# Adhan App — Changelog

Summary of everything changed in this session, in order.

## 1. Prayer-time notification reliability
- **Problem:** the Adhan popup sometimes never appeared (phone locked / app backgrounded), leaving no way to stop the sound.
- **Fix (`TimerService.java`):**
  - Popups now call `Application.requestForeground()` before showing, forcing the app to the front.
  - The popup is now a custom two-button dialog ("Stop Adhan" / "Dismiss") wired directly to the audio player, instead of a plain OK-only `Dialog.alert()`.
  - Added a **"Stop Adhan / Alarm Sound"** menu item as a manual backup that always works, regardless of the popup.

## 2. New feature: Pre-Fajr Alarm
- **New file `PreFajrAlarmPlayer.java`:** loops `peep.mp3` for 2 minutes, then auto-stops.
- **`AppSettings.java`:** stores enabled/offset choice (15 / 30 / 60 / 90 / 120 min before Fajr), persisted across launches.
- **`TimerService.java`:** fires the alarm once daily at Fajr-minus-offset, with its own stoppable popup.
- **Menu:** single item that cycles **Off → 15 min → 30 min → 1h → 1h30m → 2h → Off...**

## 3. Bug fixes found during testing
- Fixed a `Calendar.DAY_OF_YEAR` crash — that field doesn't exist on BlackBerry JRE 6.0.0's cut-down `java.util.Calendar`; replaced with a YEAR/MONTH/DAY_OF_MONTH-based day key.

## 4. Custom in-app Settings screen
- **New file `SettingsScreen.java`:** replaces reliance on the plain BlackBerry system menu with a dedicated, Arabic, RTL-styled settings screen (label on the right, value on the left, matching the app's existing prayer-row visual style).
- **`AdhanMainScreen.java`:** added a "☰" hamburger icon (bottom-center of the screen) that opens it; responds to both trackpad click and touchscreen tap.
- Settings screen includes: Theme, Timezone (GMT+0/+1), Adhan sound mute, Pre-Fajr Alarm, Stop Sound, Refresh, Run in Background, About.
- Theme/appearance changes apply live and persist when returning to the main screen.

## 5. Layout tuning (main screen)
- Reduced prayer-row padding and font sizes slightly so all 6 rows + footer fit on screen after adding the hamburger icon.
- Hamburger icon repositioned to bottom-center as the very last on-screen element.

## 6. Maghrib time accuracy investigation
- Found and fixed a redundant, unexplained "+2 min" term stacked in the original Maghrib formula (the 0.833° depression angle already accounts for the sun's disc + refraction).
- Further testing (Aug 29 vs Dec 29, 2026) showed Maghrib's needed correction genuinely varies by month — a single constant can't satisfy both dates. The underlying equation-of-time math was checked against known real values and confirmed correct (not a bug).
- **Decision:** rather than guess a seasonal curve from 2 data points, `PrayerCalculator.java` was **reverted to the original algorithm exactly as first provided** (all original constants restored, including the "+2 min" term).

## 7. New feature: manual per-prayer time offset
- **`AppSettings.java`:** added persistent storage for a ±30 minute manual nudge per prayer (Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha), defaulting to 0 (no change to original behavior).
- **`PrayerCalculator.java`:** each computed prayer time now adds its configured offset (0 by default).
- **`SettingsScreen.java`:** new section **"ضبط دقيق لأوقات الصلاة"** (fine-tune prayer times) with a −/value/+ stepper row for each of the 5 real prayers, so any drift can be corrected permanently on-device without needing a new build.

## 8. Settings screen layout tuning
- Reduced vertical padding on both settings row types so the whole screen is more compact.

## 9. Reverted requestForeground() - it was destabilizing background execution
- `TimerService.java`'s popup logic had been calling `Application.requestForeground()` to force the dialog into view. That method requires **RIM Runtime API** signing, unlike `requestBackground()` (already in the original code, unsigned, unaffected).
- With signing currently unavailable (RIM servers down), this unsigned protected-API call appears to have been undermining the app's overall background reliability — the same "smart" persistent background behavior that worked fine in the very first build.
- **Removed** the `requestForeground()` call entirely. The Adhan sound still plays regardless of foreground state either way; the in-dialog Stop button and the "Stop Adhan / Alarm Sound" menu item remain as signing-free ways to silence it. This can be reconsidered once the app can be signed again.

---

**Files touched overall:** `AdhanMainScreen.java`, `AppSettings.java`, `AdhanPlayer.java`, `TimerService.java`, `PrayerCalculator.java`, `SettingsScreen.java` (new), `PreFajrAlarmPlayer.java` (new).
