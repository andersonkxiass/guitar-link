package app.guitarlink.tuner

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The detector against sound whose pitch is known because it was made to order.
 *
 * Sines and sums of sines rather than recordings: a recording says what the detector
 * heard, and only a made wave says what it should have. The cases are the ones a tuner
 * meets and gets wrong - the bottom of a bass, the top of a flute, a string whose
 * fundamental the microphone never picked up.
 */
class PitchDetectorTest {

    private val rate = 48_000
    private val detector = PitchDetector(rate)

    /** A window of [harmonics] - the weight of each, the fundamental first - on [hz]. */
    private fun tone(hz: Double, vararg harmonics: Double = doubleArrayOf(1.0), rate: Int = this.rate, size: Int = detector.windowSize) =
        FloatArray(size) { i ->
            var sample = 0.0
            harmonics.forEachIndexed { n, weight ->
                sample += weight * sin(2 * PI * hz * (n + 1) * i / rate)
            }
            (sample * 0.2).toFloat()
        }

    private fun centsBetween(heard: Float, played: Double) = abs(1200 * log2(heard / played))

    private fun assertHears(played: Double, samples: FloatArray, within: Double = 1.0, with: PitchDetector = detector) {
        val heard = assertNotNull(with.detect(samples), "nothing heard at $played Hz")
        assertTrue(centsBetween(heard, played) < within, "$played Hz was heard as $heard Hz")
    }

    @Test
    fun hearsEveryOpenStringOfAGuitar() {
        for (hz in listOf(82.41, 110.0, 146.83, 196.0, 246.94, 329.63)) assertHears(hz, tone(hz))
    }

    @Test
    fun hearsFromTheBottomOfABassToTheTopOfAFlute() {
        // Low B of a five-string, low E of a double bass, then up to the flute's top C.
        for (hz in listOf(30.87, 41.2, 440.0, 1046.5, 2093.0)) assertHears(hz, tone(hz), within = 3.0)
    }

    @Test
    fun aNoteBetweenTwoSamplesIsNotRoundedToOne() {
        // 48000 / 1000.7 is 47.97 samples: read to the whole sample it is 3 cents out,
        // and a tuner's whole target is 5.
        assertHears(1000.7, tone(1000.7), within = 1.0)
    }

    @Test
    fun aStringWithNoFundamentalIsStillItsOwnNote() {
        // What a phone hears of a low E: the overtones, and almost none of the 82 Hz
        // they are overtones of. The loudest thing in it is an octave and a fifth up.
        assertHears(82.41, tone(82.41, 0.02, 0.6, 1.0, 0.5, 0.3))
    }

    @Test
    fun aBrightNoteIsNotReadAnOctaveHigh() {
        // A second harmonic stronger than the fundamental - a plucked string near the
        // bridge. The wave repeats at the fundamental and only half repeats at the octave.
        assertHears(110.0, tone(110.0, 0.6, 1.0))
    }

    @Test
    fun silenceHasNoPitch() {
        assertNull(detector.detect(FloatArray(detector.windowSize)))
    }

    @Test
    fun noiseHasNoPitch() {
        val random = Random(7)
        val noise = FloatArray(detector.windowSize) { random.nextFloat() * 0.4f - 0.2f }
        assertNull(detector.detect(noise))
    }

    @Test
    fun worksAtAndroidsSampleRateToo() {
        val other = PitchDetector(44_100)
        assertHears(82.41, tone(82.41, rate = 44_100, size = other.windowSize), with = other)
    }

    @Test
    fun readsTheWindowItIsPointedAt() {
        // Silence, then the note: the detector is told where to start.
        val lead = 500
        val samples = FloatArray(lead + detector.windowSize)
        tone(440.0).copyInto(samples, lead)
        val heard = assertNotNull(detector.detect(samples, from = lead))
        assertTrue(centsBetween(heard, 440.0) < 1.0)
    }
}
