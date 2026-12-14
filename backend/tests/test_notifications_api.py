from datetime import date, datetime, timedelta
from zoneinfo import ZoneInfo

import pytest

from conftest import make_folder

BERLIN = ZoneInfo("Europe/Berlin")
RESET_HOUR = 4


# ---------- Helfer ----------

def heute() -> date:
    """Heutiger *logischer* Tag: vor 04:00 Ortszeit zählt noch der Vortag."""
    return (datetime.now(BERLIN) - timedelta(hours=RESET_HOUR)).date()


def make_todo(client, text="Test", **fields):
    return client.post("/todos", json={"text": text, **fields})


def ids(response) -> list[int]:
    return [t["id"] for t in response.json()]


def urgent_todo(client, days, text="Dringend", **fields):
    payload = {
        "important": True,
        "due_type": "deadline",
        "due_date": (heute() + timedelta(days=days)).isoformat(),
        **fields,
    }
    return make_todo(client, text, **payload)


def urgent(client, within_days=None, **params):
    if within_days is not None:
        params["within_days"] = within_days
    return client.get("/todos/urgent", params=params)


def set_urgent_days(client, n):
    r = client.patch("/settings", json={"urgent_days": n})
    assert r.status_code == 200


# ---------- 1-3: Fenster within_days ----------

def test_within_14_includes_day_14_not_day_15(client):
    in14 = urgent_todo(client, 14).json()
    in15 = urgent_todo(client, 15).json()
    result = ids(urgent(client, 14))
    assert in14["id"] in result
    assert in15["id"] not in result


def test_within_0_only_today_and_overdue(client):
    overdue = urgent_todo(client, -1).json()
    today = urgent_todo(client, 0).json()
    tomorrow = urgent_todo(client, 1).json()
    result = ids(urgent(client, 0))
    assert overdue["id"] in result
    assert today["id"] in result
    assert tomorrow["id"] not in result


def test_within_1_morgen_steht_an(client):
    overdue = urgent_todo(client, -3).json()
    today = urgent_todo(client, 0).json()
    tomorrow = urgent_todo(client, 1).json()
    day_after = urgent_todo(client, 2).json()
    result = ids(urgent(client, 1))
    assert {overdue["id"], today["id"], tomorrow["id"]} <= set(result)
    assert day_after["id"] not in result


# ---------- 4-5: Zusammenspiel mit urgent_days ----------

def test_within_days_overrides_smaller_urgent_days(client):
    set_urgent_days(client, 2)
    todo = urgent_todo(client, 5).json()
    assert todo["id"] not in ids(urgent(client))
    assert todo["id"] in ids(urgent(client, 5))


def test_within_days_overrides_larger_urgent_days(client):
    set_urgent_days(client, 14)
    todo = urgent_todo(client, 3).json()
    assert todo["id"] in ids(urgent(client))
    assert todo["id"] not in ids(urgent(client, 0))


def test_within_days_does_not_change_settings(client):
    set_urgent_days(client, 2)
    before = client.get("/settings").json()
    urgent(client, 9)
    assert client.get("/settings").json() == before
    assert before["urgent_days"] == 2


def test_without_within_days_urgent_days_applies(client):
    set_urgent_days(client, 4)
    inside = urgent_todo(client, 4).json()
    outside = urgent_todo(client, 5).json()
    result = ids(urgent(client))
    assert inside["id"] in result
    assert outside["id"] not in result


# ---------- 6: Validierung ----------

@pytest.mark.parametrize("value", ["-1", "15", "abc"])
def test_within_days_invalid_returns_422(client, value):
    assert client.get("/todos/urgent", params={"within_days": value}).status_code == 422


@pytest.mark.parametrize("value", [0, 14])
def test_within_days_bounds_are_valid(client, value):
    assert urgent(client, value).status_code == 200


# ---------- 7: Ordnerfilter ----------

def test_within_days_with_folder_id_only_that_folder(client):
    folder = make_folder(client).json()
    a = urgent_todo(client, 5).json()
    b = urgent_todo(client, 5, folder_id=folder["id"]).json()
    result = ids(urgent(client, 14, folder_id=folder["id"]))
    assert result == [b["id"]]
    assert a["id"] not in result


# ---------- 8: Reihenfolge ----------

def test_order_most_overdue_first(client):
    soon = urgent_todo(client, 3, text="bald").json()
    overdue = urgent_todo(client, -4, text="überfällig").json()
    today = urgent_todo(client, 0, text="heute").json()
    assert ids(urgent(client, 14)) == [overdue["id"], today["id"], soon["id"]]


def test_order_same_due_date_important_before_not_important(client):
    plain = urgent_todo(client, 2, text="nicht wichtig", important=False).json()
    important = urgent_todo(client, 2, text="wichtig", important=True).json()
    assert ids(urgent(client, 14)) == [important["id"], plain["id"]]


def test_not_important_todo_still_counts(client):
    todo = urgent_todo(client, 1, important=False).json()
    assert todo["id"] in ids(urgent(client, 14))


# ---------- 9: Ausschlüsse ----------

def test_excludes_done_recurring_and_without_deadline(client):
    done = urgent_todo(client, 1, text="erledigt").json()
    assert client.post(f"/todos/{done['id']}/complete").status_code == 200
    recurring = make_todo(client, "täglich", recurrence="daily").json()
    no_deadline = make_todo(client, "ohne Datum", important=True).json()
    keep = urgent_todo(client, 1, text="bleibt").json()
    result = ids(urgent(client, 14))
    assert result == [keep["id"]]
    for excluded in (done, recurring, no_deadline):
        assert excluded["id"] not in result


# ---------- 10: Felder + Anzahl ----------

def test_days_until_due_and_not_done(client):
    a = urgent_todo(client, -2).json()
    b = urgent_todo(client, 0).json()
    c = urgent_todo(client, 3).json()
    body = {t["id"]: t for t in urgent(client, 14).json()}
    assert body[a["id"]]["days_until_due"] == -2
    assert body[b["id"]]["days_until_due"] == 0
    assert body[c["id"]]["days_until_due"] == 3
    assert all(t["is_done"] is False for t in body.values())


def test_count_for_plus_n_weitere(client):
    for d in (-1, 0, 5):
        urgent_todo(client, d)
    todos = urgent(client, 14).json()
    assert len(todos) - 1 == 2


# ---------- 11: leer ----------

def test_nothing_urgent_returns_empty_list(client):
    r = urgent(client, 14)
    assert r.status_code == 200
    assert r.json() == []


# ---------- 12: Auth ----------

def test_urgent_within_days_requires_token(client):
    r = client.get("/todos/urgent", params={"within_days": 14}, headers={"Authorization": ""})
    assert r.status_code == 401


def test_urgent_within_days_rejects_wrong_token(client):
    r = client.get(
        "/todos/urgent", params={"within_days": 14}, headers={"Authorization": "Bearer falsch"}
    )
    assert r.status_code == 401


# ---------- 13: Aktion „Erledigt“ ----------

def test_complete_most_urgent_promotes_next(client):
    first = urgent_todo(client, -3, text="erstes").json()
    second = urgent_todo(client, 1, text="zweites").json()
    third = urgent_todo(client, 6, text="drittes").json()
    assert ids(urgent(client, 14)) == [first["id"], second["id"], third["id"]]

    assert client.post(f"/todos/{first['id']}/complete").status_code == 200

    after = ids(urgent(client, 14))
    assert first["id"] not in after
    assert after[0] == second["id"]
