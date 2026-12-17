package app.guitarlink.tuner

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A frequency, named: which note, which octave, how far off. */
class TunerReadingTest {

    @Test
    fun theOrchestrasAIsA4AndExact() {
        val reading = TunerReading.of(440f)
        assertEquals(69, reading.midi)
        assertEquals(9, reading.pitchClass)
        assertEquals(4, reading.octave)
        assertTrue(abs(reading.cents) < 0.01f)
        assertTrue(reading.inTune)
    }

    @Test
    fun octavesTurnOverAtC() {
        // Middle C is C4 and the B under it is B3: the number changes at C, not at A.
        assertEquals(0 to 4, TunerReading.of(261.63f).let { it.pitchClass to it.octave })
        assertEquals(11 to 3, TunerReading.of(246.94f).let { it.pitchClass to it.octave })
        // A guitar's low E, and the bottom of a five-string bass.
        assertEquals(4 to 2, TunerReading.of(82.41f).let { it.pitchClass to it.octave })
        assertEquals(11 to 0, TunerReading.of(30.87f).let { it.pitchClass to it.octave })
    }

    @Test
    fun flatIsNegativeAndSharpIsPositive() {
        // 20 cents either side of A.
        val flat = TunerReading.of(434.95f)
        val sharp = TunerReading.of(445.11f)
        assertEquals(69, flat.midi)
        assertEquals(69, sharp.midi)
        assertTrue(abs(flat.cents + 20f) < 0.5f, "flat by ${flat.cents}")
        assertTrue(abs(sharp.cents - 20f) < 0.5f, "sharp by ${sharp.cents}")
        assertFalse(flat.inTune)
        assertFalse(sharp.inTune)
    }

    @Test
    fun pastAQuarterToneItIsTheNextNoteFlat() {
        // 60 cents above A is 40 below B flat, and that is the nearer thing to say.
        val reading = TunerReading.of(455.52f)
        assertEquals(70, reading.midi)
        assertTrue(abs(reading.cents + 40f) < 0.5f, "off by ${reading.cents}")
    }

    @Test
    fun theReferenceMovesEveryNoteWithIt() {
        // An orchestra at 442: its A is in tune at 442 and sharp against 440.
        assertTrue(TunerReading.of(442f, a4 = 442f).inTune)
        assertFalse(TunerReading.of(442f).inTune)
    }
}
