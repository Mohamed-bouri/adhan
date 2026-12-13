package net.mbeffects.adhan;

import net.rim.device.api.system.Application;
import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.*;
import net.rim.device.api.ui.container.*;
import net.rim.device.api.ui.decor.BackgroundFactory;

/**
 * In-app settings screen, opened via the hamburger icon on the main
 * screen. Rows use the same right-to-left layout as the prayer-time
 * rows on the main screen: the Arabic label sits on the right (primary
 * reading position for RTL text) and the current value sits on the
 * left, mirroring the app's existing visual language instead of relying
 * on the plain BlackBerry system Menu.
 *
 * Tapping/clicking a row cycles or toggles that setting immediately and
 * updates its value label in place; the main screen re-applies its
 * theme and refreshes automatically when this screen is popped
 * (see AdhanMainScreen#onExposed).
 */
public class SettingsScreen extends MainScreen {

    private static final String TITLE_AR = "الإعدادات";

    private final AdhanMainScreen _main;
    private final TimerService    _timer;
    private int[] _pal;

    private Font _fontTitle;
    private Font _fontLabel;
    private Font _fontValue;
    private Font _fontFooter;
    private Font _fontStepSymbol;

    private CustomColorLabel _titleLabel;
    private SettingsRow _rowTheme;
    private SettingsRow _rowTimezone;
    private SettingsRow _rowSound;
    private CustomColorLabel _offsetSectionLabel;
    private CustomColorLabel _legendLabel;
    private ScheduleRow[] _scheduleRows;   // 7 rows, see buildUi()
    private SettingsRow _rowStop;
    private SettingsRow _rowRefresh;
    private SettingsRow _rowBackground;
    private SettingsRow _rowAbout;

    // Schedule list, top to bottom:
    //   1 Pre-Fajr alarm   2 Fajr   3 Sunrise   4 Dhuhr   5 Asr
    //   6 Maghrib   7 Isha
    // Prayer rows use PrayerCalculator's 6-slot order (index 1 = Sunrise).
    private static final int SUNRISE_INDEX = 1;
    private static final String[] PRAYER_LABEL_AR = {
        "الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"
    };
    private static final String PRE_FAJR_ALARM_AR = "منبه ما قبل الفجر";
    private static final String SECTION_AR = "الأوقات والتنبيهات (بالدقائق)";
    private static final String LEGEND_AR  = "اضغط على الاسم: أخضر = مفعّل ، أحمر = متوقف";

    public SettingsScreen(AdhanMainScreen main, TimerService timer) {
        super(MainScreen.VERTICAL_SCROLL | MainScreen.NO_VERTICAL_SCROLLBAR);
        _main  = main;
        _timer = timer;
        _pal   = AdhanMainScreen.currentPalette();
        initFonts();
        buildUi();
    }

    private void initFonts() {
        try {
            Font base   = Font.getDefault();
            _fontTitle  = base.derive(Font.BOLD,  18);
            _fontLabel  = base.derive(Font.BOLD,  20);
            _fontValue  = base.derive(Font.PLAIN, 16);
            _fontFooter = base.derive(Font.PLAIN, 12);
            _fontStepSymbol = base.derive(Font.BOLD, 18);
        } catch (Throwable t) {
            Font d = Font.getDefault();
            _fontTitle = _fontLabel = _fontValue = _fontFooter = _fontStepSymbol = d;
        }
    }

    private void buildUi() {
        getMainManager().setBackground(
            BackgroundFactory.createSolidBackground(_pal[AdhanMainScreen.C_BG_MAIN]));

        _titleLabel = new CustomColorLabel(
            TITLE_AR, _pal[AdhanMainScreen.C_TEXT_PRIMARY], _fontTitle,
            DrawStyle.HCENTER | Field.FIELD_HCENTER | Field.USE_ALL_WIDTH);
        _titleLabel.setBackground(
            BackgroundFactory.createSolidBackground(_pal[AdhanMainScreen.C_BG_TITLE]));
        _titleLabel.setPadding(8, 0, 8, 0);
        setTitle(_titleLabel);

        _rowTheme = new SettingsRow(themeLabel(), themeValue()) {
            public void onActivate() {
                AppSettings.cycleTheme();
                _main.applyTheme();
                refreshAll();
            }
        };
        add(_rowTheme);

        _rowTimezone = new SettingsRow("التوقيت", timezoneValue()) {
            public void onActivate() {
                AppSettings.toggleGmtPlusOne();
                _main.refresh();
                refreshAll();
            }
        };
        add(_rowTimezone);

        _rowSound = new SettingsRow("صوت الأذان", soundValue()) {
            public void onActivate() {
                if (_timer != null) _timer.setMuted(!_timer.isMuted());
                _main.refresh();
                refreshAll();
            }
        };
        add(_rowSound);

        _offsetSectionLabel = new CustomColorLabel(
            SECTION_AR,
            _pal[AdhanMainScreen.C_TEXT_MUTED], _fontFooter,
            DrawStyle.RIGHT | Field.FIELD_RIGHT | Field.USE_ALL_WIDTH);
        _offsetSectionLabel.setPadding(14, 20, 0, 20);
        add(_offsetSectionLabel);

        _legendLabel = new CustomColorLabel(
            LEGEND_AR,
            _pal[AdhanMainScreen.C_TEXT_MUTED], _fontFooter,
            DrawStyle.RIGHT | Field.FIELD_RIGHT | Field.USE_ALL_WIDTH);
        _legendLabel.setPadding(0, 20, 4, 20);
        add(_legendLabel);

        _scheduleRows = new ScheduleRow[1 + PRAYER_LABEL_AR.length];

        // 1. Pre-Fajr alarm: "-N min" before Fajr. "+" moves it closer to
        //    Fajr (smaller N), "-" moves it earlier, like a signed offset.
        _scheduleRows[0] = new ScheduleRow(PRE_FAJR_ALARM_AR, true) {
            protected String  valueText() {
                return AppSettings.formatAlarmOffset(AppSettings.getPreFajrOffsetMinutes());
            }
            protected void    step(int dir) {
                AppSettings.adjustPreFajrOffset(-dir * AppSettings.ALARM_STEP_MIN);
            }
            protected boolean isOn()   { return AppSettings.isPreFajrAlarmEnabled(); }
            protected void    toggle() { AppSettings.togglePreFajrAlarm(); }
        };

        // 2-7. Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha: +/- adjusts the
        //      time in minutes; tapping the name switches that prayer's Adhan
        //      on (green) / off (red). Sunrise has no Adhan, so its name is
        //      plain and not tappable.
        for (int p = 0; p < PRAYER_LABEL_AR.length; p++) {
            final int idx = p;
            _scheduleRows[1 + p] = new ScheduleRow(PRAYER_LABEL_AR[p], p != SUNRISE_INDEX) {
                protected String  valueText() { return AppSettings.formatPrayerOffset(idx); }
                protected void    step(int dir) { AppSettings.adjustPrayerOffset(idx, dir); }
                protected boolean isOn()   { return !AppSettings.isPrayerAdhanMuted(idx); }
                protected void    toggle() { AppSettings.togglePrayerAdhanMuted(idx); }
            };
        }
        for (int i = 0; i < _scheduleRows.length; i++) {
            _scheduleRows[i].sync();
            add(_scheduleRows[i]);
        }

        _rowStop = new SettingsRow("إيقاف صوت الأذان / المنبه", "") {
            public void onActivate() {
                if (_timer != null) _timer.stopAllSounds();
            }
        };
        add(_rowStop);

        _rowRefresh = new SettingsRow("تحديث الآن", "") {
            public void onActivate() {
                _main.refresh();
            }
        };
        add(_rowRefresh);

        _rowBackground = new SettingsRow("التشغيل في الخلفية", "") {
            public void onActivate() {
                Application.getApplication().requestBackground();
            }
        };
        add(_rowBackground);

        _rowAbout = new SettingsRow("حول التطبيق", "") {
            public void onActivate() {
                showAbout();
            }
        };
        add(_rowAbout);

        VerticalFieldManager footer = new VerticalFieldManager(USE_ALL_WIDTH);
        footer.setPadding(16, 0, 10, 0);
        CustomColorLabel dev = new CustomColorLabel(
            "Developed By Mohamed BOURI",
            _pal[AdhanMainScreen.C_TEXT_MUTED], _fontFooter,
            DrawStyle.HCENTER | Field.FIELD_HCENTER | Field.USE_ALL_WIDTH);
        footer.add(dev);
        add(footer);
    }

    /** Re-reads settings + re-applies the (possibly changed) theme to this screen. */
    private void refreshAll() {
        _pal = AdhanMainScreen.currentPalette();

        getMainManager().setBackground(
            BackgroundFactory.createSolidBackground(_pal[AdhanMainScreen.C_BG_MAIN]));
        _titleLabel.setBackground(
            BackgroundFactory.createSolidBackground(_pal[AdhanMainScreen.C_BG_TITLE]));
        _titleLabel.setColor(_pal[AdhanMainScreen.C_TEXT_PRIMARY]);

        _rowTheme.updateValue(themeValue());
        _rowTimezone.updateValue(timezoneValue());
        _rowSound.updateValue(soundValue());

        _rowTheme.updatePalette(_pal);
        _rowTimezone.updatePalette(_pal);
        _rowSound.updatePalette(_pal);
        _offsetSectionLabel.setColor(_pal[AdhanMainScreen.C_TEXT_MUTED]);
        _legendLabel.setColor(_pal[AdhanMainScreen.C_TEXT_MUTED]);
        for (int i = 0; i < _scheduleRows.length; i++) {
            _scheduleRows[i].updatePalette(_pal);
        }
        _rowStop.updatePalette(_pal);
        _rowRefresh.updatePalette(_pal);
        _rowBackground.updatePalette(_pal);
        _rowAbout.updatePalette(_pal);

        invalidate();
    }

    // ── Current value strings (Arabic) ───────────────────────────────────────

    private String themeLabel() { return "المظهر"; }

    private String themeValue() {
        int idx = AdhanMainScreen.clampTheme(AppSettings.getThemeIndex());
        return AdhanMainScreen.THEME_NAMES_AR[idx];
    }

    private String timezoneValue() {
        return AppSettings.isGmtPlusOneEnabled() ? "GMT+1" : "GMT+0";
    }

    private String soundValue() {
        boolean muted = (_timer != null && _timer.isMuted());
        return muted ? "مكتوم" : "مفعل";
    }

    private void showAbout() {
    	Dialog.alert(
    		    "Adhan\n"
    		  + "Developer: Mohamed Bouri\n"
    		  + "City: Oued Zem\n"
    		  + "First Release: 04/04/2016\n"
    		  + "Device: BlackBerry Torch 9800"
    		);
    }

    // ═════════════════════════════════════════════════════════════════════════
    // SettingsRow - RTL-style row: value on the left, Arabic label on the
    // right, whole row tappable (trackpad click or touchscreen tap).
    // ═════════════════════════════════════════════════════════════════════════

    private abstract class SettingsRow extends Manager {
        private final CustomColorLabel _label;
        private final CustomColorLabel _value;
        private int[] _rowPal;

        public SettingsRow(String label, String value) {
            super(Field.FOCUSABLE | Field.USE_ALL_WIDTH);
            _rowPal = _pal;
            _label = new CustomColorLabel(
                label, _pal[AdhanMainScreen.C_TEXT_PRIMARY], _fontLabel,
                Field.NON_FOCUSABLE);
            _value = new CustomColorLabel(
                value, _pal[AdhanMainScreen.C_ACCENT], _fontValue,
                Field.NON_FOCUSABLE);
            add(_label);
            add(_value);
        }

        /** Runs when the row is activated (click/tap). Implemented per-row. */
        public abstract void onActivate();

        public void updateValue(String v) {
            _value.setText(v);
            invalidate();
        }

        public void updatePalette(int[] pal) {
            _rowPal = pal;
            boolean focused = isFocus();
            _label.setColor(focused
                ? pal[AdhanMainScreen.C_TEXT_ACTIVE]
                : pal[AdhanMainScreen.C_TEXT_PRIMARY]);
            _value.setColor(pal[AdhanMainScreen.C_ACCENT]);
            invalidate();
        }

        protected void sublayout(int width, int height) {
            layoutChild(_label, width, height);
            layoutChild(_value, width, height);
            int px = 20, py = 6;
            setPositionChild(_value, px, py);
            setPositionChild(_label, width - _label.getWidth() - px, py);
            int rowH = Math.max(_label.getHeight(), _value.getHeight()) + (py * 2) + 4;
            setExtent(width, rowH);
        }

        protected void paint(Graphics g) {
            int cx = 10, cy = 3;
            int cw = getWidth() - 20, ch = getHeight() - 6;
            boolean focused = isFocus();
            g.setColor(focused
                ? _rowPal[AdhanMainScreen.C_CARD_ACTIVE]
                : _rowPal[AdhanMainScreen.C_CARD]);
            g.fillRoundRect(cx, cy, cw, ch, 12, 12);
            if (focused) {
                // Accent bar on the right edge - RTL equivalent of the
                // left-edge accent bar used for the active prayer row.
                g.setColor(_rowPal[AdhanMainScreen.C_ACCENT]);
                g.fillRect(getWidth() - cx - 4, cy, 4, ch);
            }
            super.paint(g);
            g.setColor(_rowPal[AdhanMainScreen.C_SEPARATOR]);
            g.drawLine(20, getHeight() - 1, getWidth() - 20, getHeight() - 1);
        }

        protected boolean navigationClick(int status, int time) {
            onActivate();
            updatePalette(_rowPal);
            return true;
        }

        protected boolean touchEvent(TouchEvent message) {
            if (message.getEvent() == TouchEvent.UNCLICK) {
                onActivate();
                updatePalette(_rowPal);
                return true;
            }
            return super.touchEvent(message);
        }

        protected void onFocus(int direction) {
            super.onFocus(direction);
            updatePalette(_rowPal);
        }

        protected void onUnfocus() {
            super.onUnfocus();
            updatePalette(_rowPal);
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    // MiniStepButton - small "-" / "+" tappable control used inside a
    // ScheduleRow. Responds to trackpad click and touchscreen tap.
    // ═════════════════════════════════════════════════════════════════════════

    private class MiniStepButton extends Field {
        private final String   _symbol;
        private final Runnable _action;
        private int _color;

        public MiniStepButton(String symbol, int color, Runnable action) {
            super(Field.FOCUSABLE);
            _symbol = symbol;
            _color  = color;
            _action = action;
        }

        public void setColor(int color) {
            _color = color;
            invalidate();
        }

        protected void layout(int width, int height) {
            setExtent(34, 30);
        }

        protected void paint(Graphics g) {
            g.setColor(_color);
            g.drawRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 8, 8);
            g.setFont(_fontStepSymbol);
            int fw = g.getFont().getAdvance(_symbol);
            int fh = g.getFont().getHeight();
            g.drawText(_symbol, (getWidth() - fw) / 2, (getHeight() - fh) / 2);
        }

        protected boolean navigationClick(int status, int time) {
            _action.run();
            return true;
        }

        protected boolean touchEvent(TouchEvent message) {
            if (message.getEvent() == TouchEvent.UNCLICK) {
                _action.run();
                return true;
            }
            return super.touchEvent(message);
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    // Status colours. Green = enabled, red = disabled. Brighter shades are
    // used on dark themes so both stay readable on any background.
    // ═════════════════════════════════════════════════════════════════════════

    private static final int GREEN_ON_LIGHT = 0x00157A32;
    private static final int RED_ON_LIGHT   = 0x00D32F2F;
    private static final int GREEN_ON_DARK  = 0x0050E070;
    private static final int RED_ON_DARK    = 0x00FF5555;

    private int statusColor(boolean on, int[] pal) {
        boolean dark = luma(pal[AdhanMainScreen.C_BG_MAIN]) < 110;
        if (on) return dark ? GREEN_ON_DARK : GREEN_ON_LIGHT;
        return dark ? RED_ON_DARK : RED_ON_LIGHT;
    }

    private int luma(int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        return (r * 30 + g * 59 + b * 11) / 100;
    }

    // ═════════════════════════════════════════════════════════════════════════
    // ToggleLabel - an Arabic name that can be tapped / clicked. Used for the
    // alarm and prayer names: each tap flips that alarm on/off.
    //
    // Built to be reliable on the real device:
    //  - It spans the whole free area of the row (right-aligned text), so a
    //    tap anywhere near the name registers - not only exactly on the text.
    //  - A single physical tap can reach us as several events (touch CLICK,
    //    touch UNCLICK, trackpad click). Only the first one in a short window
    //    counts, otherwise the state would flip twice and look unchanged.
    //  - The system's default focus highlight is switched off: it is painted
    //    over the text and hid the green/red colour while the name was focused.
    //    A thin outline in the status colour marks focus instead.
    // ═════════════════════════════════════════════════════════════════════════

    private class ToggleLabel extends CustomColorLabel {
        private static final long TAP_WINDOW_MS = 400L;
        static final int PAD_V = 3;     // extra vertical hit area (top and bottom)

        private final Runnable _action;
        private long _lastFireMs = 0L;

        public ToggleLabel(String text, int color, Font font, Runnable action) {
            super(text, color, font,
                  Field.FOCUSABLE | Field.USE_ALL_WIDTH | DrawStyle.RIGHT);
            _action = action;
            setPadding(PAD_V, 0, PAD_V, 0);
        }

        private void fire() {
            long now = System.currentTimeMillis();
            if (now - _lastFireMs < TAP_WINDOW_MS) return;   // same tap, ignore
            _lastFireMs = now;
            _action.run();
        }

        protected boolean navigationClick(int status, int time) {
            fire();
            return true;
        }

        protected boolean navigationUnclick(int status, int time) {
            return true;
        }

        protected boolean touchEvent(TouchEvent message) {
            int e = message.getEvent();
            if (e == TouchEvent.CLICK || e == TouchEvent.UNCLICK) {
                fire();
                return true;
            }
            return super.touchEvent(message);
        }

        /** Replaces the default (text-hiding) highlight; see paint(). */
        protected void drawFocus(Graphics g, boolean on) {
        }

        protected void onFocus(int direction) {
            super.onFocus(direction);
            invalidate();
        }

        protected void onUnfocus() {
            super.onUnfocus();
            invalidate();
        }

        protected void paint(Graphics g) {
            super.paint(g);   // text in the status colour
            if (isFocus()) {
                g.setColor(getTextColor());
                g.drawRoundRect(0, 0, getWidth(), getHeight() - 2 * PAD_V, 8, 8);
            }
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    // ScheduleRow - one line of the "times and alarms" list. Arabic name on
    // the right (tap it to switch that alarm on/off: green = on, red = off);
    // a "-", the current value and a "+" on the left. Every row uses the same
    // column positions so the list stays neatly aligned.
    //
    // Subclasses supply the value text, the +/- step and the on/off state.
    // (Those abstract methods are only called after construction, via sync().)
    // ═════════════════════════════════════════════════════════════════════════

    private abstract class ScheduleRow extends Manager {
        private final boolean          _toggleable;
        private final String           _labelAr;
        private final CustomColorLabel _name;
        private final CustomColorLabel _value;
        private final MiniStepButton   _minus;
        private final MiniStepButton   _plus;
        private int[] _rowPal;

        public ScheduleRow(String labelAr, boolean toggleable) {
            super(Field.USE_ALL_WIDTH);
            _toggleable = toggleable;
            _labelAr = labelAr;
            _rowPal = _pal;

            if (toggleable) {
                _name = new ToggleLabel(
                    labelAr, _pal[AdhanMainScreen.C_TEXT_PRIMARY], _fontLabel,
                    new Runnable() { public void run() { onNameTapped(); } });
            } else {
                _name = new CustomColorLabel(
                    labelAr, _pal[AdhanMainScreen.C_TEXT_PRIMARY], _fontLabel,
                    Field.NON_FOCUSABLE);
            }
            _value = new CustomColorLabel(
                "", _pal[AdhanMainScreen.C_ACCENT], _fontValue,
                Field.NON_FOCUSABLE);
            _minus = new MiniStepButton("-", _pal[AdhanMainScreen.C_TEXT_PRIMARY],
                new Runnable() { public void run() { onStep(-1); } });
            _plus = new MiniStepButton("+", _pal[AdhanMainScreen.C_TEXT_PRIMARY],
                new Runnable() { public void run() { onStep(+1); } });

            // Add order = left-to-right focus order on screen.
            add(_minus);
            add(_value);
            add(_plus);
            add(_name);
        }

        protected abstract String  valueText();
        protected abstract void    step(int dir);    // dir = -1 for "-", +1 for "+"
        protected abstract boolean isOn();
        protected abstract void    toggle();

        /** Re-reads the value text and the green/red state from AppSettings. */
        public void sync() {
            _value.setText(valueText());
            _name.setColor(_toggleable
                ? statusColor(isOn(), _rowPal)
                : _rowPal[AdhanMainScreen.C_TEXT_PRIMARY]);
            invalidate();
        }

        private void onNameTapped() {
            toggle();
            sync();
        }

        private void onStep(int dir) {
            step(dir);
            sync();
            _main.refresh();
        }

        public void updatePalette(int[] pal) {
            _rowPal = pal;
            _value.setColor(pal[AdhanMainScreen.C_ACCENT]);
            _minus.setColor(pal[AdhanMainScreen.C_TEXT_PRIMARY]);
            _plus.setColor(pal[AdhanMainScreen.C_TEXT_PRIMARY]);
            sync();   // also recolours the name for the new theme
        }

        protected void sublayout(int width, int height) {
            layoutChild(_minus, width, height);
            layoutChild(_value, width, height);
            layoutChild(_plus, width, height);

            int px = 20, py = 5, gap = 6;
            int nameTextW = _fontLabel.getAdvance(_labelAr);

            // The value sits in a fixed-width slot that fits the widest text
            // any row can show ("-1h55m", "-55 min", "+30"), so the "-" and
            // "+" buttons line up in every row.
            int slotW = Math.max(
                Math.max(_fontValue.getAdvance("-1h55m"), _fontValue.getAdvance("-55 min")),
                _fontValue.getAdvance("+30")) + 4;
            slotW = Math.max(slotW, _value.getWidth());

            // Safeguard for narrow screens / long names: never let the value
            // area run into the name - shrink it (but not below the text).
            int fixedLeft = px + _minus.getWidth() + gap + gap + _plus.getWidth();
            int avail = (width - px - nameTextW) - 8 - fixedLeft;
            if (slotW > avail) slotW = Math.max(avail, _value.getWidth());

            // Horizontal positions of the left cluster: "-"  [value]  "+".
            int minusX = px;
            int valueX = minusX + _minus.getWidth() + gap;
            int plusX  = valueX + slotW + gap;
            int clusterEnd = plusX + _plus.getWidth();

            // Name: a toggleable name takes the whole free area to the right
            // of the "+" button (big tap target, text right-aligned inside);
            // a plain name (Sunrise) is just the text at the right edge.
            int nameX;
            if (_toggleable) {
                nameX = clusterEnd + gap;
                layoutChild(_name, width - px - nameX, height);
            } else {
                layoutChild(_name, width, height);
                nameX = width - _name.getWidth() - px;
            }

            // Everything is centred vertically in one shared band.
            int contentH = Math.max(Math.max(_minus.getHeight(), _value.getHeight()),
                                    _name.getHeight());
            int top = py;
            setPositionChild(_minus, minusX, top + (contentH - _minus.getHeight()) / 2);
            setPositionChild(_value, valueX + (slotW - _value.getWidth()) / 2,
                                     top + (contentH - _value.getHeight()) / 2);
            setPositionChild(_plus,  plusX,  top + (contentH - _plus.getHeight()) / 2);
            setPositionChild(_name,  nameX,  top + (contentH - _name.getHeight()) / 2);

            setExtent(width, contentH + (py * 2) + 4);
        }

        protected void paint(Graphics g) {
            int cx = 10, cy = 3;
            int cw = getWidth() - 20, ch = getHeight() - 6;
            g.setColor(_rowPal[AdhanMainScreen.C_CARD]);
            g.fillRoundRect(cx, cy, cw, ch, 12, 12);
            super.paint(g);
            g.setColor(_rowPal[AdhanMainScreen.C_SEPARATOR]);
            g.drawLine(20, getHeight() - 1, getWidth() - 20, getHeight() - 1);
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    // CustomColorLabel - small local copy of the main screen's helper so
    // this screen doesn't depend on that class's private inner type.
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

        public int getTextColor() {
            return _color;
        }

        protected void paint(Graphics g) {
            g.setColor(_color);
            super.paint(g);
        }
    }
}
