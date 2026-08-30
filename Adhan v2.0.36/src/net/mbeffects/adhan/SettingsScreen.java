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
    private SettingsRow _rowPreFajr;
    private CustomColorLabel _offsetSectionLabel;
    private PrayerOffsetRow[] _offsetRows; // Fajr, Dhuhr, Asr, Maghrib, Isha
    private SettingsRow _rowStop;
    private SettingsRow _rowRefresh;
    private SettingsRow _rowBackground;
    private SettingsRow _rowAbout;

    // Indices into PrayerCalculator's 6-slot result (skips Sunrise=1).
    private static final int[] OFFSET_PRAYER_INDEX = { 0, 2, 3, 4, 5 };
    private static final String[] OFFSET_PRAYER_LABEL_AR = {
        "الفجر", "الظهر", "العصر", "المغرب", "العشاء"
    };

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
            _fontTitle  = base.derive(Font.BOLD,  20);
            _fontLabel  = base.derive(Font.BOLD,  22);
            _fontValue  = base.derive(Font.PLAIN, 18);
            _fontFooter = base.derive(Font.PLAIN, 14);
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

        _rowPreFajr = new SettingsRow("منبه ما قبل الفجر", preFajrValue()) {
            public void onActivate() {
                AppSettings.cyclePreFajrSelection();
                _main.refresh();
                refreshAll();
            }
        };
        add(_rowPreFajr);

        _offsetSectionLabel = new CustomColorLabel(
            "ضبط دقيق لأوقات الصلاة (دقائق)",
            _pal[AdhanMainScreen.C_TEXT_MUTED], _fontFooter,
            DrawStyle.RIGHT | Field.FIELD_RIGHT | Field.USE_ALL_WIDTH);
        _offsetSectionLabel.setPadding(14, 20, 4, 20);
        add(_offsetSectionLabel);

        _offsetRows = new PrayerOffsetRow[OFFSET_PRAYER_INDEX.length];
        for (int i = 0; i < OFFSET_PRAYER_INDEX.length; i++) {
            PrayerOffsetRow row = new PrayerOffsetRow(
                OFFSET_PRAYER_INDEX[i], OFFSET_PRAYER_LABEL_AR[i]);
            _offsetRows[i] = row;
            add(row);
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
        _rowPreFajr.updateValue(preFajrValue());

        _rowTheme.updatePalette(_pal);
        _rowTimezone.updatePalette(_pal);
        _rowSound.updatePalette(_pal);
        _rowPreFajr.updatePalette(_pal);
        _offsetSectionLabel.setColor(_pal[AdhanMainScreen.C_TEXT_MUTED]);
        for (int i = 0; i < _offsetRows.length; i++) {
            _offsetRows[i].updatePalette(_pal);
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

    private String preFajrValue() {
        int sel = AppSettings.getPreFajrSelectionIndex();
        if (sel <= 0) return "متوقف";
        int minutes = AppSettings.PRE_FAJR_OFFSETS_MIN[sel - 1];
        return AppSettings.formatOffsetMinutes(minutes) + " قبل الفجر";
    }

    private void showAbout() {
    	 Dialog.alert(
    	            "Adhan\n"
    	          + "Dev: Mohamed BOURI\n"
    	          + "City: OuedZem\n"
    	          + "first Re: 04/04/2026\n"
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
            int px = 20, py = 8;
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
    // PrayerOffsetRow. Responds to trackpad click and touchscreen tap.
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
    // PrayerOffsetRow - Arabic prayer name on the right; a "-", the current
    // offset in minutes, and a "+" stepper cluster on the left. Adjusting
    // calls back into the main screen so the prayer list re-renders live.
    // ═════════════════════════════════════════════════════════════════════════

    private class PrayerOffsetRow extends Manager {
        private final int _prayerIndex;
        private final CustomColorLabel _label;
        private final CustomColorLabel _value;
        private final MiniStepButton   _minus;
        private final MiniStepButton   _plus;
        private int[] _rowPal;

        public PrayerOffsetRow(int prayerIndex, String labelAr) {
            super(Field.USE_ALL_WIDTH);
            _prayerIndex = prayerIndex;
            _rowPal = _pal;

            _label = new CustomColorLabel(
                labelAr, _pal[AdhanMainScreen.C_TEXT_PRIMARY], _fontLabel,
                Field.NON_FOCUSABLE);
            _value = new CustomColorLabel(
                valueText(), _pal[AdhanMainScreen.C_ACCENT], _fontValue,
                Field.NON_FOCUSABLE);
            _minus = new MiniStepButton("-", _pal[AdhanMainScreen.C_TEXT_PRIMARY],
                new Runnable() { public void run() { adjust(-1); } });
            _plus = new MiniStepButton("+", _pal[AdhanMainScreen.C_TEXT_PRIMARY],
                new Runnable() { public void run() { adjust(+1); } });

            add(_minus);
            add(_value);
            add(_plus);
            add(_label);
        }

        private void adjust(int delta) {
            AppSettings.adjustPrayerOffset(_prayerIndex, delta);
            _value.setText(valueText());
            _main.refresh();
            invalidate();
        }

        private String valueText() {
            return AppSettings.formatPrayerOffset(_prayerIndex);
        }

        public void updatePalette(int[] pal) {
            _rowPal = pal;
            _label.setColor(pal[AdhanMainScreen.C_TEXT_PRIMARY]);
            _value.setColor(pal[AdhanMainScreen.C_ACCENT]);
            _minus.setColor(pal[AdhanMainScreen.C_TEXT_PRIMARY]);
            _plus.setColor(pal[AdhanMainScreen.C_TEXT_PRIMARY]);
            invalidate();
        }

        protected void sublayout(int width, int height) {
            layoutChild(_minus, width, height);
            layoutChild(_value, width, height);
            layoutChild(_plus, width, height);
            layoutChild(_label, width, height);

            int px = 20, py = 5, gap = 6;
            int x = px;
            int stepperTopPad = py + (Math.max(_minus.getHeight(), _value.getHeight()) - _minus.getHeight()) / 2;
            int valueTopPad   = py + (Math.max(_minus.getHeight(), _value.getHeight()) - _value.getHeight()) / 2;

            setPositionChild(_minus, x, stepperTopPad);
            x += _minus.getWidth() + gap;
            setPositionChild(_value, x, valueTopPad);
            x += _value.getWidth() + gap;
            setPositionChild(_plus, x, stepperTopPad);

            int labelTopPad = py + (Math.max(_minus.getHeight(), _label.getHeight()) - _label.getHeight()) / 2;
            setPositionChild(_label, width - _label.getWidth() - px, labelTopPad);

            int rowH = Math.max(_minus.getHeight(), _label.getHeight()) + (py * 2) + 4;
            setExtent(width, rowH);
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

        protected void paint(Graphics g) {
            g.setColor(_color);
            super.paint(g);
        }
    }
}