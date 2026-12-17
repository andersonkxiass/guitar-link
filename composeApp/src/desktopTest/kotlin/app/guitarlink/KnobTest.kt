package app.guitarlink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import app.guitarlink.ui.design.Knob
import app.guitarlink.ui.design.formatDb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Turns the knob with a pretend mouse: it sets the volume, so it has to go the right way. */
@OptIn(ExperimentalComposeUiApi::class)
class KnobTest {

    private var db by mutableFloatStateOf(0f)
    private var time = 0L
    private val scene = ImageComposeScene(200, 200, Density(1f)) { Knob("Volume", db, -40f..12f, { db = it }) }
    private val middle = Offset(64f, 90f)

    private fun send(type: PointerEventType, at: Offset) {
        time += 16
        scene.sendPointerEvent(type, at, timeMillis = time)
        scene.render(time * 1_000_000)
    }

    private fun drag(by: Offset) {
        scene.render(0)
        send(PointerEventType.Press, middle)
        for (i in 1..20) send(PointerEventType.Move, middle + by * (i / 20f))
        send(PointerEventType.Release, middle + by)
    }

    @Test
    fun draggingDownTurnsItDownInProportion() {
        drag(Offset(0f, 80f))
        // 80 of 220 dp is about 19 dB, less the few pixels before a drag counts as one.
        assertTrue(db in -19f..-13f, "was $db")
    }

    @Test
    fun itStopsAtTheEndOfTheRange() {
        drag(Offset(0f, -400f))
        assertEquals(12f, db)
    }

    @Test
    fun aDoubleClickGoesBackToZero() {
        db = -20f
        scene.render(0)
        repeat(2) {
            send(PointerEventType.Press, middle)
            send(PointerEventType.Release, middle)
            time += 60
        }
        assertEquals(0f, db)
    }

    @Test
    fun levelsReadWithASign() {
        assertEquals("+3.5 dB", formatDb(3.5f))
        assertEquals("−0.4 dB", formatDb(-0.4f))
        assertEquals("0.0 dB", formatDb(0.02f))
    }
}
