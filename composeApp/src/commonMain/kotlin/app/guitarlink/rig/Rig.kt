package app.guitarlink.rig

import app.guitarlink.text.English
import app.guitarlink.text.Strings
import app.guitarlink.tuner.Tuner
import app.guitarlink.tuner.TunerReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One slot of the effect chain as the screen shows it. */
data class SlotState(
    /** The file chosen, remembered across sessions and reconnects. */
    val path: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val bypass: Boolean = false,
    /** What the engine reports once the file is loaded into a running stream. */
    val model: LoadedModel? = null,
) {
    val name: String? get() = path?.substringAfterLast('/')?.substringAfterLast('\\')?.substringBeforeLast('.')
    /** Loaded and playing at a rate it was not trained for. */
    val rateWarning: Boolean get() = model != null && !model.rateMatches
}

/** Everything the screen shows. One value, replaced whole, so the UI never sees half a change. */
data class RigState(
    val available: Boolean = true,
    val mic: MicAccess = MicAccess.NOT_ASKED,
    val devices: List<Device> = emptyList(),
    val input: Device? = null,
    val channel: Int = 0,
    /** Reading [channel] and the next as a stereo pair. */
    val stereo: Boolean = false,
    val output: Device? = null,
    val requestedBuffer: Int = 128,
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val error: String? = null,
    /** A non-error message, such as an interface that was unplugged or came back. */
    val notice: String? = null,
    val monitor: Boolean = false,
    val inputGainDb: Float = 0f,
    /**
     * Above 0 dB is fine: the engine's limiter holds the peaks under -1 dBFS, which is what
     * lets the guitar reach the loudness of other apps without clipping.
     */
    val outputGainDb: Float = 0f,
    /** How hard the output limiter is working, in dB, held and falling like a meter. */
    val limitingDb: Float = 0f,
    val inputDb: Float = -60f,
    val outputDb: Float = -60f,
    /** True for a moment after the raw input touched full scale. */
    val clipping: Boolean = false,
    val xruns: Int = 0,
    val sampleRate: Double = 0.0,
    val bufferFrames: Int = 0,
    val latencyMs: Double = 0.0,
    /** Input and output are different devices, joined on one clock. */
    val singleClock: Boolean = false,
    val tuner: TunerReading? = null,
    /** An interface that was just plugged in, offered rather than switched to. */
    val suggestion: Device? = null,
    val amp: SlotState = SlotState(),
    val cab: SlotState = SlotState(),
    /** Peak share of the audio deadline the chain is using; near 1 means dropouts. */
    val dspLoad: Float = 0f,
) {
    fun slot(slot: Slot): SlotState = when (slot) {
        Slot.AMP -> amp
        Slot.CAB -> cab
    }

    val inputs: List<Device> get() = devices.filter { it.hasInput }
    val outputs: List<Device> get() = devices.filter { it.hasOutput }
    val feedbackRisk: Boolean get() = Routing.feedbackRisk(input, output)
    val latencyQuality: LatencyQuality get() = Routing.latencyQuality(latencyMs)
}

/**
 * The live rig: picks devices, keeps a connection open, and turns what the engine
 * reports into [RigState].
 *
 * Every mutation and every poll runs on one logical thread ([rigThread]), so the
 * connection is never opened on one thread while another is reading its meters. The
 * sound itself is not here at all - it never leaves the native callback.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Rig(
    private val backend: LiveBackend,
    private val scope: CoroutineScope,
    private val store: SettingsStore = MemoryStore(),
    private val strings: Strings = English,
) {

    private val rigThread = Dispatchers.Default.limitedParallelism(1)
    private val _state = MutableStateFlow(RigState(available = backend.isAvailable))
    val state: StateFlow<RigState> = _state.asStateFlow()

    private var connection: LiveConnection? = null
    private var tuner = Tuner()
    private var tunerJob: Job? = null
    private var generation = -1
    private var clipsSeen = 0
    private var clipHoldUntil = 0L
    private var ticks = 0L

    /**
     * What the player chose, by name. CoreAudio hands out a new id when a device is
     * replugged, so the name is what lets "the interface came back" be recognised.
     */
    private var wantedInput: String? = null
    private var wantedOutput: String? = null

    fun start() {
        scope.launch(rigThread) {
            if (!backend.isAvailable) return@launch
            _state.update {
                it.copy(
                    outputGainDb = store.get(VOLUME_KEY)?.toFloatOrNull()?.coerceIn(MIN_VOLUME_DB, MAX_VOLUME_DB) ?: it.outputGainDb,
                    amp = SlotState(path = store.get(key(Slot.AMP)), bypass = store.get(bypassKey(Slot.AMP)) == "1"),
                    cab = SlotState(path = store.get(key(Slot.CAB)), bypass = store.get(bypassKey(Slot.CAB)) == "1"),
                )
            }
            rescan(initial = true)
            connect()
            launch { fastLoop() }
            launch { slowLoop() }
        }
    }

    fun stop() = scope.launch(rigThread) { disconnect() }

    fun selectInput(device: Device) = act {
        val output = preferredOutput(_state.value.devices)
            ?: if (device.hasOutput) device else _state.value.output ?: Routing.chooseOutput(device, _state.value.devices)
        wantedInput = device.name
        wantedOutput = output?.name
        val route = routeFor(device)
        _state.update { it.copy(input = device, channel = route.channel, stereo = route.stereo, output = output, suggestion = null, notice = null) }
        connect()
    }

    fun selectRoute(route: InputRoute) = act {
        _state.value.input?.let { input ->
            store.put(routeKey(input), "${route.channel}:${if (route.stereo) "stereo" else "mono"}")
        }
        _state.update { it.copy(channel = route.channel, stereo = route.stereo) }
        // No reopen: the engine switches channel in place, without a click.
        connection?.setInputChannel(route.channel)
        connection?.setInputStereo(route.stereo)
    }

    fun selectOutput(device: Device) = act {
        wantedOutput = device.name
        store.put(OUTPUT_KEY, device.name)
        _state.update { it.copy(output = device, notice = null) }
        connect()
    }

    /** The output the player chose last time, if it is plugged in. */
    private fun preferredOutput(devices: List<Device>): Device? =
        store.get(OUTPUT_KEY)?.let { name -> devices.firstOrNull { it.hasOutput && it.name == name } }

    private fun routeKey(device: Device) = "route.input.${device.name}"

    /** The channel(s) last chosen on [device], or what suits it by default. */
    private fun routeFor(device: Device): InputRoute {
        val saved = store.get(routeKey(device))?.split(':')
        val channel = saved?.getOrNull(0)?.toIntOrNull()
        if (channel != null && channel < device.inputChannels) {
            val stereo = saved.getOrNull(1) == "stereo" && channel + 1 < device.inputChannels
            return InputRoute(channel, stereo)
        }
        return Routing.defaultRoute(device)
    }

    fun setBuffer(frames: Int) = act {
        _state.update { it.copy(requestedBuffer = frames) }
        connect()
    }

    fun setMonitor(on: Boolean) = act {
        _state.update { it.copy(monitor = on) }
        connection?.monitor = on
    }

    fun setInputGainDb(db: Float) = act {
        _state.update { it.copy(inputGainDb = db) }
        connection?.inputGain = Routing.dbToGain(db)
    }

    fun setOutputGainDb(db: Float) = act {
        store.put(VOLUME_KEY, db.toString())
        _state.update { it.copy(outputGainDb = db) }
        connection?.outputGain = Routing.dbToGain(db)
    }

    fun acceptSuggestion() = act {
        val device = _state.value.suggestion ?: return@act
        val output = preferredOutput(_state.value.devices) ?: Routing.chooseOutput(device, _state.value.devices)
        wantedInput = device.name
        wantedOutput = output?.name
        val route = routeFor(device)
        _state.update { it.copy(input = device, channel = route.channel, stereo = route.stereo, output = output, suggestion = null, notice = null) }
        connect()
    }

    fun dismissSuggestion() = act { _state.update { it.copy(suggestion = null) } }

    /** Puts [path] (a .nam capture, or a .wav impulse response for the cabinet) into [slot]. */
    fun loadModel(slot: Slot, path: String) = act {
        store.put(key(slot), path)
        updateSlot(slot) { SlotState(path = path, bypass = it.bypass) }
        applySlot(slot)
    }

    fun clearModel(slot: Slot) = act {
        store.put(key(slot), null)
        updateSlot(slot) { SlotState(bypass = it.bypass) }
        try {
            connection?.loadSlot(slot, null)
        } catch (_: ModelError) {
            // Emptying a slot does not read a file; nothing to report.
        }
    }

    fun setBypass(slot: Slot, bypass: Boolean) = act {
        store.put(bypassKey(slot), if (bypass) "1" else null)
        updateSlot(slot) { it.copy(bypass = bypass) }
        connection?.setSlotBypass(slot, bypass)
    }

    private fun key(slot: Slot) = "chain.${slot.name.lowercase()}.path"
    private fun bypassKey(slot: Slot) = "chain.${slot.name.lowercase()}.bypass"

    private fun updateSlot(slot: Slot, change: (SlotState) -> SlotState) = _state.update {
        when (slot) {
            Slot.AMP -> it.copy(amp = change(it.amp))
            Slot.CAB -> it.copy(cab = change(it.cab))
        }
    }

    /**
     * Loads the slot's file into the open stream. Called on choosing a file and again
     * after every (re)connect: a new stream starts with an empty chain, possibly at a
     * different rate, so models are loaded afresh for it.
     */
    private fun applySlot(slot: Slot) {
        val c = connection
        val path = _state.value.slot(slot).path
        if (c == null || path == null) {
            updateSlot(slot) { it.copy(loading = false, model = null) }
            return
        }
        updateSlot(slot) { it.copy(loading = true, error = null) }
        try {
            val model = c.loadSlot(slot, path)
            c.setSlotBypass(slot, _state.value.slot(slot).bypass)
            updateSlot(slot) { it.copy(loading = false, model = model, error = null) }
        } catch (e: ModelError) {
            updateSlot(slot) { it.copy(loading = false, model = null, error = e.message ?: strings.fileNotRecognised) }
        }
    }

    fun retry() = act {
        rescan(initial = false)
        connect()
    }

    private fun act(block: suspend () -> Unit) {
        scope.launch(rigThread) { block() }
    }

    // ---- Connection -------------------------------------------------------------------

    private suspend fun connect() {
        disconnect()
        val s = _state.value
        val input = s.input
        val output = s.output
        if (input == null || output == null) {
            _state.update { it.copy(error = if (it.inputs.isEmpty()) strings.noInputFound else null) }
            return
        }
        if (!ensureMicAccess()) return

        _state.update { it.copy(connecting = true, error = null) }
        try {
            // 48 kHz: what amp captures are trained at. A device that cannot do it stays
            // at its own rate, and the slot then says the model will sound off.
            val c = backend.open(input, s.channel.coerceIn(0, input.inputChannels - 1), output, s.requestedBuffer, MODEL_RATE)
            c.setInputStereo(s.stereo)
            c.inputGain = Routing.dbToGain(s.inputGainDb)
            c.outputGain = Routing.dbToGain(s.outputGainDb)
            c.monitor = s.monitor && !s.feedbackRisk
            connection = c
            clipsSeen = 0
            tuner = Tuner()
            tunerJob = scope.launch(rigThread) { tuner.reading.collect { r -> _state.update { it.copy(tuner = r) } } }
            _state.update {
                it.copy(
                    connected = true, connecting = false,
                    monitor = c.monitor,
                    sampleRate = c.sampleRate, bufferFrames = c.bufferFrames,
                    latencyMs = c.latencyMillis(), xruns = 0, singleClock = c.singleClock,
                )
            }
            Slot.entries.forEach(::applySlot)
        } catch (e: LiveOpenError) {
            _state.update { it.copy(connected = false, connecting = false, error = e.message) }
        }
    }

    private fun disconnect() {
        tunerJob?.cancel()
        tunerJob = null
        connection?.close()
        connection = null
        _state.update {
            it.copy(
                connected = false, inputDb = -60f, outputDb = -60f, tuner = null, clipping = false, dspLoad = 0f, limitingDb = 0f,
                amp = it.amp.copy(model = null, loading = false), cab = it.cab.copy(model = null, loading = false),
            )
        }
    }

    /**
     * Without permission CoreAudio does not fail - it delivers silence, which looks
     * exactly like a guitar with its volume knob down. So ask first, and say which it is.
     */
    private suspend fun ensureMicAccess(): Boolean {
        var access = backend.micAccess()
        if (access == MicAccess.NOT_ASKED) {
            backend.requestMicAccess()
            _state.update { it.copy(mic = MicAccess.NOT_ASKED, notice = strings.allowMicrophone) }
            // The system dialog is up; wait for the answer (or give up after a minute).
            repeat(600) {
                delay(100)
                access = backend.micAccess()
                if (access != MicAccess.NOT_ASKED) return@repeat
            }
            _state.update { it.copy(notice = null) }
        }
        _state.update { it.copy(mic = access) }
        if (access != MicAccess.GRANTED) {
            _state.update {
                it.copy(error = strings.microphoneDenied)
            }
            return false
        }
        return true
    }

    // ---- Polling ------------------------------------------------------------------------

    private val tap = FloatArray(8192)

    /** ~30 times a second: meters and the tuner. */
    private suspend fun fastLoop() {
        while (scope.isActive) {
            delay(33)
            ticks++
            val c = connection ?: continue
            val m = c.meters()
            val now = ticks
            if (m.clips > clipsSeen) {
                clipsSeen = m.clips
                clipHoldUntil = now + 45 // ~1.5 s
            }
            val n = c.readTap(tap)
            if (n > 0) tuner.hear(tap, n, c.sampleRate.toInt())
            _state.update {
                it.copy(
                    // Meters fall slowly and rise at once, the way a needle does.
                    inputDb = maxOf(Routing.gainToDb(m.inputPeak), it.inputDb - 1.5f),
                    outputDb = maxOf(Routing.gainToDb(m.outputPeak), it.outputDb - 1.5f),
                    clipping = now < clipHoldUntil,
                    xruns = m.xruns,
                    // Peaks matter here (one late block is a click), but a needle that
                    // jumps and drops reads as noise: hold the peak and let it fall.
                    dspLoad = maxOf(m.dspLoad, it.dspLoad * 0.97f),
                    limitingDb = maxOf(m.limitingDb, it.limitingDb - 0.5f).coerceAtLeast(0f),
                )
            }
        }
    }

    /** Twice a second: devices coming and going, the connection still being there. */
    private suspend fun slowLoop() {
        while (scope.isActive) {
            delay(500)
            val gen = backend.devicesGeneration()
            if (gen != generation) {
                rescan(initial = false)
            }
            val c = connection
            if (c != null) {
                if (!c.isAlive()) {
                    disconnect()
                    _state.update { it.copy(notice = strings.unplugged(it.input?.name)) }
                } else {
                    _state.update { it.copy(latencyMs = c.latencyMillis()) }
                }
            }
        }
    }

    private suspend fun rescan(initial: Boolean) {
        generation = backend.devicesGeneration()
        val before = _state.value.devices
        val devices = backend.devices()
        val s = _state.value

        if (initial) {
            val input = Routing.chooseInput(devices)
            val output = preferredOutput(devices) ?: Routing.chooseOutput(input, devices)
            wantedInput = input?.name
            wantedOutput = output?.name
            val route = input?.let(::routeFor) ?: InputRoute(0, false)
            _state.update {
                it.copy(
                    devices = devices, input = input, output = output, mic = backend.micAccess(),
                    channel = route.channel, stereo = route.stereo,
                )
            }
            return
        }

        val input = devices.firstOrNull { it.hasInput && it.name == wantedInput }
        val output = devices.firstOrNull { it.hasOutput && it.name == wantedOutput }
        val suggestion = Routing.newInterface(before, devices, input)
        _state.update { it.copy(devices = devices, input = input, output = output, suggestion = suggestion ?: it.suggestion) }

        // What we were on was missing and is back (a cable pulled and replugged): reconnect.
        val wasMissing = s.input == null || s.output == null
        if (connection == null && wasMissing && input != null && output != null) {
            _state.update { it.copy(notice = strings.reconnected(input.name)) }
            connect()
        }
    }
}

/** The rate amp captures are trained at; what the rig asks the devices for. */
private const val MODEL_RATE = 48000.0

/** The output the player picked, by device name. */
private const val OUTPUT_KEY = "route.output"
private const val VOLUME_KEY = "output.volume.db"

/** The volume slider's range. The top is above unity on purpose; see [RigState.outputGainDb]. */
const val MIN_VOLUME_DB = -40f
const val MAX_VOLUME_DB = 12f
