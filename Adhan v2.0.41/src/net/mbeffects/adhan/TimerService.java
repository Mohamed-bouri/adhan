package net.mbeffects.adhan;

import net.rim.device.api.system.Application;
import net.rim.device.api.ui.component.Dialog;
import java.util.*;

public class TimerService extends Thread {

    private static final String[] NAMES =
        { "Fajr","Sunrise","Dhuhr","Asr","Maghrib","Isha" };

    // Sleep in short slices so the loop wakes up often and can catch up
    // after the device resumes from sleep. 5 s slices, check every 30 s.
    private static final long SLICE_MS       = 5000L;
    private static final long CHECK_EVERY_MS = 30000L;
    // Debounce: don't play adhan twice for same prayer within 90 s
    private static final long DEBOUNCE_MS    = 90000L;
    // The alert popup lives only as long as the alert itself:
    //  - it closes by itself shortly after the sound ends, and
    //  - these caps guarantee it can never be left on screen: one for a
    //    sound that never reports its end, one for a muted alert (no sound).
    private static final long POPUP_MAX_SOUND_MS = 5 * 60 * 1000L;
    private static final long POPUP_MUTED_MS     = 60 * 1000L;

    private AdhanMainScreen     _screen;
    private boolean             _running  = true;
    private boolean             _muted    = false;
    private int                 _lastIdx  = -1;
    private long                _lastPlayMs = 0L;
    private AdhanPlayer         _player   = null;
    private PreFajrAlarmPlayer  _preFajrPlayer = null;
    // Encodes year+month+day so the pre-Fajr alarm fires at most once/day.
    private int                 _lastPreFajrDay = -1;

    // The one alert popup currently open (or about to open), if any.
    private final Object        _popupLock = new Object();
    private Popup               _popup = null;   // guarded by _popupLock

    /** State of a single alert popup. */
    private class Popup {
        final boolean hasSound;     // an alert sound was started with it
        final boolean preFajr;      // which player to watch
        final long    deadlineMs;   // hard cap on how long it may stay up
        Dialog        dialog;       // touched only on the UI event thread
        boolean       closedByApp;  // guarded by _popupLock

        Popup(boolean hasSound, boolean preFajr) {
            this.hasSound   = hasSound;
            this.preFajr    = preFajr;
            this.deadlineMs = System.currentTimeMillis()
                + (hasSound ? POPUP_MAX_SOUND_MS : POPUP_MUTED_MS);
        }
    }

    public TimerService(AdhanMainScreen screen) {
        _screen = screen;
        // Higher priority keeps the thread alive when OS schedules aggressively
        setPriority(Thread.MAX_PRIORITY - 1);
    }

    private AdhanPlayer getPlayer() {
        if (_player == null)
            _player = new AdhanPlayer();
        return _player;
    }

    private PreFajrAlarmPlayer getPreFajrPlayer() {
        if (_preFajrPlayer == null)
            _preFajrPlayer = new PreFajrAlarmPlayer();
        return _preFajrPlayer;
    }

    public void run() {
        long lastCheckMs = 0L;

        while (_running) {
            try {
                long sleepStart = System.currentTimeMillis();
                Thread.sleep(SLICE_MS);
                long now = System.currentTimeMillis();

                if (!_running) break;

                // Take the popup down once its alert is over (cheap; runs
                // every slice so it closes within ~5 s of the sound ending).
                expirePopupIfDone();

                // Catch-up: if we slept much longer than SLICE_MS the device
                // was probably suspended. Fire a check immediately.
                boolean wokeFromSuspend = (now - sleepStart) > SLICE_MS * 2;
                boolean checkDue        = (now - lastCheckMs) >= CHECK_EVERY_MS;

                if (checkDue || wokeFromSuspend) {
                    lastCheckMs = now;
                    checkPrayerTime();
                    refreshScreen();
                }

            } catch (InterruptedException e) {
                break;
            } catch (Throwable t) {
                // Never let any error kill the background loop
            }
        }
    }

    private void checkPrayerTime() {
        try {
            Calendar now   = Calendar.getInstance();
            String[] times = PrayerCalculator.calculate(now.getTime());
            long     nowMs = System.currentTimeMillis();

            for (int i = 0; i < times.length; i++) {
                if (i == 1) continue;  // skip Sunrise
                if (!timeMatches(now, times[i])) continue;

                // Adhan muted for this specific prayer (Settings): no sound
                // and no popup at all.
                if (AppSettings.isPrayerAdhanMuted(i)) continue;

                // Debounce: same index played recently?
                boolean sameIdx = (_lastIdx == i);
                boolean tooSoon = (nowMs - _lastPlayMs) < DEBOUNCE_MS;
                if (sameIdx && tooSoon) continue;

                _lastIdx    = i;
                _lastPlayMs = nowMs;

                if (!_muted) getPlayer().play();
                showAlert(i);
            }

            checkPreFajrAlarm(now, times);
        } catch (Throwable t) {}
    }

    // ── Pre-Fajr alarm ────────────────────────────────────────────────────────
    // Rings "N minutes before Fajr" (N is set in Settings; on/off is the
    // green/red name in Settings or the menu item).

    private void checkPreFajrAlarm(Calendar now, String[] times) {
        if (!AppSettings.isPreFajrAlarmEnabled()) return;
        try {
            int    offsetMin = AppSettings.getPreFajrOffsetMinutes();
            String trigger   = minusMinutes(times[0], offsetMin); // times[0] = Fajr
            if (trigger == null || !timeMatches(now, trigger)) return;

            // Once-per-day guard (Fajr only occurs once daily, no debounce needed).
            // Note: this JRE's java.util.Calendar has no DAY_OF_YEAR field, so
            // the day identity is built from YEAR/MONTH/DAY_OF_MONTH instead.
            int today = (now.get(Calendar.YEAR) * 13 + now.get(Calendar.MONTH)) * 32
                      + now.get(Calendar.DAY_OF_MONTH);
            if (_lastPreFajrDay == today) return;
            _lastPreFajrDay = today;

            if (!_muted) getPreFajrPlayer().play();
            showPreFajrAlert(offsetMin);
        } catch (Throwable t) {}
    }

    /** Subtracts minutes from an "HH:MM" string, wrapping across midnight. */
    private String minusMinutes(String hhmm, int minutes) {
        try {
            int h = Integer.parseInt(hhmm.substring(0, 2));
            int m = Integer.parseInt(hhmm.substring(3, 5));
            int total = h * 60 + m - minutes;
            total = ((total % 1440) + 1440) % 1440;
            int hh = total / 60, mm = total % 60;
            return (hh < 10 ? "0" : "") + hh + ":" + (mm < 10 ? "0" : "") + mm;
        } catch (Throwable t) {
            return null;
        }
    }

    private void refreshScreen() {
        try {
            Application.getApplication().invokeLater(new Runnable() {
                public void run() {
                    try { _screen.refresh(); }
                    catch (Throwable t) {}
                }
            });
        } catch (Throwable t) {}
    }

    private boolean timeMatches(Calendar now, String t) {
        try {
            int h = Integer.parseInt(t.substring(0, 2));
            int m = Integer.parseInt(t.substring(3, 5));
            return now.get(Calendar.HOUR_OF_DAY) == h
                && now.get(Calendar.MINUTE)      == m;
        } catch (Throwable e) {
            return false;
        }
    }

    // ── Notification popups ──────────────────────────────────────────────────
    //
    // One popup at a time, and only while its alert is active:
    //  - Showing a new alert first closes any popup still open from an
    //    earlier alert, so popups can no longer pile up on top of each other
    //    (previously every prayer/alarm opened another blocking modal that
    //    stayed until tapped - hours later you'd find a stack of them).
    //  - The popup closes automatically when the sound ends (or after a
    //    fixed cap if the alert is muted / the sound never reports its end).
    //  - Stopping sounds from the menu also closes it.
    //
    // NOTE: Application.requestForeground() is deliberately NOT used - it
    // needs RIM Runtime API signing and the unsigned call was destabilizing
    // background execution. The audio plays regardless of foreground state.

    private void showAlert(final int idx) {
        boolean hasSound = !_muted && getPlayer().isPlaying();
        showPopup("Prayer Time: " + NAMES[idx], "Stop Adhan", new Runnable() {
            public void run() { getPlayer().stop(); }
        }, hasSound, false);
    }

    private void showPreFajrAlert(int offsetMin) {
        String msg = "Pre-Fajr Alarm (" + AppSettings.formatOffsetMinutes(offsetMin)
                   + " before Fajr)";
        boolean hasSound = !_muted && getPreFajrPlayer().isPlaying();
        showPopup(msg, "Stop Alarm", new Runnable() {
            public void run() { getPreFajrPlayer().stop(); }
        }, hasSound, true);
    }

    private void showPopup(final String message, final String stopLabel,
                           final Runnable stopAction,
                           boolean hasSound, boolean preFajr) {
        // Close whatever is still up from a previous alert first.
        dismissPopup();

        final Popup popup = new Popup(hasSound, preFajr);
        synchronized (_popupLock) { _popup = popup; }

        Application.getApplication().invokeLater(new Runnable() {
            public void run() {
                try {
                    synchronized (_popupLock) {
                        // Already dismissed/expired before it got a chance
                        // to appear - don't show a stale popup.
                        if (popup.closedByApp) return;
                    }

                    String[] labels = { stopLabel, "Dismiss" };
                    int[]    values = { 0, 1 };
                    Dialog dialog = new Dialog(message, labels, values, 0, null);
                    popup.dialog = dialog;

                    int choice = dialog.doModal();

                    // Only run the Stop action for a real tap on the Stop
                    // button. A popup closed by the app (alert over, or
                    // replaced by a newer alert) must not stop the sound.
                    boolean byApp;
                    synchronized (_popupLock) { byApp = popup.closedByApp; }
                    if (choice == 0 && !byApp) stopAction.run();

                } catch (Throwable t) {
                    // Fallback only if the custom dialog never came up.
                    if (popup.dialog == null) {
                        try { Dialog.alert(message); } catch (Throwable t2) {}
                    }
                } finally {
                    synchronized (_popupLock) {
                        if (_popup == popup) _popup = null;
                    }
                }
            }
        });
    }

    /** Closes the current alert popup, if any. Safe from any thread. */
    private void dismissPopup() {
        final Popup p;
        synchronized (_popupLock) {
            p = _popup;
            _popup = null;
            if (p != null) p.closedByApp = true;
        }
        if (p == null) return;

        try {
            // Dialog.close() must run on the UI event thread. This runs
            // inside the dialog's own modal loop, which still dispatches it.
            Application.getApplication().invokeLater(new Runnable() {
                public void run() {
                    try {
                        Dialog d = p.dialog;
                        if (d != null) d.close();
                    } catch (Throwable t) {}
                }
            });
        } catch (Throwable t) {}
    }

    /** Called every slice: closes the popup when its alert has finished. */
    private void expirePopupIfDone() {
        Popup p;
        synchronized (_popupLock) { p = _popup; }
        if (p == null) return;

        boolean playing = p.preFajr
            ? (_preFajrPlayer != null && _preFajrPlayer.isPlaying())
            : (_player        != null && _player.isPlaying());

        if (p.hasSound && !playing) {
            dismissPopup();                       // sound finished
        } else if (System.currentTimeMillis() >= p.deadlineMs) {
            stopAllSounds();                      // safety cap: silence + close
        }
    }

    // ── Manual override (menu) ───────────────────────────────────────────────
    // Always-available way to silence whatever is currently playing, in case
    // the popup above didn't reach the user for any reason.

    public void stopAllSounds() {
        try { getPlayer().stop(); } catch (Throwable t) {}
        try { getPreFajrPlayer().stop(); } catch (Throwable t) {}
        dismissPopup();   // the alert is over, so its popup goes too
    }

    public boolean isAnySoundPlaying() {
        boolean a = (_player != null && _player.isPlaying());
        boolean b = (_preFajrPlayer != null && _preFajrPlayer.isPlaying());
        return a || b;
    }

    public void stopTimer()         { _running = false; dismissPopup(); interrupt(); }
    public void setMuted(boolean m) { _muted   = m; }
    public boolean isMuted()        { return _muted; }
}
