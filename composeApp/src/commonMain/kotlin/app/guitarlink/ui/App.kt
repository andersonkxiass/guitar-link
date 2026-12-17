package app.guitarlink.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.guitarlink.rig.Device
import app.guitarlink.rig.DeviceKind
import app.guitarlink.rig.InputRoute
import app.guitarlink.rig.LatencyQuality
import app.guitarlink.rig.MAX_VOLUME_DB
import app.guitarlink.rig.MIN_VOLUME_DB
import app.guitarlink.rig.Rig
import app.guitarlink.rig.RigState
import app.guitarlink.rig.Routing
import app.guitarlink.rig.Slot
import app.guitarlink.rig.SlotState
import app.guitarlink.text.English
import app.guitarlink.text.LocalStrings
import app.guitarlink.text.Strings
import app.guitarlink.tuner.TunerReading
import app.guitarlink.ui.design.AmberDisplay
import app.guitarlink.ui.design.EngravedFrame
import app.guitarlink.ui.design.GuitarLinkTheme
import app.guitarlink.ui.design.Hint
import app.guitarlink.ui.design.Knob
import app.guitarlink.ui.design.Lamp
import app.guitarlink.ui.design.LampButton
import app.guitarlink.ui.design.LedMeter
import app.guitarlink.ui.design.Palette
import app.guitarlink.ui.design.Printed
import app.guitarlink.ui.design.Rocker
import app.guitarlink.ui.design.TunerScope
import app.guitarlink.ui.design.faceplate
import app.guitarlink.ui.design.formatDb
import app.guitarlink.ui.design.recessed
import app.guitarlink.ui.design.well
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Below this the three modules stack instead of standing side by side. */
private val WIDE = 940.dp

/**
 * The front panel, laid out the way the signal runs: in on the left, tuner and amp in the
 * middle, out on the right.
 *
 * @param strings the language; see [app.guitarlink.text.stringsFor].
 * @param labelFont the condensed face for printed labels; platform code, so it is passed in.
 * @param pickModel shows the platform's file chooser for a slot and returns the chosen
 * path, or null if the player cancelled. Platform code too.
 */
@Composable
fun App(rig: Rig, strings: Strings = English, labelFont: FontFamily = FontFamily.Default, pickModel: (Slot) -> String? = { null }) {
    GuitarLinkTheme(labelFont) {
        CompositionLocalProvider(LocalStrings provides strings) {
            Panel(rig, pickModel)
        }
    }
}

@Composable
private fun Panel(rig: Rig, pickModel: (Slot) -> String?) {
    val s by rig.state.collectAsState()
    BoxWithConstraints(Modifier.fillMaxSize().faceplate()) {
        val wide = maxWidth >= WIDE
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(s)
            Banners(s, rig)
            if (wide) {
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    InputModule(s, rig, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1.2f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        TunerFrame(s.tuner)
                        ChainFrame(s, rig, pickModel, Modifier.weight(1f))
                        LatencyFrame(s, rig)
                    }
                    OutputModule(s, rig, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                TunerFrame(s.tuner)
                InputModule(s, rig)
                ChainFrame(s, rig, pickModel)
                OutputModule(s, rig)
                LatencyFrame(s, rig)
            }
        }
    }
}

@Composable
private fun Header(s: RigState) {
    val t = LocalStrings.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Printed("Guitar Link", size = 30.sp, color = Palette.text)
        Spacer(Modifier.weight(1f))
        val (text, color) = when {
            !s.available -> t.engineUnavailable to Palette.bad
            s.connecting -> t.connecting to Palette.warn
            s.connected && s.monitor -> t.live to Palette.good
            s.connected -> t.connectedSilent to Palette.lamp
            s.error != null -> t.noConnection to Palette.bad
            else -> t.waitingForInterface to Palette.textDim
        }
        Lamp(color)
        Printed(text, size = 18.sp, color = color)
    }
}

@Composable
private fun Banners(s: RigState, rig: Rig) {
    val t = LocalStrings.current
    s.suggestion?.let { d ->
        Banner(t.interfaceFound(d.name), Palette.good, t.use, rig::acceptSuggestion, rig::dismissSuggestion)
    }
    s.error?.let { Banner(it, Palette.bad, t.tryAgain, rig::retry) }
    s.notice?.let { Banner(it, Palette.lamp) }
    if (s.feedbackRisk) {
        Banner(t.feedbackWarning, Palette.warn)
    }
    if (s.output?.kind == DeviceKind.WIRELESS) {
        Banner(t.wirelessWarning, Palette.warn)
    }
}

@Composable
private fun Banner(
    text: String,
    color: Color,
    action: String? = null,
    onAction: () -> Unit = {},
    onDismiss: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().well(8.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Lamp(color)
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        action?.let { PrintedButton(it, color, onAction) }
        onDismiss?.let { PrintedButton(LocalStrings.current.notNow, Palette.textDim, it) }
    }
}

@Composable
private fun PrintedButton(text: String, color: Color, onClick: () -> Unit) {
    Printed(
        text,
        Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp),
        size = 16.sp,
        color = color,
    )
}

/** One of the two big modules, in and out: a frame inside a recess. */
@Composable
private fun Module(title: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.recessed().padding(14.dp)) {
        EngravedFrame(title, Modifier.fillMaxHeight(), content)
    }
}

@Composable
private fun InputModule(s: RigState, rig: Rig, modifier: Modifier = Modifier) {
    val t = LocalStrings.current
    val held = heldLevel(s.inputDb)
    val light = if (s.connected) ((held + 55f) / 30f).coerceIn(0f, 1f) else 0f
    Module(t.input, modifier) {
        DeviceField(s.inputs, s.input, t.chooseInput, rig::selectInput) { it.inputChannels }
        val (title, hint) = when {
            !s.connected -> t.off to t.offHint
            s.clipping -> t.clipping to t.clippingHint
            held < -50f -> t.noSignal to t.noSignalHint
            held < -30f -> t.lowSignal to t.lowSignalHint
            else -> t.goodLevel to t.goodLevelHint
        }
        AmberDisplay(title, if (s.connected) t.guitar else null, light, alarm = s.clipping)
        LedMeter(s.inputDb, clipping = s.clipping)
        Hint(hint, minLines = 2)
        val input = s.input
        if (input != null && input.inputChannels > 1) {
            LampGroup(t.channel, Routing.routes(input), InputRoute(s.channel, s.stereo), { it.label }, rig::selectRoute)
        }
        Knob(
            t.gain,
            s.inputGainDb,
            -12f..24f,
            rig::setInputGainDb,
            Modifier.align(Alignment.CenterHorizontally),
            warmth = light,
        )
    }
}

/**
 * The level as a sentence needs it: up at once, down slowly. The meter drops between
 * notes; "good level" should not flip to "no signal" on every rest.
 */
@Composable
private fun heldLevel(db: Float): Float {
    val now by rememberUpdatedState(db)
    var held by remember { mutableFloatStateOf(db) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(100)
            held = maxOf(now, held - 1f)
        }
    }
    return maxOf(held, db)
}

@Composable
private fun OutputModule(s: RigState, rig: Rig, modifier: Modifier = Modifier) {
    val t = LocalStrings.current
    Module(t.output, modifier) {
        DeviceField(s.outputs, s.output, t.chooseOutput, rig::selectOutput) { it.outputChannels }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Rocker(t.listen, s.monitor, rig::setMonitor, enabled = s.connected && !s.feedbackRisk)
            Knob(t.volume, s.outputGainDb, MIN_VOLUME_DB..MAX_VOLUME_DB, rig::setOutputGainDb, diameter = 190.dp)
        }
        LedMeter(s.outputDb)
        val live = s.connected && s.monitor
        val limiting = live && s.limitingDb > 0.5f
        val squashing = live && s.limitingDb > 6f
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lamp(if (squashing) Palette.bad else Palette.warn, lit = limiting)
            Printed(t.limiter, color = if (limiting) Palette.text else Palette.textDim)
            Spacer(Modifier.weight(1f))
            if (limiting) Printed(formatDb(-s.limitingDb), caps = false, color = if (squashing) Palette.bad else Palette.warn)
        }
        Hint(
            when {
                !s.connected -> " "
                s.feedbackRisk -> t.mutedByFeedback
                !s.monitor -> t.switchOnToHear
                squashing -> t.limiterSquashing
                limiting -> t.limiterWorking
                else -> t.limiterIdle
            },
            color = if (squashing) Palette.warn else Palette.textDim,
            minLines = 2,
        )
        if (s.monitor && s.input != null && s.input.id == s.output?.id && Routing.isModeler(s.input)) {
            Hint(t.doubleSound(s.input.name), color = Palette.warn)
        }
    }
}

private val NOTE_NAMES = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")

@Composable
private fun TunerFrame(reading: TunerReading?, modifier: Modifier = Modifier) {
    val t = LocalStrings.current
    EngravedFrame(t.tuner, modifier) {
        TunerScope(
            note = reading?.let { NOTE_NAMES[it.pitchClass] } ?: "",
            octave = reading?.octave?.toString() ?: "",
            cents = reading?.cents,
            inTune = reading?.inTune == true,
            left = reading?.let { "${(it.frequency * 10).roundToInt() / 10f} Hz" } ?: t.playAString,
            right = reading?.let { r ->
                val c = r.cents.roundToInt()
                "${if (c > 0) "+" else if (c < 0) "−" else ""}${kotlin.math.abs(c)} cents"
            } ?: "",
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TunerLamp(t.flat, Palette.warn, reading != null && !reading.inTune && reading.cents < 0)
            TunerLamp(t.inTune, Palette.good, reading?.inTune == true)
            TunerLamp(t.sharp, Palette.warn, reading != null && !reading.inTune && reading.cents > 0)
        }
    }
}

@Composable
private fun TunerLamp(label: String, color: Color, lit: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Lamp(color, lit)
        Printed(label, color = if (lit) color else Palette.textDim)
    }
}

@Composable
private fun ChainFrame(s: RigState, rig: Rig, pickModel: (Slot) -> String?, modifier: Modifier = Modifier) {
    val t = LocalStrings.current
    EngravedFrame(t.chain, modifier) {
        SlotRow(t.amp, t.loadAmp, s.amp, s.connected,
            onPick = { pickModel(Slot.AMP)?.let { rig.loadModel(Slot.AMP, it) } },
            onBypass = { rig.setBypass(Slot.AMP, it) },
            onClear = { rig.clearModel(Slot.AMP) },
        )
        SlotRow(t.cab, t.loadCab, s.cab, s.connected,
            onPick = { pickModel(Slot.CAB)?.let { rig.loadModel(Slot.CAB, it) } },
            onBypass = { rig.setBypass(Slot.CAB, it) },
            onClear = { rig.clearModel(Slot.CAB) },
        )
        if (s.amp.model != null || s.cab.model != null) {
            val color = when {
                s.dspLoad > 0.7f -> Palette.bad
                s.dspLoad > 0.4f -> Palette.warn
                else -> Palette.good
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Lamp(color)
                Printed("CPU ${(s.dspLoad * 100).roundToInt()}%")
            }
        }
        val hint = when {
            s.dspLoad > 0.7f -> t.cpuAtLimit
            s.amp.path == null -> t.whereToFindAmps
            else -> null
        }
        hint?.let { Hint(it, color = if (s.dspLoad > 0.7f) Palette.warn else Palette.textDim) }
    }
}

@Composable
private fun SlotRow(
    label: String,
    empty: String,
    slot: SlotState,
    connected: Boolean,
    onPick: () -> Unit,
    onBypass: (Boolean) -> Unit,
    onClear: () -> Unit,
) {
    val t = LocalStrings.current
    val loaded = slot.path != null
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Rocker(label, loaded && !slot.bypass, { on -> onBypass(!on) }, enabled = loaded, marked = false, width = 26.dp, height = 46.dp)
            Printed(label, Modifier.width(42.dp), size = 17.sp, color = Palette.text)
            Row(
                Modifier
                    .weight(1f)
                    .well()
                    .clickable(role = Role.Button, onClick = onPick)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    slot.name ?: empty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (slot.name == null || slot.bypass) Palette.textDim else Palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                when {
                    slot.loading -> Printed(t.loading, color = Palette.lamp)
                    slot.model?.isImpulseResponse == true -> Printed("IR", color = Palette.good)
                    slot.model != null -> Printed("NAM", color = Palette.good)
                    loaded && !connected -> Printed(t.waitingForAudio)
                }
            }
            if (loaded) {
                Text(
                    "✕",
                    color = Palette.textDim,
                    modifier = Modifier
                        .semantics { contentDescription = t.remove(label) }
                        .clickable(role = Role.Button, onClick = onClear)
                        .padding(6.dp),
                )
            }
        }
        slot.error?.let { Hint(it, color = Palette.bad) }
        if (slot.rateWarning) {
            Hint(
                t.wrongRate(slot.model?.expectedRate?.let { "${(it / 1000).roundToInt()} kHz" } ?: "48 kHz"),
                color = Palette.warn,
            )
        }
    }
}

@Composable
private fun LatencyFrame(s: RigState, rig: Rig) {
    val t = LocalStrings.current
    EngravedFrame(t.latency) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val (label, color) = when (s.latencyQuality) {
                LatencyQuality.GREAT -> t.great to Palette.good
                LatencyQuality.OK -> t.fair to Palette.warn
                LatencyQuality.HIGH -> t.high to Palette.bad
                LatencyQuality.UNKNOWN -> "" to Palette.textDim
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Printed(
                    if (s.latencyMs > 0) "${(s.latencyMs * 10).roundToInt() / 10f} ms" else "— ms",
                    size = 34.sp,
                    color = Palette.text,
                    caps = false,
                )
                if (s.latencyQuality != LatencyQuality.UNKNOWN) {
                    Lamp(color)
                    Printed(label, size = 18.sp, color = color)
                }
            }
            LampGroup(t.buffer, listOf(64, 128, 256, 512), s.requestedBuffer, { "$it" }, rig::setBuffer)
        }
        val details = buildList {
            if (s.sampleRate > 0) add("${(s.sampleRate / 100).roundToInt() / 10.0} kHz")
            if (s.bufferFrames > 0) add(t.samples(s.bufferFrames))
            if (s.input != null && s.output != null && s.input.id != s.output.id) {
                add(if (s.singleClock) t.oneClock else t.twoDevices)
            }
            if (s.xruns > 0) add(t.dropouts(s.xruns))
        }
        Hint(details.joinToString(" · ").ifEmpty { " " }, color = if (s.xruns > 0) Palette.warn else Palette.textDim)
    }
}

/** A row of lamp buttons with one lit: input channels, buffer sizes. */
@Composable
private fun <T> LampGroup(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Printed(title, size = 17.sp, color = Palette.text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                LampButton(label(option), option == selected, { onSelect(option) }, diameter = 30.dp)
            }
        }
    }
}

private fun DeviceKind.color(): Color = when (this) {
    DeviceKind.INTERFACE -> Palette.good
    DeviceKind.WIRELESS -> Palette.warn
    else -> Palette.textDim
}

/** A device picker that reads as a field, not a menu: the choice is the point. */
@Composable
private fun DeviceField(
    devices: List<Device>,
    selected: Device?,
    placeholder: String,
    onSelect: (Device) -> Unit,
    channels: (Device) -> Int,
) {
    val t = LocalStrings.current
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .well()
                .clickable(role = Role.DropdownList) { open = true }
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                selected?.name ?: placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected == null) Palette.textDim else Palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            selected?.let { Printed(t.kind(it.kind), color = it.kind.color()) }
            Text("▾", color = Palette.textDim)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            devices.forEach { d ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(d.name, style = MaterialTheme.typography.bodyMedium)
                            Printed(t.kind(d.kind), color = d.kind.color())
                            Printed("${channels(d)} ch")
                        }
                    },
                    onClick = { open = false; onSelect(d) },
                )
            }
        }
    }
}
