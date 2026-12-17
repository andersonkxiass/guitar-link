package app.guitarlink.tuner

import kotlin.math.sqrt

/**
 * The pitch of one stretch of sound, or nothing when it has none.
 *
 * YIN (de Cheveigné and Kawahara, 2002): the signal is laid over a copy of itself moved
 * along by a lag, and the lag at which the two agree is the period. It works on the wave
 * rather than on a spectrum, and both reasons a tuner needs that are about low notes. An
 * FFT of a window this size has bins some 12 Hz apart, which around a guitar's low E is
 * more than two semitones; and a phone microphone hears almost nothing of the fundamental
 * of that string, only its overtones - whose shared period is still the string's, which
 * is what a lag finds and a spectrum's tallest peak does not.
 *
 * Kept free of anything the platform owns, so the arithmetic is tested on a desk with
 * sines rather than on a phone with a guitar.
 */
class PitchDetector(
    val sampleRate: Int,
    lowestHz: Float = LOWEST_HZ,
    highestHz: Float = HIGHEST_HZ,
) {
    /** The shortest and longest periods looked for, in samples. */
    private val shortestLag = (sampleRate / highestHz).toInt().coerceAtLeast(2)
    private val longestLag = (sampleRate / lowestHz).toInt()

    /**
     * How much sound is compared at each lag: about 43 ms, a period and three quarters of
     * a double bass's low E and many more of anything higher.
     */
    private val span = sampleRate * 43 / 1000

    /** How much sound [detect] reads: the span, and room to move it by the longest lag. */
    val windowSize: Int = span + longestLag

    /** The normalised difference at each lag, kept so the dip can be refined afterwards. */
    private val difference = FloatArray(longestLag + 1)

    /**
     * The frequency of the [windowSize] samples starting at [from], in Hz.
     *
     * Null for silence and for sound with no pitch - breath, a pick scraping, a room. A
     * tuner that always answers shows a confident note for a cough.
     */
    fun detect(samples: FloatArray, from: Int = 0): Float? {
        require(from >= 0 && from + windowSize <= samples.size) { "window runs past the samples" }

        var energy = 0.0
        for (i in 0 until span) energy += samples[from + i] * samples[from + i]
        if (sqrt(energy / span) < QUIET) return null

        // The difference at each lag, divided by its own running mean. Raw, it is zero
        // at lag zero and small just after, so the smallest value is always the wrong
        // one; divided, it starts at one and only falls where the wave really repeats.
        var running = 0.0
        var found = -1
        difference[0] = 1f
        var lag = 1
        while (lag <= longestLag) {
            var sum = 0f
            for (i in 0 until span) {
                val apart = samples[from + i] - samples[from + i + lag]
                sum += apart * apart
            }
            running += sum
            difference[lag] = if (running > 0.0) (sum * lag / running).toFloat() else 1f

            // The first dip under the threshold, followed down to its floor - not the
            // deepest anywhere, which is as likely to sit at twice the period and read
            // an octave low. Stopping here is also what keeps a high note cheap.
            if (lag > shortestLag && difference[lag - 1] < CLEAR && difference[lag] >= difference[lag - 1]) {
                found = lag - 1
                break
            }
            lag++
        }
        if (found < shortestLag) return null

        // The period falls between samples. At the top of a flute that matters: one
        // whole sample is a quarter tone there, so the dip is fitted with a parabola
        // through its floor and the lags either side.
        val before = difference[found - 1]
        val at = difference[found]
        val after = difference[found + 1]
        val curve = before - 2 * at + after
        val period = if (curve > 0f) found + (before - after) / (2 * curve) else found.toFloat()
        return sampleRate / period
    }

    companion object {
        /** A little under the low B of a five-string bass. */
        const val LOWEST_HZ = 28f

        /** The top C of a piano, above anything that gets tuned by ear. */
        const val HIGHEST_HZ = 4200f

        /**
         * How alike the wave and its moved copy must be to count as pitched. YIN's own
         * suggestion is 0.1 to 0.15; the looser end, because a plucked string heard
         * through a phone is not a clean wave.
         */
        private const val CLEAR = 0.15f

        /**
         * About -60 dBFS. Only there to save the work on a silent room - it is the
         * threshold above that refuses noise - so it sits well under a quiet instrument
         * heard through a microphone with no gain applied.
         */
        private const val QUIET = 0.001
    }
}
