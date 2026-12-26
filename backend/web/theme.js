// Farben der Web-Ansicht. Alle Werte stammen aus der Android-App und müssen mit ihr übereinstimmen:
//   android/app/src/main/java/com/twaldow/koe/ui/theme/
//     ColorFamily.kt        Farbfamilien + Stufenberechnung (shadeHex)
//     ArcticMountainsTheme.kt, PolarSkiesTheme.kt, VolcanicGlowTheme.kt   Farb-Plätze und Rollen
//     HeatmapColors.kt      Heatmap-Stufen (30 / 55 / 78 % Deckkraft über dem Hintergrund)
// Änderungen an den Themes der App hier von Hand nachziehen.

const FAMILIES = {
  POLARNACHT: "#0B2E6B", FJORD: "#1E5FD1", GLETSCHER: "#3B8BF0", HIMMEL: "#7CB8F7",
  SCHNEE: "#CFE6FF", AURORA: "#14B8A6",
  TUERKISNACHT: "#063B3A", FICHTE: "#1F5C4F", FLECHTE: "#5FD3A6", SCHIMMER: "#B8F5D8", GLUT: "#E5484D",
  BASALT: "#2B1B1E", LAVA: "#8E1F2B", MAGMA: "#F07A5A", ASCHE: "#EBD9D4",
};

// Hintergrund-/Text-Rollen gelten in allen Themes gleich (ArcticMountainsTheme.kt);
// jedes Theme überschreibt nur Akzent, Warnfarbe, Fehler und die Heatmap-Familie.
const BASE_LIGHT = {
  background: "#F4F8FC", onBackground: "#0A1626", surface: "#FFFFFF", onSurface: "#0A1626",
  surfaceVariant: "#E8F0F8", onSurfaceVariant: "#3D5272",
  accent: "#1E5FD1", onAccent: "#FFFFFF", accentContainer: "#D9E6FB", onAccentContainer: "#0B2E6B",
  warning: "#F0A04B", warningStrong: "#B85C1E", error: "#B3261E", onError: "#FFFFFF",
  heatmapEmpty: "#E1E9F1",
};
const BASE_DARK = {
  background: "#12161C", onBackground: "#E2EAF3", surface: "#1A2029", onSurface: "#E2EAF3",
  surfaceVariant: "#1A2029", onSurfaceVariant: "#B3C7E0",
  accent: "#6FA8F5", onAccent: "#12161C", accentContainer: "#1B2A44", onAccentContainer: "#CFE6FF",
  warning: "#F0A04B", warningStrong: "#F0A04B", error: "#F2B8B5", onError: "#601410",
  heatmapEmpty: "#232B36",
};

export const THEMES = {
  arctic: {
    name: "Arctic Mountains",
    slots: ["POLARNACHT", "FJORD", "GLETSCHER", "HIMMEL", "SCHNEE", "AURORA"],
    light: { ...BASE_LIGHT, heatmapFamily: "AURORA" },
    dark: { ...BASE_DARK, heatmapFamily: "AURORA" },
  },
  polar: {
    name: "Polar Skies",
    slots: ["TUERKISNACHT", "FICHTE", "AURORA", "FLECHTE", "SCHIMMER", "GLUT"],
    light: {
      ...BASE_LIGHT, accent: "#0F8F80", onAccent: "#FFFFFF", accentContainer: "#D3F0EB",
      onAccentContainer: "#063B3A", heatmapFamily: "GLUT",
    },
    dark: {
      ...BASE_DARK, accent: "#3CCFB9", onAccent: "#12161C", accentContainer: "#17302E",
      onAccentContainer: "#B8F5D8", heatmapFamily: "GLUT",
    },
  },
  volcanic: {
    name: "Volcanic Glow",
    slots: ["BASALT", "LAVA", "GLUT", "MAGMA", "ASCHE", "FJORD"],
    light: {
      ...BASE_LIGHT, accent: "#B23A48", onAccent: "#FFFFFF", accentContainer: "#F6DADD",
      onAccentContainer: "#5A1420", warning: "#E8C547", warningStrong: "#8A6D0B",
      error: "#D4380D", onError: "#FFFFFF", heatmapFamily: "FJORD",
    },
    dark: {
      ...BASE_DARK, accent: "#F07A84", onAccent: "#12161C", accentContainer: "#3A1F25",
      onAccentContainer: "#FBD3D6", warning: "#E8C547", warningStrong: "#E8C547",
      error: "#FFB4A1", onError: "#5C1500", heatmapFamily: "FJORD",
    },
  },
};

// ---- Stufen einer Familie (Port von shadeHex in ColorFamily.kt) ----

const LIGHT_BASE_THRESHOLD = 0.8;
const LIGHT_END = 0.88;
const LIGHT_BASE_DARKEN = 0.30;

function hexToHsl(hex) {
  const c = hex.replace("#", "");
  const [r, g, b] = [0, 2, 4].map((i) => parseInt(c.slice(i, i + 2), 16) / 255);
  const mx = Math.max(r, g, b);
  const mn = Math.min(r, g, b);
  const l = (mx + mn) / 2;
  const d = mx - mn;
  if (d === 0) return [0, 0, l];
  const s = d / (1 - Math.abs(2 * l - 1));
  let h;
  if (mx === r) h = (((g - b) / d) % 6 + 6) % 6;
  else if (mx === g) h = (b - r) / d + 2;
  else h = (r - g) / d + 4;
  return [h * 60, s, l];
}

function hslToHex(h, s, l) {
  const c = (1 - Math.abs(2 * l - 1)) * s;
  const x = c * (1 - Math.abs(((h / 60) % 2) - 1));
  const m = l - c / 2;
  const table = [[c, x, 0], [x, c, 0], [0, c, x], [0, x, c], [x, 0, c], [c, 0, x]];
  const [r, g, b] = table[Math.floor(h / 60) % 6];
  const ch = (v) => Math.min(255, Math.max(0, Math.round((v + m) * 255)));
  return "#" + [r, g, b].map((v) => ch(v).toString(16).padStart(2, "0")).join("").toUpperCase();
}

function shadeHex(baseHex, shade) {
  const [h, s, l] = hexToHsl(baseHex);
  const t = (shade - 1) / 4;
  let newS, newL;
  if (l >= LIGHT_BASE_THRESHOLD) {
    newS = Math.min(1, s + (1 - s) * 0.5 * t);
    newL = l - LIGHT_BASE_DARKEN * t;
  } else {
    const endL = Math.max(l, LIGHT_END);
    newS = s + (s * 0.5 - s) * t;
    newL = l + (endL - l) * t;
  }
  return hslToHex(h, newS, newL);
}

/** Ordnerfarbe: Farb-Platz (1–6, sonst 3) -> Familie des Themes -> Stufe (1–5). */
export function folderColor(themeId, slot, shade) {
  const theme = THEMES[themeId] ?? THEMES.arctic;
  const family = theme.slots[(slot >= 1 && slot <= 6 ? slot : 3) - 1];
  return shadeHex(FAMILIES[family], Math.min(5, Math.max(1, shade || 1)));
}

// ---- Heatmap (HeatmapColors.kt): Stufen 1–3 mischen die Grundfarbe mit dem Hintergrund ----

const OPACITIES = [0.30, 0.55, 0.78];

function mix(backgroundHex, baseHex, amount) {
  const bg = [1, 3, 5].map((i) => parseInt(backgroundHex.slice(i, i + 2), 16));
  const fg = [1, 3, 5].map((i) => parseInt(baseHex.slice(i, i + 2), 16));
  return "#" + bg.map((v, i) => Math.round(v + (fg[i] - v) * amount).toString(16).padStart(2, "0")).join("");
}

export function heatmapLevels(roles) {
  const base = shadeHex(FAMILIES[roles.heatmapFamily], 1);
  return [...OPACITIES.map((o) => mix(roles.background, base, o)), base];
}

// ---- Anwenden als CSS-Variablen ----

export const THEME_KEY = "koe.theme";
export const MODE_KEY = "koe.mode"; // system | light | dark

const dark = window.matchMedia("(prefers-color-scheme: dark)");

export function currentThemeId() {
  const id = localStorage.getItem(THEME_KEY);
  return id in THEMES ? id : "arctic";
}

export function currentMode() {
  const m = localStorage.getItem(MODE_KEY);
  return m === "light" || m === "dark" ? m : "system";
}

export function isDark() {
  const mode = currentMode();
  return mode === "dark" || (mode === "system" && dark.matches);
}

/** Setzt alle Farb-Variablen am <html>. Aufrufer zeichnet danach Ordnerfarben neu. */
export function applyTheme() {
  const roles = THEMES[currentThemeId()][isDark() ? "dark" : "light"];
  const root = document.documentElement;
  const vars = {
    bg: roles.background, "on-bg": roles.onBackground, surface: roles.surface,
    "on-surface": roles.onSurface, "surface-variant": roles.surfaceVariant,
    "on-surface-variant": roles.onSurfaceVariant, accent: roles.accent, "on-accent": roles.onAccent,
    "accent-container": roles.accentContainer, "on-accent-container": roles.onAccentContainer,
    warn: roles.warning, "warn-text": roles.warningStrong, error: roles.error,
    "heat-empty": roles.heatmapEmpty,
  };
  for (const [k, v] of Object.entries(vars)) root.style.setProperty(`--${k}`, v);
  heatmapLevels(roles).forEach((c, i) => root.style.setProperty(`--heat-${i + 1}`, c));
  root.dataset.dark = isDark() ? "1" : "0";
  root.style.colorScheme = isDark() ? "dark" : "light";
}

export function onSystemSchemeChange(fn) {
  dark.addEventListener("change", fn);
}
