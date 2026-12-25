# EXP-SOLAR-001 — Native solar data probe

Status: not executed. Branch: experiment/wff-solar-probe.

## Procedure

1. Create the branch from the functional main baseline.
2. Inspect current official WFF ComplicationSlot, Complication and DefaultProviderPolicy references and confirm WFF version compatibility.
3. Add one SHORT_TEXT slot with SUNRISE_SUNSET as default system provider; render COMPLICATION.TEXT inside its complication. Preserve the existing digital clock.
4. Build and deploy. Record whether the provider is available, whether a selection or permission is required, the actual text, and the local date/time.
5. Add a second identical slot in a separate iteration. Determine whether both return the same next event.
6. Test location changes (emulator extended controls if supported, then physical watch), date changes and missing location. Record actual observations rather than assuming injected GPS reaches the provider.
7. Only if numeric event data exist, test a transform within the slot and then investigate documented scope outside it. Do not assume cross-slot access.

## Decision gate

Pure WFF passes only if both event boundaries for the relevant local day are available with adequate precision, automatically updated and usable for geometry, with explicit missing-data handling. A text-only next-event provider is a partial result, not a pass.

## Record

Device / OS / WFF version / location / timezone / provider / raw output / expected output / build result / rendering result / limitations.

## Follow-up

Investigate weather sources in a separate WFF 2 variant if supported. Test a custom complication provider only after the native path is characterized.
