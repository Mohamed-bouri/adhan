package net.mbeffects.adhan;

import javax.microedition.rms.RecordStore;

public final class AppSettings {

    private static final String STORE_NAME = "AdhanSettings";
    // VERSION 6: byte[0]=version, byte[1]=gmtPlusOne, byte[2]=themeIndex,
    //            byte[3]=preFajrAlarmEnabled, byte[4]=legacy preset index
    //            (no longer used, kept so the layout stays stable),
    //            byte[5..10]=per-prayer minute offset (Fajr,Sunrise,Dhuhr,
    //            Asr,Maghrib,Isha), stored as signed bytes,
    //            byte[11..16]=per-prayer Adhan DISABLED flag (0/1), same order,
    //            byte[17]=pre-Fajr alarm minutes before Fajr.
    //            (Bytes beyond 17 in a record saved by an interim build are
    //            simply ignored.)
    // Backward compat: every older record (lengths 2, 3, 5, 11, 17) still
    // loads; fields missing from an older record keep their defaults, and an
    // old pre-Fajr preset index is converted to its minutes value.
    private static final byte VERSION = 6;

    public static final int THEME_DARK         = 0;
    public static final int THEME_COFFEE_LIGHT = 1;
    public static final int THEME_COFFEE_DEEP  = 2;
    public static final int THEME_SKY          = 3;
    public static final int THEME_COUNT        = 4;

    // Old presets - only used to convert a record saved by an older version
    // (which stored an index into this table) to a minutes value.
    private static final int[] LEGACY_PRE_FAJR_PRESETS_MIN = { 15, 30, 60, 90, 120 };

    // The pre-Fajr alarm rings "N minutes before Fajr", adjusted in steps of
    // ALARM_STEP_MIN within [ALARM_OFFSET_MIN, ALARM_OFFSET_MAX].
    public static final int ALARM_OFFSET_MIN = 5;
    public static final int ALARM_OFFSET_MAX = 120;
    public static final int ALARM_STEP_MIN   = 5;
    private static final int PRE_FAJR_DEFAULT_MIN = 30;

    // Manual per-prayer time nudge, in minutes. Index order matches
    // PrayerCalculator.calculate()'s return order: 0=Fajr, 1=Sunrise,
    // 2=Dhuhr, 3=Asr, 4=Maghrib, 5=Isha.
    public static final int PRAYER_COUNT       = 6;
    public static final int PRAYER_OFFSET_MIN  = -30;
    public static final int PRAYER_OFFSET_MAX  = 30;

    private static boolean _loaded              = false;
    private static boolean _gmtPlusOne          = false;
    private static int     _themeIndex          = THEME_DARK;
    private static boolean _preFajrEnabled      = true;
    private static int     _preFajrMinutes      = PRE_FAJR_DEFAULT_MIN;
    private static int[]   _prayerOffsetMin     = new int[PRAYER_COUNT];
    private static boolean[] _prayerAdhanMuted  = new boolean[PRAYER_COUNT];

    private AppSettings() {}

    // ── GMT offset ────────────────────────────────────────────────────────────

    public static synchronized boolean isGmtPlusOneEnabled() {
        ensureLoaded();
        return _gmtPlusOne;
    }

    public static synchronized int getTimeOffsetHours() {
        return isGmtPlusOneEnabled() ? 1 : 0;
    }

    public static synchronized void setGmtPlusOneEnabled(boolean enabled) {
        ensureLoaded();
        _gmtPlusOne = enabled;
        save();
    }

    public static synchronized void toggleGmtPlusOne() {
        setGmtPlusOneEnabled(!isGmtPlusOneEnabled());
    }

    // ── Theme ─────────────────────────────────────────────────────────────────

    public static synchronized int getThemeIndex() {
        ensureLoaded();
        return _themeIndex;
    }

    public static synchronized void setThemeIndex(int index) {
        ensureLoaded();
        if (index < 0 || index >= THEME_COUNT) index = THEME_DARK;
        _themeIndex = index;
        save();
    }

    public static synchronized void cycleTheme() {
        setThemeIndex((getThemeIndex() + 1) % THEME_COUNT);
    }

    // ── Pre-Fajr alarm ────────────────────────────────────────────────────────

    public static synchronized boolean isPreFajrAlarmEnabled() {
        ensureLoaded();
        return _preFajrEnabled;
    }

    public static synchronized void setPreFajrAlarmEnabled(boolean enabled) {
        ensureLoaded();
        _preFajrEnabled = enabled;
        save();
    }

    public static synchronized void togglePreFajrAlarm() {
        setPreFajrAlarmEnabled(!isPreFajrAlarmEnabled());
    }

    /** Minutes before Fajr at which the pre-Fajr alarm rings. */
    public static synchronized int getPreFajrOffsetMinutes() {
        ensureLoaded();
        return _preFajrMinutes;
    }

    public static synchronized void setPreFajrOffsetMinutes(int minutes) {
        ensureLoaded();
        _preFajrMinutes = clampAlarmMinutes(minutes);
        save();
    }

    public static synchronized void adjustPreFajrOffset(int deltaMinutes) {
        setPreFajrOffsetMinutes(getPreFajrOffsetMinutes() + deltaMinutes);
    }

    private static int clampAlarmMinutes(int m) {
        if (m < ALARM_OFFSET_MIN) m = ALARM_OFFSET_MIN;
        if (m > ALARM_OFFSET_MAX) m = ALARM_OFFSET_MAX;
        return m;
    }

    /** e.g. "-10 min" or "-1h30m" - an alarm that rings before Fajr. */
    public static String formatAlarmOffset(int minutes) {
        return "-" + formatOffsetMinutes(minutes);
    }

    /** e.g. "30 min" or "1h30m" — for display in menus/status text. */
    public static String formatOffsetMinutes(int minutes) {
        if (minutes < 60) return minutes + " min";
        int h = minutes / 60, m = minutes % 60;
        return (m == 0) ? (h + "h") : (h + "h" + m + "m");
    }

    // ── Manual per-prayer offset ──────────────────────────────────────────────

    public static synchronized int getPrayerOffsetMinutes(int prayerIndex) {
        ensureLoaded();
        if (prayerIndex < 0 || prayerIndex >= PRAYER_COUNT) return 0;
        return _prayerOffsetMin[prayerIndex];
    }

    public static synchronized void setPrayerOffsetMinutes(int prayerIndex, int minutes) {
        ensureLoaded();
        if (prayerIndex < 0 || prayerIndex >= PRAYER_COUNT) return;
        if (minutes < PRAYER_OFFSET_MIN) minutes = PRAYER_OFFSET_MIN;
        if (minutes > PRAYER_OFFSET_MAX) minutes = PRAYER_OFFSET_MAX;
        _prayerOffsetMin[prayerIndex] = minutes;
        save();
    }

    public static synchronized void adjustPrayerOffset(int prayerIndex, int deltaMinutes) {
        setPrayerOffsetMinutes(prayerIndex, getPrayerOffsetMinutes(prayerIndex) + deltaMinutes);
    }

    /** e.g. "+3" / "-2" / "0" — for display next to a prayer's offset control. */
    public static String formatPrayerOffset(int prayerIndex) {
        int m = getPrayerOffsetMinutes(prayerIndex);
        if (m == 0) return "0";
        return (m > 0 ? "+" : "") + m;
    }

    // ── Per-prayer Adhan on/off ───────────────────────────────────────────────
    // A prayer whose Adhan is "muted" (shown red in Settings) has its Adhan
    // notification (sound + popup) skipped entirely. Same index order as the
    // offsets above; default is enabled (green).

    public static synchronized boolean isPrayerAdhanMuted(int prayerIndex) {
        ensureLoaded();
        if (prayerIndex < 0 || prayerIndex >= PRAYER_COUNT) return false;
        return _prayerAdhanMuted[prayerIndex];
    }

    public static synchronized void setPrayerAdhanMuted(int prayerIndex, boolean muted) {
        ensureLoaded();
        if (prayerIndex < 0 || prayerIndex >= PRAYER_COUNT) return;
        _prayerAdhanMuted[prayerIndex] = muted;
        save();
    }

    public static synchronized void togglePrayerAdhanMuted(int prayerIndex) {
        setPrayerAdhanMuted(prayerIndex, !isPrayerAdhanMuted(prayerIndex));
    }

    // ── Persistence ───────────────────────────────────────────────────────────

    private static void ensureLoaded() {
        if (_loaded) return;
        load();
    }

    private static void load() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(STORE_NAME, true);
            if (rs.getNumRecords() > 0) {
                byte[] data = rs.getRecord(1);
                if (data != null && data.length >= 2
                        && data[0] >= 1 && data[0] <= VERSION) {
                    _gmtPlusOne = (data[1] == 1);
                    // Theme byte present only in VERSION 2+
                    if (data.length >= 3) {
                        int t = data[2] & 0xFF;
                        _themeIndex = (t < THEME_COUNT) ? t : THEME_DARK;
                    }
                    // Pre-Fajr alarm bytes present only in VERSION 3+;
                    // older records simply keep the defaults set above.
                    if (data.length >= 4) {
                        _preFajrEnabled = (data[3] == 1);
                    }
                    // Records before VERSION 6 stored a preset index here;
                    // convert it to minutes. (VERSION 6 overrides it below.)
                    if (data.length >= 5) {
                        int o = data[4] & 0xFF;
                        _preFajrMinutes = (o < LEGACY_PRE_FAJR_PRESETS_MIN.length)
                                        ? LEGACY_PRE_FAJR_PRESETS_MIN[o]
                                        : PRE_FAJR_DEFAULT_MIN;
                    }
                    // Per-prayer offset bytes present only in VERSION 4+;
                    // older records simply keep all offsets at 0.
                    if (data.length >= 5 + PRAYER_COUNT) {
                        for (int i = 0; i < PRAYER_COUNT; i++) {
                            int v = data[5 + i];
                            if (v < PRAYER_OFFSET_MIN) v = PRAYER_OFFSET_MIN;
                            if (v > PRAYER_OFFSET_MAX) v = PRAYER_OFFSET_MAX;
                            _prayerOffsetMin[i] = v;
                        }
                    }
                    // Per-prayer Adhan disabled bytes present only in VERSION 5+;
                    // older records simply keep every prayer enabled.
                    if (data.length >= 5 + 2 * PRAYER_COUNT) {
                        for (int i = 0; i < PRAYER_COUNT; i++) {
                            _prayerAdhanMuted[i] = (data[5 + PRAYER_COUNT + i] == 1);
                        }
                    }
                    // Pre-Fajr alarm minutes present only in VERSION 6+.
                    int alarmBase = 5 + 2 * PRAYER_COUNT;   // = 17
                    if (data.length >= alarmBase + 1) {
                        _preFajrMinutes = clampAlarmMinutes(data[alarmBase] & 0xFF);
                    }
                }
            }
        } catch (Throwable t) {
            _gmtPlusOne       = false;
            _themeIndex       = THEME_DARK;
            _preFajrEnabled   = true;
            _preFajrMinutes   = PRE_FAJR_DEFAULT_MIN;
            _prayerOffsetMin  = new int[PRAYER_COUNT];
            _prayerAdhanMuted = new boolean[PRAYER_COUNT];
        } finally {
            try { if (rs != null) rs.closeRecordStore(); } catch (Throwable t) {}
            _loaded = true;
        }
    }

    private static void save() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(STORE_NAME, true);
            int alarmBase = 5 + 2 * PRAYER_COUNT;   // = 17
            byte[] data = new byte[alarmBase + 1];
            data[0] = VERSION;
            data[1] = (byte)(_gmtPlusOne ? 1 : 0);
            data[2] = (byte)(_themeIndex);
            data[3] = (byte)(_preFajrEnabled ? 1 : 0);
            data[4] = 0;   // legacy preset index, no longer used
            for (int i = 0; i < PRAYER_COUNT; i++) {
                data[5 + i] = (byte)(_prayerOffsetMin[i]);
                data[5 + PRAYER_COUNT + i] = (byte)(_prayerAdhanMuted[i] ? 1 : 0);
            }
            data[alarmBase] = (byte)(_preFajrMinutes);
            if (rs.getNumRecords() == 0) {
                rs.addRecord(data, 0, data.length);
            } else {
                rs.setRecord(1, data, 0, data.length);
            }
        } catch (Throwable t) {
            // Ignore persistence failure; app still runs
        } finally {
            try { if (rs != null) rs.closeRecordStore(); } catch (Throwable t) {}
        }
    }
}
