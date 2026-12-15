"""Fokus-Ansicht (spec-v1.md §2 „Einplanen“, §3): /todos/{id}/plan, /todos/planned,
/todos/suggestions, /todos/open und das Feld `plan` bei /voice-todos."""
from datetime import date, datetime, timedelta
from zoneinfo import ZoneInfo

import pytest

from app import claude_client
from conftest import make_folder

BERLIN = ZoneInfo("Europe/Berlin")
RESET_HOUR = 4


def heute() -> date:
    return (datetime.now(BERLIN) - timedelta(hours=RESET_HOUR)).date()


def tage(n: int) -> str:
    return (heute() + timedelta(days=n)).isoformat()


def make_todo(client, text="Test", **fields):
    r = client.post("/todos", json={"text": text, **fields})
    assert r.status_code == 201, r.text
    return r.json()


def deadline(client, days, text="Frist", **fields):
    return make_todo(client, text, due_type="deadline", due_date=tage(days), **fields)


def plan(client, todo_id, day):
    return client.post(f"/todos/{todo_id}/plan", json={"day": day})


def ids(response) -> list[int]:
    assert response.status_code == 200, response.text
    return [t["id"] for t in response.json()]


# ---------- POST /todos/{id}/plan ----------

@pytest.mark.parametrize("day, expected", [("today", 0), ("tomorrow", 1)])
def test_plan_sets_logical_day(client, day, expected):
    todo = make_todo(client)
    r = plan(client, todo["id"], day)
    assert r.status_code == 200
    assert r.json()["planned_for"] == tage(expected)
    assert r.json()["planned_day"] == day


def test_plan_null_clears(client):
    todo = make_todo(client)
    plan(client, todo["id"], "today")
    r = plan(client, todo["id"], None)
    assert r.status_code == 200
    assert r.json()["planned_for"] is None
    assert r.json()["planned_day"] is None


def test_plan_overwrites_previous_day(client):
    todo = make_todo(client)
    plan(client, todo["id"], "today")
    r = plan(client, todo["id"], "tomorrow")
    assert r.json()["planned_day"] == "tomorrow"
    assert ids(client.get("/todos/planned", params={"day": "today"})) == []
    assert ids(client.get("/todos/planned", params={"day": "tomorrow"})) == [todo["id"]]


@pytest.mark.parametrize("recurrence", ["daily", "weekly", "monthly"])
def test_plan_recurring_returns_422(client, recurrence):
    todo = make_todo(client, recurrence=recurrence)
    assert plan(client, todo["id"], "today").status_code == 422


def test_plan_unknown_todo_returns_404(client):
    assert plan(client, 9999, "today").status_code == 404


def test_plan_invalid_day_returns_422(client):
    todo = make_todo(client)
    assert plan(client, todo["id"], "yesterday").status_code == 422


def test_plan_requires_day_field(client):
    todo = make_todo(client)
    assert client.post(f"/todos/{todo['id']}/plan", json={}).status_code == 422


def test_plan_requires_token(client):
    todo = make_todo(client)
    r = client.post(f"/todos/{todo['id']}/plan", json={"day": "today"}, headers={"Authorization": "Bearer falsch"})
    assert r.status_code == 401


def test_new_todo_is_not_planned(client):
    todo = make_todo(client)
    assert todo["planned_for"] is None
    assert todo["planned_day"] is None


def test_making_todo_recurring_drops_plan(client):
    todo = make_todo(client)
    plan(client, todo["id"], "today")
    r = client.patch(f"/todos/{todo['id']}", json={"recurrence": "daily"})
    assert r.status_code == 200
    assert r.json()["planned_day"] is None


# ---------- Vergangene Pläne ----------

def test_past_plan_counts_as_not_planned(client, db):
    from app import models

    todo = make_todo(client)
    row = db.get(models.Todo, todo["id"])
    row.planned_for = heute() - timedelta(days=1)
    db.commit()

    for day in ("today", "tomorrow"):
        assert ids(client.get("/todos/planned", params={"day": day})) == []
    folder_list = client.get("/todos", params={"folder_id": todo["folder_id"]}).json()
    assert folder_list[0]["planned_for"] is None
    assert folder_list[0]["planned_day"] is None


# ---------- GET /todos/planned ----------

def test_planned_requires_valid_day(client):
    assert client.get("/todos/planned").status_code == 422
    assert client.get("/todos/planned", params={"day": "morgen"}).status_code == 422


def test_planned_today_open_before_done(client):
    erledigt = make_todo(client, "Erledigt")
    offen = make_todo(client, "Offen")
    for t in (erledigt, offen):
        plan(client, t["id"], "today")
    client.post(f"/todos/{erledigt['id']}/complete")

    r = client.get("/todos/planned", params={"day": "today"})
    assert ids(r) == [offen["id"], erledigt["id"]]
    assert [t["is_done"] for t in r.json()] == [False, True]


def test_planned_tomorrow_shows_only_open(client):
    offen = make_todo(client, "Offen")
    erledigt = make_todo(client, "Erledigt")
    for t in (offen, erledigt):
        plan(client, t["id"], "tomorrow")
    client.post(f"/todos/{erledigt['id']}/complete")
    assert ids(client.get("/todos/planned", params={"day": "tomorrow"})) == [offen["id"]]


def test_planned_sorted_important_then_deadline_then_age(client):
    normal = make_todo(client, "Normal")
    frist = deadline(client, 5, "Frist")
    wichtig = make_todo(client, "Wichtig", important=True)
    for t in (normal, frist, wichtig):
        plan(client, t["id"], "today")
    assert ids(client.get("/todos/planned", params={"day": "today"})) == [wichtig["id"], frist["id"], normal["id"]]


def test_planned_spans_all_folders(client):
    other = make_folder(client).json()["id"]
    a = make_todo(client, "A")
    b = make_todo(client, "B", folder_id=other)
    for t in (a, b):
        plan(client, t["id"], "today")
    assert set(ids(client.get("/todos/planned", params={"day": "today"}))) == {a["id"], b["id"]}


def test_planned_does_not_mix_days(client):
    a = make_todo(client, "A")
    b = make_todo(client, "B")
    plan(client, a["id"], "today")
    plan(client, b["id"], "tomorrow")
    assert ids(client.get("/todos/planned", params={"day": "today"})) == [a["id"]]
    assert ids(client.get("/todos/planned", params={"day": "tomorrow"})) == [b["id"]]


def test_planned_excludes_recurring(client):
    routine = make_todo(client, "Routine", recurrence="daily")
    assert ids(client.get("/todos/planned", params={"day": "today"})) == []
    assert routine["planned_day"] is None


# ---------- GET /todos/suggestions ----------

def test_suggestions_only_open_one_time_with_deadline_within_7_days(client):
    ok = deadline(client, 7, "ok")
    deadline(client, 8, "zu spaet")
    make_todo(client, "ohne Frist")
    erledigt = deadline(client, 1, "erledigt")
    client.post(f"/todos/{erledigt['id']}/complete")
    assert ids(client.get("/todos/suggestions")) == [ok["id"]]


def test_suggestions_include_overdue(client):
    ueberfaellig = deadline(client, -3)
    assert ids(client.get("/todos/suggestions")) == [ueberfaellig["id"]]


def test_suggestions_order_urgent_important_first(client):
    # urgent_days = 2 (Standard)
    normal = deadline(client, 6, "normal")
    wichtig = deadline(client, 5, "wichtig", important=True)
    dringend = deadline(client, 2, "dringend")
    dringend_wichtig = deadline(client, 2, "dringend+wichtig", important=True)
    assert ids(client.get("/todos/suggestions")) == [
        dringend_wichtig["id"], dringend["id"], wichtig["id"], normal["id"],
    ]


def test_suggestions_within_group_sorted_by_due_date(client):
    spaeter = deadline(client, 5, "spaeter")
    frueher = deadline(client, 4, "frueher")
    assert ids(client.get("/todos/suggestions")) == [frueher["id"], spaeter["id"]]


def test_suggestions_limited_to_10(client):
    for i in range(12):
        deadline(client, 3, f"T{i}")
    assert len(client.get("/todos/suggestions").json()) == 10


def test_suggestions_include_already_planned_tomorrow(client):
    todo = deadline(client, 2)
    plan(client, todo["id"], "tomorrow")
    r = client.get("/todos/suggestions")
    assert ids(r) == [todo["id"]]
    assert r.json()[0]["planned_day"] == "tomorrow"


def test_suggestions_span_all_folders(client):
    other = make_folder(client).json()["id"]
    a = deadline(client, 1, "A")
    b = deadline(client, 2, "B", folder_id=other)
    assert set(ids(client.get("/todos/suggestions"))) == {a["id"], b["id"]}


# ---------- GET /todos/open ----------

def test_open_lists_only_open_one_time_todos(client):
    offen = make_todo(client, "offen")
    erledigt = make_todo(client, "erledigt")
    client.post(f"/todos/{erledigt['id']}/complete")
    make_todo(client, "Routine", recurrence="daily")
    assert ids(client.get("/todos/open")) == [offen["id"]]


def test_open_contains_folder_id_and_plan(client):
    other = make_folder(client).json()["id"]
    todo = make_todo(client, "X", folder_id=other)
    plan(client, todo["id"], "today")
    item = client.get("/todos/open").json()[0]
    assert item["folder_id"] == other
    assert item["planned_day"] == "today"


def test_open_ordered_by_folder_position_then_default_sort(client):
    erster = make_folder(client, "Erster").json()["id"]
    zweiter = make_folder(client, "Zweiter").json()["id"]
    client.patch(f"/folders/{zweiter}", json={"position": 1})
    client.patch(f"/folders/{erster}", json={"position": 2})
    a = make_todo(client, "a", folder_id=erster)
    b_normal = make_todo(client, "b normal", folder_id=zweiter)
    b_wichtig = make_todo(client, "b wichtig", folder_id=zweiter, important=True)
    # Allgemein (position 0) ist leer; Zweiter (1) vor Erster (2), darin wichtig zuerst
    assert ids(client.get("/todos/open")) == [b_wichtig["id"], b_normal["id"], a["id"]]


def test_open_includes_urgent_todos(client):
    todo = deadline(client, 0)
    assert todo["id"] in ids(client.get("/todos/open"))


# ---------- POST /voice-todos mit plan ----------

@pytest.fixture
def haiku(monkeypatch):
    state = {"items": []}

    def fake(text, today_iso, weekday, folder_names, current_folder):
        return state["items"]

    monkeypatch.setattr(claude_client, "parse_transcript", fake)
    return state


def item(text, **fields):
    return {"text": text, "folder": "", "important": False, "recurrence": "none",
            "due_type": None, "due_date": None, **fields}


@pytest.mark.parametrize("day, expected", [("today", 0), ("tomorrow", 1)])
def test_voice_plan_plans_created_todos(client, haiku, day, expected):
    haiku["items"] = [item("Eins"), item("Zwei")]
    r = client.post("/voice-todos", json={"text": "x", "plan": day})
    assert r.status_code == 200
    assert [t["planned_for"] for t in r.json()["created"]] == [tage(expected)] * 2


def test_voice_without_plan_does_not_plan(client, haiku):
    haiku["items"] = [item("Eins")]
    created = client.post("/voice-todos", json={"text": "x"}).json()["created"]
    assert created[0]["planned_for"] is None


def test_voice_plan_skips_recurring(client, haiku):
    haiku["items"] = [item("Einmal"), item("Routine", recurrence="daily")]
    created = client.post("/voice-todos", json={"text": "x", "plan": "tomorrow"}).json()["created"]
    by_text = {t["text"]: t for t in created}
    assert by_text["Einmal"]["planned_day"] == "tomorrow"
    assert by_text["Routine"]["planned_day"] is None


def test_voice_invalid_plan_returns_422(client, haiku):
    assert client.post("/voice-todos", json={"text": "x", "plan": "gestern"}).status_code == 422
