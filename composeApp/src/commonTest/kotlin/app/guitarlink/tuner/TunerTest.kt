package app.guitarlink.tuner

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The tuner as the microphone drives it: sound in pieces of any length, a steady note out.
 *
 * What is being checked is the part that is not arithmetic - that a note appears, stays
 * through a gap, survives one bad hearing and gives way to two.
 */
class TunerTest {

    private val rate = 48_000

    /** Carried across calls, so one note fed in pieces is one unbroken wave. */
    private var phase = 0.0

    private fun sound(hz: Double, seconds: Double): FloatArray =
        FloatArray((rate * seconds).toInt()) {
            phase += 2 * PI * hz / rate
            (0.2 * sin(phase)).toFloat()
        }

    private fun quiet(seconds: Double) = FloatArray((rate * seconds).toInt())

    private fun Tuner.hear(samples: FloatArray, inPiecesOf: Int = 1024) {
        var at = 0
        while (at < samples.size) {
            val count = minOf(inPiecesOf, samples.size - at)
            hear(samples.copyOfRange(at, at + count), count, rate)
            at += count
        }
    }

    @Test
    fun namesTheNoteBeingPlayed() {
        val tuner = Tuner()
        assertNull(tuner.reading.value)
        tuner.hear(sound(110.0, 0.5))
        val reading = assertNotNull(tuner.reading.value)
        assertEquals(45, reading.midi)
        assertTrue(abs(reading.cents) < 1f, "an exact A read ${reading.cents} cents out")
    }

    @Test
    fun theLengthSoundArrivesInDoesNotMatter() {
        // Android hands over about a thousand samples at a time, iOS nearly five
        // thousand, and neither is the length the detector looks at.
        for (pieces in listOf(160, 1024, 4800)) {
            phase = 0.0
            val tuner = Tuner()
            tuner.hear(sound(196.0, 0.5), inPiecesOf = pieces)
            assertEquals(55, tuner.reading.value?.midi, "in pieces of $pieces")
        }
    }

    @Test
    fun aStringOutOfTuneSaysWhichWay() {
        val tuner = Tuner()
        // A low E fifteen cents flat.
        tuner.hear(sound(81.7, 0.6))
        val reading = assertNotNull(tuner.reading.value)
        assertEquals(40, reading.midi)
        assertTrue(abs(reading.cents + 15f) < 1.5f, "read ${reading.cents} cents")
    }

    @Test
    fun theNoteOutlastsTheGapBetweenTwoPlucks() {
        val tuner = Tuner()
        tuner.hear(sound(110.0, 0.5))
        tuner.hear(quiet(0.2))
        assertEquals(45, tuner.reading.value?.midi, "gone after a fifth of a second")
        tuner.hear(quiet(0.6))
        assertNull(tuner.reading.value, "still there after the player stopped")
    }

    @Test
    fun oneStrayHearingChangesNothingAndASecondNoteDoes() {
        val tuner = Tuner()
        tuner.hear(sound(110.0, 0.5))
        // Under a twentieth of a second of something else: one look's worth at most.
        tuner.hear(sound(330.0, 0.04))
        tuner.hear(sound(110.0, 0.2))
        assertEquals(45, tuner.reading.value?.midi)
        // And then the player really does move.
        tuner.hear(sound(146.83, 0.4))
        assertEquals(50, tuner.reading.value?.midi)
    }

    @Test
    fun stoppingForgetsTheNote() {
        val tuner = Tuner()
        tuner.hear(sound(110.0, 0.5))
        tuner.reset()
        assertNull(tuner.reading.value)
    }
}
