package it.smg.hu.manager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;

import it.smg.hu.config.Settings;
import it.smg.hu.service.ODAService;
import it.smg.hu.ui.MainActivity;
import it.smg.hu.ui.PlayerActivity;
import it.smg.hu.ui.notification.NotificationFactory;
import it.smg.libs.common.Log;

public class UsbReceiver extends BroadcastReceiver {

    private static final String TAG = "UsbReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        USBManager manager = USBManager.instance();
        if (manager == null || intent == null) {
            return;
        }
        if (Log.isDebug()) Log.d(TAG, "onReceive action= " + intent.getAction());

        String action = intent.getAction();
        UsbDevice device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
        if (USBManager.ACTION_USB_PERMISSION.equals(action)) {
            manager.onUsbPermissionResult(device,
                    intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false));
        } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
            manager.onUsbDetached(device);
        } else if (USBManager.ATTACH_AOAP_DEVICE.equals(action)) {
            AutoStartPolicy autoStart = ConnectionManager.instance().autoStart();
            if (autoStart.shouldStart(Settings.instance().connectivity.autoStart())) {
                PlayerActivity.launch(context, ODAService.MODE_USB);
            } else if (ConnectionManager.instance().isManualStartAllowed()
                    && !autoStart.isHeld() && !MainActivity.isActive()) {
                NotificationFactory.instance().notifyStartRequest();
            }
        }
    }
}
