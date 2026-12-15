# Koe – Kontext

Persönliche, ADHS-freundliche Sprach-Todo-App. Die Grundwette: Ein Todo festzuhalten muss so wenig Aufwand sein wie möglich, sonst wird es nicht genutzt.
Gültige Regeln: [spec-v1.md](spec-v1.md). Aufbau: [ARCHITECTURE.md](ARCHITECTURE.md).

## Vision

- Button halten, sprechen, loslassen. Den Rest übernimmt die App: Sprache wird zu Text, ein Sprachmodell zerlegt ihn in Todos, ordnet sie Ordnern zu und erkennt Deadlines und Wiederholungen.
- Widgets sind zentral: Todos sollen auf dem Startbildschirm sichtbar und abhakbar sein, ohne die App zu öffnen.
- Nur für Android und nur für den eigenen Gebrauch (Samsung Galaxy S23+, One UI 8.5). Eine Veröffentlichung als Open Source ist angedacht.
- Zweites Ziel: native Android-Entwicklung (Kotlin, Compose) lernen.
- v1-Grenze: Was als „später“ markiert ist, bleibt draußen (siehe [PLAN.md](PLAN.md)). Bearbeiten gibt es nur in der App, nicht im Widget.

## Entscheidungen

**Architektur**
- **Spracherkennung auf dem Gerät, nur Text zum Backend.** Audio direkt an Claude wäre bei Namen besser, aber teurer, langsamer und ein größerer Umbau.
- **Thin Client, kein lokaler Speicher.** Einfacher und immer aktuell. Nachteil: kein Offline-Modus (siehe [PLAN.md](PLAN.md), geplant).
- **Fernzugriff per Tailscale** statt offenem Port. Das Handy hat ein Always-on-VPN, die App spricht immer den MagicDNS-Namen an, daheim wie unterwegs.
- **Ein statischer Bearer-Token plus Tailscale** als Schutz. Ein Nutzer, daher keine Benutzerverwaltung.
- **„Erledigt“ wird beim Lesen berechnet** (`completed_at` gegen die aktuelle Periode). Es gibt keinen Reset-Job, nichts wird umgeschrieben.
- **Routinen sind eine Ansicht, kein Ordner.** Ein wiederkehrendes Todo kann so in jedem Ordner liegen.
- **Lokale Benachrichtigungen** statt Push. Kein Firebase, kein Dienst auf dem Pi, die App plant selbst.

**Sprache und Korrektur**
- **Haiku korrigiert das Transkript** vor der Bestätigung (`/voice-todos/correct`), statt die Sprache der Erkennung umzuschalten. Der Sprachwechsel hat falsch verstandene Titel nicht verbessert.
- **Auslöser per Hardware-Taste verworfen.** Android bietet keine allgemeine API dafür, Samsungs Seitentaste ist nicht verlässlich nutzbar ([ADR-0001](adr/0001-trigger-method.md), [research-android.md](research-android.md)). Ersatz: Aufnahme-Widget und App-Shortcut.
- **Sprach-Todos werden erst nach einer Bestätigung gespeichert.** STT verhört sich oft bei Namen und Titeln; der Nutzer kann den Text vorher ändern.

**Fachlich**
- **Dringend gilt für alle einmaligen Todos mit Deadline**, nicht nur für wichtige. `important` bestimmt nur die Sortierung. Die Schwelle (`urgent_days`) ist einstellbar.
- **Kein Snackbar-Rückgängig.** Rückgängig geht durch erneutes Antippen. Erledigtes bleibt durchgestrichen sichtbar.
- **Ordner löschen** fragt bei offenen Todos: nach „Allgemein“ verschieben (Standard) oder mitlöschen.
- **„Allgemein“ darf umbenannt werden**, nur `is_system` schützt vor dem Löschen.
- **Termine gehören in den Kalender**, nicht in die Todo-Liste (siehe [PLAN.md](PLAN.md), Kalender).
- **Fokus-Ansicht:** Ein Todo ist heute, morgen oder gar nicht eingeplant. Nicht Geschafftes fällt still zurück und wird wieder Vorschlag, ohne Schuldgefühle.

**UI**
- **Kapsel als Tor:** Die Kopfzeile ist der einzige Zugang zu allem außer der Liste (keine Sidebar). Gründe: ruhiger, weniger Bedienelemente.
- **Ruhe zuerst (ADHS):** Bewegung nur bei Zustandswechseln, keine Rahmenlinien, schwebender Look, freundliche Texte.
- **Zeitzone automatisch vom Gerät**, nie manuell.
- **Widgets zeigen jede Info nur einmal** (Dringendes nur im Dringend-Widget, keine Routinen).
