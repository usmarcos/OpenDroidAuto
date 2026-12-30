package it.smg.hu.config;

import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class ODALogTest {

    @Test
    public void onlyAMountedStickReceivesTheLog() {
        assertEquals(new File("/mnt/sdcard/usbdrive1"),
                ODALog.stick("/dev/block/vold/8:1 /mnt/sdcard/usbdrive1 vfat rw,dirsync 0 0"));
        assertNull(ODALog.stick("/dev/block/vold/179:1 /mnt/sdcard vfat rw,dirsync 0 0"));
        assertNull(ODALog.stick("tmpfs"));
    }
}
