package app.guitarlink

import app.guitarlink.rig.Device
import app.guitarlink.rig.DeviceKind
import app.guitarlink.rig.LiveBackend
import app.guitarlink.rig.LoadedModel
import app.guitarlink.rig.ModelError
import app.guitarlink.rig.Slot
import app.guitarlink.rig.LiveConnection
import app.guitarlink.rig.LiveOpenError
import app.guitarlink.rig.Meters
import app.guitarlink.rig.MicAccess
import io.github.andersonkxiass.tonewire.AudioDevice
import io.github.andersonkxiass.tonewire.ChainSlot
import io.github.andersonkxiass.tonewire.ModelLoadException
import io.github.andersonkxiass.tonewire.LiveAudio
import io.github.andersonkxiass.tonewire.LiveAudioException
import io.github.andersonkxiass.tonewire.LiveStream
import io.github.andersonkxiass.tonewire.MicPermission
import io.github.andersonkxiass.tonewire.Transport
import app.guitarlink.text.English
import app.guitarlink.text.Strings
import java.io.File

/** The rig on the shared native engine: CoreAudio, with the render path in C. */
class DesktopLiveBackend(private val strings: Strings = English) : LiveBackend {

    /** The engine's own device records, so open() can hand back exactly what it listed. */
    private var known: Map<Int, AudioDevice> = emptyMap()

    override val isAvailable: Boolean get() = LiveAudio.isAvailable

    override fun devices(): List<Device> {
        val devices = LiveAudio.devices()
        known = devices.associateBy { it.id }
        return devices.map { it.toDevice() }
    }

    override fun devicesGeneration(): Int = LiveAudio.devicesGeneration()

    override fun micAccess(): MicAccess = when (LiveAudio.micPermission()) {
        MicPermission.GRANTED -> MicAccess.GRANTED
        MicPermission.NOT_ASKED -> MicAccess.NOT_ASKED
        MicPermission.DENIED, MicPermission.RESTRICTED -> MicAccess.DENIED
    }

    override fun requestMicAccess() = LiveAudio.requestMicPermission()

    override fun open(input: Device, channel: Int, output: Device, bufferFrames: Int, sampleRate: Double): LiveConnection {
        val i = known[input.id] ?: throw LiveOpenError(strings.notConnected(input.name))
        val o = known[output.id] ?: throw LiveOpenError(strings.notConnected(output.name))
        return try {
            Connection(LiveAudio.open(i, channel, o, bufferFrames, sampleRate), strings)
        } catch (e: LiveAudioException) {
            throw LiveOpenError(explain(e, input, output))
        }
    }

    private fun explain(e: LiveAudioException, input: Device, output: Device): String = when (e.stage) {
        LiveAudioException.Stage.UNAVAILABLE -> strings.engineMissing
        LiveAudioException.Stage.CHANNEL -> strings.noSuchChannel(input.name)
        LiveAudioException.Stage.DEVICE -> strings.couldNotUse(input.name, output.name)
        // 'what' at start is the device itself refusing to run - seen with a USB interface
        // behind a hub, where no app could start it, not even a bare CoreAudio IOProc. Nothing
        // the app changes fixes that; reconnecting the cable usually does.
        LiveAudioException.Stage.START -> strings.refusedToStart(input.name, e.status)
        else -> strings.couldNotOpen(e.stage.name.lowercase(), e.status)
    }

    private class Connection(private val stream: LiveStream, private val strings: Strings) : LiveConnection {
        override val sampleRate: Double get() = stream.sampleRate
        override val bufferFrames: Int get() = stream.bufferFrames
        override var inputGain: Float
            get() = stream.inputGain
            set(v) { stream.inputGain = v }
        override var outputGain: Float
            get() = stream.outputGain
            set(v) { stream.outputGain = v }
        override var monitor: Boolean
            get() = stream.monitor
            set(v) { stream.monitor = v }

        override fun setInputChannel(channel: Int) = stream.setInputChannel(channel)
        override fun setInputStereo(stereo: Boolean) = stream.setInputStereo(stereo)
        override val singleClock: Boolean get() = stream.usesAggregate
        override fun meters(): Meters =
            stream.readMeters().let { Meters(it.inputPeak, it.outputPeak, it.clips, it.xruns, it.dspLoad, it.limitingDb) }
        override fun latencyMillis(): Double = stream.latencyMillis()
        override fun isAlive(): Boolean = stream.isAlive()
        override fun readTap(into: FloatArray): Int = stream.readTap(into)
        override fun close() = stream.close()

        override fun loadSlot(slot: Slot, path: String?): LoadedModel? {
            if (path != null && !File(path).isFile) throw ModelError(strings.fileNotFound(path))
            return try {
                stream.loadSlot(slot.toChain(), path?.let(::File))?.let {
                    LoadedModel(it.expectedRate, it.rateMatches, it.isImpulseResponse)
                }
            } catch (e: ModelLoadException) {
                throw ModelError(strings.couldNotLoad(path?.substringAfterLast('/'), e.message))
            }
        }

        override fun setSlotBypass(slot: Slot, bypass: Boolean) = stream.setSlotBypass(slot.toChain(), bypass)

        private fun Slot.toChain() = when (this) {
            Slot.AMP -> ChainSlot.AMP
            Slot.CAB -> ChainSlot.CAB
        }
    }
}

internal fun AudioDevice.toDevice() = Device(
    id = id,
    name = name,
    inputChannels = inputChannels,
    outputChannels = outputChannels,
    kind = when (transport) {
        Transport.USB, Transport.THUNDERBOLT, Transport.FIREWIRE, Transport.PCI, Transport.AVB -> DeviceKind.INTERFACE
        Transport.BUILT_IN -> DeviceKind.BUILT_IN
        Transport.BLUETOOTH, Transport.BLUETOOTH_LE, Transport.AIRPLAY -> DeviceKind.WIRELESS
        Transport.AGGREGATE, Transport.VIRTUAL -> DeviceKind.VIRTUAL
        Transport.CONTINUITY -> DeviceKind.PHONE
        Transport.HDMI, Transport.DISPLAY_PORT, Transport.UNKNOWN -> DeviceKind.OTHER
    },
    sampleRate = sampleRate,
    isDefaultInput = isDefaultInput,
    isDefaultOutput = isDefaultOutput,
)
