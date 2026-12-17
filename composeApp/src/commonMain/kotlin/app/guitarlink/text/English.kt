package app.guitarlink.text

import app.guitarlink.rig.DeviceKind

object English : Strings {
    override val engineUnavailable = "Audio engine unavailable"
    override val connecting = "Connecting…"
    override val live = "Live"
    override val connectedSilent = "Connected · sound off"
    override val noConnection = "Not connected"
    override val waitingForInterface = "Waiting for an interface"

    override fun interfaceFound(name: String) = "$name was plugged in. Use it as the guitar input?"
    override val use = "Use"
    override val notNow = "Not now"
    override val tryAgain = "Try again"
    override val feedbackWarning = "The built-in microphone and speakers together will howl. Listen on headphones or on the interface's output."
    override val wirelessWarning = "Bluetooth headphones delay the sound by 100–200 ms. To play, use wired headphones on the interface."

    override val input = "Input"
    override val chooseInput = "Choose the interface"
    override val channel = "Channel"
    override val gain = "Gain"
    override val guitar = "Guitar"
    override val off = "Off"
    override val offHint = "Connect the interface to start."
    override val clipping = "Clipping"
    override val clippingHint = "Turn the gain down on the interface."
    override val noSignal = "No signal"
    override val noSignalHint = "Play a string; check the cable and the interface's gain."
    override val lowSignal = "Low signal"
    override val lowSignalHint = "Turn the gain up on the interface."
    override val goodLevel = "Good level"
    override val goodLevelHint = "The guitar is coming through well."

    override val output = "Output"
    override val chooseOutput = "Choose where to listen"
    override val listen = "Listen"
    override val volume = "Volume"
    override val limiter = "Limiter"
    override val mutedByFeedback = "Off, so it does not howl."
    override val switchOnToHear = "Flip the switch to hear the guitar."
    override val limiterSquashing = "The sound is getting squashed. Turn the volume down here or up on the Mac."
    override val limiterWorking = "Holding the peaks back from clipping."
    override val limiterIdle = "No clipping: peaks stay under −1 dB."
    override fun doubleSound(device: String) =
        "$device already plays its own sound on its headphones and outputs; the app adds a late copy on top " +
            "and the tone turns muddy. To play through the Mac, choose the Mac's headphones or speakers here."

    override val tuner = "Tuner"
    override val playAString = "Play a string"
    override val flat = "Flat"
    override val inTune = "In tune"
    override val sharp = "Sharp"

    override val chain = "Chain"
    override val amp = "Amp"
    override val cab = "Cab"
    override val loadAmp = "Load a .nam capture"
    override val loadCab = "Load a .wav IR"
    override val loading = "Loading…"
    override val waitingForAudio = "Waiting for audio"
    override val cpuAtLimit = "The amp is at the CPU's limit: raise the buffer to avoid clicks."
    override val whereToFindAmps = "Free captures of real amps: tonehunt.org. If the capture has no cabinet, load an IR."
    override fun remove(slot: String) = "Remove $slot"
    override fun wrongRate(trainedAt: String) =
        "This model was trained at $trainedAt and the interface is at another rate: it will sound different."
    override val pickAmpTitle = "Choose an amp capture (.nam)"
    override val pickCabTitle = "Choose a cabinet (.wav or .nam)"

    override val latency = "Latency"
    override val great = "Great"
    override val fair = "Good"
    override val high = "High"
    override val buffer = "Buffer"
    override fun samples(count: Int) = "$count samples"
    override val oneClock = "input and output on one clock"
    override val twoDevices = "input and output on different devices"
    override fun dropouts(count: Int) = "$count dropouts. Hearing clicks? Raise the buffer"

    override fun kind(kind: DeviceKind) = when (kind) {
        DeviceKind.INTERFACE -> "Interface"
        DeviceKind.BUILT_IN -> "Built-in"
        DeviceKind.WIRELESS -> "Wireless"
        DeviceKind.VIRTUAL -> "Virtual"
        DeviceKind.PHONE -> "iPhone"
        DeviceKind.OTHER -> "Other"
    }

    override val noInputFound = "No audio input found."
    override val allowMicrophone = "Allow microphone access to hear the guitar."
    override val microphoneDenied =
        "No microphone permission. Allow it in System Settings › Privacy & Security › Microphone, then try again."
    override fun unplugged(device: String?) = "${device ?: "The interface"} was unplugged."
    override fun reconnected(device: String) = "$device is back."
    override val fileNotRecognised = "File not recognised."
    override fun fileNotFound(path: String) = "File not found: $path"
    override fun couldNotLoad(file: String?, reason: String?) = "Could not load $file: $reason"
    override fun notConnected(device: String) = "$device is no longer connected."
    override val engineMissing = "The audio engine is not available on this system."
    override fun noSuchChannel(device: String) = "$device does not have that input channel."
    override fun couldNotUse(input: String, output: String) = "Could not use $input → $output. Is it still connected?"
    override fun refusedToStart(device: String, status: Int) =
        "$device is connected but refused to start its audio (OSStatus $status). " +
            "Unplug the USB cable and plug it back in, straight into the Mac if you can, then press Try again."
    override fun couldNotOpen(stage: String, status: Int) = "Could not open the audio ($stage, OSStatus $status)."
}
