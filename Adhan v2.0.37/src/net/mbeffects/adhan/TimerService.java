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

    private AdhanMainScreen     _screen;
    private boolean             _running  = true;
    private boolean             _muted    = false;
    private int                 _lastIdx  = -1;
    private long                _lastPlayMs = 0L;
    private AdhanPlayer         _player   = null;
    private PreFajrAlarmPlayer  _preFajrPlayer = null;
    // Encodes year+day-of-year so the pre-Fajr alarm fires at most once/day.
    private int                 _lastPreFajrDay = -1;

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
    // Previously this used the blocking, OK-only Dialog.alert(), fired from
    // invokeLater with no attempt to bring the app forward. If the phone was
    // locked or the app was backgrounded, the dialog could be created but
    // never actually become visible to the user - and even when it did show,
    // there was no button that stopped the sound.
    //
    // Fix: explicitly request foreground before showing anything, and use a
    // custom two-button dialog whose first button is wired directly to
    // stopping the relevant player.

    private void showAlert(final int idx) {
        showPopup("Prayer Time: " + NAMES[idx], "Stop Adhan", new Runnable() {
            public void run() { getPlayer().stop(); }
        });
    }

    private void showPreFajrAlert(final int offsetMin) {
        String msg = "Pre-Fajr Alarm (" + AppSettings.formatOffsetMinutes(offsetMin)
                   + " before Fajr)";
        showPopup(msg, "Stop Alarm", new Runnable() {
            public void run() { getPreFajrPlayer().stop(); }
        });
    }

    // ── Notification popups ──────────────────────────────────────────────────
    //
    // NOTE: this used to also call Application.requestForeground() here to
    // force the dialog into view even from a locked/backgrounded state.
    // That call requires RIM Runtime API signing - a signed build isn't
    // available right now, and the unsigned call appears to have been
    // destabilizing the app's overall background execution (the same
    // "smart" background behavior that worked fine before). Removed.
    // The audio itself always plays regardless of foreground state; the
    // Stop button below and the always-available "Stop Adhan / Alarm
    // Sound" menu item remain as the way to silence it. Once the app can
    // be signed again, requestForeground() could be reintroduced if the
    // popup-visibility issue still needs it.

    private void showPopup(final String message, final String stopLabel,
                            final Runnable stopAction) {
        Application.getApplication().invokeLater(new Runnable() {
            public void run() {
                try {
                    String[] labels = { stopLabel, "Dismiss" };
                    int[]    values = { 0, 1 };
                    Dialog dialog = new Dialog(message, labels, values, 0, null);
                    int choice = dialog.doModal();
                    if (choice == 0) stopAction.run();

                } catch (Throwable t) {
                    // Fallback: if the custom dialog failed for any reason,
                    // still make an attempt to notify the user.
                    try { Dialog.alert(message); } catch (Throwable t2) {}
                }
            }
        });
    }

    // ── Manual override (menu) ───────────────────────────────────────────────
    // Always-available way to silence whatever is currently playing, in case
    // the popup above didn't reach the user for any reason.

    public void stopAllSounds() {
        try { getPlayer().stop(); } catch (Throwable t) {}
        try { getPreFajrPlayer().stop(); } catch (Throwable t) {}
    }

    public boolean isAnySoundPlaying() {
        boolean a = (_player != null && _player.isPlaying());
        boolean b = (_preFajrPlayer != null && _preFajrPlayer.isPlaying());
        return a || b;
    }

    public void stopTimer()         { _running = false; interrupt(); }
    public void setMuted(boolean m) { _muted   = m; }
    public boolean isMuted()        { return _muted; }
}
