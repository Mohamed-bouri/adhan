package net.mbeffects.adhan;

import javax.microedition.rms.RecordStore;

public final class AppSettings {

    private static final String STORE_NAME = "AdhanSettings";
    // VERSION 4: byte[0]=version, byte[1]=gmtPlusOne, byte[2]=themeIndex,
    //            byte[3]=preFajrAlarmEnabled, byte[4]=preFajrOffsetIndex,
    //            byte[5..10]=per-prayer minute offset (Fajr,Sunrise,Dhuhr,
    //            Asr,Maghrib,Isha), stored as signed bytes.
    // Backward compat: VERSION 1 (length==2), VERSION 2 (length==3) and
    // VERSION 3 (length==5) data all still load fine; new fields default.
    private static final byte VERSION = 4;

    public static final int THEME_DARK         = 0;
    public static final int THEME_COFFEE_LIGHT = 1;
    public static final int THEME_COFFEE_DEEP  = 2;
    public static final int THEME_SKY          = 3;
    public static final int THEME_COUNT        = 4;

    // Selectable "start alarm N minutes before Fajr" choices.
    public static final int[] PRE_FAJR_OFFSETS_MIN = { 15, 30, 60, 90, 120 };
    private static final int  PRE_FAJR_DEFAULT_IDX = 1; // 30 minutes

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
    private static int     _preFajrOffsetIdx    = PRE_FAJR_DEFAULT_IDX;
    private static int[]   _prayerOffsetMin     = new int[PRAYER_COUNT];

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

    /** Index into {@link #PRE_FAJR_OFFSETS_MIN}. */
    public static synchronized int getPreFajrOffsetIndex() {
        ensureLoaded();
        return _preFajrOffsetIdx;
    }

    public static synchronized int getPreFajrOffsetMinutes() {
        return PRE_FAJR_OFFSETS_MIN[getPreFajrOffsetIndex()];
    }

    public static synchronized void setPreFajrOffsetIndex(int index) {
        ensureLoaded();
        if (index < 0 || index >= PRE_FAJR_OFFSETS_MIN.length) {
            index = PRE_FAJR_DEFAULT_IDX;
        }
        _preFajrOffsetIdx = index;
        save();
    }

    public static synchronized void cyclePreFajrOffset() {
        setPreFajrOffsetIndex(
            (getPreFajrOffsetIndex() + 1) % PRE_FAJR_OFFSETS_MIN.length);
    }

    // ── Unified Off/offset selection (for a single cycling menu item) ───────────
    // Selection index 0 = Off (alarm disabled). Indices 1..N map to
    // PRE_FAJR_OFFSETS_MIN[0..N-1] with the alarm enabled.

    public static synchronized int getPreFajrSelectionIndex() {
        return isPreFajrAlarmEnabled() ? (getPreFajrOffsetIndex() + 1) : 0;
    }

    public static synchronized void setPreFajrSelectionIndex(int selectionIndex) {
        int total = PRE_FAJR_OFFSETS_MIN.length + 1; // +1 for "Off"
        if (selectionIndex < 0)     selectionIndex = 0;
        if (selectionIndex >= total) selectionIndex = total - 1;

        if (selectionIndex == 0) {
            setPreFajrAlarmEnabled(false);
        } else {
            setPreFajrOffsetIndex(selectionIndex - 1);
            setPreFajrAlarmEnabled(true);
        }
    }

    public static synchronized void cyclePreFajrSelection() {
        int total = PRE_FAJR_OFFSETS_MIN.length + 1;
        setPreFajrSelectionIndex((getPreFajrSelectionIndex() + 1) % total);
    }

    /** e.g. "Off", "30 min", or "1h30m" - for the unified menu cycle. */
    public static String formatPreFajrSelection(int selectionIndex) {
        if (selectionIndex <= 0) return "Off";
        return formatOffsetMinutes(PRE_FAJR_OFFSETS_MIN[selectionIndex - 1]);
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
                        && (data[0] == 1 || data[0] == 2 || data[0] == 3 || data[0] == VERSION)) {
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
                    if (data.length >= 5) {
                        int o = data[4] & 0xFF;
                        _preFajrOffsetIdx = (o < PRE_FAJR_OFFSETS_MIN.length)
                                          ? o : PRE_FAJR_DEFAULT_IDX;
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
                }
            }
        } catch (Throwable t) {
            _gmtPlusOne       = false;
            _themeIndex       = THEME_DARK;
            _preFajrEnabled   = true;
            _preFajrOffsetIdx = PRE_FAJR_DEFAULT_IDX;
            _prayerOffsetMin  = new int[PRAYER_COUNT];
        } finally {
            try { if (rs != null) rs.closeRecordStore(); } catch (Throwable t) {}
            _loaded = true;
        }
    }

    private static void save() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(STORE_NAME, true);
            byte[] data = new byte[5 + PRAYER_COUNT];
            data[0] = VERSION;
            data[1] = (byte)(_gmtPlusOne ? 1 : 0);
            data[2] = (byte)(_themeIndex);
            data[3] = (byte)(_preFajrEnabled ? 1 : 0);
            data[4] = (byte)(_preFajrOffsetIdx);
            for (int i = 0; i < PRAYER_COUNT; i++) {
                data[5 + i] = (byte)(_prayerOffsetMin[i]);
            }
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
