# ADR-0001: Lock-screen voice-recording trigger

**Status**: Verworfen für v1 (Spike gestrichen). Die Aufnahme startet stattdessen über das Aufnahme-Widget und den App-Shortcut, siehe [spec-v1.md](../spec-v1.md). Bleibt als Hintergrund für „Aufnahme per Geste“ in [PLAN.md](../PLAN.md).

## Context

The app needs to start voice recording from a hardware action that works
from the lock screen, on a Samsung Galaxy S23+ (One UI 8.5, heading to
One UI 9.0). Full research: [docs/research-android.md](../research-android.md).

Key facts:

- There is no no-root Android API to globally intercept an arbitrary
  hardware key combo system-wide, including on the lock screen.
- Samsung's Side button supports two user-configurable actions that come
  close: **Double press → Open app** (any installed app), and **Press and
  hold → Digital assistant** (Samsung's own picker only lists Bixby /
  Google Assistant — a third-party app in that slot is unconfirmed).
- Whether either of those actually launches our app *over* the lock
  screen without requiring unlock first is undocumented and has been
  inconsistent across past One UI versions. The legitimate mechanism that
  would make it possible — `Activity.setShowWhenLocked(true)` +
  `setTurnScreenOn(true)` — is real, documented in AOSP, and open to
  third-party apps, but no source confirms it works through the Side
  button path specifically.
- A fallback exists: an `AccessibilityService` can observe/consume key
  events via `flagRequestFilterKeyEvents`, but reliable lock-screen
  behavior needs a one-time ADB grant (`WRITE_SECURE_SETTINGS`-style),
  not just a runtime permission prompt.

Because the documentation is silent or contradictory on the one thing
that actually matters (does it work *without unlocking first*), this
can't be decided on paper — it has to be tested on the device.

## Decision

Resolve this with a throwaway spike (PLAN.md Slice 0), trying options in
this order and stopping at the first one that works:

1. **Side button double press → Open app**, where the app's launch
   Activity calls `setShowWhenLocked(true)` + `setTurnScreenOn(true)` and
   immediately starts recording. Cheapest, most standard mechanism if it
   works.
2. **Side button press-and-hold → Digital assistant**, with our app
   registered as the Android assistant role (`VoiceInteractionService`),
   testing whether One UI actually offers/launches a third-party
   assistant here and whether it bypasses the lock screen. Only tried if
   (1) fails.
3. **AccessibilityService + one-time ADB grant**, listening for a chosen
   key combo. Only tried if both (1) and (2) fail. Accepted as a
   last-resort, personal-use-only mechanism (not Play-Store-friendly).

The spike's only job is to find out which option actually starts
recording from a locked screen with no unlock step. It produces a
findings note, not shipped code.

## Consequences

- Whichever option wins, setup still requires one manual Settings step
  from the user (and possibly one ADB command for option 3) — acceptable
  for a personal app, not for public distribution.
- Recording itself still needs a foreground service declared with
  `foregroundServiceType="microphone"` plus a persistent notification
  (Android 10+/14+ rules) — the trigger only gets us to the point of
  starting that service without requiring unlock.
- Option 2 depends on undocumented Samsung behavior and could silently
  break on a future One UI update (already at 8.5, heading to 9.0).
- Option 3 requires the user to have USB debugging available once during
  setup, and is the most fragile/least portable if this ever goes beyond
  personal use.

## Alternatives considered and rejected

- **Root-based solution**: more capable but against the stated no-root
  preference and more fragile across OS updates.
- **Require unlocking before recording**: simplest, fully documented,
  but defeats the point — added friction is exactly what the voice
  capture feature exists to remove for ADHD-friendly fast logging.
