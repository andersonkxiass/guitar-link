package app.guitarlink

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import app.guitarlink.rig.Device
import app.guitarlink.rig.DeviceKind
import app.guitarlink.rig.KNOWN_MODELERS
import app.guitarlink.rig.LiveBackend
import app.guitarlink.rig.LiveConnection
import app.guitarlink.rig.LoadedModel
import app.guitarlink.rig.MemoryStore
import app.guitarlink.rig.Slot
import app.guitarlink.rig.Meters
import app.guitarlink.rig.MicAccess
import app.guitarlink.rig.Rig
import app.guitarlink.text.English
import app.guitarlink.text.Portuguese
import app.guitarlink.text.Strings
import app.guitarlink.ui.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Renders the whole screen off-screen against a pretend audio interface with a guitar playing an A
 * slightly sharp, and writes it to build/screenshots/ - a look at the UI without
 * a window, a microphone or a cable.
 */
class ScreenshotTest {

    private val usbInterface = Device(1, "USB Audio Interface", 4, 4, DeviceKind.INTERFACE, 48000.0)
    private val mic = Device(2, "Microfone (MacBook Pro)", 1, 0, DeviceKind.BUILT_IN, 44100.0, isDefaultInput = true)
    private val speakers = Device(3, "Alto-falantes (MacBook Pro)", 0, 2, DeviceKind.BUILT_IN, 44100.0, isDefaultOutput = true)

    private class FakeConnection : LiveConnection {
        override val sampleRate = 48000.0
        override val bufferFrames = 128
        override var inputGain = 1f
        override var outputGain = 1f
        override var monitor = false
        private var phase = 0.0
        override fun setInputChannel(channel: Int) = Unit
        override fun setInputStereo(stereo: Boolean) = Unit
        override fun meters() = Meters(0.12f, 0.06f, 0, 0, dspLoad = 0.18f)
        override fun latencyMillis() = 6.8
        override fun isAlive() = true
        override fun readTap(into: FloatArray): Int {
            // An A string a little sharp: 111 Hz against 110.
            val n = 1600
            for (i in 0 until n) {
                into[i] = (0.3 * sin(phase)).toFloat()
                phase += 2 * PI * 111.0 / sampleRate
            }
            return n
        }
        override fun close() = Unit
        override fun loadSlot(slot: Slot, path: String?) =
            path?.let { LoadedModel(48000.0, rateMatches = true, isImpulseResponse = it.endsWith(".wav")) }
        override fun setSlotBypass(slot: Slot, bypass: Boolean) = Unit
    }

    private class FakeBackend(val devices: List<Device>) : LiveBackend {
        override val isAvailable = true
        override fun devices() = devices
        override fun devicesGeneration() = 1
        override fun micAccess() = MicAccess.GRANTED
        override fun requestMicAccess() = Unit
        override fun open(input: Device, channel: Int, output: Device, bufferFrames: Int, sampleRate: Double): LiveConnection = FakeConnection()
    }

    @Test
    fun rendersTheMainScreen() {
        val store = MemoryStore().apply {
            put("chain.amp.path", "/Users/me/Models/Plexi 1959 Crunch.nam")
            put("chain.cab.path", "/Users/me/IRs/4x12 Greenback SM57.wav")
        }
        render("app", listOf(mic, speakers, usbInterface), 1180, 860, store)
    }

    @Test
    fun rendersInPortuguese() = render("app-pt", listOf(usbInterface), 1180, 860, strings = Portuguese)

    @Test
    fun rendersWithNothingLoaded() = render("app-empty", listOf(usbInterface), 1180, 860)

    @Test
    fun rendersWithNoDevice() = render("app-no-device", emptyList(), 1180, 860)

    /** The busiest screen: stereo routes, the double-sound warning, a full chain hint. */
    @Test
    fun rendersWithAModeler() = render(
        "app-modeler",
        listOf(usbInterface.copy(name = KNOWN_MODELERS.first().uppercase())),
        1180,
        860,
    )

    @Test
    fun rendersNarrow() = render("app-narrow", listOf(mic, speakers, usbInterface), 560, 1700)

    private fun render(name: String, devices: List<Device>, width: Int, height: Int, store: MemoryStore = MemoryStore(), strings: Strings = English) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val rig = Rig(FakeBackend(devices), scope, store, strings)
        rig.start()
        rig.setMonitor(true)
        Thread.sleep(1500) // let the meters and the tuner settle

        val scene = ImageComposeScene(width * 2, height * 2, Density(2f)) { App(rig, strings, labelFont) }
        repeat(3) { scene.render(it * 16_000_000L) }
        val bytes = scene.render(100_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        val out = File("build/screenshots/$name.png").apply { parentFile.mkdirs() }
        out.writeBytes(bytes)
        scene.close()
        scope.cancel()
        println("[screenshot] ${out.absolutePath}")
        assertTrue(out.length() > 10_000)
    }
}
