#!/usr/bin/env python3
"""Validate WCAG AA (>= 4.5:1) contrast for every theme in design-system/tokens.json."""

from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TOKENS_PATH = ROOT / "design-system" / "tokens.json"

MIN_TEXT_CONTRAST = 4.5
FOREGROUND_KEYS = ("text", "textSecondary", "muted", "accent", "gold", "inflow", "outflow", "lent", "borrowed", "transfer", "goal")
SURFACE_KEYS = ("bg", "surface", "surfaceElevated", "surfaceWell")


def luminance(hex_color: str) -> float:
    h = hex_color.lstrip("#")
    rgb = [int(h[i : i + 2], 16) / 255.0 for i in (0, 2, 4)]
    rgb = [c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4 for c in rgb]
    return 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]


def contrast_ratio(a: str, b: str) -> float:
    la, lb = luminance(a), luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)


def main() -> int:
    data = json.loads(TOKENS_PATH.read_text(encoding="utf-8"))
    failures: list[str] = []
    checks = 0

    for theme_id, palette in data["themes"].items():
        min_seen = 999.0
        for sk in SURFACE_KEYS:
            for fk in FOREGROUND_KEYS:
                ratio = contrast_ratio(palette[fk], palette[sk])
                checks += 1
                min_seen = min(min_seen, ratio)
                if ratio < MIN_TEXT_CONTRAST:
                    failures.append(f"{theme_id}: {fk} ({palette[fk]}) on {sk} ({palette[sk]}) = {ratio:.2f}")

        btn_ratio = contrast_ratio(palette["onAccent"], palette["accent"])
        checks += 1
        min_seen = min(min_seen, btn_ratio)
        if btn_ratio < MIN_TEXT_CONTRAST:
            failures.append(
                f"{theme_id}: onAccent ({palette['onAccent']}) on accent ({palette['accent']}) = {btn_ratio:.2f}"
            )
        print(f"[OK] {theme_id:<18} ({palette['mode']:<5}) min contrast = {min_seen:.2f}:1")

    if failures:
        print("\nCONTRAST FAILURES:")
        for item in failures:
            print("  -", item)
        return 1

    print(f"\nAll {checks} contrast checks passed >= {MIN_TEXT_CONTRAST}:1 across {len(data['themes'])} themes.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
