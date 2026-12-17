package app.guitarlink.tuner

import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * What the tuner heard, as a musician would say it: the nearest note, and how far off.
 *
 * Chromatic, so it names whichever of the twelve is closest and makes no assumption
 * about which string or which instrument - a horn player and a bassist use the same
 * screen. Always concert pitch: a transposing instrument's own name for the note is
 * worked out where it is shown, from [midi].
 */
data class TunerReading(
    /** The nearest note, as a MIDI number: 69 is the A above middle C. */
    val midi: Int,
    /** How far from that note, in hundredths of a semitone. Negative is flat. */
    val cents: Float,
    val frequency: Float,
) {
    /** 0 for C up to 11 for B. */
    val pitchClass: Int get() = midi.mod(12)

    /** Scientific pitch: middle C is C4, and the A that orchestras tune to is A4. */
    val octave: Int get() = floor(midi / 12.0).toInt() - 1

    /** Close enough that a player would stop turning the peg. */
    val inTune: Boolean get() = cents > -IN_TUNE_CENTS && cents < IN_TUNE_CENTS

    companion object {
        /** The reference every other note is counted from. */
        const val A4_HZ = 440f

        /**
         * Five cents either side. Nobody hears less than that on a single note, and a
         * string drifts by about as much while it rings, so a narrower target is one
         * that can never be held.
         */
        const val IN_TUNE_CENTS = 5f

        fun of(frequency: Float, a4: Float = A4_HZ): TunerReading = at(pitchOf(frequency, a4), a4)

        /** The reading for a pitch already counted in semitones - see [pitchOf]. */
        fun at(pitch: Float, a4: Float = A4_HZ): TunerReading {
            val nearest = pitch.roundToInt()
            return TunerReading(nearest, (pitch - nearest) * 100f, a4 * 2f.pow((pitch - 69f) / 12f))
        }

        /** A frequency as a MIDI number with a fraction: 69.5 is a quarter tone above A4. */
        fun pitchOf(frequency: Float, a4: Float = A4_HZ): Float = 69f + 12f * log2(frequency / a4)
    }
}
