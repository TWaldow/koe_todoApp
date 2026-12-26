// Heatmap der letzten 13 Wochen (wie die App: Montag oben, aktuelle Woche rechts,
// Stufen 0 / 1–2 / 3–4 / 5 / 6+, Wochentage Di/Do/Sa, Monatskürzel über den Spalten).

const WEEKS = 13;
const MONTHS = ["Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez"];
const WEEKDAY_LABELS = { 1: "Di", 3: "Do", 5: "Sa" };
const DAY_MS = 86400000;

const parse = (ymd) => {
  const [y, m, d] = ymd.split("-").map(Number);
  return Date.UTC(y, m - 1, d);
};
const format = (ms) => new Date(ms).toISOString().slice(0, 10);
const mondayIndex = (ms) => (new Date(ms).getUTCDay() + 6) % 7;

export function level(count) {
  return count <= 0 ? 0 : count <= 2 ? 1 : count <= 4 ? 2 : count === 5 ? 3 : 4;
}

/** Anzahl Tage, die `/stats/completions` laden muss, damit alle 13 Spalten voll sind. */
export function daysNeeded(todayYmd) {
  const today = parse(todayYmd);
  const start = today - mondayIndex(today) * DAY_MS - (WEEKS - 1) * 7 * DAY_MS;
  return Math.round((today - start) / DAY_MS) + 1;
}

function el(tag, cls, text) {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text != null) e.textContent = text;
  return e;
}

export function renderHeatmap(todayYmd, completions) {
  const today = parse(todayYmd);
  const start = today - mondayIndex(today) * DAY_MS - (WEEKS - 1) * 7 * DAY_MS;
  const counts = new Map(completions.map((c) => [c.day, c.count]));

  const grid = el("div", "heatmap-grid");
  grid.setAttribute("role", "img");
  let total = 0;

  // Kopfzeile: Monatskürzel über der Spalte, in der ein Monat beginnt.
  grid.append(el("span"));
  for (let w = 0; w < WEEKS; w++) {
    const cell = el("span", "heat-month");
    for (let d = 0; d < 7; d++) {
      const day = new Date(start + (w * 7 + d) * DAY_MS);
      if (day.getUTCDate() === 1 && start + (w * 7 + d) * DAY_MS <= today) {
        cell.textContent = MONTHS[day.getUTCMonth()];
      }
    }
    grid.append(cell);
  }

  for (let row = 0; row < 7; row++) {
    grid.append(el("span", "heat-weekday", WEEKDAY_LABELS[row] ?? ""));
    for (let w = 0; w < WEEKS; w++) {
      const ms = start + (w * 7 + row) * DAY_MS;
      const cell = el("span", "heat-cell");
      if (ms > today) {
        cell.classList.add("future");
      } else {
        const ymd = format(ms);
        const count = counts.get(ymd) ?? 0;
        total += count;
        cell.dataset.level = level(count);
        const [y, m, d] = ymd.split("-");
        cell.title = `${count} erledigt am ${d}.${m}.${y}`;
      }
      grid.append(cell);
    }
  }

  const legend = el("div", "heat-legend");
  legend.append(el("span", null, "Weniger"));
  for (let i = 0; i <= 4; i++) {
    const swatch = el("span", "heat-cell");
    swatch.dataset.level = i;
    legend.append(swatch);
  }
  legend.append(el("span", null, "Mehr"));

  grid.setAttribute("aria-label", `${total} erledigt in 3 Monaten`);
  const wrap = el("div", "heatmap");
  wrap.append(grid, legend, el("p", "heat-total", `${total} erledigt in 3 Monaten`));
  return wrap;
}
