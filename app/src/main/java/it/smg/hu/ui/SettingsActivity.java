package it.smg.hu.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.List;

import it.smg.hu.R;
import it.smg.hu.config.AppLocale;
import it.smg.hu.config.ODALog;
import it.smg.hu.config.Settings;
import it.smg.hu.config.WheelButton;
import it.smg.hu.manager.ConnectionManager;
import it.smg.hu.manager.HondaConnectManager;
import it.smg.hu.manager.HondaPlatform;
import it.smg.hu.manager.USBManager;
import it.smg.hu.util.SessionJournal;
import it.smg.libs.common.Log;

/** Settings as one list per section; every row is built from the preference it edits. */
public class SettingsActivity extends Activity {

    private static final String SECTION = "section";

    private enum Section {
        GENERAL(R.string.section_general, R.drawable.ic_general),
        CONNECTION(R.string.section_connection, R.drawable.ic_link),
        SCREEN(R.string.section_screen, R.drawable.ic_screen),
        CAR(R.string.section_car, R.drawable.ic_car),
        WHEEL(R.string.section_wheel, R.drawable.ic_wheel),
        DIAGNOSTICS(R.string.section_diagnostics, R.drawable.ic_diagnostics);

        final int title;
        final int icon;

        Section(int title, int icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private final Settings settings_ = Settings.instance();
    private Palette palette_;
    private Section section_ = Section.GENERAL;
    private LinearLayout rows_;
    private WheelButton learning_;
    private boolean wheelBound_;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLocale.apply(this);
        if (savedInstanceState != null) {
            section_ = Section.values()[savedInstanceState.getInt(SECTION)];
        }
        setContentView(R.layout.activity_settings);
        rows_ = findViewById(R.id.settingsRows);
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(SECTION, section_.ordinal());
    }

    @Override
    protected void onStop() {
        super.onStop();
        learning_ = null;
        bindWheel(false);
    }

    private void render() {
        palette_ = new Palette(getResources());
        findViewById(R.id.settingsRoot).setBackgroundColor(palette_.ground);

        LinearLayout nav = findViewById(R.id.settingsNav);
        nav.removeAllViews();
        addNavItem(nav, R.string.settings_back, R.drawable.ic_back, false, v -> finish());
        for (Section section : Section.values()) {
            addNavItem(nav, section.title, section.icon, section == section_, v -> {
                section_ = section;
                learning_ = null;
                findViewById(R.id.settingsScroll).scrollTo(0, 0);
                render();
            });
        }

        rows_.removeAllViews();
        switch (section_) {
            case GENERAL: general(); break;
            case CONNECTION: connection(); break;
            case SCREEN: screen(); break;
            case CAR: car(); break;
            case WHEEL: wheel(); break;
            case DIAGNOSTICS: diagnostics(); break;
        }
        bindWheel(section_ == Section.WHEEL);
    }

    private void general() {
        toggle(R.string.set_auto_start, R.string.set_auto_start_hint, settings_.connectivity,
                Settings.Connectivity.CONN_AUTO_START, Settings.Connectivity.CONN_AUTO_START_DEFAULT_VALUE, null);
        choice(R.string.set_language, 0, settings_.appearance, Settings.Appearance.LANGUAGE, AppLocale.AUTO,
                new String[]{AppLocale.AUTO, AppLocale.PORTUGUESE, AppLocale.ENGLISH},
                new String[]{getString(R.string.language_auto), "Português (Brasil)", "English"}, this::recreate);
        choice(R.string.set_theme, 0, settings_.appearance, Settings.Appearance.DARK_THEME,
                Settings.Appearance.DARK_THEME_DEFAULT_VALUE, new Boolean[]{false, true},
                getResources().getStringArray(R.array.theme_labels), null);
        header(R.string.group_background);
        toggle(R.string.set_navigation_popup, 0, settings_.video, Settings.Video.VIDEO_SHOW_NAVIGATION_NOTIFICATION,
                Settings.Video.VIDEO_SHOW_NAVIGATION_NOTIFICATION_DEFAULT_VALUE, null);
        toggle(R.string.set_media_popup, 0, settings_.video, Settings.Video.VIDEO_SHOW_MEDIA_NOTIFICATION,
                Settings.Video.VIDEO_SHOW_MEDIA_NOTIFICATION_DEFAULT_VALUE, null);
        toggle(R.string.set_badge, R.string.set_badge_hint, settings_.video, Settings.Video.VIDEO_SHOW_APP_BADGE,
                Settings.Video.VIDEO_SHOW_APP_BADGE_DEFAULT_VALUE, null);
    }

    private void connection() {
        action(R.string.set_usb_reconnect, R.string.set_usb_reconnect_hint, "", () -> {
            ConnectionManager.instance().autoStart().userRequested();
            USBManager.instance().recoverConnection();
            finish();
        });
        toggle(R.string.set_wifi, R.string.set_wifi_hint, settings_.advanced, Settings.Advanced.ADVANCED_ENABLE_WIFI,
                Settings.Advanced.ADVANCED_ENABLE_WIFI_DEFAULT_VALUE, null);
        header(R.string.group_bluetooth);
        toggle(R.string.set_a2dp, 0, settings_.connectivity, Settings.Connectivity.CONN_ENABLED_AD2P,
                Settings.Connectivity.CONN_ENABLED_AD2P_DEFAULT_VALUE, null);
        toggle(R.string.set_hfp, 0, settings_.connectivity, Settings.Connectivity.CONN_ENABLED_HFP,
                Settings.Connectivity.CONN_ENABLED_HFP_DEFAULT_VALUE, null);
    }

    private void screen() {
        note(R.string.set_next_session);
        choice(R.string.set_resolution, R.string.set_resolution_hint, settings_.video, Settings.Video.VIDEO_RESOLUTION,
                Settings.Video.VIDEO_RESOLUTION_DEFAULT_VALUE, values(R.array.video_resolution_values),
                getResources().getStringArray(R.array.video_resolution_labels), null);
        choice(R.string.set_fps, R.string.set_fps_hint, settings_.video, Settings.Video.VIDEO_FPS,
                Settings.Video.VIDEO_FPS_DEFAULT_VALUE, values(R.array.video_fps_values),
                getResources().getStringArray(R.array.video_fps_labels), null);
        number(R.string.set_dpi, R.string.set_dpi_hint, settings_.video, Settings.Video.VIDEO_DPI,
                Settings.Video.VIDEO_DPI_DEFAULT_VALUE);
        text(R.string.set_margin, R.string.set_margin_hint, settings_.video, Settings.Video.VIDEO_MARGIN,
                Settings.Video.VIDEO_MARGIN_DEFAULT_VALUE, "\\d+,\\d+", null);
        choice(R.string.set_map_theme, 0, settings_.video, Settings.Video.VIDEO_NIGHT_MODE,
                Settings.Video.VIDEO_NIGHT_MODE_DEFAULT_VALUE, new String[]{"DEVICE", "TIME/GPS", "DAY", "NIGHT"},
                getResources().getStringArray(R.array.map_theme_labels), null);
    }

    private void car() {
        note(R.string.set_next_session);
        toggle(R.string.set_left_drive, 0, settings_.car, Settings.Car.CAR_SETTINGS_LEFT_HAND_DRIVE,
                Settings.Car.CAR_SETTINGS_LEFT_HAND_DRIVE_DEFAULT_VALUE, null);
        toggle(R.string.set_hide_clock, 0, settings_.car, Settings.Car.CAR_SETTINGS_HIDE_CLOCK,
                Settings.Car.CAR_SETTINGS_HIDE_CLOCK_DEFAULT_VALUE, null);
        toggle(R.string.set_media_during_voice, 0, settings_.car, Settings.Car.CAR_SETTINGS_PLAY_MEDIA_DURING_VR,
                Settings.Car.CAR_SETTINGS_PLAY_MEDIA_DURING_VR_DEFAULT_VALUE, null);
        header(R.string.group_identity);
        identity(R.string.set_hu_name, Settings.Car.CAR_SETTINGS_HU_NAME, Settings.Car.CAR_SETTINGS_HU_NAME_DEFAULT_VALUE);
        identity(R.string.set_model, Settings.Car.CAR_SETTINGS_MODEL, Settings.Car.CAR_SETTINGS_MODEL_DEFAULT_VALUE);
        identity(R.string.set_year, Settings.Car.CAR_SETTINGS_YEAR, Settings.Car.CAR_SETTINGS_YEAR_DEFAULT_VALUE);
        identity(R.string.set_hu_make, Settings.Car.CAR_SETTINGS_HU_MAKE, Settings.Car.CAR_SETTINGS_HU_MAKE_DEFAULT_VALUE);
        identity(R.string.set_hu_model, Settings.Car.CAR_SETTINGS_HU_MODEL, Settings.Car.CAR_SETTINGS_HU_MODEL_DEFAULT_VALUE);
        identity(R.string.set_sw_build, Settings.Car.CAR_SETTINGS_SW_BUILD, Settings.Car.CAR_SETTINGS_SW_BUILD_DEFAULT_VALUE);
        identity(R.string.set_sw_version, Settings.Car.CAR_SETTINGS_SW_VERSION, Settings.Car.CAR_SETTINGS_SW_VERSION_DEFAULT_VALUE);
    }

    private void identity(int title, String key, String defaultValue) {
        text(title, 0, settings_.car, key, defaultValue, ".+", null);
    }

    private void wheel() {
        if (!HondaPlatform.isAvailable()) {
            note(R.string.set_honda_missing);
        }
        Integer[] actions = values(R.array.keymap_btn_values);
        String[] labels = getResources().getStringArray(R.array.keymap_btn_labels);
        header(R.string.group_wheel_actions);
        for (WheelButton button : WheelButton.values()) {
            choice(button.label, 0, settings_.keymap, button.actionKey, button.defaultAction, actions, labels, null);
        }
        header(R.string.group_wheel_codes);
        for (WheelButton button : WheelButton.values()) {
            boolean learning = learning_ == button;
            String code = button.code() == WheelButton.NOT_ASSIGNED
                    ? getString(R.string.wheel_unassigned) : String.valueOf(button.code());
            action(button.label, learning ? R.string.wheel_press_now : 0, learning ? "" : code, () -> {
                learning_ = learning ? null : button;
                renderInPlace();
            });
        }
        action(R.string.wheel_restore, R.string.wheel_restore_hint, "", () -> {
            for (WheelButton button : WheelButton.values()) {
                settings_.keymap.set(button.codeKey, button.defaultCode);
                settings_.keymap.set(button.actionKey, button.defaultAction);
            }
            renderInPlace();
        });

        header(R.string.group_honda);
        toggle(R.string.set_honda, R.string.set_honda_hint, settings_.advanced,
                Settings.Advanced.ADVANCED_ENABLE_HONDA_INTEGRATION,
                Settings.Advanced.ADVANCED_ENABLE_HONDA_INTEGRATION_DEFAULT_VALUE, () -> {
                    if (settings_.advanced.hondaIntegrationEnabled() && HondaConnectManager.instance() == null) {
                        HondaConnectManager.init(getApplicationContext());
                    }
                });
        toggle(R.string.set_honda_mic, 0, settings_.advanced, Settings.Advanced.ADVANCED_ENABLE_HONDA_MIC_VR,
                Settings.Advanced.ADVANCED_ENABLE_HONDA_MIC_VR_DEFAULT_VALUE, null);
        toggle(R.string.set_bt_mic, 0, settings_.advanced, Settings.Advanced.ADVANCED_USE_BT_MIC_VR,
                Settings.Advanced.ADVANCED_USE_BT_MIC_VR_DEFAULT_VALUE, null);
        toggle(R.string.set_imid, 0, settings_.advanced, Settings.Advanced.ADVANCED_ENABLE_HONDA_IMID,
                Settings.Advanced.ADVANCED_ENABLE_HONDA_IMID_DEFAULT_VALUE, null);
        number(R.string.set_idx_audio, R.string.set_idx_hint, settings_.advanced,
                Settings.Advanced.ADVANCED_MODEMGRAUDIOVIDEO_IDX, Settings.Advanced.ADVANCED_MODEMGRAUDIOVIDEO_IDX_DEFAULT_VALUE);
        number(R.string.set_idx_video, R.string.set_idx_hint, settings_.advanced,
                Settings.Advanced.ADVANCED_MODEMGRVIDEO_IDX, Settings.Advanced.ADVANCED_MODEMGRVIDEO_IDX_DEFAULT_VALUE);
        number(R.string.set_idx_wheel, R.string.set_idx_hint, settings_.advanced,
                Settings.Advanced.ADVANCED_SW_IDX, Settings.Advanced.ADVANCED_SW_IDX_DEFAULT_VALUE);
    }

    private void diagnostics() {
        row(getString(R.string.app_name), "Android " + android.os.Build.VERSION.RELEASE + ", " + android.os.Build.MODEL,
                version(), null);
        if (SessionJournal.rebootedDuring() != null) {
            row(getString(R.string.journal_reboot), SessionJournal.rebootedDuring(), "", null);
        }
        header(R.string.group_journal);
        List<String> lines = SessionJournal.read();
        StringBuilder text = new StringBuilder();
        for (int i = lines.size() - 1; i >= Math.max(0, lines.size() - 25); i--) {
            text.append(lines.get(i)).append('\n');
        }
        TextView journal = new TextView(this);
        journal.setText(text);
        journal.setTextColor(palette_.textSoft);
        journal.setTypeface(Typeface.MONOSPACE);
        journal.setTextSize(13);
        journal.setPadding(dp(12), dp(4), dp(12), dp(12));
        rows_.addView(journal);
        header(R.string.group_log);
        toggle(R.string.set_log, R.string.set_log_hint, settings_.advanced, Settings.Advanced.ADVANCED_ENABLED_DEBUG,
                Settings.Advanced.ADVANCED_ENABLED_DEBUG_DEFAULT_VALUE, Log::reload);
        if (settings_.advanced.enabledDebug()) {
            File file = ((ODALog) Log.instance()).logFile();
            row(getString(file == null ? R.string.log_no_stick : R.string.log_writing),
                    file == null ? getString(R.string.log_no_stick_hint) : file.getPath(), "", null);
        }
        text(R.string.set_log_dir, 0, settings_.advanced, Settings.Advanced.ADVANCED_LOG_DIR,
                Settings.Advanced.ADVANCED_LOG_DIR_DEFAULT_VALUE, "/.+", Log::reload);
        choice(R.string.set_log_level, 0, settings_.advanced, Settings.Advanced.ADVANCED_LOG_LEVEL,
                Settings.Advanced.ADVANCED_LOG_LEVEL_DEFAULT_VALUE, values(R.array.loglevel_values),
                getResources().getStringArray(R.array.loglevel_labels),
                () -> Log.setLogLevel(settings_.advanced.logLevel()));
        toggle(R.string.set_log_protocol, R.string.set_log_protocol_hint, settings_.advanced,
                Settings.Advanced.ADVANCED_LOG_PROTOCOL, Settings.Advanced.ADVANCED_LOG_PROTOCOL_DEFAULT_VALUE,
                () -> Log.setLogProtocol(settings_.advanced.logProtocol()));
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private void toggle(int title, int hint, Settings.Base store, String key, boolean defaultValue, Runnable changed) {
        boolean value = store.get(key, defaultValue);
        View view = row(getString(title), hint == 0 ? null : getString(hint), "", () -> {
            store.set(key, !value);
            applied(changed);
        });
        CheckBox box = view.findViewById(R.id.rowSwitch);
        box.setVisibility(View.VISIBLE);
        box.setChecked(value);
    }

    private <T> void choice(int title, int hint, Settings.Base store, String key, T defaultValue,
                            T[] values, String[] labels, Runnable changed) {
        Object current = read(store, key, defaultValue);
        int selected = -1;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                selected = i;
            }
        }
        int checked = selected;
        row(getString(title), hint == 0 ? null : getString(hint),
                checked < 0 ? String.valueOf(current) : labels[checked],
                () -> dialog(title).setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    write(store, key, values[which]);
                    applied(changed);
                }).show());
    }

    private void number(int title, int hint, Settings.Base store, String key, int defaultValue) {
        int value = store.get(key, defaultValue);
        edit(title, hint, String.valueOf(value), InputType.TYPE_CLASS_NUMBER, "\\d{1,6}",
                entered -> store.set(key, Integer.parseInt(entered)), null);
    }

    private void text(int title, int hint, Settings.Base store, String key, String defaultValue, String pattern,
                      Runnable changed) {
        edit(title, hint, store.get(key, defaultValue), InputType.TYPE_CLASS_TEXT, pattern,
                entered -> store.set(key, entered), changed);
    }

    private interface Entered {
        void save(String value);
    }

    private void edit(int title, int hint, String value, int inputType, String pattern, Entered entered, Runnable changed) {
        row(getString(title), hint == 0 ? null : getString(hint), value, () -> {
            EditText field = new EditText(this);
            field.setInputType(inputType);
            field.setText(value);
            field.setSelection(value.length());
            AlertDialog dialog = dialog(title).setView(field)
                    .setPositiveButton(android.R.string.ok, null).create();
            dialog.show();
            // Set after show() so an invalid value keeps the dialog open.
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String result = field.getText().toString().trim();
                if (!result.matches(pattern)) {
                    field.setError(getString(R.string.settings_invalid));
                    return;
                }
                dialog.dismiss();
                entered.save(result);
                applied(changed);
            });
        });
    }

    private void action(int title, int hint, String value, Runnable run) {
        row(getString(title), hint == 0 ? null : getString(hint), value, run);
    }

    private View row(String title, String summary, String value, Runnable click) {
        View view = getLayoutInflater().inflate(R.layout.settings_row, rows_, false);
        TextView rowTitle = view.findViewById(R.id.rowTitle);
        rowTitle.setText(title);
        rowTitle.setTextColor(palette_.text);
        TextView rowSummary = view.findViewById(R.id.rowSummary);
        rowSummary.setText(summary);
        rowSummary.setTextColor(palette_.textSoft);
        rowSummary.setVisibility(summary == null ? View.GONE : View.VISIBLE);
        TextView rowValue = view.findViewById(R.id.rowValue);
        rowValue.setText(value);
        rowValue.setTextColor(palette_.text);
        rowValue.setVisibility(value.length() == 0 ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.rowSwitch).setVisibility(View.GONE);
        int left = view.getPaddingLeft();
        int top = view.getPaddingTop();
        view.setBackgroundDrawable(palette_.button(palette_.card, click == null ? palette_.card : palette_.pressed));
        view.setPadding(left, top, left, top);
        if (click != null) {
            view.setOnClickListener(v -> click.run());
        }
        ((ViewGroup.MarginLayoutParams) view.getLayoutParams()).bottomMargin = dp(6);
        rows_.addView(view);
        return view;
    }

    private void header(int title) {
        TextView view = label(getString(title), palette_.text);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(dp(12), dp(18), dp(12), dp(6));
    }

    private void note(int text) {
        label(getString(text), palette_.textSoft).setPadding(dp(12), dp(4), dp(12), dp(8));
    }

    private TextView label(String text, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.row_summary));
        rows_.addView(view);
        return view;
    }

    private void addNavItem(LinearLayout nav, int title, int icon, boolean selected, View.OnClickListener click) {
        View view = getLayoutInflater().inflate(R.layout.settings_nav_item, nav, false);
        int ink = selected ? palette_.ink(palette_.blue) : palette_.text;
        view.setBackgroundDrawable(palette_.button(selected ? palette_.blue : Color.TRANSPARENT, palette_.pressed));
        view.setPadding(dp(10), 0, dp(8), 0);
        view.setSelected(selected);
        ImageView navIcon = view.findViewById(R.id.navIcon);
        navIcon.setImageResource(icon);
        navIcon.setColorFilter(ink);
        TextView navLabel = view.findViewById(R.id.navLabel);
        navLabel.setText(title);
        navLabel.setTextColor(ink);
        view.setOnClickListener(click);
        nav.addView(view);
    }

    private AlertDialog.Builder dialog(int title) {
        return new AlertDialog.Builder(this, palette_.night ? AlertDialog.THEME_HOLO_DARK : AlertDialog.THEME_HOLO_LIGHT)
                .setTitle(title).setNegativeButton(android.R.string.cancel, null);
    }

    private void applied(Runnable changed) {
        if (changed != null) {
            changed.run();
        }
        renderInPlace();
    }

    /** Rebuilds the rows without moving the list under the driver's finger. */
    private void renderInPlace() {
        View scroll = findViewById(R.id.settingsScroll);
        int position = scroll.getScrollY();
        render();
        scroll.post(() -> scroll.scrollTo(0, position));
    }

    private Integer[] values(int array) {
        int[] source = getResources().getIntArray(array);
        Integer[] values = new Integer[source.length];
        for (int i = 0; i < source.length; i++) {
            values[i] = source[i];
        }
        return values;
    }

    private static Object read(Settings.Base store, String key, Object defaultValue) {
        if (defaultValue instanceof Integer) {
            return store.get(key, (int) (Integer) defaultValue);
        } else if (defaultValue instanceof Boolean) {
            return store.get(key, (boolean) (Boolean) defaultValue);
        }
        return store.get(key, (String) defaultValue);
    }

    private static void write(Settings.Base store, String key, Object value) {
        if (value instanceof Integer) {
            store.set(key, (int) (Integer) value);
        } else if (value instanceof Boolean) {
            store.set(key, (boolean) (Boolean) value);
        } else {
            store.set(key, (String) value);
        }
    }

    /** Honda only delivers the steering keys to the app that holds the audio source. */
    private void bindWheel(boolean bind) {
        HondaConnectManager honda = settings_.advanced.hondaIntegrationEnabled() ? HondaConnectManager.instance() : null;
        if (bind == wheelBound_ || honda == null) {
            return;
        }
        wheelBound_ = bind;
        if (bind) {
            honda.initialize();
            honda.initAudioBinding();
            honda.requestAudioFocus();
        } else {
            honda.endAudioBinding();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (learning_ != null && keyCode != KeyEvent.KEYCODE_BACK) {
            settings_.keymap.set(learning_.codeKey, keyCode);
            learning_ = null;
            renderInPlace();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
