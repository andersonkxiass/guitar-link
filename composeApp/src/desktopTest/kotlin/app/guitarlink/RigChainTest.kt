package app.guitarlink

import app.guitarlink.rig.Device
import app.guitarlink.rig.DeviceKind
import app.guitarlink.rig.KNOWN_MODELERS
import app.guitarlink.rig.LiveBackend
import app.guitarlink.rig.LiveConnection
import app.guitarlink.rig.LoadedModel
import app.guitarlink.rig.MemoryStore
import app.guitarlink.rig.Meters
import app.guitarlink.rig.MicAccess
import app.guitarlink.rig.ModelError
import app.guitarlink.rig.Rig
import app.guitarlink.rig.RigState
import app.guitarlink.rig.Slot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** The rig's handling of the effect chain, against a backend that records what it is asked. */
class RigChainTest {

    /** An amp modeler, named from the table the rig recognises them by. */
    private val modeler = Device(1, KNOWN_MODELERS.first().uppercase(), 4, 4, DeviceKind.INTERFACE, 48000.0)
    private val speakers = Device(2, "Alto-falantes (MacBook Pro)", 0, 2, DeviceKind.BUILT_IN, 44100.0, isDefaultOutput = true)

    /** Every connection opened, and what each was asked to load, in order. */
    private val opened = mutableListOf<Recorder>()

    private inner class Recorder : LiveConnection {
        val loads = mutableListOf<Pair<Slot, String?>>()
        val bypasses = mutableListOf<Pair<Slot, Boolean>>()
        override val sampleRate = 48000.0
        override val bufferFrames = 128
        override var inputGain = 1f
        override var outputGain = 1f
        override var monitor = false
        override fun setInputChannel(channel: Int) = Unit
        var stereo: Boolean? = null
        override fun setInputStereo(stereo: Boolean) {
            this.stereo = stereo
        }
        override fun meters() = Meters(0f, 0f, 0, 0)
        override fun latencyMillis() = 5.0
        override fun isAlive() = true
        override fun readTap(into: FloatArray) = 0
        override fun close() = Unit
        override fun loadSlot(slot: Slot, path: String?): LoadedModel? {
            synchronized(loads) { loads += slot to path }
            if (path != null && "broken" in path) throw ModelError("missing required key \"version\"")
            return path?.let { LoadedModel(48000.0, true, it.endsWith(".wav")) }
        }
        override fun setSlotBypass(slot: Slot, bypass: Boolean) {
            synchronized(bypasses) { bypasses += slot to bypass }
        }
    }

    private val backend = object : LiveBackend {
        override val isAvailable = true
        override fun devices() = listOf(modeler, speakers)
        override fun devicesGeneration() = 1
        override fun micAccess() = MicAccess.GRANTED
        override fun requestMicAccess() = Unit
        override fun open(input: Device, channel: Int, output: Device, bufferFrames: Int, sampleRate: Double): LiveConnection {
            assertEquals(48000.0, sampleRate, "the rig should ask for the rate captures are trained at")
            return Recorder().also { synchronized(opened) { opened += it } }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    private fun Rig.awaitState(timeoutMs: Long = 3000, what: String, test: (RigState) -> Boolean): RigState {
        val until = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < until) {
            val s = state.value
            if (test(s)) return s
            Thread.sleep(10)
        }
        fail("timed out waiting for $what; state was ${state.value}")
    }

    @Test
    fun aChosenAmpIsLoadedAndRememberedForNextTime() {
        val store = MemoryStore()
        val rig = Rig(backend, scope, store).apply { start() }
        rig.awaitState(what = "connection") { it.connected }

        rig.loadModel(Slot.AMP, "/models/Plexi.nam")
        val s = rig.awaitState(what = "amp loaded") { it.amp.model != null }

        assertEquals("Plexi", s.amp.name)
        assertEquals(Slot.AMP to "/models/Plexi.nam", opened.last().loads.last())
        assertEquals("/models/Plexi.nam", store.get("chain.amp.path"))
    }

    @Test
    fun aNewConnectionGetsTheChainLoadedAgain() {
        val store = MemoryStore().apply {
            put("chain.amp.path", "/models/Plexi.nam")
            put("chain.cab.path", "/irs/4x12.wav")
            put("chain.cab.bypass", "1")
        }
        val rig = Rig(backend, scope, store).apply { start() }
        rig.awaitState(what = "chain on first connection") { it.amp.model != null && it.cab.model != null }

        rig.setBuffer(256) // reopens the stream
        rig.awaitState(what = "second connection") { opened.size >= 2 && it.connected && it.amp.model != null && it.cab.model != null }

        val second = opened[1]
        assertTrue(Slot.AMP to "/models/Plexi.nam" in second.loads, "amp not reloaded: ${second.loads}")
        assertTrue(Slot.CAB to "/irs/4x12.wav" in second.loads, "cab not reloaded: ${second.loads}")
        assertTrue(Slot.CAB to true in second.bypasses, "the cab's bypass was not carried over")
    }

    @Test
    fun aBrokenFileIsAMessageNotACrash() {
        val rig = Rig(backend, scope, MemoryStore()).apply { start() }
        rig.awaitState(what = "connection") { it.connected }

        rig.loadModel(Slot.AMP, "/models/broken.nam")
        val s = rig.awaitState(what = "error") { it.amp.error != null }

        assertNull(s.amp.model)
        assertTrue(s.connected, "a bad model must not take the audio down")
        assertTrue("version" in s.amp.error!!)
    }

    @Test
    fun clearingASlotEmptiesItInTheEngineAndForgetsIt() {
        val store = MemoryStore().apply { put("chain.amp.path", "/models/Plexi.nam") }
        val rig = Rig(backend, scope, store).apply { start() }
        rig.awaitState(what = "amp loaded") { it.amp.model != null }

        rig.clearModel(Slot.AMP)
        rig.awaitState(what = "amp cleared") { it.amp.path == null }

        assertEquals(Slot.AMP to null, opened.last().loads.last())
        assertNull(store.get("chain.amp.path"))
    }

    @Test
    fun aModelerIsReadAsItsProcessedStereoPair() {
        val rig = Rig(backend, scope, MemoryStore()).apply { start() }
        val s = rig.awaitState(what = "connection") { it.connected }

        assertEquals(0, s.channel)
        assertTrue(s.stereo, "a modeler's USB 1/2 is its processed stereo sound")
        assertEquals(true, opened.last().stereo)
    }

    @Test
    fun theChosenOutputAndChannelAreKeptForNextTime() {
        val store = MemoryStore()
        val first = Rig(backend, scope, store).apply { start() }
        first.awaitState(what = "connection") { it.connected }
        first.selectOutput(speakers)
        first.selectRoute(app.guitarlink.rig.InputRoute(2, stereo = false))
        first.awaitState(what = "speakers") { it.output == speakers && it.channel == 2 && it.connected }
        first.stop()

        val second = Rig(backend, scope, store).apply { start() }
        val s = second.awaitState(what = "second session") { it.connected }
        assertEquals(speakers, s.output, "the Mac's output should be remembered, not replaced by the interface's")
        assertEquals(2, s.channel)
        assertEquals(false, s.stereo)
    }

    @Test
    fun theVolumeStartsAtUnityAndIsRemembered() {
        val store = MemoryStore()
        val first = Rig(backend, scope, store).apply { start() }
        val s = first.awaitState(what = "connection") { it.connected }
        assertEquals(0f, s.outputGainDb, "with the limiter there is no reason to start below unity")

        first.setOutputGainDb(8f)
        first.awaitState(what = "volume") { it.outputGainDb == 8f }
        first.stop()

        val second = Rig(backend, scope, store).apply { start() }
        second.awaitState(what = "remembered volume") { it.connected && it.outputGainDb == 8f }
    }
}

