package app.guitarlink.tuner

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * The microphone's sound in, a note steady enough to tune by out.
 *
 * Two jobs sit between the two. The microphone hands over sound in whatever lengths the
 * platform likes - a thousand samples on one phone, nearly five thousand on another -
 * and [PitchDetector] wants a fixed window, so the sound is gathered here and looked at
 * twenty-five times a second whatever it arrived in.
 *
 * And a pitch detector on a real instrument is right most of the time, not all of it:
 * the attack of a plucked string has no pitch, and now and then one window reads an
 * octave out. Shown raw, that is a needle that twitches and a note name that flickers,
 * which is the difference between a tuner people trust and one they do not. So what is
 * shown is the middle of the last few hearings, and one stray is never shown at all.
 *
 * [hear] is called on the microphone's thread and does its work there; [reading] is
 * safe to collect from anywhere.
 */
class Tuner(private val a4: Float = TunerReading.A4_HZ) {

    private val heard = MutableStateFlow<TunerReading?>(null)

    /** The note sounding now, or null while there is nothing to name. */
    val reading: StateFlow<TunerReading?> get() = heard

    private var detector: PitchDetector? = null
    private var window = FloatArray(0)
    private var filled = 0
    private var hop = 0

    /** The last few pitches of the note on screen, as MIDI numbers with a fraction. */
    private val recent = ArrayDeque<Float>()

    /** A pitch that disagreed with [recent], waiting to see whether the next one agrees with it. */
    private var stray: Float? = null

    /** How many windows in a row have had no pitch in them. */
    private var silent = 0

    /** The next [count] of [samples], recorded at [sampleRate]. */
    fun hear(samples: FloatArray, count: Int, sampleRate: Int) {
        val detector = detectorFor(sampleRate)
        var taken = 0
        while (taken < count) {
            val fits = minOf(count - taken, window.size - filled)
            samples.copyInto(window, filled, taken, taken + fits)
            filled += fits
            taken += fits
            if (filled == window.size) {
                take(detector.detect(window))
                // Slide rather than empty: each look shares most of its sound with the
                // one before, which is what lets there be twenty-five a second out of
                // windows nearly twice that long.
                window.copyInto(window, 0, hop, filled)
                filled -= hop
            }
        }
    }

    /** Forget what was heard, for when the microphone stops: the next note starts clean. */
    fun reset() {
        filled = 0
        recent.clear()
        stray = null
        silent = 0
        heard.value = null
    }

    /** The sample rate is the phone's to choose, and on iOS it can change with the route. */
    private fun detectorFor(sampleRate: Int): PitchDetector {
        detector?.takeIf { it.sampleRate == sampleRate }?.let { return it }
        return PitchDetector(sampleRate).also {
            detector = it
            window = FloatArray(it.windowSize)
            hop = sampleRate / LOOKS_PER_SECOND
            reset()
        }
    }

    /**
     * Told every pitch as it is found, unsteadied - a MIDI number with a fraction, or
     * null for a look that found none - on the microphone's thread. For keeping track
     * of a session, which wants each look as it was and not the needle's settled view.
     */
    @kotlin.concurrent.Volatile
    var onLook: ((Float?) -> Unit)? = null

    private fun take(frequency: Float?) {
        onLook?.invoke(frequency?.let { TunerReading.pitchOf(it, a4) })
        if (frequency == null) {
            // A note does not vanish the moment one window fails to find it - the gap
            // between two plucks would blank the screen. It goes when the quiet has
            // lasted long enough to be the player stopping.
            if (++silent > HELD_LOOKS) {
                recent.clear()
                stray = null
                heard.value = null
            }
            return
        }
        silent = 0
        val pitch = TunerReading.pitchOf(frequency, a4)
        if (recent.isEmpty() || abs(pitch - median()) <= SAME_NOTE) {
            stray = null
            recent.addLast(pitch)
            if (recent.size > STEADIED_OVER) recent.removeFirst()
        } else {
            // Somewhere else entirely. Once is a misreading and changes nothing; twice
            // running in the same place is the player having moved to another note.
            val earlier = stray
            if (earlier == null || abs(pitch - earlier) > SAME_NOTE) {
                stray = pitch
                return
            }
            stray = null
            recent.clear()
            recent.addLast(earlier)
            recent.addLast(pitch)
        }
        heard.value = TunerReading.at(median(), a4)
    }

    private fun median(): Float {
        val sorted = recent.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2f
    }

    private companion object {
        /** Often enough that the needle moves with the peg, seldom enough to cost little. */
        const val LOOKS_PER_SECOND = 25

        /** About a fifth of a second of hearings: steady, and still quick to follow a turn of the peg. */
        const val STEADIED_OVER = 5

        /** Two fifths of a second of nothing before the note is let go. */
        const val HELD_LOOKS = 10

        /** Further apart than this, in semitones, and it is not the same note drifting. */
        const val SAME_NOTE = 0.7f
    }
}
