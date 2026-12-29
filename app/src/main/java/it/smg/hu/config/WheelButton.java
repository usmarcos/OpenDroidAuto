package it.smg.hu.config;

import it.smg.hu.R;

/** Steering wheel buttons: the key code each one sends and the Android Auto action it triggers. */
public enum WheelButton {
    LEFT(Settings.Keymap.KEYMAP_BTN_LEFT, R.string.wheel_left, -65532, Settings.Keymap.KEYMAP_BTN_LEFT_DEFAULT_VALUE),
    RIGHT(Settings.Keymap.KEYMAP_BTN_RIGHT, R.string.wheel_right, -65533, Settings.Keymap.KEYMAP_BTN_RIGHT_DEFAULT_VALUE),
    SOURCE(Settings.Keymap.KEYMAP_BTN_SOURCE, R.string.wheel_source, -65531, Settings.Keymap.KEYMAP_BTN_SOURCE_DEFAULT_VALUE),
    PLUS(Settings.Keymap.KEYMAP_BTN_PLUS, R.string.wheel_plus, -65535, Settings.Keymap.KEYMAP_BTN_PLUS_DEFAULT_VALUE),
    MINUS(Settings.Keymap.KEYMAP_BTN_MINUS, R.string.wheel_minus, -65534, Settings.Keymap.KEYMAP_BTN_MINUS_DEFAULT_VALUE),
    TALK(Settings.Keymap.KEYMAP_BTN_TALK, R.string.wheel_talk, -65526, Settings.Keymap.KEYMAP_BTN_TALK_DEFAULT_VALUE);

    public static final int NOT_ASSIGNED = -1;

    public final String actionKey;
    public final String codeKey;
    public final int label;
    public final int defaultCode;
    public final int defaultAction;

    WheelButton(String key, int label, int defaultCode, int defaultAction) {
        this.actionKey = key;
        this.codeKey = key + "_code";
        this.label = label;
        this.defaultCode = defaultCode;
        this.defaultAction = defaultAction;
    }

    public int code() {
        return stored(codeKey, defaultCode);
    }

    public int action() {
        return stored(actionKey, defaultAction);
    }

    /** Zero is how older versions stored "never set". */
    private static int stored(String key, int defaultValue) {
        int value = Settings.instance().keymap.get(key, defaultValue);
        return value == 0 ? defaultValue : value;
    }
}
