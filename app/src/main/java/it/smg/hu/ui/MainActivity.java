package it.smg.hu.ui;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import it.smg.hu.R;
import it.smg.hu.config.AppLocale;
import it.smg.hu.config.Settings;
import it.smg.hu.manager.ConnectionManager;
import it.smg.hu.manager.ConnectionState;
import it.smg.hu.manager.USBManager;
import it.smg.hu.manager.WIFIManager;
import it.smg.hu.service.ODAService;
import it.smg.hu.ui.notification.AppBadge;
import it.smg.hu.ui.notification.NotificationFactory;

/** Home screen: one road sign whose colour is the connection state, with the one action that fits it. */
public class MainActivity extends Activity {

    private static boolean isActive_;

    private Palette palette_;
    private String language_;

    private final BroadcastReceiver wifiReceiver_ = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            WIFIManager.instance().checkNetwork();
        }
    };

    private final BroadcastReceiver stateReceiver_ = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            render();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLocale.apply(this);
        language_ = Settings.instance().appearance.language();
        setContentView(R.layout.activity_main);

        findViewById(R.id.primaryBtn).setOnClickListener(v -> runPrimaryAction());
        findViewById(R.id.settingsBtn).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.themeBtn).setOnClickListener(v -> {
            Settings.instance().appearance.darkTheme(!palette_.night);
            render();
        });
        findViewById(R.id.exitBtn).setOnClickListener(v -> exitApplication());
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!language_.equals(Settings.instance().appearance.language())) {
            recreate();
            return;
        }
        isActive_ = true;
        registerReceiver(wifiReceiver_, new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION));
        LocalBroadcastManager.getInstance(this).registerReceiver(stateReceiver_,
                new IntentFilter(ConnectionManager.ACTION_STATE_CHANGED));
        if (AppBadge.instance() != null) {
            AppBadge.instance().dismiss();
        }
        NotificationFactory.instance().dismissAll();
        USBManager.instance().rescanAttachedDevices();
        WIFIManager.instance().checkNetwork();
        render();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (isActive_) {
            isActive_ = false;
            unregisterReceiver(wifiReceiver_);
            LocalBroadcastManager.getInstance(this).unregisterReceiver(stateReceiver_);
        }
    }

    public static boolean isActive() {
        return isActive_;
    }

    private void runPrimaryAction() {
        ConnectionManager connection = ConnectionManager.instance();
        if (connection.state() == ConnectionState.ACTIVE) {
            // The projection is alive behind this screen, so it only has to come back.
            startActivity(new Intent(this, PlayerActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            return;
        }
        connection.autoStart().userRequested();
        if (ODAService.MODE_WIFI.equals(connection.mode())) {
            if (connection.state() == ConnectionState.ERROR) {
                connection.transportAvailable(ODAService.MODE_WIFI, connection.lastMessage());
            }
            PlayerActivity.launch(this, ODAService.MODE_WIFI);
        } else if (USBManager.instance().aoapDevice() == null
                || !PlayerActivity.launch(this, ODAService.MODE_USB)) {
            // Opens by itself as soon as the phone is ready.
            USBManager.instance().recoverConnection();
        }
    }

    private void render() {
        palette_ = new Palette(getResources());
        ConnectionManager connection = ConnectionManager.instance();
        boolean autoStart = Settings.instance().connectivity.autoStart();

        findViewById(R.id.homeRoot).setBackgroundColor(palette_.ground);
        renderRail(R.id.settingsBtn, R.id.settingsIcon, R.id.settingsLabel, R.drawable.ic_settings, R.string.settings);
        renderRail(R.id.themeBtn, R.id.themeIcon, R.id.themeLabel,
                palette_.night ? R.drawable.ic_day : R.drawable.ic_night,
                palette_.night ? R.string.theme_to_day : R.string.theme_to_night);
        renderRail(R.id.exitBtn, R.id.exitIcon, R.id.exitLabel, R.drawable.ic_exit, R.string.exit);

        switch (connection.state()) {
            case PERMISSION_PENDING:
                renderSign(palette_.yellow, R.drawable.ic_warning, R.string.home_permission_title,
                        getString(R.string.home_permission_detail), R.string.home_permission_action, false);
                break;
            case AOAP_SWITCHING:
            case CONNECTING:
                renderSign(palette_.blue, R.drawable.ic_link, R.string.home_connecting_title,
                        getString(R.string.home_connecting_detail), 0, true);
                break;
            case DISCONNECTING:
                renderSign(palette_.blue, R.drawable.ic_link, R.string.home_stopping_title,
                        getString(R.string.home_stopping_detail), 0, true);
                break;
            case ACTIVE:
                renderSign(palette_.green, R.drawable.ic_ready, R.string.home_active_title,
                        getString(R.string.home_active_detail), R.string.home_active_action, false);
                break;
            case ERROR:
                renderSign(palette_.red, R.drawable.ic_warning, R.string.home_error_title,
                        connection.lastMessage(), R.string.home_error_action, false);
                break;
            case EXITED:
                renderSign(palette_.blue, R.drawable.ic_phone, R.string.home_exited_title,
                        getString(R.string.home_exited_detail), R.string.home_start, false);
                break;
            case IDLE:
            default:
                if (connection.mode() == null) {
                    renderSign(palette_.blue, R.drawable.ic_phone, R.string.home_waiting_title,
                            getString(autoStart ? R.string.home_waiting_auto : R.string.home_waiting_manual), 0, false);
                } else {
                    renderSign(palette_.green, R.drawable.ic_phone, R.string.home_ready_title,
                            getString(R.string.home_ready_detail), R.string.home_start, false);
                }
                break;
        }
    }

    private void renderSign(int color, int icon, int title, String detail, int action, boolean moving) {
        int ink = palette_.ink(color);
        View sign = findViewById(R.id.sign);
        // setBackgroundDrawable() drops the padding set in the layout.
        int padding = getResources().getDimensionPixelSize(R.dimen.sign_padding);
        sign.setBackgroundDrawable(palette_.sign(color));
        sign.setPadding(padding, padding, padding, padding);

        ImageView signIcon = findViewById(R.id.signIcon);
        signIcon.setImageResource(icon);
        signIcon.setColorFilter(ink);
        TextView statusTitle = findViewById(R.id.statusTitle);
        statusTitle.setText(title);
        statusTitle.setTextColor(ink);
        TextView statusDetail = findViewById(R.id.statusDetail);
        statusDetail.setText(detail);
        statusDetail.setTextColor(ink);
        ((LaneView) findViewById(R.id.lane)).show(moving, ink);

        Button primary = findViewById(R.id.primaryBtn);
        primary.setVisibility(action == 0 ? View.GONE : View.VISIBLE);
        if (action != 0) {
            primary.setText(action);
            primary.setTextColor(color);
            primary.setBackgroundDrawable(palette_.button(ink, palette_.pressed));
        }
    }

    private void renderRail(int buttonId, int iconId, int labelId, int icon, int label) {
        findViewById(buttonId).setBackgroundDrawable(palette_.button(palette_.card, palette_.pressed));
        ImageView image = findViewById(iconId);
        image.setImageResource(icon);
        image.setColorFilter(palette_.text);
        TextView text = findViewById(labelId);
        text.setText(label);
        text.setTextColor(palette_.text);
    }

    private void exitApplication() {
        ConnectionManager.instance().userExited(getString(R.string.connection_user_stopped));
        finish();
        ODAService.exitProcess(getApplicationContext());
    }

    @Override
    public void onBackPressed() {
        // Hides the app and keeps it ready to open when the phone is plugged in.
        moveTaskToBack(true);
    }
}
