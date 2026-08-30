package net.mbeffects.adhan;

import net.rim.device.api.system.Application;
import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.*;
import net.rim.device.api.ui.container.*;
import net.rim.device.api.ui.decor.BackgroundFactory;
import java.util.*;

public class AdhanMainScreen extends MainScreen {

    // ── Arabic strings (direct UTF-8) ─────────────────────────────────────────
    private static final String TITLE_AR    = "أوقات الصلاة لمدينة وادي زم";
    private static final String NEXT_PREFIX = "الصلاة القادمة: ";
    private static final String DAY_DONE    = "انتهت صلوات اليوم";

    private static final String[] AR_NAMES = {
        "الفجر",
        "الشروق",
        "الظهر",
        "العصر",
        "المغرب",
        "العشاء"
    };

    // ── Themes ────────────────────────────────────────────────────────────────
    // Slot order: 0=BG_MAIN 1=BG_TITLE 2=BG_HEADER 3=CARD 4=CARD_ACTIVE
    //             5=TEXT_PRIMARY 6=TEXT_SECONDARY 7=TEXT_MUTED 8=TEXT_ACTIVE
    //             9=TIME 10=ACCENT 11=DONE 12=SEPARATOR 13=COUNTDOWN

    static final int[][] THEMES = {

        // 0 ── Sky Blue
        { 0x00E8F4FD, 0x00D4EAFB, 0x00C1E0FA,
          0x00F0F8FF, 0x00D6EEFB,
          0x001A3B5C, 0x004A6A8A, 0x007A9AB5,
          0x002281B8, 0x0035667A,
          0x004AA8E0, 0x0066B5E8,
          0x00B8D8F0, 0x005A9ECF },

        // 1 ── Coffee & Gold Light
        { 0x00F9F6F0, 0x00F0E8D9, 0x00E6DAC8,
          0x00FDFAF5, 0x00F7EFE2,
          0x003E2A1F, 0x006B4E3A, 0x009C7B61,
          0x00C49A2E, 0x008B6B4A,
          0x00D4AF37, 0x00E8B82E,
          0x00E2D4C0, 0x00DAA520 },

        // 2 ── Dark Gold Luxury
        { 0x001A1510, 0x00221C15, 0x002D241C,
          0x002E251E, 0x003D3126,
          0x00F5ECD7, 0x00CBB99D, 0x009A8468,
          0x00FFD700, 0x00E6C48A,
          0x00FFBF00, 0x00D4AF37,
          0x004F3E2E, 0x00F5B81B }
    };

    static final String[] THEME_NAMES = {
        "Sky Blue", "Coffee & Gold", "Dark Gold"
    };

    static final String[] THEME_NAMES_AR = {
        "أزرق سماوي", "قهوة وذهبي", "ذهبي داكن"
    };

    // ── Color slot indices ────────────────────────────────────────────────────
    static final int C_BG_MAIN        =  0;
    static final int C_BG_TITLE       =  1;
    static final int C_BG_HEADER      =  2;
    static final int C_CARD           =  3;
    static final int C_CARD_ACTIVE    =  4;
    static final int C_TEXT_PRIMARY   =  5;
    static final int C_TEXT_SECONDARY =  6;
    static final int C_TEXT_MUTED     =  7;
    static final int C_TEXT_ACTIVE    =  8;
    static final int C_TIME           =  9;
    static final int C_ACCENT         = 10;
    static final int C_DONE           = 11;
    static final int C_SEPARATOR      = 12;
    static final int C_COUNTDOWN      = 13;

    private static final int ROW_COUNT   = 6;
    private static final int IDX_SUNRISE = 1;

    // ── State ─────────────────────────────────────────────────────────────────
    private int[] _pal;

    private CustomColorLabel[] _timeLbls = new CustomColorLabel[ROW_COUNT];
    private PrayerRowManager[] _rows     = new PrayerRowManager[ROW_COUNT];

    private CustomColorLabel _lblNext;
    private CustomColorLabel _lblCountdown;
    private CustomColorLabel _lblDate;
    private CustomColorLabel _lblStatus;
    private CustomColorLabel _titleLabel;
    private CustomColorLabel _devLabel;

    private VerticalFieldManager _header;
    private VerticalFieldManager _footer;
    private MenuIconField        _menuIcon;

    private TimerService _timer;

    private Font _fontTitle;
    private Font _fontHeader;
    private Font _fontCountdown;
    private Font _fontSub;
    private Font _fontRowName;
    private Font _fontRowTime;
    private Font _fontFooter;

    // ── Constructor ───────────────────────────────────────────────────────────

    public AdhanMainScreen() {
        super(MainScreen.VERTICAL_SCROLL | MainScreen.NO_VERTICAL_SCROLLBAR);
        _pal = THEMES[clampTheme(AppSettings.getThemeIndex())];
        initFonts();
        buildUi();
        ensureTimerRunning();
        refresh();
    }

    // ── Clamp theme index to valid range ──────────────────────────────────────

    static int clampTheme(int idx) {
        return (idx >= 0 && idx < THEMES.length) ? idx : 0;
    }

    /** The palette matching the currently saved theme - used by SettingsScreen. */
    static int[] currentPalette() {
        return THEMES[clampTheme(AppSettings.getThemeIndex())];
    }

    // ── Fonts ─────────────────────────────────────────────────────────────────

    private void initFonts() {
        try {
            Font base     = Font.getDefault();
            _fontTitle    = base.derive(Font.BOLD,  16);
            _fontHeader   = base.derive(Font.BOLD,  31);
            _fontCountdown= base.derive(Font.PLAIN, 15);
            _fontSub      = base.derive(Font.PLAIN, 21);
            _fontRowName  = base.derive(Font.BOLD,  25);
            _fontRowTime  = base.derive(Font.BOLD,  23);
            _fontFooter   = base.derive(Font.PLAIN, 12);
        } catch (Throwable t) {
            Font d = Font.getDefault();
            _fontTitle = _fontHeader = _fontCountdown = _fontSub =
                _fontRowName = _fontRowTime = _fontFooter = d;
        }
    }

    // ── Build UI ──────────────────────────────────────────────────────────────

    private void buildUi() {
        getMainManager().setBackground(
            BackgroundFactory.createSolidBackground(_pal[C_BG_MAIN]));

        // Title bar
        _titleLabel = new CustomColorLabel(
            TITLE_AR, _pal[C_TEXT_PRIMARY], _fontTitle,
            DrawStyle.HCENTER | Field.FIELD_HCENTER | Field.USE_ALL_WIDTH);
        _titleLabel.setBackground(
            BackgroundFactory.createSolidBackground(_pal[C_BG_TITLE]));
        _titleLabel.setPadding(6, 0, 6, 0);
        setTitle(_titleLabel);

        // Header: next prayer + countdown + date
        _header = new VerticalFieldManager(USE_ALL_WIDTH | FIELD_HCENTER);
        _header.setPadding(7, 14, 7, 14);
        _header.setBackground(
            BackgroundFactory.createSolidBackground(_pal[C_BG_HEADER]));

        _lblNext = new CustomColorLabel("", _pal[C_ACCENT], _fontHeader,
            DrawStyle.HCENTER | Field.FIELD_HCENTER | Field.USE_ALL_WIDTH);
        _lblCountdown = new CustomColorLabel("", _pal[C_COUNTDOWN], _fontCountdown,
            DrawStyle.HCENTER | Field.FIELD_HCENTER | Field.USE_ALL_WIDTH);
        _lblDate = new CustomColorLabel("", _pal[C_TEXT_SECONDARY], _fontSub,
            DrawStyle.HCENTER | Field.FIELD_HCENTER | Field.USE_ALL_WIDTH);

        _header.add(_lblNext);
        _header.add(_lblCountdown);
        _header.add(_lblDate);
        add(_header);

        // Prayer rows
        for (int i = 0; i < ROW_COUNT; i++) {
            CustomColorLabel name = new CustomColorLabel(
                AR_NAMES[i], _pal[C_TEXT_PRIMARY], _fontRowName, NON_FOCUSABLE);
            CustomColorLabel time = new CustomColorLabel(
                "--:--", _pal[C_TIME], _fontRowTime, NON_FOCUSABLE);
            PrayerRowManager row = new PrayerRowManager(name, time);
            _rows[i]     = row;
            _timeLbls[i] = time;
            add(row);
        }

        // Footer: status + credit, then the menu icon flush at the very
        // bottom, centered.
        _footer = new VerticalFieldManager(USE_ALL_WIDTH);
        _footer.setPadding(8, 0, 6, 0);

        _lblStatus = new CustomColorLabel(
            "", _pal[C_TEXT_SECONDARY], _fontFooter,
            DrawStyle.HCENTER | Field.FIELD_HCENTER | Field.USE_ALL_WIDTH);
        _footer.add(_lblStatus);

        _devLabel = new CustomColorLabel(
            "Developed By Mohamed BOURI",
            _pal[C_TEXT_MUTED], _fontFooter,
            DrawStyle.HCENTER | Field.FIELD_HCENTER | Field.USE_ALL_WIDTH);
        _footer.add(_devLabel);

        _menuIcon = new MenuIconField(_pal[C_TEXT_SECONDARY]);
        _menuIcon.setMargin(6, 0, 2, 0);
        _footer.add(_menuIcon);

        add(_footer);
    }

    // ── Settings entry point ──────────────────────────────────────────────────

    private void openSettings() {
        ensureTimerRunning();
        UiApplication.getUiApplication().pushScreen(new SettingsScreen(this, _timer));
    }

    // ── Apply theme in-place (no rebuild) ─────────────────────────────────────

    void applyTheme() {
        _pal = THEMES[clampTheme(AppSettings.getThemeIndex())];

        getMainManager().setBackground(
            BackgroundFactory.createSolidBackground(_pal[C_BG_MAIN]));
        _titleLabel.setBackground(
            BackgroundFactory.createSolidBackground(_pal[C_BG_TITLE]));
        _header.setBackground(
            BackgroundFactory.createSolidBackground(_pal[C_BG_HEADER]));

        _titleLabel.setColor(_pal[C_TEXT_PRIMARY]);
        _lblDate.setColor(_pal[C_TEXT_SECONDARY]);
        _lblCountdown.setColor(_pal[C_COUNTDOWN]);
        _lblStatus.setColor(_pal[C_TEXT_SECONDARY]);
        _devLabel.setColor(_pal[C_TEXT_MUTED]);
        _menuIcon.setColor(_pal[C_TEXT_SECONDARY]);

        for (int i = 0; i < ROW_COUNT; i++)
            _rows[i].updatePalette(_pal);

        invalidate();
    }

    // ── Timer ─────────────────────────────────────────────────────────────────

    private void ensureTimerRunning() {
        if (_timer == null || !_timer.isAlive()) {
            _timer = new TimerService(this);
            _timer.start();
        }
    }

    // ── Refresh ───────────────────────────────────────────────────────────────

    public void refresh() {
        Date     now   = new Date();
        String[] times = PrayerCalculator.calculate(now);

        for (int i = 0; i < ROW_COUNT; i++)
            _timeLbls[i].setText(times[i]);

        Calendar c = Calendar.getInstance();
        c.setTime(now);
        int tz = AppSettings.getTimeOffsetHours();
        _lblDate.setText(
            c.get(Calendar.DAY_OF_MONTH) + " / "
            + (c.get(Calendar.MONTH) + 1) + " / "
            + c.get(Calendar.YEAR)
            + (tz == 1 ? "   GMT+1" : "   GMT+0"));

        long nowMs = now.getTime();
        int  next  = -1;
        for (int i = 0; i < ROW_COUNT; i++) {
            if (i == IDX_SUNRISE) continue;
            int h = Integer.parseInt(times[i].substring(0, 2));
            int m = Integer.parseInt(times[i].substring(3, 5));
            Calendar p = Calendar.getInstance();
            p.setTime(now);
            p.set(Calendar.HOUR_OF_DAY, h);
            p.set(Calendar.MINUTE,      m);
            p.set(Calendar.SECOND,      0);
            p.set(Calendar.MILLISECOND, 0);
            if (p.getTime().getTime() > nowMs) { next = i; break; }
        }

        if (next >= 0) {
            _lblNext.setText(NEXT_PREFIX + AR_NAMES[next]);
            _lblNext.setColor(_pal[C_ACCENT]);
            int nowMin  = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
            int nextMin = Integer.parseInt(times[next].substring(0, 2)) * 60
                        + Integer.parseInt(times[next].substring(3, 5));
            int diff    = nextMin - nowMin;
            if (diff < 0) diff += 1440;
            int dh = diff / 60, dm = diff % 60;
            _lblCountdown.setText(dh > 0 ? dh + "h " + dm + "m" : dm + " min");
            _lblCountdown.setColor(_pal[C_COUNTDOWN]);
        } else {
            _lblNext.setText(DAY_DONE);
            _lblNext.setColor(_pal[C_DONE]);
            _lblCountdown.setText("");
        }

        for (int i = 0; i < ROW_COUNT; i++)
            _rows[i].setActive(i == next);

        updateStatusText();
    }

    private void updateStatusText() {
        String tz    = AppSettings.isGmtPlusOneEnabled() ? "GMT+1" : "GMT+0";
        String sound = (_timer != null && _timer.isMuted()) ? "Muted" : "Sound On";
        String theme = THEME_NAMES[clampTheme(AppSettings.getThemeIndex())];
        String alarm = AppSettings.isPreFajrAlarmEnabled()
                     ? ("Pre-Fajr " + AppSettings.formatOffsetMinutes(
                            AppSettings.getPreFajrOffsetMinutes()))
                     : "Pre-Fajr Off";
        _lblStatus.setText(tz + "  |  " + sound + "  |  " + theme + "  |  " + alarm);
    }

    // ── Menu ──────────────────────────────────────────────────────────────────

    protected void makeMenu(Menu menu, int instance) {
        super.makeMenu(menu, instance);

        int cur  = clampTheme(AppSettings.getThemeIndex());
        int next = (cur + 1) % THEMES.length;
        menu.add(new MenuItem(
                "Theme: " + THEME_NAMES[cur] + "  ->  " + THEME_NAMES[next],
                10, 10) {
            public void run() {
                AppSettings.cycleTheme();
                applyTheme();
                updateStatusText();
            }
        });

        menu.add(new MenuItem(
                AppSettings.isGmtPlusOneEnabled() ? "Use GMT+0" : "Use GMT+1",
                20, 20) {
            public void run() {
                AppSettings.toggleGmtPlusOne();
                refresh();
            }
        });

        menu.add(new MenuItem(
                (_timer != null && _timer.isMuted()) ? "Unmute Adhan" : "Mute Adhan",
                30, 30) {
            public void run() {
                ensureTimerRunning();
                _timer.setMuted(!_timer.isMuted());
                updateStatusText();
            }
        });

        int   curSel  = AppSettings.getPreFajrSelectionIndex();
        int   totalSel = AppSettings.PRE_FAJR_OFFSETS_MIN.length + 1; // +1 for Off
        int   nextSel = (curSel + 1) % totalSel;
        menu.add(new MenuItem(
                "Pre-Fajr Alarm: " + AppSettings.formatPreFajrSelection(curSel)
                    + "  ->  " + AppSettings.formatPreFajrSelection(nextSel),
                40, 40) {
            public void run() {
                AppSettings.cyclePreFajrSelection();
                updateStatusText();
            }
        });

        menu.add(new MenuItem("Stop Adhan / Alarm Sound", 50, 50) {
            public void run() {
                ensureTimerRunning();
                _timer.stopAllSounds();
            }
        });

        menu.add(new MenuItem("Refresh Now", 60, 60) {
            public void run() { refresh(); }
        });

        menu.add(new MenuItem("Run In Background", 70, 70) {
            public void run() {
                Application.getApplication().requestBackground();
            }
        });

        menu.add(new MenuItem("About", 80, 80) {
            public void run() { showAbout(); }
        });
    }

    private void showAbout() {
        Dialog.alert(
            "Adhan\n"
          + "Developer: Mohamed BOURI\n"
          + "City: OUED ZEM\n"
          + "Release Date: 04/04/2026\n"
          + "Device: BlackBerry Torch 9800"
        );
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    protected void onExposed() {
        super.onExposed();
        applyTheme();
        ensureTimerRunning();
        refresh();
    }

    public boolean onClose() {
        Application.getApplication().requestBackground();
        return false;
    }

    // ═════════════════════════════════════════════════════════════════════════
    // PrayerRowManager
    // ═════════════════════════════════════════════════════════════════════════

    private class PrayerRowManager extends Manager {
        private final CustomColorLabel _name;
        private final CustomColorLabel _time;
        private boolean _active  = false;
        private int[]   _rowPal;

        public PrayerRowManager(CustomColorLabel name, CustomColorLabel time) {
            super(USE_ALL_WIDTH);
            _rowPal = _pal;
            _name   = name;
            _time   = time;
            add(_name);
            add(_time);
        }

        public void updatePalette(int[] pal) {
            _rowPal = pal;
            _name.setColor(_active ? pal[C_TEXT_ACTIVE] : pal[C_TEXT_PRIMARY]);
            _time.setColor(_active ? pal[C_TEXT_ACTIVE] : pal[C_TIME]);
            invalidate();
        }

        public void setActive(boolean active) {
            _active = active;
            _name.setColor(active ? _rowPal[C_TEXT_ACTIVE] : _rowPal[C_TEXT_PRIMARY]);
            _time.setColor(active ? _rowPal[C_TEXT_ACTIVE] : _rowPal[C_TIME]);
            invalidate();
        }

        protected void sublayout(int width, int height) {
            layoutChild(_name, width, height);
            layoutChild(_time, width, height);
            int px = 20, py = 11;
            setPositionChild(_time, px, py);
            setPositionChild(_name, width - _name.getWidth() - px, py);
            int rowH = Math.max(_name.getHeight(), _time.getHeight()) + (py * 2) + 4;
            setExtent(width, rowH);
        }

        protected void paint(Graphics g) {
            int cx = 10, cy = 3;
            int cw = getWidth() - 20, ch = getHeight() - 6;
            g.setColor(_active ? _rowPal[C_CARD_ACTIVE] : _rowPal[C_CARD]);
            g.fillRoundRect(cx, cy, cw, ch, 12, 12);
            if (_active) {
                g.setColor(_rowPal[C_ACCENT]);
                g.fillRect(cx, cy, 4, ch);
            }
            super.paint(g);
            g.setColor(_rowPal[C_SEPARATOR]);
            g.drawLine(20, getHeight() - 1, getWidth() - 20, getHeight() - 1);
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    // MenuIconField - a small custom-drawn "≡" hamburger icon that opens
    // the in-app SettingsScreen. Responds to both trackpad click and
    // touchscreen tap.
    // ═════════════════════════════════════════════════════════════════════════

    private class MenuIconField extends Field {
        private int _color;

        public MenuIconField(int color) {
            super(Field.FOCUSABLE | Field.FIELD_HCENTER);
            _color = color;
        }

        public void setColor(int color) {
            _color = color;
            invalidate();
        }

        protected void layout(int width, int height) {
            setExtent(38, 22);
        }

        protected void paint(Graphics g) {
            g.setColor(_color);
            int barW = getWidth() - 14, barH = 3;
            int x    = (getWidth() - barW) / 2;
            int gap  = (getHeight() - barH * 3) / 4;
            int y    = gap;
            g.fillRect(x, y, barW, barH);
            y += barH + gap;
            g.fillRect(x, y, barW, barH);
            y += barH + gap;
            g.fillRect(x, y, barW, barH);
        }

        protected boolean navigationClick(int status, int time) {
            openSettings();
            return true;
        }

        protected boolean touchEvent(TouchEvent message) {
            if (message.getEvent() == TouchEvent.UNCLICK) {
                openSettings();
                return true;
            }
            return super.touchEvent(message);
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    // CustomColorLabel
    // ═════════════════════════════════════════════════════════════════════════

    private class CustomColorLabel extends LabelField {
        private int _color;

        public CustomColorLabel(String text, int color, Font font, long style) {
            super(text, style);
            _color = color;
            setFont(font);
        }

        public void setColor(int color) {
            _color = color;
            invalidate();
        }

        protected void paint(Graphics g) {
            g.setColor(_color);
            super.paint(g);
        }
    }
}
