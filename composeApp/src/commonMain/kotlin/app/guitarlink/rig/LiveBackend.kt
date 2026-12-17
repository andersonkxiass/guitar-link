package app.guitarlink.rig

/**
 * What the rig needs from a platform's audio system, and nothing more.
 *
 * The desktop implementation sits on the shared native engine (CoreAudio, through
 * `io.github.andersonkxiass.tonewire.LiveAudio`); a phone would sit on Oboe or
 * AVAudioEngine. Everything above this line - choosing devices, meters, the tuner,
 * reacting to a cable being pulled - is common code and is written once.
 */
interface LiveBackend {
    val isAvailable: Boolean
    fun devices(): List<Device>

    /** Changes whenever a device is plugged in or out; cheap enough to poll. */
    fun devicesGeneration(): Int

    fun micAccess(): MicAccess
    fun requestMicAccess()

    /**
     * [sampleRate] is asked of the devices (0 keeps theirs); amp captures are trained at
     * 48 kHz and sound wrong at any other rate.
     *
     * @throws LiveOpenError with a message a player can act on.
     */
    fun open(input: Device, channel: Int, output: Device, bufferFrames: Int, sampleRate: Double = 0.0): LiveConnection
}

interface LiveConnection : AutoCloseable {
    val sampleRate: Double
    val bufferFrames: Int
    /** Two devices running on one clock (an aggregate), rather than bridged by a ring. */
    val singleClock: Boolean get() = false
    var inputGain: Float
    var outputGain: Float
    var monitor: Boolean
    fun setInputChannel(channel: Int)
    /** Takes the channel and the next as a stereo pair rather than one channel on both sides. */
    fun setInputStereo(stereo: Boolean)
    fun meters(): Meters
    fun latencyMillis(): Double
    fun isAlive(): Boolean
    fun readTap(into: FloatArray): Int

    /**
     * Loads [path] into [slot], or empties it when null. Slow (parse and prewarm), so call
     * off the UI thread; the old model plays until the new one is ready.
     *
     * @throws ModelError with the reason the file was refused.
     */
    fun loadSlot(slot: Slot, path: String?): LoadedModel?
    fun setSlotBypass(slot: Slot, bypass: Boolean)
}

/** The effect chain, in the order the guitar goes through it. */
enum class Slot {
    /** A Neural Amp Modeler capture (.nam) of an amp, pedal or full rig. */
    AMP,
    /** A cabinet: an impulse response (.wav) or a .nam capture of one. */
    CAB,
}

data class LoadedModel(
    val expectedRate: Double?,
    /** False when the stream is not at the rate the model was trained at, and it cannot adapt. */
    val rateMatches: Boolean,
    val isImpulseResponse: Boolean,
)

class ModelError(message: String) : Exception(message)

/** Where the rig remembers things between sessions (which amp was loaded). */
interface SettingsStore {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

class MemoryStore : SettingsStore {
    private val values = mutableMapOf<String, String>()
    override fun get(key: String) = values[key]
    override fun put(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

data class Device(
    val id: Int,
    val name: String,
    val inputChannels: Int,
    val outputChannels: Int,
    val kind: DeviceKind,
    val sampleRate: Double,
    val isDefaultInput: Boolean = false,
    val isDefaultOutput: Boolean = false,
) {
    val hasInput: Boolean get() = inputChannels > 0
    val hasOutput: Boolean get() = outputChannels > 0
}

/** What a player cares about in how a device is attached. */
enum class DeviceKind {
    /** USB, Thunderbolt, FireWire, PCI: an audio interface or an amp modeler. */
    INTERFACE,
    BUILT_IN,
    /** Bluetooth, AirPlay: tens of milliseconds late, whatever the buffer. */
    WIRELESS,
    /** Aggregate and virtual devices (Loopback, BlackHole, Audio MIDI Setup aggregates). */
    VIRTUAL,
    /** An iPhone's microphone over Continuity. */
    PHONE,
    OTHER,
}

enum class MicAccess { NOT_ASKED, DENIED, GRANTED }

data class Meters(
    val inputPeak: Float,
    val outputPeak: Float,
    val clips: Int,
    val xruns: Int,
    /** Peak share of the block time the chain used; near 1 means dropouts. */
    val dspLoad: Float = 0f,
    /** How far the output limiter pulled the peaks down, in dB; 0 when it is idle. */
    val limitingDb: Float = 0f,
)

class LiveOpenError(message: String) : Exception(message)
