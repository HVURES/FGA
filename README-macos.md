# macOS backend (fork addition)

A desktop app that runs the Fate Grand Automata scripts against a real iPhone
through macOS **iPhone Mirroring** — replacing the Android app's platform layer
with a desktop backend. The primary entry point is the **FGA Battle Config** GUI
(`:configui`), a Compose Desktop app for editing battle configs, building support
images, and running battles in-process. The headless CLI host (`:host`) is a bonus
entry point that may serve certain development activities (read-only probes,
scripted runs). The `:scripts` and `:libautomata` modules are used unchanged; only
the platform I/O around them is new.

## Modules

| Module    | Purpose                                                                     |
|-----------|-----------------------------------------------------------------------------|
| `:macos`  | Platform implementations: window bridge (JNA/CoreGraphics), capture, input, OpenCV image matching, tesseract OCR, JSON preferences, file storage |
| `:host`   | CLI entry point and plain-Dagger wiring (`HostComponent`)                    |
| `:configui` | Compose Desktop battle-config UI: Battle Config / Support Builder / Run tabs, in-process runs on the same `:macos` backend |

`:app` and `:prefs` (Android) are not part of this build; `settings.gradle.kts`
includes the fork modules `:macos`, `:host`, and `:configui` instead.

## How it works

- **Capture** — `CGWindowListCreateImage` in window-ID mode captures the
  Mirroring window's backing store (occlusion-proof), then the iPhone content
  box is cropped out of the window capture (title bar + side chrome removed)
  and resized to the script canvas — height 720, width following the content's
  aspect (~1559×720 at the largest Mirroring window). This is the same
  normalization the Android app applies via `ResizedScreenshotProvider`, so
  template matching is resolution-independent: the Mirroring window can be any
  size. Geometry (window id, bounds, zoom) is re-read fresh per command — never
  cached across runs.
- **Input** — session mouse events (`CGEventPost`) after activating the
  Mirroring window (`open -a "iPhone Mirroring"`). Session taps only:
  `CGEventPostToPid` is a no-op for Mirroring. Drags are paced (~15 ms per
  step) because Mirroring only registers paced moves.
- **Matching** — bytedeco OpenCV (`DesktopCvPattern`), ported 1:1 from the
  Android app's `DroidCvPattern`: same interpolation rules, `TM_CCOEFF_NORMED`
  with flood-fill suppression, same `isWhite`/`isBlack` cutoffs and
  hole-filling OCR prep.
- **OCR** — the tesseract CLI (`tesseract <png> stdout -l eng`), replacing the
  Android TessBaseAPI binding.
- **Preferences** — `preferences.json` in the data directory (`JsonPrefs`),
  replacing SharedPreferences. Battle behavior defaults match the Android core.
- **Session watchdog** — before each run, `MirrorSession.ensureOk()` probes the
  Mirroring window (capture + mean-brightness/frozen-session heuristic) and
  recovers a dropped session once; a suspected auth prompt halts loudly instead
  of tapping blindly. `--probe` stays a capture-only check.

The phone itself stays locked; all input goes through the Mirroring window on
the Mac side.

## Prerequisites (on the Mac)

1. **macOS 15+** with iPhone Mirroring set up, and an iPhone on **iOS 18+** signed
   into the same Apple Account (System Settings → Desktop & Dock… Mirroring;
   Bluetooth and Wi-Fi on both devices).
2. **JDK 21** (Gradle toolchain; the host runs on it).
3. **tesseract** with English traineddata — `brew install tesseract`. Only
   needed for text-reading modes (servant details, skill levels); battle runs
   without it.
4. **Screen Recording permission** for the process that launches the host.
   TCC attributes permissions to the responsible process: launching from SSH
   or a terminal without the grant produces black/empty captures. Either run
   the host from a terminal app that has Screen Recording, or wrap it in a
   `.app` bundle granted the permission (the pattern proven in the FGO-py
   fork's launchd agent).
5. **Accessibility permission** for the same process. The session taps
   (`CGEventPost`) a run sends are dropped without the grant, so the battle would
   tap nothing.

## Data directory

Copy the Android app's exported assets into the data directory (paths from
`host.example.json`):

```
fga-data/
  templates/<server>/<template>.png   UI templates, per server (En is the fallback)
  materials/mat_*.png                 material images (always grayscale)
  support/servant|ce|friend/*.png     support images (one or more per name)
  drops/                              battle drop screenshots land here
  screens/                            temporary captures
  preferences.json                    created on first run
```

Templates come from the Android app's asset set (`app/src/main/assets/...`).
Every capture is normalized to the 720-height canvas before matching, so
templates align at any Mirroring window size.

## Configuration

Copy `host/host.example.json` to `host.json` (or any path) and edit:

```json
{
  "dataDir": "fga-data",
  "mirroringOwner": "iPhone Mirroring",
  "tesseractBin": "tesseract",
  "tessdataDir": null,
  "holdMs": 0,
  "dragSteps": 10,
  "dragStepDelayMs": 15
}
```

- `mirroringOwner` — the Mirroring window's process owner name; localized on
  non-English macOS (e.g. `iPhone Spiegelung` on German). Matched by substring.
- `tessdataDir` — null keeps tesseract's default location.
- `holdMs` — tap hold duration; 0 is an instantaneous click.

## Build and run

The headless CLI host (`:host`) is the bonus entry point; the primary desktop app
(`:configui`) is built under "Desktop config UI" below.

```bash
./gradlew :host:installDist                      # build the runnable distribution
./gradlew :host:run --args="--probe"             # or run directly

# read-only bring-up check (no taps/drags):
build/install/host/bin/host --probe host.json

# run a script mode (default: mode saved in preferences.json):
build/install/host/bin/host host.json --mode Battle
```

Modes: `Battle`, `FP`, `Lottery`, `PresentBox`, `CEBomb`, `ServantLevel`,
`Skill`, `SupportImageMaker`. `--debug` enables FINE-level script logs; Ctrl+C
requests a clean script exit.

Exit codes: `0` on a clean finish (including a requested abort), `1` on an
unexpected error. The battle exit summary (runs, refills, CE drops, turn
stats) is printed at the end of a Battle run.

## Desktop config UI (`:configui`)

A Compose Desktop app that configures and runs battles on the Mac, driving the
same `:macos` backend in-process (no separate host process). Tabs:

- **Battle Config** — create/edit battle configs, with a visual skill-command
  builder ("Build visually"). A preferred-servant entry may name a support
  sub-folder (e.g. `castoria`), which expands to every image inside it.
- **Support Builder** — capture support images from the mirroring window and save
  them; names may be folder-qualified (`castoria/artoria.png`).
- **Run** — start/pause/stop a battle run in-process, with live status and run
  settings (loop counts, apples).

Settings (gesture prefs, hold time, and similar) live in the top bar, reachable
from every tab.

### Build and run

```bash
./gradlew :configui:createDistributable
```

The bundle lands at `configui/build/compose/binaries/main/app/configui.app`.
Launch it with the data directory as its single argument (the folder containing
`preferences.json`):

```bash
open -a configui/build/compose/binaries/main/app/configui.app --args <dataDir>
```

The app is packaged on the JetBrains Runtime when the `jbrHome` Gradle property
points at a JBR SDK (its macOS AWT fixes a keyboard-focus defect); otherwise the
build JDK is used. It needs the same TCC grants as the host — **Screen Recording**
(capture) and **Accessibility** (taps).

## Known limitations (v1 scaffold)

- Screen recording is not supported (`startRecording()` returns null); the
  headless host never calls it, so it only matters if recording is added later.
- The session watchdog is a startup gate, not a mid-run monitor: `ensureOk()`
  probes the window (capture + mean-brightness/frozen heuristic) and recovers a
  dropped session once before the script starts, halting loudly on a suspected
  auth prompt. A session that drops mid-run surfaces as a capture/injection error.
- Window resize mid-run: capture and input re-read geometry per command, but
  the DI container resolves window geometry (and thus the canvas resize
  target) once at startup — restart the host after resizing the Mirroring
  window.

## Testing

`:macos` has JVM-runnable unit tests (no Android, no macOS APIs required for
most): preferences round-trips, storage layout, and the OpenCV pattern
semantics. The window bridge itself needs macOS to exercise; its geometry math
is pure and tested anywhere.