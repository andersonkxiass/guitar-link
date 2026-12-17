package app.guitarlink.rig

import kotlin.math.log10
import kotlin.math.pow

/**
 * The decisions a player should not have to make: which device the guitar is probably
 * on, where to listen, and when listening would howl. Pure functions, so they are tested
 * with lists of made-up devices rather than with cables.
 */
object Routing {

    /**
     * The input a guitar is most likely plugged into. An interface beats everything
     * (that is what a guitarist plugs in); after that the system default, unless it is
     * wireless - AirPods' microphone is the default on many Macs and is never the guitar.
     */
    fun chooseInput(devices: List<Device>): Device? {
        val inputs = devices.filter { it.hasInput }
        return inputs.firstOrNull { it.kind == DeviceKind.INTERFACE }
            ?: inputs.firstOrNull { it.isDefaultInput && it.kind != DeviceKind.WIRELESS }
            ?: inputs.firstOrNull { it.kind == DeviceKind.BUILT_IN }
            ?: inputs.firstOrNull()
    }

    /**
     * Where to listen. The input's own device when it has outputs - the headphone jack on
     * the interface is the lowest-latency path there is, one clock and no ring - and
     * otherwise the system's default output.
     */
    fun chooseOutput(input: Device?, devices: List<Device>): Device? {
        if (input != null && input.hasOutput) return devices.firstOrNull { it.id == input.id } ?: input
        val outputs = devices.filter { it.hasOutput }
        return outputs.firstOrNull { it.isDefaultOutput } ?: outputs.firstOrNull()
    }

    /**
     * An amp modeler (see [KNOWN_MODELERS]): its first USB pair carries its own
     * processed, stereo sound, and it has its own headphone and line outputs.
     */
    fun isModeler(device: Device?): Boolean {
        val name = device?.name?.lowercase() ?: return false
        return KNOWN_MODELERS.any { it in name }
    }

    /**
     * What to read from [device] when the player has not chosen: a modeler's processed
     * stereo pair (what a DAW records from it), or the first input of anything else -
     * where a guitar is plugged on a plain interface.
     */
    fun defaultRoute(device: Device): InputRoute =
        if (isModeler(device) && device.inputChannels >= 2) InputRoute(0, stereo = true) else InputRoute(0, stereo = false)

    /** Stereo pairs first (1+2, 3+4), then each channel alone. */
    fun routes(device: Device): List<InputRoute> {
        val n = device.inputChannels.coerceAtMost(8)
        if (n <= 1) return listOf(InputRoute(0, false))
        return (0 until n - 1 step 2).map { InputRoute(it, true) } + (0 until n).map { InputRoute(it, false) }
    }

    /** A microphone in the same room as the speaker it feeds: monitoring will howl. */
    fun feedbackRisk(input: Device?, output: Device?): Boolean =
        input != null && output != null &&
            input.kind == DeviceKind.BUILT_IN && output.kind == DeviceKind.BUILT_IN

    /**
     * After a rescan, the same device again. CoreAudio ids are not stable across a
     * reconnect, so a device that disappeared and came back is found by name.
     */
    fun reidentify(previous: Device?, devices: List<Device>): Device? {
        if (previous == null) return null
        return devices.firstOrNull { it.id == previous.id && it.name == previous.name }
            ?: devices.firstOrNull { it.name == previous.name }
    }

    /**
     * An interface that has just appeared while the rig is on something lesser - worth
     * offering, never worth switching to behind the player's back mid-song.
     */
    fun newInterface(before: List<Device>, after: List<Device>, current: Device?): Device? {
        if (current?.kind == DeviceKind.INTERFACE) return null
        val known = before.map { it.name }.toSet()
        return after.firstOrNull { it.kind == DeviceKind.INTERFACE && it.hasInput && it.name !in known }
    }

    fun dbToGain(db: Float): Float = 10f.pow(db / 20f)

    /** Linear peak to dBFS, floored so silence is a number a meter can draw. */
    fun gainToDb(gain: Float, floor: Float = -60f): Float =
        if (gain <= 0f) floor else (20f * log10(gain)).coerceAtLeast(floor)

    /** How a latency feels under the fingers. */
    fun latencyQuality(ms: Double): LatencyQuality = when {
        ms <= 0.0 -> LatencyQuality.UNKNOWN
        ms < 10.0 -> LatencyQuality.GREAT
        ms < 20.0 -> LatencyQuality.OK
        else -> LatencyQuality.HIGH
    }
}

enum class LatencyQuality { UNKNOWN, GREAT, OK, HIGH }

/** Which input channel(s) the rig reads: [channel] alone, or it and the next as a pair. */
data class InputRoute(val channel: Int, val stereo: Boolean) {
    val label: String get() = if (stereo) "${channel + 1}+${channel + 2}" else "${channel + 1}"
}

/**
 * Name fragments of amp modelers that send their processed sound as a stereo pair on USB
 * 1/2, matched against the device name CoreAudio reports. Data, not a recommendation.
 */
internal val KNOWN_MODELERS = listOf("fm3", "fm9", "axe-fx", "helix", "hx stomp", "quad cortex", "kemper", "headrush", "gt-1000", "tonex")
