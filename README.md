# Roman24hClock

Native Wear OS Watch Face Format (WFF) project migrating the Roman 24h Clock Day-Night design from Facer.

## Status

The initial digital WFF template builds, deploys and renders on the Wear OS API 37 emulator. The 24-hour dial and automatic solar visualization are not implemented yet. Physical Galaxy Watch 6 validation remains pending.

## Development

Windows PowerShell, Android Studio, Android SDK 37, Gradle Wrapper 9.6.0 and daemon JDK 25 (reported baseline). The watchface module uses WFF 1, minSdk 33 and no executable application code.

```powershell
.\gradlew.bat :watchface:assembleDebug
adb devices -l
```

Use the Android Studio Run configuration to deploy and activate the face. Build success alone does not establish WFF rendering correctness.

## Next milestone

Run the [Solar Probe protocol](docs/experiments/EXP-SOLAR-001.md) on an isolated branch. Preserve the functional main branch and the public Facer Legacy design.

## Engineering references

- [Requirements](docs/specifications/ER_R24_001_v0.1.md)
- [Architecture decision](docs/architecture/ADR-001.md)
- [Change history](CHANGELOG.md)

Distribution and licensing decisions remain pending.
