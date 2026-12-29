package it.smg.hu.ui;

import android.app.Activity;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;

import it.smg.hu.manager.USBManager;

/**
 * Invisible target of the USB_DEVICE_ATTACHED filter.
 *
 * Android 4.0 delivers that event only as an activity launch and grants the USB
 * permission by itself when this app is the default, so without this entry "use by
 * default" is stored but never honoured.
 */
public class UsbActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UsbDevice device = getIntent().getParcelableExtra(UsbManager.EXTRA_DEVICE);
        if (device != null && USBManager.instance() != null) {
            USBManager.instance().onUsbAttached(device);
        }
        finish();
    }
}
