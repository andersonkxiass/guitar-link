package app.guitarlink

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.guitarlink.rig.MicAccess
import app.guitarlink.rig.Rig
import app.guitarlink.rig.Routing
import app.guitarlink.rig.Slot
import app.guitarlink.text.Strings
import app.guitarlink.text.stringsFor
import app.guitarlink.ui.App
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers

fun main(args: Array<String>) {
    if ("--probe" in args) return probe(models = args.dropWhile { it != "--amp" }.drop(1))

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val strings = stringsFor(Locale.getDefault(Locale.Category.DISPLAY).language)
    val rig = Rig(DesktopLiveBackend(strings), scope, PreferencesStore(), strings).also { it.start() }

    application {
        Window(
            onCloseRequest = {
                rig.stop()
                scope.cancel()
                exitApplication()
            },
            title = "Guitar Link",
            state = rememberWindowState(width = 1180.dp, height = 860.dp),
        ) {
            App(rig, strings, labelFont, pickModel = { slot -> pickModelFile(window, slot, strings) })
        }
    }
}

/** The macOS file chooser, limited to what the slot can load. */
private fun pickModelFile(owner: Frame, slot: Slot, strings: Strings): String? {
    val dialog = FileDialog(owner, if (slot == Slot.AMP) strings.pickAmpTitle else strings.pickCabTitle, FileDialog.LOAD)
    val extensions = if (slot == Slot.AMP) setOf("nam") else setOf("wav", "nam")
    dialog.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in extensions }
    dialog.isVisible = true
    val file = dialog.file ?: return null
    return File(dialog.directory, file).absolutePath
}

/**
 * No window: list devices, show what the rig would choose, and - only if microphone
 * access was already granted - open that route for two seconds with monitoring off and
 * report what came back. Never triggers the system's permission dialog.
 */
private fun probe(models: List<String>) {
    val backend = DesktopLiveBackend()
    println("engine available: ${backend.isAvailable}")
    val devices = backend.devices()
    devices.forEach {
        println("  [${it.id}] ${it.name}  in=${it.inputChannels} out=${it.outputChannels}  ${it.kind}  ${it.sampleRate} Hz" +
            (if (it.isDefaultInput) "  (default in)" else "") + (if (it.isDefaultOutput) "  (default out)" else ""))
    }
    val input = Routing.chooseInput(devices)
    val output = Routing.chooseOutput(input, devices)
    println("would choose: input=${input?.name} -> output=${output?.name}; feedback risk=${Routing.feedbackRisk(input, output)}")

    val mic = backend.micAccess()
    println("microphone access: $mic")
    if (mic != MicAccess.GRANTED || input == null || output == null) {
        println("not opening a stream (needs granted access and both devices)")
        return
    }
    backend.open(input, 0, output, 128, 48000.0).use { c ->
        println("opened: ${c.sampleRate} Hz, buffer ${c.bufferFrames}, latency ${"%.1f".format(c.latencyMillis())} ms")
        val tap = FloatArray(16384)
        var samples = 0
        var peak = 0f
        repeat(20) {
            Thread.sleep(100)
            samples += c.readTap(tap)
            peak = maxOf(peak, c.meters().inputPeak)
        }
        val m = c.meters()
        println("2 s: $samples tap samples (expected ~${(c.sampleRate * 2).toInt()}), input peak ${"%.1f".format(Routing.gainToDb(peak))} dBFS, xruns ${m.xruns}, alive ${c.isAlive()}")

        // Each model is loaded into the running stream, replacing the one before it - the
        // swap the engine must make without a click or a crash.
        for (path in models) {
            val started = System.nanoTime()
            val loaded = c.loadSlot(Slot.AMP, path)
            val loadMs = (System.nanoTime() - started) / 1e6
            c.meters() // reset the peaks so the next read covers only this model
            var load = 0f
            repeat(20) {
                Thread.sleep(100)
                load = maxOf(load, c.meters().dspLoad)
            }
            println("amp ${File(path).name}: loaded in ${"%.0f".format(loadMs)} ms, $loaded, peak chain load ${"%.0f".format(load * 100)}% of the deadline, xruns ${c.meters().xruns}, alive ${c.isAlive()}")
        }
        if (models.isNotEmpty()) {
            c.loadSlot(Slot.AMP, null)
            println("amp removed; xruns ${c.meters().xruns}")
        }
    }
    println("closed")
}
