// Koe Web-Ansicht: Anmeldung, Laden, Rendern. Nur Lesen und Abhaken (kein Anlegen/Bearbeiten/Löschen).
import * as api from "./api.js";
import { renderHeatmap, daysNeeded } from "./heatmap.js";
import {
  THEMES, THEME_KEY, MODE_KEY, applyTheme, currentThemeId, currentMode, folderColor,
  onSystemSchemeChange,
} from "./theme.js";

const REFRESH_MS = 60_000;
const MIN_GAP_MS = 5_000;
const VIEW_KEY = "koe.view"; // "today" | "tomorrow" | "routines" | "folder:<id>"

const $ = (id) => document.getElementById(id);
const RECURRENCE = { daily: "Täglich", weekly: "Wöchentlich", monthly: "Monatlich" };

// ---------- Zustand ----------

/** Alle Daten eines Ladevorgangs; wird nur ersetzt, wenn sich etwas geändert hat. */
let snap = null;
let snapKey = "";
let profile = null;
let view = localStorage.getItem(VIEW_KEY) || "today";
let pending = 0; // laufende Abhak-Anfragen
let mutationGen = 0; // zählt lokale Änderungen, damit ein älterer Ladevorgang sie nicht überschreibt
let lastLoad = 0;
let timer = null;
let toastTimer = null;
let envInfo = null;

// ---------- Kleine Helfer ----------

function h(tag, props = {}, ...kids) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props ?? {})) {
    if (v == null || v === false) continue;
    if (k === "class") el.className = v;
    else if (k === "style") el.setAttribute("style", v);
    else if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
    else el.setAttribute(k, v === true ? "" : v);
  }
  for (const kid of kids.flat()) {
    if (kid == null || kid === false) continue;
    el.append(kid.nodeType ? kid : document.createTextNode(kid));
  }
  return el;
}

function logicalToday(settings) {
  const shifted = new Date(Date.now() - settings.reset_hour * 3600_000);
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: settings.timezone, year: "numeric", month: "2-digit", day: "2-digit",
  }).format(shifted);
}

function deadlineText(days) {
  if (days < -1) return `seit ${-days} Tagen überfällig`;
  if (days === -1) return "seit 1 Tag überfällig";
  if (days === 0) return "heute fällig";
  if (days === 1) return "noch 1 Tag";
  return `noch ${days} Tage`;
}

const doneLast = (todos) => [...todos].sort((a, b) => a.is_done - b.is_done); // stabil

function allTodoLists() {
  return [snap.urgent, snap.routines, snap.today, snap.tomorrow, ...Object.values(snap.byFolder)];
}

function folderOf(todo) {
  return snap.folders.find((f) => f.id === todo.folder_id);
}

function color(folder) {
  return folder ? folderColor(currentThemeId(), folder.color_slot, folder.color_shade) : "var(--accent)";
}

// ---------- Anmeldung ----------

function showLogin(message) {
  stopRefresh();
  profile = null;
  snap = null;
  snapKey = "";
  $("app").hidden = true;
  $("login").hidden = false;
  const err = $("login-error");
  err.hidden = !message;
  err.textContent = message ?? "";
  $("login-token").focus();
}

$("login-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  const token = $("login-token").value.trim();
  if (!token) return;
  try {
    profile = await api.checkToken(token);
  } catch (err) {
    showLogin(err instanceof api.AuthError ? "Dieser Profil-Code ist nicht gültig." : "Backend nicht erreichbar.");
    return;
  }
  api.setToken(token);
  $("login-token").value = "";
  start();
});

$("logout").addEventListener("click", () => {
  api.clearToken();
  showLogin();
});

// ---------- Laden ----------

async function fetchSnapshot() {
  const folders = await api.get("/folders");
  const settings = await api.get("/settings");
  const today = logicalToday(settings);
  const [urgent, routines, todayList, tomorrow, completions, ...lists] = await Promise.all([
    api.get("/todos/urgent"),
    api.get("/todos?view=routine"),
    api.get("/todos/planned?day=today"),
    api.get("/todos/planned?day=tomorrow"),
    api.get(`/stats/completions?days=${daysNeeded(today)}`),
    ...folders.map((f) => api.get(`/todos?folder_id=${f.id}`)),
  ]);
  const byFolder = {};
  folders.forEach((f, i) => (byFolder[f.id] = lists[i] ?? []));
  return {
    folders, urgent: urgent ?? [], routines: routines ?? [], today: todayList ?? [], tomorrow: tomorrow ?? [],
    completions: completions ?? [], byFolder, day: today,
  };
}

async function load() {
  lastLoad = Date.now();
  const gen = mutationGen;
  try {
    const fresh = await fetchSnapshot();
    if (gen !== mutationGen || pending > 0) return; // lokale Änderung ist neuer
    setBanner(null);
    const key = JSON.stringify(fresh);
    if (key === snapKey) return; // nichts geändert: kein Neuzeichnen, kein Flackern
    snap = fresh;
    snapKey = key;
    render();
  } catch (err) {
    if (err instanceof api.AuthError) {
      api.clearToken();
      showLogin("Bitte erneut anmelden.");
    } else if (err instanceof api.NetworkError) {
      setBanner(snap ? "Backend nicht erreichbar – zeige den letzten Stand. Neuer Versuch in Kürze." : "Backend nicht erreichbar.");
    } else {
      setBanner("Daten konnten nicht geladen werden.");
    }
    if (!snap) $("main").replaceChildren(h("p", { class: "empty" }, "Noch keine Daten."));
  }
}

function setBanner(text) {
  const b = $("banner");
  b.hidden = !text;
  b.textContent = text ?? "";
}

function toast(text) {
  const t = $("toast");
  t.textContent = text;
  t.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (t.hidden = true), 4000);
}

function start() {
  $("login").hidden = true;
  $("app").hidden = false;
  $("profile-name").textContent = profile.name;
  $("main").replaceChildren(h("p", { class: "empty" }, "Lade …"));
  load();
  stopRefresh();
  timer = setInterval(load, REFRESH_MS);
}

function stopRefresh() {
  clearInterval(timer);
  timer = null;
}

function refreshIfStale() {
  if (api.getToken() && !$("app").hidden && Date.now() - lastLoad > MIN_GAP_MS) load();
}
document.addEventListener("visibilitychange", () => {
  if (document.visibilityState === "visible") refreshIfStale();
});
window.addEventListener("focus", refreshIfStale);

// ---------- Abhaken (optimistisch) ----------

function patchTodo(id, patch) {
  for (const list of allTodoLists()) for (const t of list) if (t.id === id) Object.assign(t, patch);
}

function findTodo(id) {
  for (const list of allTodoLists()) for (const t of list) if (t.id === id) return t;
  return null;
}

async function toggle(id, done) {
  const todo = findTodo(id);
  if (!todo) return;
  const before = { is_done: todo.is_done, completed_at: todo.completed_at, days_until_due: todo.days_until_due };
  mutationGen++;
  pending++;
  patchTodo(id, { is_done: done });
  snapKey = "";
  render();
  try {
    const fresh = await api.post(`/todos/${id}/${done ? "complete" : "uncomplete"}`);
    patchTodo(id, {
      is_done: fresh.is_done, completed_at: fresh.completed_at, days_until_due: fresh.days_until_due,
    });
  } catch (err) {
    if (err instanceof api.AuthError) {
      api.clearToken();
      showLogin("Bitte erneut anmelden.");
      return;
    }
    patchTodo(id, before);
    render();
    toast(err instanceof api.NetworkError ? "Backend nicht erreichbar – Änderung nicht gespeichert." : "Änderung konnte nicht gespeichert werden.");
  } finally {
    pending--;
    if (pending === 0 && api.getToken()) load();
  }
}

// ---------- Rendern ----------

/** Zeichnet neu und behält den Tastaturfokus (gleiche Checkbox bzw. gleicher Listeneintrag). */
function render() {
  if (!snap) return;
  const active = document.activeElement;
  let restore = null;
  if (active && active !== document.body) {
    const area = active.closest("#sidebar, #main, #side");
    if (area) {
      const sel = active.dataset.todo ? `[data-todo="${active.dataset.todo}"]` : active.dataset.nav ? `[data-nav="${active.dataset.nav}"]` : null;
      if (sel) restore = { area: area.id, sel };
    }
  }
  if (!validView()) view = "today";
  renderSidebar();
  renderMain();
  renderSide();
  if (restore) document.querySelector(`#${restore.area} ${restore.sel}`)?.focus({ preventScroll: true });
}

function validView() {
  if (view.startsWith("folder:")) return snap.folders.some((f) => `folder:${f.id}` === view);
  return ["today", "tomorrow", "routines"].includes(view);
}

const open = (todos) => todos.filter((t) => !t.is_done).length;

function folderOpenCount(folder) {
  const urgent = snap.urgent.filter((t) => t.folder_id === folder.id).length;
  return open(snap.byFolder[folder.id] ?? []) + urgent;
}

function navButton(key, label, count, dotColor) {
  return h(
    "button",
    {
      type: "button", class: "nav-item", "data-nav": key,
      "aria-current": view === key ? "page" : null,
      onclick: () => selectView(key),
    },
    dotColor ? h("span", { class: "dot", style: `background:${dotColor}` }) : null,
    h("span", { class: "nav-label" }, label),
    count > 0 ? h("span", { class: "count" }, String(count)) : null,
  );
}

function selectView(key) {
  view = key;
  localStorage.setItem(VIEW_KEY, key);
  render();
  $("main").scrollTop = 0;
}

function renderSidebar() {
  $("sidebar").replaceChildren(
    navButton("today", "Heute", open(snap.today)),
    navButton("tomorrow", "Morgen", snap.tomorrow.length),
    navButton("routines", "Routinen", open(snap.routines)),
    h("p", { class: "nav-heading" }, "Ordner"),
    ...snap.folders.map((f) => navButton(`folder:${f.id}`, f.name, folderOpenCount(f), color(f))),
  );
}

$("sidebar").addEventListener("keydown", (e) => {
  if (e.key !== "ArrowDown" && e.key !== "ArrowUp") return;
  const items = [...$("sidebar").querySelectorAll(".nav-item")];
  const i = items.indexOf(document.activeElement);
  if (i < 0) return;
  e.preventDefault();
  items[Math.min(items.length - 1, Math.max(0, i + (e.key === "ArrowDown" ? 1 : -1)))].focus();
});

function todoRow(todo, opts) {
  const showFolder = opts?.showFolder ?? false;
  const folder = folderOf(todo);
  const c = color(folder);
  const meta = [];
  if (showFolder && folder) {
    meta.push(h("span", { class: "meta-folder" }, h("span", { class: "dot", style: `background:${c}` }), folder.name));
  }
  if (!todo.is_done && todo.days_until_due != null) {
    meta.push(h("span", { class: todo.days_until_due < 0 ? "meta-due overdue" : "meta-due" }, deadlineText(todo.days_until_due)));
  }
  if (todo.recurrence !== "none") meta.push(h("span", { class: "meta-rec" }, RECURRENCE[todo.recurrence]));

  const input = h("input", { type: "checkbox", "data-todo": todo.id, onchange: (e) => toggle(todo.id, e.target.checked) });
  input.checked = todo.is_done;
  return h(
    "li",
    { class: `todo${todo.is_done ? " done" : ""}${todo.important ? " important" : ""}`, style: `--c:${c}` },
    h(
      "label",
      { class: "todo-label" },
      input,
      h("span", { class: "box", "aria-hidden": "true" }),
      h(
        "span",
        { class: "todo-body" },
        h("span", { class: "todo-text" }, todo.important ? h("span", { class: "sr-only" }, "Wichtig: ") : null, todo.text),
        meta.length ? h("span", { class: "todo-meta" }, meta) : null,
      ),
    ),
  );
}

function section(title, todos, opts = {}) {
  if (!todos?.length) return null;
  return h(
    "section",
    { class: "section" },
    h("h3", { class: "section-title" }, title, h("span", { class: "section-count" }, String(open(todos)))),
    h("ul", { class: "todos" }, doneLast(todos).map((t) => todoRow(t, opts))),
  );
}

function pageHeader(title, subtitle, tint) {
  return h(
    "header",
    { class: "page-head", style: tint ? `--c:${tint}` : null },
    h("h2", null, title),
    subtitle ? h("p", { class: "muted" }, subtitle) : null,
  );
}

function recurringSections(todos, opts) {
  return Object.entries(RECURRENCE).map(([key, label]) =>
    section(label, (todos ?? []).filter((t) => t.recurrence === key), opts));
}

function renderMain() {
  const main = $("main");
  let nodes;

  if (view === "today") {
    const routines = snap.routines;
    nodes = [
      pageHeader("Heute", "Für heute geplant"),
      routines.length
        ? h(
            "details",
            { class: "routines-fold" },
            h("summary", null, `Routinen (${open(routines)} offen)`),
            ...recurringSections(routines, { showFolder: true }),
          )
        : null,
      snap.today.length
        ? h("ul", { class: "todos" }, doneLast(snap.today).map((t) => todoRow(t, { showFolder: true })))
        : h("p", { class: "empty" }, "Noch nichts für heute geplant."),
    ];
  } else if (view === "tomorrow") {
    nodes = [
      pageHeader("Morgen", "Routinen laufen morgen automatisch weiter. Eingeplant wird in der App."),
      snap.tomorrow.length
        ? section("Für morgen geplant", snap.tomorrow, { showFolder: true })
        : h("p", { class: "empty" }, "Noch nichts für morgen geplant."),
    ];
  } else if (view === "routines") {
    nodes = [
      pageHeader("Routinen", `${open(snap.routines)} offen`),
      ...(snap.routines.length
        ? recurringSections(snap.routines, { showFolder: true })
        : [h("p", { class: "empty" }, "Keine Routinen.")]),
    ];
  } else {
    const folder = snap.folders.find((f) => `folder:${f.id}` === view);
    const todos = snap.byFolder[folder.id] ?? [];
    const urgent = snap.urgent.filter((t) => t.folder_id === folder.id);
    const once = todos.filter((t) => t.recurrence === "none");
    const recurring = todos.filter((t) => t.recurrence !== "none");
    const empty = !urgent.length && !todos.length;
    nodes = [
      pageHeader(folder.name, `${folderOpenCount(folder)} offen`, color(folder)),
      section("Dringend", urgent),
      ...recurringSections(recurring, {}),
      section("Einmalig", once),
      empty ? h("p", { class: "empty" }, "Dieser Ordner ist leer.") : null,
    ];
  }
  main.replaceChildren(...nodes.filter(Boolean));
}

function renderSide() {
  const urgent = snap.urgent;
  $("side").replaceChildren(
    h(
      "section",
      { class: "card" },
      h("h3", { class: "section-title" }, "Dringend", h("span", { class: "section-count" }, String(urgent.length))),
      urgent.length
        ? h("ul", { class: "todos compact" }, urgent.map((t) => todoRow(t, { showFolder: true })))
        : h("p", { class: "empty small" }, "Nichts Dringendes."),
    ),
    h("section", { class: "card" }, h("h3", { class: "section-title" }, "Erledigt"), renderHeatmap(snap.day, snap.completions)),
  );
}

// ---------- Theme-Auswahl ----------

function initThemeControls() {
  const themeSelect = $("theme-select");
  for (const [id, t] of Object.entries(THEMES)) themeSelect.append(h("option", { value: id }, t.name));
  themeSelect.value = currentThemeId();
  $("mode-select").value = currentMode();
  themeSelect.addEventListener("change", () => changeTheme(THEME_KEY, themeSelect.value));
  $("mode-select").addEventListener("change", (e) => changeTheme(MODE_KEY, e.target.value));
  onSystemSchemeChange(() => currentMode() === "system" && changeTheme());
}

function changeTheme(key, value) {
  if (key) localStorage.setItem(key, value);
  applyTheme();
  render();
}

// ---------- Start ----------

async function init() {
  applyTheme();
  initThemeControls();
  envInfo = await api.health();
  if (envInfo?.env === "dev") {
    $("env-badge").hidden = false;
    document.title = "Koe (dev)";
  }
  if (!api.getToken()) return showLogin();
  try {
    profile = await api.get("/profiles/me");
  } catch (err) {
    if (err instanceof api.AuthError) {
      api.clearToken();
      return showLogin("Bitte erneut anmelden.");
    }
    // Backend gerade nicht erreichbar: Name unbekannt, trotzdem Oberfläche zeigen und weiter versuchen.
    profile = { name: "" };
  }
  start();
}

init();
