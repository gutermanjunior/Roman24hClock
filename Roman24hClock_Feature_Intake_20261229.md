# Roman24hClock | Feature intake and distribution notes
2026-12-29 · Reference revision 160c343 · Draft for backlog review

This note preserves owner feedback and the temporary conversation summary supplied by the owner (00:41, Brasilia time). The identifiers below are proposals. Keep the historical 4A–4G identifiers in docs/roadmap/BACKLOG.md. Cycle 2 remains focused on WFF integrity.

## TST-HAPTIC-01 | Manual refresh gives no perceptible click
Priority P1 for device diagnosis in Cycle 3. Owner observation on Galaxy Watch 6. The installed revision was not independently identified. Taps and Toasts work. No vibration was felt. Root cause unknown.

WatchFeedbackDispatcher accepts UPDATING only if the gate still admits the event, and calls click only for the owner. Check the interruption filter, vibrator availability, system preferences and event timing. The implementation requests EFFECT_CLICK with USAGE_TOUCH and falls back to 35 ms only on explicit lack of support. A SolarRefresh "haptic requested" line records a request, not physical feedback.

Compare a new manual acquisition after cooldown, a repeated tap, a join and an automatic refresh. Correlate admission, dispatch and perceived feedback without logging coordinates. Require one subtle, perceptible click per accepted manual owner when settings permit and none for other cases. Respect suppression. Tune intensity only after verifying delivery. Avoid additional acquisitions.

## FEAT-4H | Adjustable text and element sizes
Proposed enhancement to 4A and 4B. P2, medium complexity. Assess independent presets for text and selected dial elements, preserving current defaults. Verify WFF 1 support first. Check long labels, font choices, clipping, overlap, tap regions and AOD on the physical watch and XL Round. Preserve solar angles and avoid new periodic work.

## FEAT-4I | Coordinate display resolution
Proposed extension to 4G. P2, medium complexity. Keep whole arcminutes as default. Evaluate coarser rounding and optional tenths of a minute. Display resolution does not establish fix accuracy. Preserve acquisition, permissions, cache, bucket and solar calculations. Assess privacy, available width, configuration ownership and the LONG_TEXT contract. Test rounding across degrees, hemispheres, boundaries and three-digit longitude. Correct the CoordinateFormatter example when editing its documentation. The current example should read 23° 35′ S and 46° 39′ W.

## REL-PACK-01 | Coordinated distribution
Open option for Cycles 5–7. Two installable packages, com.example.roman24hclock.provider and com.example.roman24hclock. The provider incorporates solar-engine. Candidate archive contents are solar-provider.apk, watchface.apk, install.ps1, verify.ps1, README.md, SHA256SUMS.txt and build-info.txt.

Proposed sequence for a controlled test after recovery planning: verify package IDs, hashes, versions, signer history and compatibility, install the provider, grant location permissions, install and select the face, then check location, coordinates, date and solar rendering. Preserve existing installations until recovery has been tested. Verify any cross-package signer requirement for provider trust separately from update compatibility. No final distribution format has been selected. Compare the ZIP with supported integrated distribution options, AAB constraints, WFF requirements and Google Play delivery.

## Language follow-up
The provider still contains Portuguese user-facing resources in solar-provider/src/main/res/values/strings.xml. Review status labels, Toasts and permission text together with the WFF contract. This note does not change the repository.
