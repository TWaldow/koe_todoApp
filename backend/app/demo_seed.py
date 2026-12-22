"""Demo-Daten für Screenshots (Admin-Befehl `seed-demo`, siehe admin.py).

Füllt EIN Profil mit Ordnern, Todos und einer Erledigt-Historie. Alle Datumswerte hängen am
heutigen logischen Tag (Zeitzone und reset_hour aus `settings`), das Ergebnis sieht also an jedem
Tag gleich gut aus. Ändert nur das übergebene Profil; die Transaktion bestimmt der Aufrufer.
"""

import random
from datetime import date, datetime, time, timedelta
from zoneinfo import ZoneInfo

from sqlalchemy import delete, func, select
from sqlalchemy.orm import Session

from app.enums import DueType, Recurrence
from app.models import Completion, Folder, ServerSettings, Todo
from app.recurrence import period_start

WEEKS = 13
SEED = 7

# Ordner: Schlüssel -> (Name, Farb-Platz, Stufe, System)
FOLDERS = {
    "allgemein": ("Allgemein", 3, 1, True),
    "arbeit": ("Arbeit", 2, 1, False),
    "einkaufen": ("Einkaufen", 4, 2, False),
    "haushalt": ("Haushalt", 1, 2, False),
    "uni": ("Uni", 5, 3, False),
    "gesundheit": ("Gesundheit & Sport", 6, 1, False),
}

# Tägliche Routinen (Ordner, Text); die ersten drei sind heute schon erledigt.
DAILY = [
    ("gesundheit", "Wasser trinken"),
    ("gesundheit", "Vitamine nehmen"),
    ("allgemein", "10 Min. lesen"),
    ("haushalt", "Wohnung kurz aufräumen"),
    ("gesundheit", "Dehnen"),
    ("allgemein", "Tag planen"),
]
DAILY_DONE_TODAY = 3

# Einmalige, früher erledigte Todos: füllen Tage, an denen die Routinen allein nicht reichen.
HISTORY = [
    ("arbeit", "Protokoll vom Montag verschicken"), ("arbeit", "Rechnung an Kunden schreiben"),
    ("arbeit", "Urlaubsantrag einreichen"), ("arbeit", "Folien für das Meeting prüfen"),
    ("arbeit", "Reisekosten abrechnen"), ("arbeit", "Mails vom Vormonat aufräumen"),
    ("arbeit", "Angebot Nr. 2 nachfassen"), ("arbeit", "Drucker-Toner bestellen"),
    ("einkaufen", "Brot und Butter kaufen"), ("einkaufen", "Waschmittel besorgen"),
    ("einkaufen", "Obst für die Woche kaufen"), ("einkaufen", "Batterien kaufen"),
    ("einkaufen", "Geschenkpapier besorgen"), ("einkaufen", "Spülmittel nachkaufen"),
    ("einkaufen", "Tomaten und Nudeln einkaufen"), ("einkaufen", "Blumen für Oma kaufen"),
    ("haushalt", "Kühlschrank abtauen"), ("haushalt", "Fenster putzen"),
    ("haushalt", "Staubsaugerbeutel wechseln"), ("haushalt", "Altglas wegbringen"),
    ("haushalt", "Balkon aufräumen"), ("haushalt", "Schrank ausmisten"),
    ("haushalt", "Pfandflaschen zurückbringen"), ("haushalt", "Vorhänge waschen"),
    ("uni", "Skript Kapitel 3 lesen"), ("uni", "Hausaufgabe Statistik abgeben"),
    ("uni", "Bibliothek-Buch zurückgeben"), ("uni", "Lerngruppe organisieren"),
    ("uni", "Folien zur Vorlesung nacharbeiten"), ("uni", "Klausuranmeldung prüfen"),
    ("uni", "Zusammenfassung schreiben"), ("uni", "Sprechstunde vereinbaren"),
    ("gesundheit", "Termin beim Hausarzt ausmachen"), ("gesundheit", "30 Min. Joggen"),
    ("gesundheit", "Yoga-Kurs buchen"), ("gesundheit", "Sonnencreme kaufen"),
    ("gesundheit", "Trinkflasche spülen"), ("gesundheit", "Schwimmbad-Karte aufladen"),
    ("allgemein", "Geburtstagsgruß an Tom schicken"), ("allgemein", "Fotos sichern"),
    ("allgemein", "Passwörter aktualisieren"), ("allgemein", "Zugtickets buchen"),
    ("allgemein", "Handyvertrag prüfen"), ("allgemein", "Brief zur Post bringen"),
]


def _month_back(day: date, anchor_day: int) -> date:
    year, month = (day.year, day.month - 1) if day.month > 1 else (day.year - 1, 12)
    last = (date(year + (month == 12), month % 12 + 1, 1) - timedelta(days=1)).day
    return date(year, month, min(anchor_day, last))


class _Builder:
    def __init__(self, db: Session, profile_id: int):
        self.db = db
        self.profile_id = profile_id
        settings = db.get(ServerSettings, 1)
        self.tz = ZoneInfo(settings.timezone)
        self.reset_hour = settings.reset_hour
        self.now = datetime.now(self.tz)
        self.today = (self.now - timedelta(hours=self.reset_hour)).date()
        self.day_start = datetime.combine(self.today, time(self.reset_hour), tzinfo=self.tz)
        self.rng = random.Random(SEED)
        self.folders: dict[str, Folder] = {}
        self.todos: list[Todo] = []
        self.completions: list[tuple[Todo, datetime, date]] = []

    # --- Zeitpunkte -------------------------------------------------------------------------

    def at(self, day: date) -> datetime:
        """Zufälliger Zeitpunkt innerhalb des logischen Tages [day]; heute zwischen Tagesbeginn und jetzt."""
        if day >= self.today:
            return self.day_start + (self.now - self.day_start) * self.rng.uniform(0.3, 0.8)
        hour = self.rng.randint(max(self.reset_hour + 3, 7), 22)
        return datetime.combine(day, time(hour, self.rng.randint(0, 59)), tzinfo=self.tz)

    def created(self, days_ago: int) -> datetime:
        return self.at(self.today - timedelta(days=days_ago))

    # --- Bausteine ----------------------------------------------------------------------------

    def folder(self, key: str, position: int) -> None:
        name, slot, shade, system = FOLDERS[key]
        self.folders[key] = Folder(
            profile_id=self.profile_id, name=name, color_slot=slot, color_shade=shade,
            is_system=system, position=position,
        )
        self.db.add(self.folders[key])

    def todo(self, folder: str, text: str, **fields) -> Todo:
        created_at = fields.pop("created_at", None) or self.created(self.rng.randint(1, 6))
        todo = Todo(profile_id=self.profile_id, text=text, folder=self.folders[folder], created_at=created_at, **fields)
        self.todos.append(todo)
        self.db.add(todo)
        return todo

    def complete(self, todo: Todo, day: date) -> None:
        when = self.at(day)
        self.completions.append((todo, when, day))
        if todo.completed_at is None or when > todo.completed_at:
            todo.completed_at = when

    def routine(self, folder: str, text: str, recurrence: Recurrence, anchor: date) -> Todo:
        return self.todo(folder, text, recurrence=recurrence, recurrence_anchor=anchor, created_at=self.created(100))

    def once(self, folder: str, text: str, due_in: int | None = None, fixed: bool = False,
             important: bool = False, plan: int | None = None, done_today: bool = False) -> Todo:
        fields: dict = {"important": important}
        if due_in is not None:
            fields["due_type"] = DueType.FIXED if fixed else DueType.DEADLINE
            fields["due_date"] = self.today + timedelta(days=due_in)
        if plan is not None:
            fields["planned_for"] = self.today + timedelta(days=plan)
        todo = self.todo(folder, text, **fields)
        if done_today:
            self.complete(todo, self.today)
        return todo

    # --- Inhalt -------------------------------------------------------------------------------

    def build(self) -> None:
        for position, key in enumerate(FOLDERS):
            self.folder(key, position)
        window_start = self.today - timedelta(days=self.today.weekday() + 7 * (WEEKS - 1))

        routines = [self.routine(f, t, Recurrence.DAILY, self.today - timedelta(days=100)) for f, t in DAILY]
        weekly = self._weekly(window_start)
        monthly = self._monthly(window_start)
        fixed_per_day: dict[date, int] = {}
        for _, _, day in self.completions:
            fixed_per_day[day] = fixed_per_day.get(day, 0) + 1

        self._open_todos()
        self._history(routines, window_start, fixed_per_day)
        # Heute: die ersten Routinen sind schon erledigt (dazu die zwei geplanten Todos oben).
        for todo in routines[:DAILY_DONE_TODAY]:
            self.complete(todo, self.today)

    def _weekly(self, window_start: date) -> list[Todo]:
        out = []
        saturday = self.today - timedelta(days=(self.today.weekday() - 5) % 7)
        wash = self.routine("haushalt", "Wäsche waschen", Recurrence.WEEKLY, saturday)
        out.append(wash)
        for k in range(WEEKS + 1):
            day = saturday - timedelta(days=7 * k) + timedelta(days=1)
            if window_start <= day <= self.today:
                self.complete(wash, day)
        trash_anchor = self.today - timedelta(days=2)
        trash = self.routine("haushalt", "Müll rausbringen", Recurrence.WEEKLY, trash_anchor)
        out.append(trash)
        for k in range(1, WEEKS + 1):  # aktuelle Periode bleibt offen
            day = trash_anchor - timedelta(days=7 * k)
            if day >= window_start:
                self.complete(trash, day)
        return out

    def _monthly(self, window_start: date) -> list[Todo]:
        out = []
        for text, folder, anchor_day, open_now in [
            ("Miete prüfen", "allgemein", 1, False),
            ("Rechnungen ablegen", "arbeit", 20, True),
        ]:
            anchor = self.today.replace(day=1) - timedelta(days=95)
            anchor = anchor.replace(day=anchor_day)
            todo = self.routine(folder, text, Recurrence.MONTHLY, anchor)
            out.append(todo)
            start = period_start(Recurrence.MONTHLY, anchor, self.today)
            for k in range(0, 5):
                day = start + timedelta(days=1)
                if k > 0 or not open_now:
                    if window_start <= day <= self.today:
                        self.complete(todo, day)
                start = _month_back(start, anchor_day)
        return out

    def _open_todos(self) -> None:
        o = self.once
        # Überfällig, Dringend-Bereich (heute/morgen), später.
        o("arbeit", "Angebot an Kunden schicken", due_in=-2, important=True)
        o("einkaufen", "Milch und Haferdrink kaufen", due_in=0, plan=0)
        o("uni", "Mathe-Übungsblatt 5 abgeben", due_in=1, important=True)
        o("arbeit", "Präsentation vorbereiten", due_in=1, important=True, plan=1)
        o("haushalt", "Paket zur Post bringen", due_in=2)
        o("uni", "Literatur für das Referat bestellen", due_in=3)
        o("arbeit", "Zeiterfassung abgeben", due_in=4)
        o("gesundheit", "Zahnarzttermin", due_in=5, fixed=True)
        o("einkaufen", "Geburtstagsgeschenk für Lena besorgen", due_in=6, important=True)
        o("uni", "Gliederung der Seminararbeit schreiben", due_in=7, important=True, plan=0)
        o("haushalt", "Steuerunterlagen sortieren", due_in=10)
        # Ohne Frist.
        o("allgemein", "Geburtstagskarte schreiben")
        o("gesundheit", "Laufschuhe bestellen", plan=1)
        o("einkaufen", "Kaffeebohnen nachkaufen", plan=1)
        o("arbeit", "Agenda für das Team-Meeting schreiben", plan=0)
        o("haushalt", "Bettwäsche wechseln", plan=-1)  # gestern geplant, nicht geschafft
        o("allgemein", "Urlaub im Sommer recherchieren")
        o("haushalt", "Regal im Flur aufbauen")
        # Heute geplant und schon erledigt.
        o("haushalt", "Glühbirne im Flur wechseln", plan=0, done_today=True)
        o("gesundheit", "Rezept in der Apotheke abholen", plan=0, done_today=True)

    def _history(self, routines: list[Todo], window_start: date, fixed_per_day: dict[date, int]) -> None:
        rng = self.rng
        days = [window_start + timedelta(days=i) for i in range((self.today - window_start).days)]
        n = len(days)
        target: dict[date, int] = {}
        for i, day in enumerate(days):
            weekend = day.weekday() >= 5
            trend = 1 + 0.35 * min(1.0, max(0.0, (i - (n - 28)) / 28))
            target[day] = max(0, round((1.6 if weekend else 3.6) * trend + rng.gauss(0, 1.1)))
        weekdays = [d for d in days[n // 3:] if d.weekday() < 5]
        for day in rng.sample(weekdays, 5):
            target[day] = rng.choice([6, 7, 8])
        quiet = rng.sample([d for d in days if d.weekday() >= 5], 2) + rng.sample([d for d in days[:n // 2] if d.weekday() < 5], 2)
        for day in quiet:
            target[day] = 0
        history = list(HISTORY)
        rng.shuffle(history)
        for day in days:
            fixed = fixed_per_day.get(day, 0)
            want = target[day] if target[day] == 0 else max(target[day], fixed)
            if want == 0:
                self._drop_fixed(day)
                continue
            rest = want - fixed
            daily = min(len(routines), rest)
            for todo in rng.sample(routines, daily):
                self.complete(todo, day)
            for _ in range(rest - daily):
                if not history:
                    break
                folder, text = history.pop()
                todo = self.once(folder, text)
                todo.created_at = self.at(day - timedelta(days=rng.randint(1, 5)))
                self.complete(todo, day)

    def _drop_fixed(self, day: date) -> None:
        """Ein leerer Tag bekommt keine Wochen-/Monats-Erledigung: Zeilen entfernen, Todo-Stand neu setzen."""
        keep = [c for c in self.completions if c[2] != day]
        self.completions = keep
        latest: dict[int, datetime] = {}
        for todo, when, _ in keep:
            if id(todo) not in latest or when > latest[id(todo)]:
                latest[id(todo)] = when
        for todo in self.todos:
            if todo.recurrence != Recurrence.NONE:
                todo.completed_at = latest.get(id(todo))


def _clear(db: Session, profile_id: int) -> None:
    db.execute(delete(Completion).where(Completion.profile_id == profile_id))
    db.execute(delete(Todo).where(Todo.profile_id == profile_id))
    db.execute(delete(Folder).where(Folder.profile_id == profile_id))


def has_data(db: Session, profile_id: int) -> bool:
    for model in (Folder, Todo, Completion):
        count = db.scalar(select(func.count()).select_from(model).where(model.profile_id == profile_id))
        if model is Folder:
            if count > 1:
                return True
        elif count:
            return True
    return False


def seed(db: Session, profile_id: int) -> dict[str, int]:
    """Leert dieses Profil (Ordner, Todos, Erledigungen; nur dieses) und befüllt es neu; ohne Commit."""
    # Das frische Profil hat nur "Allgemein" (das der Seed ersetzt); mit [reset] geht auch Altes weg.
    _clear(db, profile_id)
    builder = _Builder(db, profile_id)
    builder.build()
    db.flush()
    for todo, when, day in builder.completions:
        db.add(Completion(profile_id=profile_id, todo_id=todo.id, completed_at=when, day=day))
    db.flush()
    return {
        "folders": len(builder.folders),
        "todos": len(builder.todos),
        "completions": len(builder.completions),
    }
