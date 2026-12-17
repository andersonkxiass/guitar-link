package app.guitarlink.rig

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoutingTest {

    // A MacBook as CoreAudio lists it, plus a USB interface plugged in.
    private val airpodsMic = Device(113, "AirPods", 1, 0, DeviceKind.WIRELESS, 24000.0, isDefaultInput = true)
    private val airpods = Device(107, "AirPods", 0, 2, DeviceKind.WIRELESS, 48000.0, isDefaultOutput = true)
    private val macMic = Device(100, "Microfone (MacBook Pro)", 1, 0, DeviceKind.BUILT_IN, 44100.0)
    private val macSpeakers = Device(93, "Alto-falantes (MacBook Pro)", 0, 2, DeviceKind.BUILT_IN, 44100.0)
    private val usbInterface = Device(120, "USB Audio Interface", 4, 4, DeviceKind.INTERFACE, 48000.0)
    private val laptop = listOf(airpodsMic, airpods, macMic, macSpeakers)

    @Test
    fun anInterfaceIsTheGuitarWheneverThereIsOne() {
        assertEquals(usbInterface, Routing.chooseInput(laptop + usbInterface))
    }

    @Test
    fun aWirelessDefaultMicIsNeverTakenForTheGuitar() {
        assertEquals(macMic, Routing.chooseInput(laptop))
    }

    @Test
    fun listeningHappensOnTheInterfaceItselfWhenItHasOutputs() {
        assertEquals(usbInterface, Routing.chooseOutput(usbInterface, laptop + usbInterface))
    }

    @Test
    fun anInputOnlyDeviceIsHeardOnTheDefaultOutput() {
        assertEquals(airpods, Routing.chooseOutput(macMic, laptop))
    }

    @Test
    fun builtInMicIntoBuiltInSpeakersIsAFeedbackRisk() {
        assertTrue(Routing.feedbackRisk(macMic, macSpeakers))
        assertFalse(Routing.feedbackRisk(macMic, airpods))
        assertFalse(Routing.feedbackRisk(usbInterface, usbInterface))
    }

    @Test
    fun aDeviceIsRecognisedByNameAfterItsIdChanges() {
        val replugged = usbInterface.copy(id = 131)
        assertEquals(replugged, Routing.reidentify(usbInterface, laptop + replugged))
        assertNull(Routing.reidentify(usbInterface, laptop))
    }

    @Test
    fun aNewlyPluggedInterfaceIsOfferedOnlyWhenNotAlreadyOnOne() {
        assertEquals(usbInterface, Routing.newInterface(laptop, laptop + usbInterface, current = macMic))
        assertNull(Routing.newInterface(laptop, laptop + usbInterface, current = usbInterface))
        assertNull(Routing.newInterface(laptop + usbInterface, laptop + usbInterface, current = macMic))
    }

    @Test
    fun decibelsRoundTrip() {
        assertTrue(abs(Routing.dbToGain(0f) - 1f) < 1e-6f)
        assertTrue(abs(Routing.dbToGain(-6f) - 0.501f) < 0.001f)
        assertTrue(abs(Routing.gainToDb(Routing.dbToGain(-18f)) + 18f) < 1e-3f)
        assertEquals(-60f, Routing.gainToDb(0f))
    }

    @Test
    fun latencyIsJudgedTheWayItFeels() {
        assertEquals(LatencyQuality.GREAT, Routing.latencyQuality(6.5))
        assertEquals(LatencyQuality.OK, Routing.latencyQuality(14.0))
        assertEquals(LatencyQuality.HIGH, Routing.latencyQuality(180.0))
        assertEquals(LatencyQuality.UNKNOWN, Routing.latencyQuality(0.0))
    }
}
