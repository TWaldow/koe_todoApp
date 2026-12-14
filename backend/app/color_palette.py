"""Arctic-Mountains-Palette, 1:1 gespiegelt aus der App (ui/theme/ColorFamily.kt).

Ordner speichern keinen Hex-Wert mehr, sondern einen stabilen Palettenverweis
(color_family + color_shade, siehe models.Folder) - die App löst ihn je Theme in einen
Hex-Wert auf. Dieses Modul ist nur fürs Backend nötig: Validierung und die
Migration bestehender Hex-Werte (siehe migrate_folder_colors.py).
"""

FAMILIES: dict[str, list[str]] = {
    "abyss": ["#010B1A", "#031837", "#052659", "#2073F2", "#B8D2FB"],
    "slate": ["#0E121A", "#243043", "#3D5272", "#8299BC", "#D6DDE9"],
    "steel": ["#101A24", "#2F4B69", "#5483B3", "#9CB7D3", "#DCE6F0"],
    "mist": ["#121E2C", "#365A85", "#7DA0CA", "#B3C7E0", "#E2EAF3"],
    "ice": ["#003250", "#009FFD", "#C1E8FF", "#D6F0FF", "#E9F7FF"],
}

DEFAULT_COLOR_FAMILY = "steel"
DEFAULT_COLOR_SHADE = 3


def shade_hex(family: str, shade: int) -> str:
    return FAMILIES[family][shade - 1]


def _hex_to_rgb(hex_color: str) -> tuple[int, int, int]:
    h = hex_color.lstrip("#")
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)


def nearest_family_shade(hex_color: str) -> tuple[str, int]:
    """Nächster Palettenwert zu [hex_color] per quadratischem RGB-Abstand - für die Migration
    bestehender Ordnerfarben (siehe migrate_folder_colors.py)."""
    r, g, b = _hex_to_rgb(hex_color)
    best: tuple[str, int] | None = None
    best_distance = None
    for family, shades in FAMILIES.items():
        for index, shade_color in enumerate(shades, start=1):
            sr, sg, sb = _hex_to_rgb(shade_color)
            distance = (r - sr) ** 2 + (g - sg) ** 2 + (b - sb) ** 2
            if best_distance is None or distance < best_distance:
                best_distance = distance
                best = (family, index)
    assert best is not None
    return best
