# Guitar Link

Plug a guitar into the Mac through any audio interface (a plain interface or an amp modeler), and play, hear and tune it with low latency.

![The Guitar Link front panel: input with an amber level display, a green tuner scope, amp and cabinet slots, latency, and the output volume knob](docs/screenshot.png)

A sample app for [tonewire](https://github.com/andersonkxiass/tonewire-kt), a real-time audio engine for JVM apps on macOS. It shows live input and monitoring, Neural Amp Modeler captures and impulse responses, the output limiter, and running two devices on one clock. The screen follows the system language: Portuguese, or English for everything else.

Compose Multiplatform, desktop first. The UI and the rig's logic live in `commonMain`, so Android and iOS backends can be added later.

## Requirements

The native audio engine is [tonewire](https://github.com/andersonkxiass/tonewire-kt) (`io.github.andersonkxiass:tonewire`), included as a build from a checkout beside this one:

```
git clone https://github.com/andersonkxiass/tonewire-kt.git
git clone https://github.com/andersonkxiass/guitar-link.git
cd guitar-link
```

The Kotlin version here must match tonewire's, because a composite build loads one Kotlin plugin.

## Run

```
./gradlew :composeApp:run                    # the app
./gradlew :composeApp:run --args="--probe"   # no window: list devices and test a route
./gradlew :composeApp:run --args="--probe --amp a.nam b.nam"   # also load and swap models live
./gradlew :composeApp:desktopTest            # tests; also renders build/screenshots/*.png
```

On first launch macOS asks for microphone access. When the app is started from a terminal, the prompt names the terminal app.

## Amp and cabinet

The chain has two slots. **Amp** takes a [Neural Amp Modeler](https://www.neuralampmodeler.com) capture (`.nam`); free captures of real amps are at [tonehunt.org](https://tonehunt.org). **Cab** takes a cabinet impulse response (`.wav`) for amp-only captures. The rig asks the interface for 48 kHz, the rate captures are trained at, and the engine restores the device's previous rate on close. The chosen files are remembered (`java.util.prefs`, node `app/guitarlink`) and reloaded on every reconnect. The **Chain** frame shows the chain's peak share of the audio deadline; above about 70%, raise the buffer.

## Design system

Studio hardware: a matte charcoal faceplate lit from above, condensed printed labels, and light only where something is on. Everything is drawn in code; there are no image assets.

- `Theme.kt`: `Palette`, `Printed` (labels) and `Hint` (sentences in ordinary type). Units keep their own case with `caps = false`: dB, Hz, ms.
- `Surfaces.kt`: `faceplate`, `recessed`, `well`, `EngravedFrame`.
- `Controls.kt`: `Knob` (drag, double-click for the default, arrow keys), `Rocker`, `LampButton`.
- `Displays.kt`: `AmberDisplay` (glows with the signal), `TunerScope` (runs like a strobe tuner, still when in tune), `LedMeter`, `Lamp`.

Labels use DIN Condensed from macOS (`LabelFont.kt`); it is not bundled. Below 940 dp the modules stack in one column.

## Layout

- `rig/`: `LiveBackend` (platform interface), `Routing` (device choice, pure functions), `Rig` (connection, meters, tuner, hot-plug).
- `text/`: every word on the screen. To add a language, implement `Strings` and return it from `stringsFor`.
- `tuner/`: YIN pitch detector.
- `ui/App.kt`: the screen.
- `ui/design/`: the design system (below).
- `desktopMain`: `DesktopLiveBackend` on `LiveAudio`.

The live audio path is the engine's C callback; the JVM side only controls and reads it.

## License

MIT, see [LICENSE](LICENSE).
