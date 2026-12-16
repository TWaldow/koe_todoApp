import json

from anthropic import Anthropic

from app.config import env

_client: Anthropic | None = None

# Obergrenzen je Haiku-Aufruf (Sekunden). Timeout -> 504 (parse) bzw. Rückfall auf den Originaltext (correct).
PARSE_TIMEOUT_S = 20.0
CORRECT_TIMEOUT_S = 8.0
MODEL = "claude-haiku-5-5"

SYSTEM_PROMPT = """\
Du zerlegst ein gesprochenes Transkript in ein oder mehrere Todos.
Antworte NUR mit einem JSON-Array, kein Fließtext, keine Markdown-Fences.

Format pro Todo:
{"text": "", "folder": "", "new_folder": false, "important": false,
 "recurrence": "none", "due_type": null, "due_date": null}

- recurrence: "none" | "daily" | "weekly" | "monthly"
- due_type: null | "deadline" | "fixed" (fixed = fester Termin mit Uhrzeit)
- due_date: "YYYY-MM-DD" oder null
- folder: einer der gegebenen Ordnernamen, sonst der aktuelle Ordner
- new_folder: true nur, wenn im Transkript explizit ein Zielordner genannt wird, der
  NICHT in der gegebenen Ordnerliste steht (z. B. "in Ordner Z", "neuer Ordner Z für...",
  "Ordner Z anlegen"). Dann steht der gewünschte neue Name in "folder". Wird im
  Transkript gar kein Ordner genannt, bleibt "folder" der aktuelle Ordner und
  "new_folder" false - rate nie einfach einen Ordnernamen.
"""


CORRECT_SYSTEM_PROMPT = """\
Das Transkript stammt von einer fehlerhaften Spracherkennung (Deutsch mit englischen
Wörtern und Titeln). Korrigiere nur Wörter, die lautlich nach einem anderen Begriff
klingen, vor allem Titel und Eigennamen, auch wenn sie nicht im Kontext stehen, falls du
sie sicher kennst. Formuliere nichts um, füge nichts hinzu, lass Unsicheres unverändert.
Antworte NUR mit JSON: {"text": "..."}
"""


def _get_client() -> Anthropic:
    global _client
    if _client is None:
        _client = Anthropic(api_key=env.anthropic_api_key)
    return _client


def parse_transcript(text: str, today_iso: str, weekday: str, folder_names: list[str], current_folder: str) -> list[dict]:
    user_message = (
        f"Heutiges Datum: {today_iso} ({weekday}), Zeitzone Europe/Berlin\n"
        f"Ordner: {', '.join(folder_names)}\n"
        f"Aktueller Ordner: {current_folder}\n\n"
        f"Transkript: {text}"
    )

    response = _get_client().with_options(timeout=PARSE_TIMEOUT_S, max_retries=0).messages.create(
        model=MODEL,
        max_tokens=4096,
        system=SYSTEM_PROMPT,
        messages=[{"role": "user", "content": user_message}],
    )

    text_blocks = [b.text for b in response.content if b.type == "text"]
    if not text_blocks:
        raise ValueError("No text block in Claude response")

    raw = text_blocks[0].strip()
    if raw.startswith("```"):  # falls Haiku doch Markdown-Fences schickt
        raw = raw.strip("`").removeprefix("json").strip()
    return json.loads(raw)


def correct_transcript(
    text: str, current_folder: str, folder_names: list[str], recent_todos: list[str]
) -> str:
    user_message = (
        f"Aktueller Ordner: {current_folder}\n"
        f"Ordner: {', '.join(folder_names)}\n"
        f"Zuletzt angelegte Todos:\n"
        + "\n".join(f"- {t}" for t in recent_todos)
        + f"\n\nTranskript: {text}"
    )

    response = _get_client().with_options(timeout=CORRECT_TIMEOUT_S).messages.create(
        model=MODEL,
        max_tokens=1024,
        system=CORRECT_SYSTEM_PROMPT,
        messages=[{"role": "user", "content": user_message}],
    )

    text_blocks = [b.text for b in response.content if b.type == "text"]
    if not text_blocks:
        raise ValueError("No text block in Claude response")

    raw = text_blocks[0].strip()
    if raw.startswith("```"):
        raw = raw.strip("`").removeprefix("json").strip()
    return json.loads(raw)["text"]