"""Farb-Plätze für Ordner. Das Backend kennt keine Hex-Werte.

Ein Ordner speichert Platz (1-6) und Stufe (1-5); die App löst beides je Theme in einen
Hex-Wert auf (siehe docs/spec-v1.md §1 "Farb-Plätze").
"""

SLOT_COUNT = 6
SHADE_COUNT = 5

DEFAULT_COLOR_SLOT = 3
DEFAULT_COLOR_SHADE = 1
