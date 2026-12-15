# Voice Todo App (personal, ADHD-friendly), light MVP

## Goal
A minimal first version I can start using at home as fast as possible.
Planning and architecture decisions come first; I want to take the next steps correctly with you.

## Core features (v1)
1. Voice capture: a hardware key combination on my Android phone starts recording
   (ideally also from the lock screen or any app). The speech is sent to the
   Claude API (a cheap model such as Haiku), which splits it into one or
   multiple todos and creates them.
2. Home screen widget: shows my todos directly on the home screen (like a
   weather widget). It should be scrollable and let me check off todos.
3. Checking off todos.
4. Editing todos in the app (not in the widget).

## Todo model
- text
- recurring or one-time
- normal or important/urgent
- optional due date (can be empty)
All properties should be editable.

## Technical context and preferences
- Device: Android phone. Leaning towards Android-only for v1 (global key
  combination, lock screen recording and widgets need native features).
  Cross-platform (iOS + Android) is a possible far-future option if I
  open-source or commercialize it.
- Backend: undecided (Go? Node.js? earlier idea: FastAPI). Must run in Docker
  on a Raspberry Pi 5.
- Database: I suggest PostgreSQL (earlier idea: SQLite).
- Speech-to-text: Android SpeechRecognizer on the phone.
- Parsing: one Claude API call per input, free text -> JSON.
- Access: home network only at first; later remote via WireGuard/Tailscale.
- I want a typical best-practice project structure and a setup I can run from
  home.

## Ideas for later (not v1)
- Categories Routine / Daily (with rollover of unfinished tasks) / Important
- Subtasks/checklists (e.g. shopping list)
- Popup with category buttons when the AI is unsure
- Voice editing/deleting, wishlist, recipe book (separate project)
- Three separate widgets (Urgent / Daily / Routine)

## Known risks / open questions
- Android background services and permissions (Android 10+) are probably the
  biggest hurdle; my Android experience is limited.
- Test the backend and parsing first with a simple client, or start the
  Kotlin app right away?
- I want a light v1, but I also keep wanting more features. Help me draw the
  scope line.

Grill me one question at a time, give your recommended answer for each, and
don't build anything until I confirm we share the same understanding.
