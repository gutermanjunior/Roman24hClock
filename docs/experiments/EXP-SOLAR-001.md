
# EXP-SOLAR-001 — Native Solar Data Probe

**Status:** Partially executed — inconclusive  
**Branch:** `experiment/wff-solar-probe`  
**Platform:** Wear OS Emulator, Android 17  
**Date:** 2026-12-25

## 1. Objective

Determine whether the native Wear OS Watch Face Format (WFF)
solar complication provider can expose sunrise and sunset data
with sufficient accuracy, update behavior and accessibility
to drive the Roman 24h Clock Day-Night geometry.

The investigation distinguishes between:

- Native system-provided solar complications.
- Android location provider behavior.
- Mathematical solar calculations implemented directly
  in the watch face.

These are independent mechanisms and must not be treated
as equivalent.

## 2. Environment

| Property | Observed value |
|---|---|
| Device | Android Studio Wear OS Emulator |
| Product model | `sdk_gwear_x86_64` |
| Android version | 17 |
| Build fingerprint | `google/sdk_gwear_x86_64/emu64xa:17/CP4A.261205.006.E1/17028312:user/release-keys` |
| Build characteristics | `emulator,nosdcard,watch` |
| ADB serial | `emulator-5554` |
| Location setting | Enabled |
| Location mode | `3` |
| GNSS hardware | Android Studio Emulator GPS |
| Test branch | `experiment/wff-solar-probe` |

The emulator's location configuration was inspected using:

- `settings get secure location_mode`
- `dumpsys location`
- `getprop ro.build.characteristics`
- `getprop ro.build.version.release`
- `getprop ro.product.model`
- `getprop ro.build.fingerprint`

## 3. Experiments

### 3.1. Initial location provider inspection

The initial `dumpsys location` output showed:

- Location services enabled.
- Fused provider available.
- GPS provider enabled but not actively started.
- Network provider disabled.
- No last known location.
- Zero GNSS location reports.

The Wear OS system UI package
`com.google.android.clockwork.sysui` registered
requests against the fused location provider.

However, no location reports were recorded.

**Result:** Location services were enabled, but the emulator
did not have a valid location fix.

### 3.2. Standard emulator GPS injection

The following command was executed:

```powershell
adb -s emulator-5554 emu geo fix -46.642150 -23.584001
```

ADB returned `OK`.

However, subsequent `dumpsys location` inspections
continued to show:

```text
last location=null
```

The fused, GPS and network providers did not report
a valid location.

**Result:** The standard emulator GPS injection did not
produce an observable location update in the providers
being inspected.

An ADB success response alone was insufficient to
establish that the Android location subsystem had
received a usable location.

### 3.3. Fused mock location provider

A mock location provider was configured directly
through Android's location service.

First, mock location permission was granted to the shell:

```powershell
adb -s emulator-5554 shell appops set `
    com.android.shell android:mock_location allow
```

The fused test provider was then created and enabled:

```powershell
adb -s emulator-5554 shell cmd location providers `
    add-test-provider fused

adb -s emulator-5554 shell cmd location providers `
    set-test-provider-enabled fused true
```

A São Paulo location was injected:

```powershell
adb -s emulator-5554 shell cmd location providers `
    set-test-provider-location fused `
    --location -23.584001,-46.642150 `
    --accuracy 10
```

The location service subsequently reported:

```text
Location[fused -23.584001,-46.642150
hAcc=10.0 ... mock]
```

The location was then changed to London:

```powershell
adb -s emulator-5554 shell cmd location providers `
    set-test-provider-location fused `
    --location 51.507200,-0.127600 `
    --accuracy 10
```

The service confirmed:

```text
Location[fused 51.507200,-0.127600
hAcc=10.0 ... mock]
```

**Result:** The fused mock provider successfully delivered
both test coordinates to Android's location service.

This confirms location injection at the Android location
service level, but does not independently establish that
the native solar complication consumed the new coordinates.

## 4. Native Sunrise/Sunset complication observations

The Sunrise/Sunset complication was observed displaying:

```text
6:54 PM
```

The displayed value remained unchanged during the
location-change experiments.

The following actions were also performed:

- Changing the emulator location.
- Replacing the São Paulo coordinates with London.
- Removing and re-adding the complication.
- Reopening the watch face editor.

The displayed value continued to show `6:54 PM`.

**Result:** No observable correlation between the injected
location changes and the displayed complication value
was established.

The experiment is therefore inconclusive regarding
the native provider's location-update behavior.

Possible explanations include:

- The complication provider did not receive the updated
  location.
- The provider retained cached solar event data.
- The provider used a different location source.
- The complication refreshed only under conditions
  not yet reproduced.
- The displayed value represented a different event
  or data context.

These remain hypotheses, not established findings.

## 5. Mathematical solar implementation

A separate implementation was developed using
mathematical solar calculations directly inside
`watchface.xml`.

The current implementation uses:

| Parameter | Value |
|---|---|
| Latitude | -23.584001° |
| Longitude | -46.642150° |
| Time zone | UTC-03:00 |
| Solar altitude convention | Approximately -0.833° |
| Temporal input | `DAY_OF_YEAR` |

The equations calculate:

- Solar declination.
- Equation of time.
- Sunrise hour angle.
- Sunset hour angle.
- Local sunrise and sunset times.
- Solar day/night geometry.

This implementation is independent of the native
`SUNRISE_SUNSET` complication provider.

It provides a working fixed-location solar model
for the development location in São Paulo.

**Important limitations:**

1. Latitude and longitude are hardcoded.
2. The UTC-03:00 correction is embedded in the equations.
3. Automatic location acquisition is not implemented.
4. Automatic time-zone adaptation is not implemented.
5. Polar day and polar night handling are not yet validated.
6. Independent astronomical accuracy validation remains pending.

The mathematical implementation must not be considered
evidence that native WFF solar data are available.

## 6. Decision Gate

**Current result: NOT PASSED.**

Pure WFF has not yet demonstrated all required capabilities.

| Requirement | Result |
|---|---|
| Native sunrise availability | Inconclusive |
| Native sunset availability | Inconclusive |
| Automatic location adaptation | Not demonstrated |
| Automatic event updates | Not demonstrated |
| Numeric event data | Not established |
| Access to both event boundaries | Not established |
| Use of native values in geometry | Not established |
| Missing-data handling | Not validated |

A text-only next-event complication would be considered
a partial result, not a successful architecture.

The mathematical fixed-location implementation is
a separate working prototype and does not change
this decision.

## 7. Pending Experiments

1. Confirm the exact WFF version and supported
   complication data sources.
2. Inspect official documentation for:
   - `ComplicationSlot`
   - `Complication`
   - `DefaultProviderPolicy`
   - `SUNRISE_SUNSET`
   - `COMPLICATION.TEXT`
3. Determine whether the native provider exposes
   structured numerical solar event data.
4. Investigate provider refresh and location caching.
5. Repeat location tests on the physical Galaxy Watch 6.
6. Investigate whether two independent solar
   complication slots return the same event.
7. Test date changes and unavailable location.
8. Investigate custom complication providers only
   after characterizing the native implementation.

## 8. References

- https://developer.android.com/training/wearables/wff
- https://developer.android.com/reference/wear-os/wff/common/attributes/source-type
- https://developer.android.com/reference/androidx/wear/watchface/complications/SystemDataSources

## 9. Experimental Record

All observations must distinguish:

- Actual system output.
- Expected astronomical output.
- Injected test coordinates.
- Location service state.
- Complication display.
- Mathematical model output.

Do not interpret a successful location injection
as proof of successful complication data delivery.

Do not interpret a visually plausible solar display
as proof of astronomical accuracy.
