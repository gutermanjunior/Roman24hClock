# Local Dependencies

## 1. Ludwigon Personal Use Regular

**Purpose:** Typography for Roman numerals in the Roman24hClock watch face.

| Property | Value |
|---|---|
| Font family | Ludwigon Personal Use Regular |
| Designer | Ibra Creative Studio |
| Weight | 400 (Regular) |
| Version | 1.000 |
| Original format | OTF |
| License | Free for personal use |
| Copyright | Copyright by Ibra Creative Studio. All rights reserved. |
| Publication date | 19 December 2024 |
| Last updated | 12 June 2026 |

### Source

- Fontmirror: https://www.fontmirror.com/ludwigon-personal-use-regular
- Original designer: Ibra Creative Studio.

### License and Distribution

This font is identified by its publisher as **Free for personal use**.

The font is used locally during development and is not included in this repository.

The available license information does not establish permission for redistribution, commercial use, or public distribution of applications embedding the font.

Any broader use requires confirmation from the copyright holder.

### Local Installation

The font must be obtained independently from its original source and placed at:

`watchface/src/main/res/font/ludwigon_regular.otf`

The filename and resource identifier must remain consistent with the reference in `watchface.xml`.

### SHA-256 Checksum

The following SHA-256 checksum identifies the exact font file used during development:

```text
1C1028903AC7D70194A5D787053D8617B7FF192233806A36CBA93CCAA619939E
```

To verify the integrity of a locally installed copy, run:

```powershell
Get-FileHash `
    ".\watchface\src\main\res\font\ludwigon_regular.otf" `
    -Algorithm SHA256
```

The resulting hash must match the recorded value above.

### Development Notes

- The font file is intentionally excluded from Git.
- Developers must provide their own legally obtained copy.
- Builds without the font may not reproduce the intended typography.
- Do not commit the original font, ZIP archives, or redistributed copies without appropriate authorization.

### License Verification

Last checked: 25 December 2026.

License information should be reviewed again before any public release or redistribution.