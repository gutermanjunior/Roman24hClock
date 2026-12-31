# Roman 24h Clock Day-Night

A 24-hour watch face for Wear OS that shows local time, sunrise, and sunset on the same dial. The hour hand makes one clockwise revolution per day. The daylight sector changes with your location and the date.

<p align="center">
  <img src="watchface/src/main/res/drawable/preview.png" width="320" alt="Roman 24-hour dial showing 15:54, with sunrise at 05:19 on the left and sunset at 18:54 on the right. Noon is at the top." />
</p>

<p align="center"><em>Bundled preview of the Roman dial. Times and coordinates are illustrative.</em></p>

**Development status** — The solar engine, location provider, and configurable dial are integrated. The current build is intended for development and testing. Official WFF schema validation and on-watch testing of the expanded typography options are still pending.

[Read the dial](#reading-the-dial) · [Customize](#customization) · [Build and install](#build-and-install) · [Verify](#verification) · [Contribute](CONTRIBUTING.md)

## Reading the dial

The upper half of the dial runs from 06:00 to 18:00. Sunrise and sunset can fall outside that half as the seasons change. The two rays mark the boundaries of daylight.

| Position | Local time | Roman numeral | Angle clockwise from the top |
|---|---|---|---|
| Top | 12:00, noon | XII | 0° |
| Right | 18:00 | XVIII | 90° |
| Bottom | 00:00, midnight | XXIIII | 180° |
| Left | 06:00 | VI | 270° |

In the preview, sunrise is at 05:19 and sunset is at 18:54. That gives **13 hours 35 minutes of daylight**, so the daylight sector spans **203.75°**. The dial uses local civil time. The fixed XII marker represents clock noon, which can differ from solar noon.

For local time expressed in decimal hours, the clockwise angle in degrees is

$$
\theta(t) = (15t + 180) \bmod 360, \qquad
t = h + \frac{m}{60} + \frac{s}{3600}.
$$

The solar engine distinguishes ordinary days, polar day, polar night, days with a single solar event, and unavailable data. If the watch face receives an invalid or missing solar payload, it can display a provisional horizontal split with `--:--` labels. The 06:00 and 18:00 directions in that view are reference markers, not calculated event times.

## Customization

The default configuration is **Roman Classic · Classic Bold · Medium**. The Roman styles preserve the original dial's `IIII` and `XXIIII` spellings.

| Dial style | Numbered hours | Layout |
|---|---:|---|
| Roman Classic | 24 | One Roman numeral per hour |
| Roman Spacious | 12 | Even hours in Roman numerals, dots for odd hours |
| Roman Minimal | 4 | VI, XII, XVIII, and XXIIII with intermediate markers |
| Arabic Classic | 24 | All hours from 1 to 24 |
| Arabic Spacious | 12 | Even hours from 2 to 24, dots for odd hours |

**For larger numerals**, try **Roman Spacious · Classic Bold · Huge**. For a simpler dial, try **Arabic Spacious · Modern Bold · Huge** with coordinates hidden. These are combinations of existing settings you can select in the watch face editor.

| Setting | Options |
|---|---|
| Dial font | Classic Bold, Classic, Roman, Modern, Modern Bold |
| Text size | Small (80%), Medium (100%), Large (125%), Huge (150%) |
| Color palette | Classic, Solar Gold, Twilight Blue, Emerald Forest, Terracotta |
| Visibility and color | Coordinates, Logo, Digital clock, Tinted night |

Text size controls the dial numerals, solar times, coordinates, and orbiting digital clock together. **Roman Classic caps the numeral size at Medium** to keep XXIII and XXIIII apart. Large and Huge still enlarge the internal text. The other four layouts allow larger numerals. Modern and Modern Bold use the device font, so their appearance can vary across watches.

## Location and privacy

The watch calculates solar events locally from the date, time zone, and approximate location. No city selection is required.

- Tap **CONFIG.** in the coordinate area to open permission setup. Once configured, tap the coordinates to request a location refresh.
- The provider shares overlapping requests and applies a 60-second cooldown after a completed manual refresh. A refresh can return the same displayed coordinates.
- The provider requests approximate and background location access. It caches the coordinates returned by the location service, accuracy when available, source, and timing information in app-private storage.
- Hiding coordinates changes the display only. It does not revoke permissions or clear the cache. Review location access in the watch's app settings.

The location provider also declares notification and vibration permissions. Some setup and feedback messages are still in Brazilian Portuguese.

## Build and install

The development setup uses **two APKs on the watch**. The watch face renders the dial. The separate provider supplies local solar data and handles location permissions. The calculation library is compiled into the provider.

### Prerequisites

- Android SDK Platform 37 and Platform-Tools, including `adb`.
- The included Gradle 9.6.0 wrapper. The repository requests JDK 25 for the Gradle daemon and a Java 17 toolchain for the solar engine. Make both available locally or through Gradle toolchain provisioning.
- A Wear OS watch or emulator with WFF v1 support. Both Android modules declare a minimum SDK of 33 and target SDK 37.
- Python 3 for the optional watch face verification script.

### Build the debug packages

Run these commands in PowerShell from the repository root. If you already have a checkout, skip the first two lines.

```powershell
git clone https://github.com/gutermanjunior/Roman24hClock.git
Set-Location Roman24hClock

.\gradlew.bat --version
.\gradlew.bat :solar-provider:assembleDebug :watchface:assembleDebug --console=plain
```

Use the outputs of this build. APKs stored under the module-level `release/` directories may predate the current source.

### Install on a development watch

Connect an authorized test device and identify its serial. If the watch already has a working installation, confirm that you can restore it before replacing either package.

```powershell
adb devices -l
$serial = Read-Host "Enter the target watch serial shown by adb"
adb -s $serial install -r .\solar-provider\build\outputs\apk\debug\solar-provider-debug.apk
adb -s $serial install -r .\watchface\build\outputs\apk\debug\watchface-debug.apk
```

Confirm that both installations succeed. If Android reports a signing conflict, stop and check which build is installed before removing anything.

1. Open **Roman 24h Solar Provider** on the watch and complete the location permission flow. Enable location services on the device.
2. Select **Roman24hClock** in the watch face picker. Installing the APK and activating the face are separate steps.
3. Check the solar times. If **CONFIG.** appears, tap it to review permissions. If the times remain unavailable, confirm that the provider is installed and request a refresh from the coordinate area.

## Architecture

The project adapts the original Facer design to Watch Face Format v1. The resource-only face declares `android:hasCode="false"`. Android services and location logic live in the provider.

| Module | Responsibility |
|---|---|
| [`:watchface`](watchface/src/main/res/raw/watchface.xml) | Declarative WFF scene, hands, solar sectors, typography, and ambient presentation |
| [`:solar-engine`](solar-engine/src/main/kotlin/com/example/roman24hclock/solar) | Kotlin/JVM solar calculations, event states, angle mapping, and coordinate formatting |
| [`:solar-provider`](solar-provider/src/main) | Android location access, caching, refresh coordination, permissions, and complication data |

The provider sends data to the face through two complication slots.

| Slot | Type | Contract |
|---|---|---|
| 1 | `RANGED_VALUE` | Encodes solar geometry and event labels. The face also handles empty and provisional data. |
| 2 | `LONG_TEXT` | Displays latitude and longitude or a setup and retry prompt. Its tap action opens setup or requests a refresh. |

## Verification

Run the JVM suites and the static watch face checks from the repository root.

```powershell
.\gradlew.bat :solar-engine:test :solar-provider:testDebugUnitTest --console=plain
python -B tools/watchface_gen/generate_watchface.py --verify
```

The [watch face verifier](tools/watchface_gen/generate_watchface.py) checks XML structure, font resources, and estimated clearances. It reads bundled font metrics and estimates device-font widths. Its configuration count does not measure how many layouts have been rendered on a watch.

The [FEAT-4H integration record](docs/roadmap/features/FEAT-4H-configurable-dial-font-size.md) reports 34 passing JVM tests, successful watch face Debug and Release builds, and APK resource inspection. These results apply to that baseline. The next checks cover official WFF schema validation, emulator profiling, and the ten visual test cases on a Samsung Galaxy Watch 6.

## Project documentation

- [Roadmap](docs/roadmap/ROADMAP.md) and [backlog](docs/roadmap/BACKLOG.md) — planned work and validation status
- [Solar validation report](tools/solar_validation/VALIDATION_REPORT.md) — calculation checks and results
- [Manual refresh experiment](docs/experiments/EXP-MANUAL-002.md) — interaction tests and outstanding device checks
- [Development history](docs/engineering/DEVELOPMENT_HISTORY.md) — migration from Facer and major engineering decisions
- [Contributing](CONTRIBUTING.md) — branch workflow, focused commits, and review expectations

## Licensing

The repository does not currently specify a project-wide license for its source code and artwork. The bundled fonts have separate SIL Open Font License 1.1 notices.

| Dial font | Typeface and license |
|---|---|
| Classic Bold | [Liberation Serif Bold](docs/licenses/Liberation_Serif-OFL.txt) |
| Classic | [PT Serif Regular](docs/licenses/PT_Serif-OFL.txt) |
| Roman | [Cinzel Regular](docs/licenses/Cinzel-OFL.txt) |

Modern and Modern Bold use the watch's system font through `SYNC_TO_DEVICE`.
