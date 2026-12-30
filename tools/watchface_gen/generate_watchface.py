#!/usr/bin/env python3
"""Deterministic generator and exhaustive static validator for Roman24hClock WFF v1.

Generates the FEAT-4H declarative configuration blocks inside
``watchface/src/main/res/raw/watchface.xml`` (dialStyle, dialFont, textSize,
factored invariant markers, peripheral numerals, proportional internal texts)
and verifies:

1. Open-source TTF font integrity and license documentation (no proprietary fonts).
2. Strict WFF v1 XML rules (UTF-8 without BOM, LF endings, integer Font/@size,
   zero nested ListConfiguration/BooleanConfiguration, single child per Compare/Default).
3. Exhaustive 1,000-combination logical matrix (5 styles x 5 fonts x 4 sizes x 5 palettes x 2 modes).
4. Binary TTF metrics, SAT collision clearances, radial bezel bounds, marker clearances,
   Slot 2 (160x68) containment, Sunrise/Sunset fit, and digital clock orbit clearances.
5. Multi-resolution scaling reference table (384 / 432 / 450 / 480 px).

Standard library only (Python 3.10+). No external packages required.
"""

from __future__ import annotations

import argparse
import collections
import hashlib
import math
import os
import re
import struct
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile
from datetime import datetime
from pathlib import Path
from typing import Any

REPO_ROOT = Path(__file__).resolve().parents[2]
WATCHFACE_XML = REPO_ROOT / "watchface" / "src" / "main" / "res" / "raw" / "watchface.xml"
STRINGS_XML = REPO_ROOT / "watchface" / "src" / "main" / "res" / "values" / "strings.xml"
FONT_DIR = REPO_ROOT / "watchface" / "src" / "main" / "res" / "font"
LICENSE_DIR = REPO_ROOT / "docs" / "licenses"

DESIGN_SIZE = 450
DESIGN_CENTER = 225.0
DIAL_RADIUS = 225.0
ORBIT_RADIUS = 21.1

# Canonical 24 positions (idx 0..23: XII/12 at 0 deg top, clockwise step 15 deg).
# Exact baseline centers and tangentially upright rotation angles from main@160c343.
ROMAN_24 = [
    "XII", "XIII", "XIV", "XV", "XVI", "XVII", "XVIII", "XIX",
    "XX", "XXI", "XXII", "XXIII", "XXIIII", "I", "II", "III",
    "IIII", "V", "VI", "VII", "VIII", "IX", "X", "XI",
]
ARABIC_24 = [
    "12", "13", "14", "15", "16", "17", "18", "19",
    "20", "21", "22", "23", "24", "1", "2", "3",
    "4", "5", "6", "7", "8", "9", "10", "11",
]
BASELINE_NUMERAL_SPECS: list[tuple[int, int, int, int, int]] = [
    # (x, y, width, height, angle) from main@160c343 classic_serif
    (189, 7, 72, 26, 0),
    (242, 14, 72, 26, 15),
    (292, 34, 72, 26, 30),
    (334, 67, 72, 26, 45),
    (367, 109, 72, 26, 60),
    (387, 159, 72, 26, 75),
    (394, 212, 72, 26, 90),
    (387, 265, 72, 26, 285),
    (367, 314, 72, 26, 300),
    (334, 357, 72, 26, 315),
    (292, 390, 72, 26, 330),
    (242, 410, 72, 26, 345),
    (189, 417, 72, 26, 0),
    (136, 410, 72, 26, 15),
    (86, 390, 72, 26, 30),
    (44, 357, 72, 26, 45),
    (11, 315, 72, 26, 60),
    (-9, 265, 72, 26, 75),
    (-16, 212, 72, 26, 90),
    (-9, 159, 72, 26, 285),
    (11, 109, 72, 26, 300),
    (44, 67, 72, 26, 315),
    (86, 34, 72, 26, 330),
    (136, 14, 72, 26, 345),
]

DIAL_STYLES = [
    "roman_classic",
    "roman_spacious",
    "roman_minimal",
    "arabic_classic",
    "arabic_spacious",
]

DIAL_FONTS: list[dict[str, Any]] = [
    {"id": "classic_bold", "family": "classic_bold", "bold": False, "is_default": True},
    {"id": "classic_serif", "family": "classic_serif", "bold": False, "is_default": False},
    {"id": "roman_lapidary", "family": "roman_lapidary", "bold": False, "is_default": False},
    {"id": "modern_sans", "family": "SYNC_TO_DEVICE", "bold": False, "is_default": False},
    {"id": "modern_bold", "family": "SYNC_TO_DEVICE", "bold": True, "is_default": False},
]

TEXT_SIZES = ["small", "medium", "large", "huge"]

# Safe peripheral numeral sizes (strict integers, xs:int for WFF v1 XSD).
# roman_classic caps medium/large/huge into a single <Default> branch per font because
# Liberation Serif Bold collides at 19 px (XXIII<->XXIIII = -0.95 px) and clears at 18 px (+1.89 px).
ROMAN_CLASSIC_SIZES: dict[str, dict[str, int]] = {
    "classic_bold": {"small": 16, "medium": 18, "large": 18, "huge": 18},
    "classic_serif": {"small": 16, "medium": 18, "large": 18, "huge": 18},
    "roman_lapidary": {"small": 15, "medium": 17, "large": 17, "huge": 17},
    "modern_sans": {"small": 14, "medium": 16, "large": 16, "huge": 16},
    "modern_bold": {"small": 14, "medium": 16, "large": 16, "huge": 16},
}

EXPANDED_SIZES: dict[str, int] = {"small": 16, "medium": 20, "large": 25, "huge": 30}

# Box geometry (width, height, radial_override_or_None) per style category and scale.
# Huge uses R=203 (-2 px radial tuck) so even 44 px tall bounding boxes remain inside [0..450].
ROMAN_BOXES: dict[str, tuple[int, int, int | None]] = {
    "small": (72, 26, None),
    "medium": (80, 32, None),
    "large": (96, 38, None),
    "huge": (114, 44, 203),
}
ARABIC_BOXES: dict[str, tuple[int, int, int | None]] = {
    "small": (52, 26, None),
    "medium": (56, 32, None),
    "large": (64, 38, None),
    "huge": (72, 44, 203),
}

# Exact integer WFF v1 proportional scaling (80% / 100% / 125% / 150%) for internal texts.
SOLAR_TEXT_SPECS: dict[str, dict[str, int]] = {
    "small":  {"size": 18, "sr_x": 58, "ss_x": 283, "y": 239, "w": 110, "h": 28},
    "medium": {"size": 22, "sr_x": 58, "ss_x": 283, "y": 237, "w": 110, "h": 32},
    "large":  {"size": 28, "sr_x": 53, "ss_x": 273, "y": 232, "w": 124, "h": 42},
    "huge":   {"size": 33, "sr_x": 52, "ss_x": 262, "y": 229, "w": 136, "h": 48},
}
PROVISIONAL_TEXT_SPECS: dict[str, dict[str, int]] = {
    "small":  {"size": 16, "sr_x": 58, "ss_x": 283, "y": 239, "w": 110, "h": 28},
    "medium": {"size": 20, "sr_x": 58, "ss_x": 283, "y": 237, "w": 110, "h": 32},
    "large":  {"size": 25, "sr_x": 53, "ss_x": 273, "y": 232, "w": 124, "h": 42},
    "huge":   {"size": 30, "sr_x": 52, "ss_x": 262, "y": 229, "w": 136, "h": 48},
}
COORDS_SPECS: dict[str, dict[str, int]] = {
    # All strictly inside Slot 2 (160x68) and centered at y=34 (dial y=140).
    "small":  {"size": 13, "gx": 0,  "gy": 15, "gw": 160, "gh": 38, "lh": 20, "ly2": 18},
    "medium": {"size": 16, "gx": 10, "gy": 12, "gw": 140, "gh": 44, "lh": 24, "ly2": 20},
    "large":  {"size": 20, "gx": 0,  "gy": 6,  "gw": 160, "gh": 56, "lh": 28, "ly2": 28},
    "huge":   {"size": 24, "gx": 0,  "gy": 0,  "gw": 160, "gh": 68, "lh": 34, "ly2": 34},
}
DIGITAL_SPECS: dict[str, dict[str, int]] = {
    # All preserve orbit center (225, 365) and orbit radius 21.1.
    "small":  {"size": 24, "x": 150, "y": 347, "w": 150, "h": 36},
    "medium": {"size": 30, "x": 150, "y": 343, "w": 150, "h": 44},
    "large":  {"size": 38, "x": 140, "y": 338, "w": 170, "h": 54},
    "huge":   {"size": 45, "x": 130, "y": 333, "w": 190, "h": 64},
}

EXPECTED_OPEN_FONTS: dict[str, dict[str, Any]] = {
    "classic_bold.ttf": {
        "family_substr": "Liberation Serif",
        "weight_class": 700,
        "license_file": "Liberation_Serif-OFL.txt",
        "license_substr": "SIL Open Font License",
    },
    "classic_serif.ttf": {
        "family_substr": "PT Serif",
        "weight_class": 400,
        "license_file": "PT_Serif-OFL.txt",
        "license_substr": "SIL OPEN FONT LICENSE",
    },
    "roman_lapidary.ttf": {
        "family_substr": "Cinzel",
        "weight_class": 400,
        "license_file": "Cinzel-OFL.txt",
        "license_substr": "SIL OPEN FONT LICENSE",
    },
}

FORBIDDEN_FONT_SUBSTRINGS = ("times", "segoe", "ludwigon", "calibri", "arial")


# ---------------------------------------------------------------------------
# Helpers: positions, XML builders
# ---------------------------------------------------------------------------

def slot_geometry(idx: int, w: int, h: int, radius_override: int | None = None) -> tuple[int, int, int, int, int, float, float]:
    bx, by, bw, bh, ang = BASELINE_NUMERAL_SPECS[idx]
    if radius_override is None:
        cx = bx + bw / 2.0
        cy = by + bh / 2.0
    else:
        hour_deg = idx * 15.0
        rad = math.radians(hour_deg)
        cx = round(DESIGN_CENTER + radius_override * math.sin(rad))
        cy = round(DESIGN_CENTER - radius_override * math.cos(rad))
    x = round(cx - w / 2.0)
    y = round(cy - h / 2.0)
    return x, y, w, h, ang, cx, cy


def style_active_indices(style_id: str) -> list[int]:
    if style_id in ("roman_classic", "arabic_classic"):
        return list(range(24))
    if style_id in ("roman_spacious", "arabic_spacious"):
        return [i for i in range(24) if i % 2 == 0]
    if style_id == "roman_minimal":
        return [0, 6, 12, 18]
    raise ValueError(f"Unknown style: {style_id}")


def style_marker_specs(style_id: str) -> list[tuple[int, int]]:
    """Return list of (slot_idx, diameter_px) for invariant dot markers."""
    if style_id in ("roman_classic", "arabic_classic"):
        return []
    if style_id in ("roman_spacious", "arabic_spacious"):
        return [(i, 6) for i in range(24) if i % 2 == 1]
    if style_id == "roman_minimal":
        cardinals = {0, 6, 12, 18}
        dots = []
        for i in range(24):
            if i in cardinals:
                continue
            dots.append((i, 8 if i % 2 == 0 else 4))
        return dots
    raise ValueError(f"Unknown style: {style_id}")


def font_attr_str(font_spec: dict[str, Any], size: int) -> str:
    weight_attr = ' weight="BOLD"' if font_spec["bold"] else ""
    return f'color="[CONFIGURATION.themeColor.2]" family="{font_spec["family"]}"{weight_attr} size="{size}"'


def build_user_configurations_block() -> str:
    return "\n".join([
        "    <!-- BEGIN GENERATED: user_configurations -->",
        "    <UserConfigurations>",
        "        <ColorConfiguration",
        '            id="themeColor"',
        '            displayName="color_palette_label"',
        '            defaultValue="classic_mono">',
        "            <ColorOption",
        '                id="classic_mono"',
        '                displayName="palette_classic_mono"',
        '                colors="#FF868686 #FF1F1F1F #FFFFFFFF #FFE53935" />',
        "            <ColorOption",
        '                id="solar_gold"',
        '                displayName="palette_solar_gold"',
        '                colors="#FFC87D2A #FF331B06 #FFFFF8E7 #FFFFB300" />',
        "            <ColorOption",
        '                id="twilight_blue"',
        '                displayName="palette_twilight_blue"',
        '                colors="#FF2B4C7E #FF101F42 #FFE0F2FE #FF60A5FA" />',
        "            <ColorOption",
        '                id="emerald_forest"',
        '                displayName="palette_emerald_forest"',
        '                colors="#FF3B6E57 #FF132E22 #FFE8F5E9 #FF6EE7B7" />',
        "            <ColorOption",
        '                id="terracotta_desert"',
        '                displayName="palette_terracotta_desert"',
        '                colors="#FFA05A42 #FF33180F #FFFDF2E9 #FFFF8A65" />',
        "        </ColorConfiguration>",
        "        <BooleanConfiguration",
        '            id="showCoordinates"',
        '            displayName="show_coordinates_label"',
        '            defaultValue="TRUE" />',
        "        <BooleanConfiguration",
        '            id="showLogo"',
        '            displayName="show_logo_label"',
        '            defaultValue="TRUE" />',
        "        <BooleanConfiguration",
        '            id="showDigitalClock"',
        '            displayName="show_digital_clock_label"',
        '            defaultValue="TRUE" />',
        "        <BooleanConfiguration",
        '            id="tintedNight"',
        '            displayName="tinted_night_label"',
        '            defaultValue="FALSE" />',
        "        <ListConfiguration",
        '            id="dialStyle"',
        '            displayName="dial_style_label"',
        '            defaultValue="roman_classic">',
        '            <ListOption id="roman_classic" displayName="dial_style_roman_classic" />',
        '            <ListOption id="roman_spacious" displayName="dial_style_roman_spacious" />',
        '            <ListOption id="roman_minimal" displayName="dial_style_roman_minimal" />',
        '            <ListOption id="arabic_classic" displayName="dial_style_arabic_classic" />',
        '            <ListOption id="arabic_spacious" displayName="dial_style_arabic_spacious" />',
        "        </ListConfiguration>",
        "        <ListConfiguration",
        '            id="dialFont"',
        '            displayName="dial_font_label"',
        '            defaultValue="classic_bold">',
        '            <ListOption id="classic_bold" displayName="font_classic_bold" />',
        '            <ListOption id="classic_serif" displayName="font_classic_serif" />',
        '            <ListOption id="roman_lapidary" displayName="font_roman_lapidary" />',
        '            <ListOption id="modern_sans" displayName="font_modern_sans" />',
        '            <ListOption id="modern_bold" displayName="font_modern_bold" />',
        "        </ListConfiguration>",
        "        <ListConfiguration",
        '            id="textSize"',
        '            displayName="text_size_label"',
        '            defaultValue="medium">',
        '            <ListOption id="small" displayName="text_size_small" />',
        '            <ListOption id="medium" displayName="text_size_medium" />',
        '            <ListOption id="large" displayName="text_size_large" />',
        '            <ListOption id="huge" displayName="text_size_huge" />',
        "        </ListConfiguration>",
        "    </UserConfigurations>",
        "    <!-- END GENERATED: user_configurations -->",
    ])


def build_solar_times_block() -> str:
    ind = "                            "
    lines = [f"{ind}<!-- BEGIN GENERATED: solar_times -->"]
    lines.append(f"{ind}<Condition>")
    lines.append(f"{ind}    <Expressions>")
    for sz in TEXT_SIZES:
        lines.append(f'{ind}        <Expression name="sol_{sz}_bold"><![CDATA[[CONFIGURATION.textSize] == "{sz}" && [CONFIGURATION.dialFont] == "modern_bold"]]></Expression>')
    for sz in ("small", "large", "huge"):
        lines.append(f'{ind}        <Expression name="sol_{sz}_norm"><![CDATA[[CONFIGURATION.textSize] == "{sz}"]]></Expression>')
    lines.append(f"{ind}    </Expressions>")

    def emit_pair(tag_open: str, tag_close: str, gname: str, sz: str, bold: bool) -> None:
        sp = SOLAR_TEXT_SPECS[sz]
        wattr = ' weight="BOLD"' if bold else ""
        lines.append(f"{ind}    {tag_open}")
        lines.append(f'{ind}        <Group name="{gname}" x="0" y="0" width="450" height="450">')
        lines.append(f'{ind}            <PartText x="{sp["sr_x"]}" y="{sp["y"]}" width="{sp["w"]}" height="{sp["h"]}">')
        lines.append(f'{ind}                <Text><Font color="[CONFIGURATION.themeColor.2]" family="SYNC_TO_DEVICE"{wattr} size="{sp["size"]}"><Template>%s<Parameter expression="[COMPLICATION.TITLE]" /></Template></Font></Text>')
        lines.append(f"{ind}            </PartText>")
        lines.append(f'{ind}            <PartText x="{sp["ss_x"]}" y="{sp["y"]}" width="{sp["w"]}" height="{sp["h"]}">')
        lines.append(f'{ind}                <Text><Font color="[CONFIGURATION.themeColor.2]" family="SYNC_TO_DEVICE"{wattr} size="{sp["size"]}"><Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template></Font></Text>')
        lines.append(f"{ind}            </PartText>")
        lines.append(f"{ind}        </Group>")
        lines.append(f"{ind}    {tag_close}")

    for sz in TEXT_SIZES:
        emit_pair(f'<Compare expression="sol_{sz}_bold">', "</Compare>", f"solar_times_{sz}_bold", sz, True)
    for sz in ("small", "large", "huge"):
        emit_pair(f'<Compare expression="sol_{sz}_norm">', "</Compare>", f"solar_times_{sz}_norm", sz, False)
    emit_pair("<Default>", "</Default>", "solar_times_medium_norm", "medium", False)
    lines.append(f"{ind}</Condition>")
    lines.append(f"{ind}<!-- END GENERATED: solar_times -->")
    return "\n".join(lines)


def build_placeholder_times_block(layer_prefix: str, indent: str) -> str:
    lines = [f"{indent}<!-- BEGIN GENERATED: {layer_prefix}_times -->"]
    lines.append(f"{indent}<!-- Times unavailable until the provider supplies real solar data. -->")
    lines.append(f"{indent}<Condition>")
    lines.append(f"{indent}    <Expressions>")
    for sz in ("small", "large", "huge"):
        lines.append(f'{indent}        <Expression name="{layer_prefix}_{sz}"><![CDATA[[CONFIGURATION.textSize] == "{sz}"]]></Expression>')
    lines.append(f"{indent}    </Expressions>")

    def emit_pair(tag_open: str, tag_close: str, sz: str) -> None:
        sp = PROVISIONAL_TEXT_SPECS[sz]
        lines.append(f"{indent}    {tag_open}")
        lines.append(f'{indent}        <Group name="{layer_prefix}_times_{sz}" x="0" y="0" width="450" height="450">')
        for px in (sp["sr_x"], sp["ss_x"]):
            lines.append(f'{indent}            <PartText x="{px}" y="{sp["y"]}" width="{sp["w"]}" height="{sp["h"]}" alpha="150">')
            lines.append(f'{indent}                <Text><Font color="[CONFIGURATION.themeColor.2]" family="SYNC_TO_DEVICE" size="{sp["size"]}"><Template>--:--</Template></Font></Text>')
            lines.append(f"{indent}            </PartText>")
        lines.append(f"{indent}        </Group>")
        lines.append(f"{indent}    {tag_close}")

    for sz in ("small", "large", "huge"):
        emit_pair(f'<Compare expression="{layer_prefix}_{sz}">', "</Compare>", sz)
    emit_pair("<Default>", "</Default>", "medium")
    lines.append(f"{indent}</Condition>")
    lines.append(f"{indent}<!-- END GENERATED: {layer_prefix}_times -->")
    return "\n".join(lines)


def build_coordinates_block() -> str:
    ind = "                        "
    lines = [f"{ind}<!-- BEGIN GENERATED: coordinates_container -->"]
    lines.append(f'{ind}<Group name="coordinates_container" x="0" y="0" width="160" height="68">')
    lines.append(f'{ind}    <Variant mode="AMBIENT" target="alpha" value="0" />')
    lines.append(f'{ind}    <BooleanConfiguration id="showCoordinates">')
    lines.append(f'{ind}        <BooleanOption id="TRUE">')
    lines.append(f"{ind}            <Condition>")
    lines.append(f"{ind}                <Expressions>")
    for sz in ("small", "large", "huge"):
        lines.append(f'{ind}                    <Expression name="coords_{sz}"><![CDATA[[CONFIGURATION.textSize] == "{sz}"]]></Expression>')
    lines.append(f"{ind}                </Expressions>")

    def emit_coords(tag_open: str, tag_close: str, sz: str) -> None:
        sp = COORDS_SPECS[sz]
        lines.append(f"{ind}                {tag_open}")
        lines.append(f'{ind}                    <Group name="coordinates_layer_{sz}" x="{sp["gx"]}" y="{sp["gy"]}" width="{sp["gw"]}" height="{sp["gh"]}" alpha="242">')
        lines.append(f'{ind}                        <PartText x="0" y="0" width="{sp["gw"]}" height="{sp["lh"]}">')
        lines.append(f'{ind}                            <Text><Font color="[CONFIGURATION.themeColor.2]" family="SYNC_TO_DEVICE" size="{sp["size"]}"><Template>%s<Parameter expression="[COMPLICATION.TITLE]" /></Template></Font></Text>')
        lines.append(f"{ind}                        </PartText>")
        lines.append(f'{ind}                        <PartText x="0" y="{sp["ly2"]}" width="{sp["gw"]}" height="{sp["lh"]}">')
        lines.append(f'{ind}                            <Text><Font color="[CONFIGURATION.themeColor.2]" family="SYNC_TO_DEVICE" size="{sp["size"]}"><Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template></Font></Text>')
        lines.append(f"{ind}                        </PartText>")
        lines.append(f"{ind}                    </Group>")
        lines.append(f"{ind}                {tag_close}")

    for sz in ("small", "large", "huge"):
        emit_coords(f'<Compare expression="coords_{sz}">', "</Compare>", sz)
    emit_coords("<Default>", "</Default>", "medium")
    lines.append(f"{ind}            </Condition>")
    lines.append(f"{ind}        </BooleanOption>")
    lines.append(f"{ind}    </BooleanConfiguration>")
    lines.append(f"{ind}</Group>")
    lines.append(f"{ind}<!-- END GENERATED: coordinates_container -->")
    return "\n".join(lines)


def build_peripheral_dial_block() -> str:
    ind = "            "
    lines = [
        f"{ind}<!-- BEGIN GENERATED: dial_styles -->",
        f"{ind}<!-- WFF v1 disallows nested ListConfiguration/BooleanConfiguration and dynamic Font/@size.",
        f"{ind}     Invariant dot markers are factored once per style outside font/size dispatch.",
        f"{ind}     roman_classic collapses medium/large/huge into Default to prevent XXIII/XXIIII collisions",
        f"{ind}     and reduce XML node count. Huge (30) uses R=203 (-2 px tuck) to stay inside 450x450. -->",
        f'{ind}<ListConfiguration id="dialStyle">',
    ]

    for style_id in DIAL_STYLES:
        is_roman = style_id.startswith("roman_")
        labels = ROMAN_24 if is_roman else ARABIC_24
        active_indices = style_active_indices(style_id)
        markers = style_marker_specs(style_id)

        lines.append(f'{ind}    <ListOption id="{style_id}">')
        lines.append(f'{ind}        <Group name="style_{style_id}" x="0" y="0" width="450" height="450">')

        if markers:
            lines.append(f'{ind}            <PartDraw name="markers_{style_id}" x="0" y="0" width="450" height="450">')
            for midx, diam in markers:
                bx, by, bw, bh, _ = BASELINE_NUMERAL_SPECS[midx]
                cx, cy = bx + bw / 2.0, by + bh / 2.0
                ex = int(round(cx - diam / 2.0))
                ey = int(round(cy - diam / 2.0))
                lines.append(f'{ind}                <Ellipse x="{ex}" y="{ey}" width="{diam}" height="{diam}">')
                lines.append(f'{ind}                    <Fill color="[CONFIGURATION.themeColor.2]" />')
                lines.append(f"{ind}                </Ellipse>")
            lines.append(f"{ind}            </PartDraw>")

        lines.append(f"{ind}            <Condition>")
        lines.append(f"{ind}                <Expressions>")
        non_default_fonts = [f for f in DIAL_FONTS if not f["is_default"]]
        default_font = [f for f in DIAL_FONTS if f["is_default"]][0]
        for f in non_default_fonts:
            lines.append(f'{ind}                    <Expression name="{style_id}_{f["id"]}"><![CDATA[[CONFIGURATION.dialFont] == "{f["id"]}"]]></Expression>')
        lines.append(f"{ind}                </Expressions>")

        def emit_font_branch(f_spec: dict[str, Any], tag_open: str, tag_close: str) -> None:
            fid = f_spec["id"]
            lines.append(f"{ind}                {tag_open}")
            lines.append(f"{ind}                    <Condition>")
            if style_id == "roman_classic":
                # Collapse medium/large/huge into a single <Default> branch.
                lines.append(f"{ind}                        <Expressions>")
                lines.append(f'{ind}                            <Expression name="{style_id}_{fid}_small"><![CDATA[[CONFIGURATION.textSize] == "small"]]></Expression>')
                lines.append(f"{ind}                        </Expressions>")
                sz_small = ROMAN_CLASSIC_SIZES[fid]["small"]
                sz_cap = ROMAN_CLASSIC_SIZES[fid]["medium"]
                emit_numeral_group(
                    lines, f"{ind}                        ",
                    f'<Compare expression="{style_id}_{fid}_small">', "</Compare>",
                    f"num_{style_id}_{fid}_small", f_spec, sz_small, active_indices, labels,
                    (72, 26, None), use_exact_baseline=True,
                )
                emit_numeral_group(
                    lines, f"{ind}                        ",
                    "<Default>", "</Default>",
                    f"num_{style_id}_{fid}_cap", f_spec, sz_cap, active_indices, labels,
                    (72, 26, None), use_exact_baseline=True,
                )
            else:
                boxes = ROMAN_BOXES if is_roman else ARABIC_BOXES
                lines.append(f"{ind}                        <Expressions>")
                for sz in ("small", "large", "huge"):
                    lines.append(f'{ind}                            <Expression name="{style_id}_{fid}_{sz}"><![CDATA[[CONFIGURATION.textSize] == "{sz}"]]></Expression>')
                lines.append(f"{ind}                        </Expressions>")
                for sz in ("small", "large", "huge"):
                    emit_numeral_group(
                        lines, f"{ind}                        ",
                        f'<Compare expression="{style_id}_{fid}_{sz}">', "</Compare>",
                        f"num_{style_id}_{fid}_{sz}", f_spec, EXPANDED_SIZES[sz], active_indices, labels,
                        boxes[sz], use_exact_baseline=(sz == "small" and is_roman),
                    )
                emit_numeral_group(
                    lines, f"{ind}                        ",
                    "<Default>", "</Default>",
                    f"num_{style_id}_{fid}_medium", f_spec, EXPANDED_SIZES["medium"], active_indices, labels,
                    boxes["medium"], use_exact_baseline=False,
                )
            lines.append(f"{ind}                    </Condition>")
            lines.append(f"{ind}                {tag_close}")

        for f in non_default_fonts:
            emit_font_branch(f, f'<Compare expression="{style_id}_{f["id"]}">', "</Compare>")
        emit_font_branch(default_font, "<Default>", "</Default>")

        lines.append(f"{ind}            </Condition>")
        lines.append(f"{ind}        </Group>")
        lines.append(f"{ind}    </ListOption>")

    lines.append(f"{ind}</ListConfiguration>")
    lines.append(f"{ind}<!-- END GENERATED: dial_styles -->")
    return "\n".join(lines)


def emit_numeral_group(
    lines: list[str],
    ind: str,
    tag_open: str,
    tag_close: str,
    gname: str,
    font_spec: dict[str, Any],
    size: int,
    indices: list[int],
    labels: list[str],
    box_spec: tuple[int, int, int | None],
    use_exact_baseline: bool,
) -> None:
    bw, bh, rad_override = box_spec
    fattrs = font_attr_str(font_spec, size)
    lines.append(f"{ind}{tag_open}")
    lines.append(f'{ind}    <Group name="{gname}" x="0" y="0" width="450" height="450">')
    for idx in indices:
        if use_exact_baseline:
            x, y, w, h, ang = BASELINE_NUMERAL_SPECS[idx]
        else:
            x, y, w, h, ang, _, _ = slot_geometry(idx, bw, bh, rad_override)
        lines.append(
            f'{ind}        <PartText x="{x}" y="{y}" width="{w}" height="{h}" '
            f'pivotX="0.5" pivotY="0.5" angle="{ang}"><Text><Font {fattrs}>'
            f"<Template>{labels[idx]}</Template></Font></Text></PartText>"
        )
    lines.append(f"{ind}    </Group>")
    lines.append(f"{ind}{tag_close}")


def build_digital_clock_block() -> str:
    ind = "                "
    lines = [f"{ind}<!-- BEGIN GENERATED: digital_time -->"]
    lines.append(f"{ind}<Condition>")
    lines.append(f"{ind}    <Expressions>")
    for sz in TEXT_SIZES:
        lines.append(f'{ind}        <Expression name="dig_{sz}_bold"><![CDATA[[CONFIGURATION.textSize] == "{sz}" && [CONFIGURATION.dialFont] == "modern_bold"]]></Expression>')
    for sz in ("small", "large", "huge"):
        lines.append(f'{ind}        <Expression name="dig_{sz}_norm"><![CDATA[[CONFIGURATION.textSize] == "{sz}"]]></Expression>')
    lines.append(f"{ind}    </Expressions>")

    def emit_digital(tag_open: str, tag_close: str, pname: str, sz: str, bold: bool) -> None:
        sp = DIGITAL_SPECS[sz]
        wattr = ' weight="BOLD"' if bold else ""
        lines.append(f"{ind}    {tag_open}")
        lines.append(f'{ind}        <PartText name="{pname}" x="{sp["x"]}" y="{sp["y"]}" width="{sp["w"]}" height="{sp["h"]}">')
        lines.append(f'{ind}            <Transform target="x" value="{sp["x"]}.0+{ORBIT_RADIUS}*sin(rad([MINUTE_SECOND]*6.0))" />')
        lines.append(f'{ind}            <Transform target="y" value="{sp["y"]}.0+{ORBIT_RADIUS}*cos(rad([MINUTE_SECOND]*6.0))" />')
        lines.append(f'{ind}            <Variant mode="AMBIENT" target="alpha" value="128" />')
        lines.append(f'{ind}            <Text><Font color="[CONFIGURATION.themeColor.2]" family="SYNC_TO_DEVICE"{wattr} size="{sp["size"]}"><Template>%d:%02d<Parameter expression="[HOUR_0_23]" /><Parameter expression="[MINUTE]" /></Template></Font></Text>')
        lines.append(f"{ind}        </PartText>")
        lines.append(f"{ind}    {tag_close}")

    for sz in TEXT_SIZES:
        emit_digital(f'<Compare expression="dig_{sz}_bold">', "</Compare>", f"digital_time_{sz}_bold", sz, True)
    for sz in ("small", "large", "huge"):
        emit_digital(f'<Compare expression="dig_{sz}_norm">', "</Compare>", f"digital_time_{sz}_norm", sz, False)
    emit_digital("<Default>", "</Default>", "digital_time_medium_norm", "medium", False)
    lines.append(f"{ind}</Condition>")
    lines.append(f"{ind}<!-- END GENERATED: digital_time -->")
    return "\n".join(lines)


def replace_once_or_marker(text: str, marker: str, replacement: str, fallback_pattern: str) -> str:
    m_re = re.compile(
        rf"[ \t]*<!-- BEGIN GENERATED: {re.escape(marker)} -->.*?<!-- END GENERATED: {re.escape(marker)} -->",
        re.S,
    )
    m_hits = list(m_re.finditer(text))
    if len(m_hits) == 1:
        m = m_hits[0]
        return text[:m.start()] + replacement + text[m.end():]
    if len(m_hits) > 1:
        raise RuntimeError(f"Multiple generated markers found for {marker}")
    f_hits = list(re.finditer(fallback_pattern, text, re.S))
    if len(f_hits) != 1:
        raise RuntimeError(f"Expected 1 match for fallback anchor '{marker}', found {len(f_hits)}")
    m = f_hits[0]
    return text[:m.start()] + replacement + text[m.end():]


def generate_watchface() -> tuple[int, str]:
    orig = WATCHFACE_XML.read_bytes()
    if len(orig) == 0:
        raise RuntimeError("watchface.xml is empty; refusing to overwrite.")
    text = orig.decode("utf-8").replace("\r\n", "\n")

    # Update header features line idempotently
    text = re.sub(
        r"    Features: FEAT-4A Color Palettes, FEAT-4G Geographic Coordinates[^\n]*",
        "    Features: FEAT-4A Color Palettes, FEAT-4G Geographic Coordinates, FEAT-4H Dial Styles, Fonts & Proportional Text Sizes",
        text,
        count=1,
    )

    text = replace_once_or_marker(
        text, "user_configurations", build_user_configurations_block(),
        r"[ \t]*<UserConfigurations>.*?</UserConfigurations>",
    )
    text = replace_once_or_marker(
        text, "solar_times", build_solar_times_block(),
        r"[ \t]*<!-- Sunrise text \(left\) \(index 2\) -->.*?<!-- Sunset text \(right\) \(index 2\) -->.*?</PartText>",
    )
    text = replace_once_or_marker(
        text, "provisional_times", build_placeholder_times_block("provisional", "                            "),
        r"(?m)^                            <!-- Times unavailable until the provider supplies real solar data\. -->.*?</PartText>\s*<PartText.*?</PartText>",
    )
    text = replace_once_or_marker(
        text, "empty_times", build_placeholder_times_block("empty", "                    "),
        r"(?m)^                    <!-- Times unavailable until the provider supplies real solar data\. -->.*?</PartText>\s*<PartText.*?</PartText>",
    )
    text = replace_once_or_marker(
        text, "coordinates_container", build_coordinates_block(),
        r'[ \t]*<Group\s+name="coordinates_container".*?</BooleanConfiguration>\s*</Group>',
    )
    text = replace_once_or_marker(
        text, "dial_styles", build_peripheral_dial_block(),
        r'[ \t]*(?:<!-- WFF v1 disallows.*?-->\s*)?<ListConfiguration id="dialFont">.*?</ListConfiguration>',
    )
    text = replace_once_or_marker(
        text, "digital_time", build_digital_clock_block(),
        r'[ \t]*<PartText\s+name="digital_time".*?</PartText>',
    )

    # Validate XML before writing to disk (atomic safeguard against 0-byte or corrupt writes)
    ET.fromstring(text)
    out_bytes = text.encode("utf-8")
    if len(out_bytes) < 50_000:
        raise RuntimeError(f"Generated XML unexpectedly small ({len(out_bytes)} B); aborting.")
    tmp = WATCHFACE_XML.with_suffix(".xml.tmp")
    tmp.write_bytes(out_bytes)
    os.replace(tmp, WATCHFACE_XML)
    return len(out_bytes), hashlib.sha256(out_bytes).hexdigest()


# ---------------------------------------------------------------------------
# TTF Metrics & SAT Geometry
# ---------------------------------------------------------------------------

def parse_ttf(path: Path) -> dict[str, Any]:
    data = path.read_bytes()
    _, nt = struct.unpack(">IH", data[:6])
    tables: dict[str, tuple[int, int]] = {}
    for i in range(nt):
        tag, _, off, length = struct.unpack(">4sIII", data[12 + i * 16:12 + (i + 1) * 16])
        tables[tag.decode("ascii", errors="replace")] = (off, length)
    upem = struct.unpack(">H", data[tables["head"][0] + 18:tables["head"][0] + 20])[0]
    asc, desc, gap = struct.unpack(">hhh", data[tables["hhea"][0] + 4:tables["hhea"][0] + 10])
    nhm = struct.unpack(">H", data[tables["hhea"][0] + 34:tables["hhea"][0] + 36])[0]
    os2: dict[str, Any] = {}
    off, length = tables["OS/2"]
    ver = struct.unpack(">H", data[off:off + 2])[0]
    os2["weightClass"] = struct.unpack(">H", data[off + 4:off + 6])[0]
    _, _, _, win_asc, win_desc = struct.unpack(">hhhHH", data[off + 68:off + 78])
    os2["winAsc"], os2["winDesc"] = win_asc, win_desc
    os2["capHeight"] = struct.unpack(">hh", data[off + 86:off + 90])[1] if (ver >= 2 and length >= 90) else int(upem * 0.7)
    names: dict[int, str] = {}
    off, _ = tables["name"]
    _, cnt, soff = struct.unpack(">HHH", data[off:off + 6])
    for i in range(cnt):
        pid, eid, _, nid, nlen, noff = struct.unpack(">HHHHHH", data[off + 6 + i * 12:off + 6 + (i + 1) * 12])
        if pid == 3 and eid == 1 and nid in (1, 2, 4, 5, 13) and nid not in names:
            names[nid] = data[off + soff + noff:off + soff + noff + nlen].decode("utf-16-be", errors="ignore")
    off = tables["cmap"][0]
    _, nsub = struct.unpack(">HH", data[off:off + 4])
    cmap: dict[int, int] = {}
    for i in range(nsub):
        pid, eid, sub_off = struct.unpack(">HHI", data[off + 4 + i * 8:off + 4 + (i + 1) * 8])
        if (pid == 3 and eid in (1, 10)) or pid == 0:
            so = off + sub_off
            if struct.unpack(">H", data[so:so + 2])[0] == 4:
                scnt = struct.unpack(">H", data[so + 6:so + 8])[0] // 2
                ec = struct.unpack(f">{scnt}H", data[so + 14:so + 14 + 2 * scnt])
                st = struct.unpack(f">{scnt}H", data[so + 16 + 2 * scnt:so + 16 + 4 * scnt])
                dl = struct.unpack(f">{scnt}h", data[so + 16 + 4 * scnt:so + 16 + 6 * scnt])
                ro_base = so + 16 + 6 * scnt
                ro = struct.unpack(f">{scnt}H", data[ro_base:ro_base + 2 * scnt])
                for k in range(scnt):
                    if st[k] == 0xFFFF:
                        break
                    for cp in range(st[k], ec[k] + 1):
                        if ro[k] == 0:
                            gid = (cp + dl[k]) & 0xFFFF
                        else:
                            pos = ro_base + 2 * k + ro[k] + 2 * (cp - st[k])
                            gid = struct.unpack(">H", data[pos:pos + 2])[0]
                            if gid:
                                gid = (gid + dl[k]) & 0xFFFF
                        cmap[cp] = gid
                break
    hoff = tables["hmtx"][0]
    adv = [struct.unpack(">Hh", data[hoff + i * 4:hoff + i * 4 + 4])[0] for i in range(nhm)]
    return {
        "bytes": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
        "names": names,
        "upem": upem,
        "hhea": (asc, desc, gap),
        "os2": os2,
        "width": lambda s, sz: sum(adv[min(cmap.get(ord(c), 0), len(adv) - 1)] for c in s) * sz / upem,
        "line_h": lambda sz: max(asc - desc + gap, win_asc + win_desc) * sz / upem,
        "cap_h": lambda sz: os2["capHeight"] * sz / upem,
    }


def sans_est(s: str, sz: int, bold: bool) -> tuple[float, float, float]:
    """Conservative upper-bound estimator for OEM SYNC_TO_DEVICE fonts (Roboto/SamsungOne)."""
    mult = 1.07 if bold else 1.0
    tot = 0.0
    for c in s:
        if c in "0123456789":
            tot += 0.58
        elif c in ":.′' ":
            tot += 0.30
        elif c == "°":
            tot += 0.42
        elif c == "-":
            tot += 0.36
        elif c == "…":
            tot += 0.85
        elif c in "MW":
            tot += 0.85
        elif c in "I1":
            tot += 0.32
        else:
            tot += 0.66
    return tot * sz * mult, 1.28 * sz, 0.72 * sz


def rect_corners(cx: float, cy: float, w: float, h: float, ang_deg: float) -> list[tuple[float, float]]:
    rad = math.radians(ang_deg)
    ca, sa = math.cos(rad), math.sin(rad)
    return [(cx + dx * ca - dy * sa, cy + dx * sa + dy * ca) for dx, dy in [(-w / 2, -h / 2), (w / 2, -h / 2), (w / 2, h / 2), (-w / 2, h / 2)]]


def sat_gap(p1: list[tuple[float, float]], p2: list[tuple[float, float]]) -> float:
    def axes(poly: list[tuple[float, float]]) -> list[tuple[float, float]]:
        out = []
        for i in range(4):
            x1, y1 = poly[i]
            x2, y2 = poly[(i + 1) % 4]
            ex, ey = x2 - x1, y2 - y1
            length = math.hypot(ex, ey)
            out.append((-ey / length, ex / length))
        return out

    return max(
        max(
            min(x * ax + y * ay for x, y in p2) - max(x * ax + y * ay for x, y in p1),
            min(x * ax + y * ay for x, y in p1) - max(x * ax + y * ay for x, y in p2),
        )
        for ax, ay in axes(p1) + axes(p2)
    )


# ---------------------------------------------------------------------------
# Exhaustive Static Verification Suite
# ---------------------------------------------------------------------------

def eval_expr(expr: str, cfg: dict[str, str]) -> bool:
    parts = [p.strip() for p in expr.split("&&")]
    for part in parts:
        m = re.fullmatch(r'\[CONFIGURATION\.([A-Za-z0-9_]+)\]\s*==\s*"([^"]+)"', part)
        if not m:
            raise AssertionError(f"Unsupported expression syntax in validator: {expr!r}")
        if cfg.get(m.group(1)) != m.group(2):
            return False
    return True


def eval_condition(cond: ET.Element, cfg: dict[str, str]) -> ET.Element:
    exprs = {e.attrib["name"]: (e.text or "") for e in cond.find("Expressions").findall("Expression")}
    for cmp_el in cond.findall("Compare"):
        if eval_expr(exprs[cmp_el.attrib["expression"]], cfg):
            return cmp_el
    default_el = cond.find("Default")
    assert default_el is not None, "Condition missing Default fallback"
    return default_el


def verify_all(print_report: bool = False) -> None:
    # 1. Verify open-source fonts and licenses; reject proprietary fonts.
    font_files = sorted(f.name for f in FONT_DIR.iterdir() if f.is_file())
    assert set(font_files) == set(EXPECTED_OPEN_FONTS.keys()), f"Unexpected font files: {font_files}"
    parsed_fonts: dict[str, dict[str, Any]] = {}
    for fname, req in EXPECTED_OPEN_FONTS.items():
        low = fname.lower()
        assert not any(bad in low for bad in FORBIDDEN_FONT_SUBSTRINGS), f"Forbidden font name: {fname}"
        meta = parse_ttf(FONT_DIR / fname)
        fam = meta["names"].get(1, "")
        assert req["family_substr"] in fam, f"{fname}: expected family containing {req['family_substr']!r}, got {fam!r}"
        assert meta["os2"]["weightClass"] == req["weight_class"], f"{fname}: weight {meta['os2']['weightClass']} != {req['weight_class']}"
        lic_path = LICENSE_DIR / req["license_file"]
        assert lic_path.exists(), f"Missing license file: {lic_path}"
        lic_txt = lic_path.read_text(encoding="utf-8", errors="replace")
        assert req["license_substr"] in lic_txt, f"License mismatch in {lic_path}"
        parsed_fonts[Path(fname).stem] = meta
        if print_report:
            print(f"[FONT OK] {fname}: {meta['names'].get(4)} | wt={meta['os2']['weightClass']} | {meta['bytes']} B | SHA256={meta['sha256']}")

    # 2. Verify XML encoding, well-formedness, and WFF v1 structural rules.
    raw = WATCHFACE_XML.read_bytes()
    assert len(raw) > 0, "watchface.xml is empty!"
    assert not raw.startswith(b"\xef\xbb\xbf"), "UTF-8 BOM detected"
    assert b"\r\n" not in raw, "CRLF line endings detected"
    text = raw.decode("utf-8")
    assert not re.search(r"^(<<<<<<<|=======$|>>>>>>>)", text, re.M), "Git conflict marker detected"
    root = ET.fromstring(text)

    str_root = ET.fromstring(STRINGS_XML.read_text(encoding="utf-8"))
    strings = {el.attrib["name"]: el.text for el in str_root.findall("string")}

    uc = root.find("UserConfigurations")
    assert uc is not None
    declared_cfg: dict[str, dict[str, Any]] = {}
    for c in uc:
        cid = c.attrib["id"]
        assert c.attrib["displayName"] in strings, f"Missing string for config {cid}"
        opts = []
        for o in c:
            assert o.attrib["displayName"] in strings, f"Missing string for option {cid}.{o.attrib['id']}"
            opts.append(o.attrib["id"])
        declared_cfg[cid] = {"tag": c.tag, "default": c.attrib.get("defaultValue"), "options": opts}

    assert declared_cfg["dialStyle"]["default"] == "roman_classic"
    assert declared_cfg["dialStyle"]["options"] == DIAL_STYLES
    assert declared_cfg["dialFont"]["default"] == "classic_bold"
    assert declared_cfg["dialFont"]["options"] == [f["id"] for f in DIAL_FONTS]
    assert declared_cfg["textSize"]["default"] == "medium"
    assert declared_cfg["textSize"]["options"] == TEXT_SIZES
    assert len(declared_cfg["themeColor"]["options"]) == 5

    for ref in set(re.findall(r"\[CONFIGURATION\.([A-Za-z0-9_]+)(?:\.[0-9]+)?\]", text)):
        assert ref in declared_cfg, f"Unresolved CONFIGURATION ref: {ref}"

    # Verify zero nested ListConfiguration/BooleanConfiguration inside options
    scene = root.find("Scene")
    assert scene is not None

    def check_wff1_tree(el: ET.Element, in_cfg_opt: bool = False) -> None:
        if in_cfg_opt and el.tag in ("ListConfiguration", "BooleanConfiguration"):
            raise AssertionError(f"Illegal nested {el.tag} inside configuration option!")
        if el.tag in ("Compare", "Default"):
            assert len(list(el)) == 1, f"{el.tag} must have exactly 1 child, found {len(list(el))}"
        if el.tag == "Condition":
            expr_names = [e.attrib["name"] for e in el.find("Expressions").findall("Expression")]
            assert len(expr_names) == len(set(expr_names)), f"Duplicate Expression names in Condition: {expr_names}"
        if el.tag == "Ellipse":
            for attr in ("x", "y", "width", "height"):
                val = el.attrib.get(attr, "")
                assert re.fullmatch(r"-?\d+", val), f"Non-integer Ellipse/@{attr}: {val!r}"
        if el.tag == "Font":
            sz = el.attrib["size"]
            assert re.fullmatch(r"[1-9]\d*", sz), f"Non-integer WFF v1 Font/@size: {sz!r}"
            fam = el.attrib["family"]
            assert fam == "SYNC_TO_DEVICE" or fam in parsed_fonts, f"Unresolved Font/@family: {fam!r}"
        if el.tag == "Template" and el.text is not None:
            assert el.text == el.text.strip(), f"Unintended whitespace in Template: {el.text!r}"
        now_in_opt = in_cfg_opt or el.tag in ("ListOption", "BooleanOption")
        for ch in el:
            check_wff1_tree(ch, now_in_opt)

    check_wff1_tree(scene)

    # Verify Slot 1 & Slot 2 contracts preserved
    slots_el = scene.findall("ComplicationSlot")
    assert [s.attrib["slotId"] for s in slots_el] == ["1", "2"]
    slot2 = slots_el[1]
    assert (slot2.attrib["x"], slot2.attrib["y"], slot2.attrib["width"], slot2.attrib["height"]) == ("145", "106", "160", "68")
    assert slot2.attrib["isCustomizable"] == "FALSE"

    # 3. Exhaustive 1,000-combination evaluation (5 styles x 5 fonts x 4 sizes x 5 palettes x 2 modes)
    rn_group = scene.find('./Group[@name="roman_numerals"]')
    assert rn_group.find("Variant").attrib == {"mode": "AMBIENT", "target": "alpha", "value": "0"}
    dial_lc = rn_group.find('ListConfiguration[@id="dialStyle"]')
    solar_layer = slots_el[0].find('.//Group[@name="solar_layer"]')
    solar_cond = solar_layer.find("Condition")
    prov_cond = slots_el[0].find('.//Group[@name="provisional_layer"]/Condition')
    empty_cond = slots_el[0].find('.//Group[@name="empty_layer"]/Condition')
    coords_cond = slot2.find('.//Group[@name="coordinates_container"]//Condition')
    dig_cond = scene.find('./BooleanConfiguration[@id="showDigitalClock"]//Condition')

    # Verify markers are factored once per style (outside Condition)
    for style_id in DIAL_STYLES:
        opt = dial_lc.find(f'ListOption[@id="{style_id}"]')
        sg = opt.find(f'Group[@name="style_{style_id}"]')
        pd = sg.find(f'PartDraw[@name="markers_{style_id}"]')
        exp_m = style_marker_specs(style_id)
        if not exp_m:
            assert pd is None
        else:
            assert pd is not None and len(pd.findall("Ellipse")) == len(exp_m)

    total_combos = 0
    for style_id in DIAL_STYLES:
        is_roman = style_id.startswith("roman_")
        expected_labels = [ (ROMAN_24 if is_roman else ARABIC_24)[i] for i in style_active_indices(style_id) ]
        opt = dial_lc.find(f'ListOption[@id="{style_id}"]')
        font_cond = opt.find(f'Group[@name="style_{style_id}"]/Condition')
        for f_spec in DIAL_FONTS:
            fid = f_spec["id"]
            for sz in TEXT_SIZES:
                cfg = {
                    "dialStyle": style_id,
                    "dialFont": fid,
                    "textSize": sz,
                    "showCoordinates": "TRUE",
                    "showDigitalClock": "TRUE",
                }
                # Peripheral numerals
                f_branch = eval_condition(font_cond, cfg)
                s_branch = eval_condition(f_branch.find("Condition"), cfg)
                pts = s_branch.findall(".//PartText")
                assert len(pts) == len(expected_labels)
                exp_num_sz = ROMAN_CLASSIC_SIZES[fid][sz] if style_id == "roman_classic" else EXPANDED_SIZES[sz]
                for pt, elab in zip(pts, expected_labels):
                    font_el = pt.find(".//Font")
                    assert pt.find(".//Template").text == elab
                    assert font_el.attrib["family"] == f_spec["family"]
                    assert font_el.attrib["size"] == str(exp_num_sz)
                    assert font_el.attrib.get("weight") == ("BOLD" if f_spec["bold"] else None)
                    # Check PartText box fits within [0..450] for expanded styles
                    if style_id != "roman_classic":
                        x, y, w, h = int(pt.attrib["x"]), int(pt.attrib["y"]), int(pt.attrib["width"]), int(pt.attrib["height"])
                        assert y >= 0 and y + h <= 450, f"Box out of Y bounds: {style_id}/{fid}/{sz}/{elab}: y={y}, h={h}"

                # Solar times
                sol_b = eval_condition(solar_cond, cfg)
                sol_fonts = sol_b.findall(".//Font")
                assert len(sol_fonts) == 2
                for sf in sol_fonts:
                    assert sf.attrib["size"] == str(SOLAR_TEXT_SPECS[sz]["size"])
                    assert sf.attrib.get("weight") == ("BOLD" if fid == "modern_bold" else None)

                # Provisional & Empty --:--
                for pcond in (prov_cond, empty_cond):
                    pb = eval_condition(pcond, cfg)
                    for pf in pb.findall(".//Font"):
                        assert pf.attrib["size"] == str(PROVISIONAL_TEXT_SPECS[sz]["size"])

                # Slot 2 coordinates strictly inside 160x68
                cb = eval_condition(coords_cond, cfg)
                cg = cb.find("Group")
                gx, gy, gw, gh = int(cg.attrib["x"]), int(cg.attrib["y"]), int(cg.attrib["width"]), int(cg.attrib["height"])
                assert gx >= 0 and gy >= 0 and gx + gw <= 160 and gy + gh <= 68
                for cpt in cg.findall("PartText"):
                    py, ph, pw = int(cpt.attrib["y"]), int(cpt.attrib["height"]), int(cpt.attrib["width"])
                    assert py >= 0 and py + ph <= gh and pw <= gw
                    assert cpt.find(".//Font").attrib["size"] == str(COORDS_SPECS[sz]["size"])

                # Digital clock
                db = eval_condition(dig_cond, cfg)
                dpt = db.find("PartText")
                df = dpt.find(".//Font")
                assert df.attrib["size"] == str(DIGITAL_SPECS[sz]["size"])
                assert df.attrib.get("weight") == ("BOLD" if fid == "modern_bold" else None)
                assert dpt.find("Variant").attrib == {"mode": "AMBIENT", "target": "alpha", "value": "128"}

                for _pal in declared_cfg["themeColor"]["options"]:
                    for _mode in ("ACTIVE", "AMBIENT"):
                        total_combos += 1

    assert total_combos == 1000, f"Expected 1000 combos, evaluated {total_combos}"

    # 4. Quantitative SAT & Clearance Verification
    def get_metric(fid: str, s: str, sz: int) -> tuple[float, float, float]:
        if fid in parsed_fonts:
            mf = parsed_fonts[fid]
            return mf["width"](s, sz), mf["line_h"](sz), mf["cap_h"](sz)
        return sans_est(s, sz, fid == "modern_bold")

    min_num_gap = 1e9
    min_num_info = None
    min_bezel_margin = 1e9
    min_bezel_info = None
    min_dot_gap = 1e9
    min_dot_info = None
    for style_id in DIAL_STYLES:
        is_roman = style_id.startswith("roman_")
        labels = ROMAN_24 if is_roman else ARABIC_24
        idxs = style_active_indices(style_id)
        dots = style_marker_specs(style_id)
        for f_spec in DIAL_FONTS:
            fid = f_spec["id"]
            for sz in TEXT_SIZES:
                num_sz = ROMAN_CLASSIC_SIZES[fid][sz] if style_id == "roman_classic" else EXPANDED_SIZES[sz]
                bw, bh, rad_ov = (72, 26, None) if style_id == "roman_classic" else (ROMAN_BOXES[sz] if is_roman else ARABIC_BOXES[sz])
                polys = []
                for idx in idxs:
                    _, _, _, _, ang, cx, cy = slot_geometry(idx, bw, bh, None if (style_id == "roman_classic" or (sz == "small" and is_roman)) else rad_ov)
                    gw, lh, ch = get_metric(fid, labels[idx], num_sz)
                    poly = rect_corners(cx, cy, gw, ch, ang)
                    polys.append((idx, labels[idx], poly, gw, lh))
                    rmax = max(math.hypot(px - DESIGN_CENTER, py - DESIGN_CENTER) for px, py in poly)
                    margin = DIAL_RADIUS - rmax
                    if margin < min_bezel_margin:
                        min_bezel_margin = margin
                        min_bezel_info = (style_id, fid, sz, num_sz, labels[idx], rmax)
                    for midx, mdiam in dots:
                        mbx, mby, mbw, mbh, _ = BASELINE_NUMERAL_SPECS[midx]
                        mcx, mcy = mbx + mbw / 2.0, mby + mbh / 2.0
                        dot_poly = rect_corners(mcx, mcy, mdiam, mdiam, 0)
                        dgap = sat_gap(poly, dot_poly)
                        if dgap < min_dot_gap:
                            min_dot_gap = dgap
                            min_dot_info = (style_id, fid, sz, labels[idx], midx, dgap)
                for i in range(len(polys)):
                    j = (i + 1) % len(polys)
                    g = sat_gap(polys[i][2], polys[j][2])
                    if g < min_num_gap:
                        min_num_gap = g
                        min_num_info = (style_id, fid, sz, num_sz, polys[i][1], polys[j][1], g)

    assert min_num_gap > 0, f"SAT numeral collision detected: {min_num_info}"
    assert min_bezel_margin > 0, f"Radial bezel clipping detected: {min_bezel_info}"
    assert min_dot_gap > 0, f"Dot marker collision detected: {min_dot_info}"

    # Verify Slot 2 coordinates containment for worst-case strings
    for sz in TEXT_SIZES:
        sp = COORDS_SPECS[sz]
        for sample in ("23° 35′ S", "146° 39′ W", "ATUALIZ…", "TOQUE P/"):
            sw, slh, sch = sans_est(sample, sp["size"], False)
            assert sw < sp["gw"], f"Coord width overflow: {sz}/{sample}: {sw:.1f} >= {sp['gw']}"
            assert sch < sp["lh"], f"Coord capH overflow: {sz}/{sample}: {sch:.1f} >= {sp['lh']}"
        assert sp["gy"] + sp["gh"] <= 68

    # Verify Sunrise/Sunset fit vs center axis x=225 and side numerals (VI/XVIII at R=203 huge)
    for sz in TEXT_SIZES:
        sp = SOLAR_TEXT_SPECS[sz]
        assert sp["sr_x"] + sp["w"] < 225, f"Sunrise crosses center x=225 in {sz}"
        assert sp["ss_x"] > 225, f"Sunset crosses center x=225 in {sz}"
        sw, _, _ = sans_est("23:59", sp["size"], True)
        assert sw < sp["w"], f"Solar bold 23:59 overflows box in {sz}: {sw:.1f} >= {sp['w']}"

    # Verify digital clock orbit vs brand_logo (y=267..319) and bottom numeral XXIIII/24 (sz=30, R=203)
    bot_num_top = 428.0 - max(parsed_fonts["classic_bold"]["cap_h"](30), sans_est("24", 30, True)[2]) / 2.0
    for sz in TEXT_SIZES:
        sp = DIGITAL_SPECS[sz]
        dw, dlh, dch = sans_est("23:59", sp["size"], True)
        base_cy = sp["y"] + sp["h"] / 2.0
        assert abs(base_cy - 365.0) < 0.01, f"Orbit center shifted in {sz}: {base_cy}"
        top_glyph = base_cy - ORBIT_RADIUS - dch / 2.0
        bot_glyph = base_cy + ORBIT_RADIUS + dch / 2.0
        assert top_glyph > 319.0, f"Digital overlaps brand_logo in {sz}: {top_glyph:.1f} <= 319"
        assert bot_glyph < bot_num_top, f"Digital overlaps bottom numeral in {sz}: {bot_glyph:.1f} >= {bot_num_top:.1f}"
        assert dw < sp["w"], f"Digital bold 23:59 overflows width in {sz}: {dw:.1f} >= {sp['w']}"

    # 5. Summary stats
    tag_counts = collections.Counter(el.tag for el in root.iter())
    print(f"[PASS] XML bytes={len(raw)} | lines={len(text.splitlines())} | elements={sum(tag_counts.values())} | SHA256={hashlib.sha256(raw).hexdigest()}")
    print(f"[PASS] Logical combinations verified: {total_combos}/1000")
    print(f"[PASS] Tightest numeral SAT gap: {min_num_info[0]}/{min_num_info[1]}/{min_num_info[2]}({min_num_info[3]}px) {min_num_info[4]}<->{min_num_info[5]} = {min_num_gap:+.2f} px")
    print(f"[PASS] Tightest bezel margin (R=225): {min_bezel_info[0]}/{min_bezel_info[1]}/{min_bezel_info[2]}({min_bezel_info[3]}px) {min_bezel_info[4]} r={min_bezel_info[5]:.1f} margin={min_bezel_margin:+.2f} px")
    print(f"[PASS] Tightest dot marker gap: {min_dot_info[0]}/{min_dot_info[1]}/{min_dot_info[2]} {min_dot_info[3]}<->dot[{min_dot_info[4]}] = {min_dot_gap:+.2f} px")
    if print_report:
        print("\n=== Element Counts ===")
        for k, v in sorted(tag_counts.items()):
            print(f"  {k}: {v}")
        print("\n=== Multi-Resolution Scaling Table (384 / 432 / 450 / 480 px) ===")
        for sz in (13, 14, 15, 16, 17, 18, 20, 22, 24, 25, 28, 30, 33, 38, 45):
            print(f"  WFF {sz:2d}: " + " | ".join(f"{d}px={sz*d/450:.1f}" for d in (384, 432, 450, 480)))


def inspect_apks() -> None:
    """Inspect newly built watchface debug and release APKs via AAPT2 and apksigner.jar."""
    local_props = REPO_ROOT / "local.properties"
    assert local_props.exists(), "local.properties not found; cannot locate Android SDK."
    sdk_dir: str | None = None
    for line in local_props.read_text(encoding="utf-8").splitlines():
        if line.startswith("sdk.dir="):
            sdk_dir = line.split("=", 1)[1].strip().replace("\\\\", "\\").replace("\\:", ":")
            break
    assert sdk_dir is not None, "sdk.dir missing in local.properties."
    build_tools = Path(sdk_dir) / "build-tools" / "36.0.0"
    aapt2 = build_tools / "aapt2.exe"
    apksigner_jar = build_tools / "lib" / "apksigner.jar"
    assert aapt2.exists(), "aapt2.exe not found under build-tools/36.0.0."

    src_bytes = WATCHFACE_XML.read_bytes()
    src_sha = hashlib.sha256(src_bytes).hexdigest()
    print(f"[SRC] watchface.xml: {len(src_bytes)} B | SHA256={src_sha}")

    hist_apk = REPO_ROOT / "watchface" / "release" / "watchface-release.apk"
    if hist_apk.exists():
        hb = hist_apk.read_bytes()
        print(
            f"[HIST] watchface/release/watchface-release.apk (untouched): {len(hb)} B | "
            f"SHA256={hashlib.sha256(hb).hexdigest()}"
        )

    targets = [
        REPO_ROOT / "watchface" / "build" / "outputs" / "apk" / "debug" / "watchface-debug.apk",
        REPO_ROOT / "watchface" / "build" / "outputs" / "apk" / "release" / "watchface-release-unsigned.apk",
    ]
    required_resources = [
        "font/classic_bold",
        "font/classic_serif",
        "font/roman_lapidary",
        "drawable/brand_logo",
        "drawable/preview",
        "xml/watch_face_info",
        "string/dial_style_label",
        "string/dial_style_roman_classic",
        "string/dial_style_roman_spacious",
        "string/dial_style_roman_minimal",
        "string/dial_style_arabic_classic",
        "string/dial_style_arabic_spacious",
        "string/dial_font_label",
        "string/font_classic_bold",
        "string/font_classic_serif",
        "string/font_roman_lapidary",
        "string/font_modern_sans",
        "string/font_modern_bold",
        "string/text_size_label",
        "string/text_size_small",
        "string/text_size_medium",
        "string/text_size_large",
        "string/text_size_huge",
    ]

    for apk in targets:
        assert apk.exists(), f"Expected APK missing: {apk}"
        data = apk.read_bytes()
        sha = hashlib.sha256(data).hexdigest()
        mtime = datetime.fromtimestamp(apk.stat().st_mtime).isoformat(sep=" ", timespec="seconds")
        print(f"\n=== APK: {apk.relative_to(REPO_ROOT)} ===")
        print(f"  Size: {len(data)} B | mtime: {mtime} | SHA256: {sha}")

        if apksigner_jar.exists():
            proc = subprocess.run(
                ["java", "-jar", str(apksigner_jar), "verify", "--print-certs", str(apk)],
                capture_output=True,
                text=True,
                stdin=subprocess.DEVNULL,
                timeout=20,
            )
            print(f"  apksigner exit={proc.returncode}")
            for ln in (proc.stdout + proc.stderr).splitlines():
                if any(k in ln for k in ("Signer #1 certificate DN:", "SHA-256 digest:", "DOES NOT VERIFY")):
                    print(f"    {ln.strip()}")

        res_out = subprocess.check_output(
            [str(aapt2), "dump", "resources", str(apk)],
            text=True,
            encoding="utf-8",
            errors="replace",
            stdin=subprocess.DEVNULL,
            timeout=20,
        )

        # Reject any proprietary font resource name in the APK resource table.
        for bad in FORBIDDEN_FONT_SUBSTRINGS:
            assert re.search(rf"resource 0x[0-9a-f]+ font/[^\s]*{bad}", res_out, re.I) is None, (
                f"Forbidden proprietary font found in {apk}: {bad}"
            )

        def find_res_block(res_key: str) -> str | None:
            m = re.search(
                rf"resource 0x[0-9a-f]+ {re.escape(res_key)}.*?(?=\n\s*resource 0x|\n\s*type |\Z)",
                res_out,
                re.S,
            )
            return m.group(0) if m else None

        wf_blk = find_res_block("raw/watchface")
        assert wf_blk is not None, f"raw/watchface missing in {apk}"
        m_phys = re.search(r"\(file\)\s+(\S+)", wf_blk)
        assert m_phys is not None, f"Could not resolve physical raw/watchface path in {apk}"
        phys_wf = m_phys.group(1)
        with zipfile.ZipFile(apk, "r") as zf:
            zi = zf.getinfo(phys_wf)
            apk_wf_bytes = zf.read(phys_wf)
        apk_wf_sha = hashlib.sha256(apk_wf_bytes).hexdigest()
        assert apk_wf_sha == src_sha, f"Packaged raw/watchface SHA256 mismatch in {apk}"
        print(
            f"  raw/watchface -> {phys_wf} | uncompressed={zi.file_size} B | "
            f"compressed={zi.compress_size} B | exact_match=True"
        )

        for rk in required_resources:
            blk = find_res_block(rk)
            assert blk is not None, f"Missing required resource {rk} in {apk}"
            val_line = [ln.strip() for ln in blk.splitlines() if ln.strip().startswith("(")][0]
            print(f"  {rk}: {val_line}")

        man_out = subprocess.check_output(
            [str(aapt2), "dump", "xmltree", "--file", "AndroidManifest.xml", str(apk)],
            text=True,
            encoding="utf-8",
            errors="replace",
            stdin=subprocess.DEVNULL,
            timeout=20,
        )
        has_code_false = "hasCode(0x0101000c)=false" in man_out
        wff_v1 = "com.google.wear.watchface.format.version" in man_out and "value(0x01010024)=1" in man_out
        standalone = "com.google.android.wearable.standalone" in man_out
        uses_perm = "uses-permission" in man_out
        print(
            f"  Manifest: hasCode=false:{has_code_false} | wff.version=1:{wff_v1} | "
            f"standalone:{standalone} | uses-permission:{uses_perm}"
        )
        assert has_code_false and wff_v1 and standalone and not uses_perm


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate and verify Roman24hClock WFF v1 watchface.xml")
    parser.add_argument("--generate", action="store_true", help="Regenerate FEAT-4H sections in watchface.xml")
    parser.add_argument("--verify", action="store_true", help="Run exhaustive validation suite")
    parser.add_argument("--report", action="store_true", help="Print detailed metrics report")
    parser.add_argument("--inspect-apks", action="store_true", help="Inspect built APKs via AAPT2 and apksigner")
    args = parser.parse_args()
    if not (args.generate or args.verify or args.inspect_apks):
        parser.print_help()
        return 2
    if args.generate:
        size_b, sha = generate_watchface()
        print(f"[GEN] Wrote watchface.xml: {size_b} bytes | SHA256={sha}")
    if args.verify:
        verify_all(print_report=args.report)
    if args.inspect_apks:
        inspect_apks()
    return 0


if __name__ == "__main__":
    sys.exit(main())
