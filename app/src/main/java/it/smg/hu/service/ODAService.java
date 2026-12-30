package it.smg.hu.service;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.view.SurfaceView;

import androidx.annotation.Keep;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import it.smg.hu.R;
import it.smg.hu.config.Settings;
import it.smg.hu.manager.AutoStartPolicy;
import it.smg.hu.manager.ConnectionManager;
import it.smg.hu.manager.HondaConnectManager;
import it.smg.hu.manager.USBManager;
import it.smg.hu.manager.WIFIManager;
import it.smg.hu.projection.InputDevice;
import it.smg.hu.ui.notification.NotificationFactory;
import it.smg.hu.util.SessionJournal;
import it.smg.libs.aasdk.service.AndroidAutoEntity;
import it.smg.libs.aasdk.service.IAndroidAutoEntityEventHandler;
import it.smg.libs.aasdk.tcp.TCPConnectException;
import it.smg.libs.aasdk.tcp.TCPEndpoint;
import it.smg.libs.aasdk.usb.LibUsbDevice;
import it.smg.libs.common.Log;

public class ODAService extends Service implements IAndroidAutoEntityEventHandler {

    public static final String STOP_ACTION = "it.smg.hu.service.ODAService.STOP_ACTION";
    public static final String STOP_VIDEO_INDICATION = "it.smg.hu.service.ODAService.STOP_VIDEO_INDICATION";

    public static final String MODE_USB = "modeUSB";
    public static final String MODE_WIFI = "modeWifi";

    private static final String TAG = "ODAService";
    private static final long SHUTDOWN_TIMEOUT_MS = 2000L;
    private static final long EXIT_TIMEOUT_MS = 6000L;
    private static final long MEMORY_RECORD_MS = 5 * 60 * 1000L;

    /** Changed on the main thread only. Static because a teardown can outlive the service instance. */
    private static volatile Session session_;
    private static Handler sessionHandler_;

    private static final class Session {
        final String mode;
        final long openedAt = SystemClock.elapsedRealtime();
        // Session thread only.
        AndroidAutoEntity entity;
        LibUsbDevice usbDevice;
        // Main thread only.
        boolean ready;
        boolean closing;
        boolean userAsked;

        Session(String mode) {
            this.mode = mode;
        }
    }

    private final IBinder binder_ = new ServiceBinder();
    private final Handler mainHandler_ = new Handler(Looper.getMainLooper());

    private LocalBroadcastManager localBroadcastManager_;
    private USBManager usbManager_;
    private WIFIManager wifiManager_;

    private final Runnable shutdownTimeout_ = () -> {
        if (Log.isWarn()) Log.w(TAG, "graceful shutdown timed out; forcing teardown");
        closeByUser(session_);
    };

    private final Runnable recordMemory_ = new Runnable() {
        @Override
        public void run() {
            SessionJournal.recordMemory("session running");
            sessionHandler_.postDelayed(this, MEMORY_RECORD_MS);
        }
    };

    private final BroadcastReceiver unplugReceiver_ = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Session session = session_;
            if (session != null && MODE_USB.equals(session.mode)) {
                close(session);
            }
        }
    };

    /** True from the moment a session starts opening until its native side is completely gone. */
    public static boolean isSessionOpen() {
        return session_ != null;
    }

    /** Ends the process only after the session released USB, audio and the video decoder. */
    public static void exitProcess(Context context) {
        context.stopService(new Intent(context, ODAService.class));
        new Thread(() -> {
            long deadline = SystemClock.elapsedRealtime() + EXIT_TIMEOUT_MS;
            do {
                SystemClock.sleep(250);
            } while (isSessionOpen() && SystemClock.elapsedRealtime() < deadline);
            SessionJournal.record("app exit");
            android.os.Process.killProcess(android.os.Process.myPid());
        }, "ODA-app-exit").start();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (Log.isInfo()) Log.i(TAG, "create");
        if (sessionHandler_ == null) {
            // One thread opens and tears down every native session, so two can never
            // overlap and the slow native joins never block the interface.
            HandlerThread thread = new HandlerThread("ODA-session");
            thread.start();
            sessionHandler_ = new Handler(thread.getLooper());
        }
        usbManager_ = USBManager.instance();
        wifiManager_ = WIFIManager.instance();
        localBroadcastManager_ = LocalBroadcastManager.getInstance(this);
        localBroadcastManager_.registerReceiver(unplugReceiver_, new IntentFilter(USBManager.DETACH_AOAP_DEVICE));
    }

    /** Returns false when a previous session is still being released. */
    public boolean start(String mode, SurfaceView surfaceView, InputDevice.OnKeyHolder keyHolder) {
        if (session_ != null) {
            if (Log.isWarn()) Log.w(TAG, "start ignored: previous session still active or shutting down");
            return false;
        }
        Session session = new Session(mode);
        session_ = session;
        ConnectionManager.instance().autoStart().sessionOpened();
        ConnectionManager.instance().connecting(mode, getString(MODE_USB.equals(mode)
                ? R.string.connection_usb_connecting : R.string.connection_wifi_connecting));
        sessionHandler_.post(() -> open(session, surfaceView, keyHolder));
        return true;
    }

    private void open(Session session, SurfaceView surfaceView, InputDevice.OnKeyHolder keyHolder) {
        SessionJournal.recordMemory("session opening " + session.mode);
        String error;
        try {
            if (MODE_USB.equals(session.mode)) {
                error = openUsb(session, surfaceView, keyHolder);
            } else {
                error = openWifi(session, surfaceView, keyHolder);
            }
            if (error == null) {
                session.entity.start(this);
                sessionHandler_.postDelayed(recordMemory_, MEMORY_RECORD_MS);
                mainHandler_.post(() -> {
                    session.ready = true;
                    if (session == session_ && !session.closing) {
                        ConnectionManager.instance().active(getString(MODE_USB.equals(session.mode)
                                ? R.string.connection_usb_active : R.string.connection_wifi_active));
                    }
                });
                return;
            }
        } catch (TCPConnectException e) {
            Log.e(TAG, "TCP connection error", e);
            // The phone refuses port 5277 unless Android Auto Wireless is running on it.
            error = getString(R.string.connection_wifi_endpoint_error, wifiManager_.getIpAddress());
        } catch (Throwable e) {
            Log.e(TAG, "cannot open session", e);
            error = getString(R.string.connection_open_error);
        }
        String reason = error;
        mainHandler_.post(() -> fail(session, reason));
    }

    private String openUsb(Session session, SurfaceView surfaceView, InputDevice.OnKeyHolder keyHolder) {
        LibUsbDevice device = usbManager_.acquireSessionDevice();
        if (device == null) {
            return getString(R.string.connection_usb_unavailable);
        }
        session.usbDevice = device;
        if (!device.open()) {
            return getString(R.string.connection_open_error);
        }
        session.entity = AndroidAutoEntityFactory.create(this, device, surfaceView, keyHolder);
        return null;
    }

    private String openWifi(Session session, SurfaceView surfaceView, InputDevice.OnKeyHolder keyHolder)
            throws TCPConnectException {
        String ipAddress = wifiManager_.getIpAddress();
        if (ipAddress == null) {
            return getString(R.string.connection_wifi_gateway_error);
        }
        session.entity = AndroidAutoEntityFactory.create(this, new TCPEndpoint(ipAddress), surfaceView, keyHolder);
        return null;
    }

    /** Asks the phone to end the session; it is closed anyway if the phone does not answer. */
    public void shutdown() {
        Session session = session_;
        if (session == null || session.closing || session.userAsked) {
            return;
        }
        session.userAsked = true;
        if (!session.ready) {
            closeByUser(session);
            return;
        }
        mainHandler_.postDelayed(shutdownTimeout_, SHUTDOWN_TIMEOUT_MS);
        sessionHandler_.post(() -> {
            if (session.entity != null) {
                session.entity.shutdown();
            }
        });
    }

    public void releaseFocus() {
        withReadySession(AndroidAutoEntity::releaseFocus);
    }

    public void gainFocus() {
        withReadySession(AndroidAutoEntity::gainFocus);
    }

    private interface EntityAction {
        void run(AndroidAutoEntity entity);
    }

    /** Runs in place: the caller may be about to lose the surface the decoder draws on. */
    private void withReadySession(EntityAction action) {
        Session session = session_;
        if (session != null && session.ready && !session.closing) {
            action.run(session.entity);
        }
    }

    private void closeByUser(Session session) {
        if (session == null || session != session_ || session.closing) {
            return;
        }
        SessionJournal.record(session.userAsked ? "driver left" : "phone ended the session");
        ConnectionManager.instance().userExited(getString(R.string.connection_user_stopped));
        close(session);
    }

    private void fail(Session session, String message) {
        if (session != session_ || session.closing) {
            return;
        }
        if (session.userAsked) {
            closeByUser(session);
            return;
        }
        SessionJournal.record("session failed after "
                + (SystemClock.elapsedRealtime() - session.openedAt) / 1000 + "s: " + message);
        ConnectionManager connection = ConnectionManager.instance();
        AutoStartPolicy autoStart = connection.autoStart();
        autoStart.sessionFailed(SystemClock.elapsedRealtime() - session.openedAt);
        if (MODE_USB.equals(session.mode) && autoStart.shouldStart(Settings.instance().connectivity.autoStart())) {
            connection.switchingToAoap(getString(R.string.connection_recovering));
        } else {
            connection.failed(message);
        }
        close(session);
    }

    /** Main thread. Every way out of a session ends here, and only the first one counts. */
    private void close(Session session) {
        if (session == null || session != session_ || session.closing) {
            return;
        }
        session.closing = true;
        mainHandler_.removeCallbacks(shutdownTimeout_);
        if (Settings.instance().advanced.hondaIntegrationEnabled() && HondaConnectManager.instance() != null) {
            try {
                HondaConnectManager.instance().endAudioBinding();
            } catch (Throwable t) {
                Log.e(TAG, "error ending Honda audio binding", t);
            }
        }
        sessionHandler_.post(() -> {
            tearDown(session);
            mainHandler_.post(() -> closed(session));
        });
    }

    private void tearDown(Session session) {
        sessionHandler_.removeCallbacks(recordMemory_);
        SessionJournal.record("session closing");
        AndroidAutoEntity entity = session.entity;
        session.entity = null;
        if (entity != null) {
            try {
                entity.stop();
            } catch (Throwable t) {
                Log.e(TAG, "error stopping Android Auto entity", t);
            }
            try {
                entity.delete();
            } catch (Throwable t) {
                Log.e(TAG, "error deleting Android Auto entity", t);
            }
        }
        if (session.usbDevice != null) {
            usbManager_.finishSession(session.usbDevice);
        }
        SessionJournal.recordMemory(SessionJournal.CLOSED);
    }

    private void closed(Session session) {
        session_ = null;
        localBroadcastManager_.sendBroadcast(new Intent(STOP_ACTION));
        stopForeground(true);
        stopSelf();
        if (MODE_USB.equals(session.mode)) {
            usbManager_.rescanAfterSession();
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder_;
    }

    @Override
    public void onDestroy() {
        if (Log.isDebug()) Log.d(TAG, "onDestroy");
        localBroadcastManager_.unregisterReceiver(unplugReceiver_);
        close(session_);
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NotificationFactory.ODASERVICE_NOTIFICATION_ID, NotificationFactory.instance().create());
        // A restarted service has no session to resume.
        return START_NOT_STICKY;
    }

    /** The phone said goodbye, so it counts as the driver leaving. */
    @Keep
    @Override
    public void onAndroidAutoQuit() {
        Session session = session_;
        mainHandler_.post(() -> closeByUser(session));
    }

    /**
     * Native errors arrive on an aasdk io_service worker, which the teardown joins;
     * tearing down from that same worker would destroy the strand it is running on.
     */
    @Keep
    @Override
    public void onAndroidAutoQuitOnError(String error, int nativeErrorCode) {
        Log.e(TAG, "native error " + error + "(" + nativeErrorCode + ")");
        Session session = session_;
        // The ping timer is the only source without an error of its own.
        String message = error.contains("NONE")
                ? getString(R.string.connection_silent) : getString(R.string.connection_dropped, error);
        mainHandler_.post(() -> {
            if (session != null) {
                fail(session, message);
            }
        });
    }

    @Keep
    @Override
    public void onAVChannelStopIndication() {
        if (Log.isInfo()) Log.i(TAG, "stop video indication");
        localBroadcastManager_.sendBroadcast(new Intent(STOP_VIDEO_INDICATION));
    }

    public class ServiceBinder extends Binder {
        public ODAService getService() {
            return ODAService.this;
        }
    }
}
