"""Arctic-Mountains-Palette, 1:1 gespiegelt aus der App (ui/theme/ColorFamily.kt).

Ordner speichern keinen Hex-Wert mehr, sondern einen stabilen Palettenverweis
(color_family + color_shade, siehe models.Folder) - die App löst ihn je Theme in einen
Hex-Wert auf. Dieses Modul ist nur fürs Backend nötig: Validierung und die
Migration bestehender Hex-Werte (siehe migrate_folder_colors.py).
"""

FAMILIES: dict[str, list[str]] = {
    "abyss": ["#052659", "#144795", "#2E6AC6", "#7095CE", "#B0C0DA"],
    "slate": ["#3D5272", "#576F94", "#7D8FAB", "#A5AFBF", "#CACFD6"],
    "steel": ["#5483B3", "#7999BB", "#9BB0C5", "#BAC6D2", "#D7DCE2"],
    "mist": ["#7DA0CA", "#99B2CF", "#B3C3D6", "#CBD4DF", "#E1E5EA"],
    "ice": ["#C1E8FF", "#9BDAFF", "#75CCFF", "#4FBEFF", "#29B0FF"],
    "aurora": ["#14B8A6", "#3EC6B7", "#6DD4C8", "#9DE2DA", "#CDF0EC"],
}

DEFAULT_COLOR_FAMILY = "steel"
DEFAULT_COLOR_SHADE = 1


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
