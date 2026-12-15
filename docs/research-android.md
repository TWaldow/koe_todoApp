Research Findings: Android Platform Feasibility
1. Global hardware-key capture (lock screen / any app, no root)
Summary: No public Android API lets a regular third-party app globally intercept hardware key combos system-wide, including on the lock screen, without root/ADB.

Approaches:

AccessibilityService + onKeyEvent: Can observe/consume key events (e.g., volume up/down) before apps and IME, via flagRequestFilterKeyEvents. Works while your own app or others are foregrounded, but behavior while the screen is locked is undocumented/inconsistent — most accessibility-based remappers (e.g., Button Mapper) explicitly state they don't work screen-off without root or a one-time ADB grant (WRITE_SECURE_SETTINGS-style access).
Assistant role (VoiceInteractionService): An app can register as the default Digital Assistant (voice-interaction-service manifest entry, BIND_VOICE_INTERACTION). Since Android 14, long-pressing Power defaults to launching the assistant (Pixel 6+ "Hold for Assistant"); this works from the lock screen on many devices. This is the most legitimate, no-root path to a hardware-trigger launch, but it only captures the power-button-hold gesture (not arbitrary combos), and OEM defaults vary.
Device Admin APIs: Not designed for key capture; no global hardware key hook there.
Caveats: Samsung's double-side-key action is OEM-locked (user-assignable only to Bixby/limited actions via Good Lock, not third-party apps). Pixel's "Hold for Assistant" is the open path but is OEM/Android-version dependent and bound to the assistant role only, not custom combos. Realistic fallback for v1: assistant-role + Power-hold, or accept that true lock-screen volume-combo capture needs ADB setup (acceptable for a personal/home-use app where the user can run one-time ADB commands).

Sources: How-To Geek – Remap Android Keys, AccessibilityService reference, Android Police – Power button Assistant

2. Background/lock-screen microphone recording
Summary: Achievable, but requires strict compliance with foreground service rules.

Approach: Start recording only via a foreground service declared with android:foregroundServiceType="microphone", holding RECORD_AUDIO + FOREGROUND_SERVICE_MICROPHONE permissions, with a persistent notification. Targeting API 34+ (Android 14) enforces this — omitting the type throws MissingForegroundServiceTypeException. Android 11+ requires the FGS with mic type to have been started while the app was visible/foreground (can't silently start from background). Recording then continues while locked.

Caveats: Battery-optimization "sleeping apps" restrictions (notably Samsung) can still kill it unless the user grants "Unrestricted" battery usage. Play Store requires a separate "Background Audio Access" declaration for this FGS type. No evidence found of Android 15 adding further mic-specific restrictions beyond the general FGS type enforcement.

3. Home-screen widget: scrollable checkbox list
Summary: Scrollable lists remain possible only via the classic RemoteViewsService/ListView collection mechanism; Jetpack Glance's LazyColumn is a thin wrapper over the same mechanism, not a new engine — same limitations apply (view-count caps, risk of TransactionTooLargeException on long/nested lists).

Approach: Glance is Google's current recommended API for new widgets (Compose-based, has a CheckBox composable), but a checkbox tap still triggers an action callback that typically re-renders/updates the widget — not a true partial per-item update. AppWidgetManager.partiallyUpdateAppWidget() exists for merging small changes without a full rebuild, but it's not demonstrated specifically eliminating checkbox-toggle flicker in available sources, and Glance doesn't clearly expose fine-grained partial updates for individual list items.

Caveats: Expect some visible redraw/flicker on toggle regardless of approach; neither RemoteViews/ListView nor Glance's LazyColumn offers smooth, app-like animated state toggling. For 2026, Google's direction is Glance for new widgets, but it inherits RemoteViews collection constraints rather than solving them.

## Addendum: Samsung Galaxy S23+ Side button (Oct 2026)

Target device is a Galaxy S23+. This narrows and partly supersedes item 1
above with Samsung-specific facts.

**OS version**: Launched on One UI 5.1/Android 13. Samsung committed to 4
major upgrades. Timeline: One UI 6 → One UI 7 → **One UI 8 (Android 16)**
stable Sept 2025 → **One UI 8.5 (Android 16 QPR2)** May 2026. Samsung has
confirmed **One UI 9.0 (Android 17) will be the S23's last major update**;
as of Oct 11 2026 that rollout was imminent or just starting (beta shipped
Sept 2026). So: device is on One UI 8.5, about to land on One UI 9.0.
([SamMobile](https://www.sammobile.com/news/galaxy-s23-series-receive-one-ui-9-0-last-major-update-samsung-confirms/))

**Side button → Double press → "Open app"**: Confirmed real setting
(Settings > Advanced features > Side button > Double press > Open app >
pick any installed app). Some apps expose deeper "in-app shortcuts" here
(e.g. Camera, Voice Recorder > Start recording) if they hook into it.
Whether this actually launches the app *over the lock screen* without
requiring unlock first is **not officially documented and historically
inconsistent** across One UI versions (old forum reports: worked
unlock-free on One UI 4.x, needed an "Extend unlock" toggle on a One UI 5
beta). No authoritative source confirms current (One UI 8.5) behavior.
The underlying mechanism that *would* make this work for a third-party
app is real and documented in AOSP: an Activity can opt in to draw over
the keyguard via `Activity.setShowWhenLocked(true)` (+
`setTurnScreenOn(true)` to wake the screen) — Android "has no built-in
policy on what content may appear while locked." This is not restricted
to system apps, but nobody has confirmed it in combination with the
Side-button double-press path specifically.
([AOSP](https://source.android.com/docs/core/display/multi_display/lock-screen))

**Side button → Press and hold → Digital assistant**: Samsung's
documented picker here only offers **Bixby or Google Assistant** — no
confirmed path to select an arbitrary third-party
`VoiceInteractionService` app in this specific menu. Unverified/outdated
workarounds exist (Good Lock RegiStar, old XDA remappers) but aren't
Samsung-documented. Whether this setting respects Android's own "Default
digital assistant app" choice (Settings > Apps > Default apps), which
*can* be a third-party app, is unconfirmed either way.

**No onboarding deep link**: No consumer-facing Intent/Settings action
exists to jump a user straight to the Side button settings screen. Only
a Knox enterprise-admin mechanism exists, not usable by a regular app.
Setup is manual-only (acceptable for a personal, one-time setup).

**Net effect**: none of the three trigger options can be confirmed from
documentation alone — this is why the plan treats the trigger mechanism
as a throwaway spike to test empirically on the actual device rather
than a documented decision. See [ADR-0001](adr/0001-trigger-method.md).