package app.guitarlink.text

import androidx.compose.runtime.staticCompositionLocalOf
import app.guitarlink.rig.DeviceKind

/**
 * Every word the player reads. An interface, so a language with a missing sentence does not
 * compile. Printed labels are short on purpose: they sit on the faceplate in capitals.
 */
interface Strings {
    // Status, top right.
    val engineUnavailable: String
    val connecting: String
    val live: String
    val connectedSilent: String
    val noConnection: String
    val waitingForInterface: String

    // Banners.
    fun interfaceFound(name: String): String
    val use: String
    val notNow: String
    val tryAgain: String
    val feedbackWarning: String
    val wirelessWarning: String

    // Input.
    val input: String
    val chooseInput: String
    val channel: String
    val gain: String
    val guitar: String
    val off: String
    val offHint: String
    val clipping: String
    val clippingHint: String
    val noSignal: String
    val noSignalHint: String
    val lowSignal: String
    val lowSignalHint: String
    val goodLevel: String
    val goodLevelHint: String

    // Output.
    val output: String
    val chooseOutput: String
    val listen: String
    val volume: String
    val limiter: String
    val mutedByFeedback: String
    val switchOnToHear: String
    val limiterSquashing: String
    val limiterWorking: String
    val limiterIdle: String
    fun doubleSound(device: String): String

    // Tuner.
    val tuner: String
    val playAString: String
    val flat: String
    val inTune: String
    val sharp: String

    // Chain.
    val chain: String
    val amp: String
    val cab: String
    val loadAmp: String
    val loadCab: String
    val loading: String
    val waitingForAudio: String
    val cpuAtLimit: String
    val whereToFindAmps: String
    fun remove(slot: String): String
    fun wrongRate(trainedAt: String): String
    val pickAmpTitle: String
    val pickCabTitle: String

    // Latency.
    val latency: String
    val great: String
    val fair: String
    val high: String
    val buffer: String
    fun samples(count: Int): String
    val oneClock: String
    val twoDevices: String
    fun dropouts(count: Int): String

    fun kind(kind: DeviceKind): String

    // What the rig and the engine report.
    val noInputFound: String
    val allowMicrophone: String
    val microphoneDenied: String
    fun unplugged(device: String?): String
    fun reconnected(device: String): String
    val fileNotRecognised: String
    fun fileNotFound(path: String): String
    fun couldNotLoad(file: String?, reason: String?): String
    fun notConnected(device: String): String
    val engineMissing: String
    fun noSuchChannel(device: String): String
    fun couldNotUse(input: String, output: String): String
    fun refusedToStart(device: String, status: Int): String
    fun couldNotOpen(stage: String, status: Int): String
}

/** [language] is an ISO 639 code; anything without a translation reads in English. */
fun stringsFor(language: String): Strings = if (language.lowercase() == "pt") Portuguese else English

val LocalStrings = staticCompositionLocalOf<Strings> { English }
