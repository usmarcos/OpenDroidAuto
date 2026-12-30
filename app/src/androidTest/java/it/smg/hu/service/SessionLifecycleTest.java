package it.smg.hu.service;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.lang.reflect.Field;

import it.smg.hu.manager.ConnectionManager;
import it.smg.hu.manager.WIFIManager;
import it.smg.hu.ui.MainActivity;
import it.smg.hu.ui.PlayerActivity;
import it.smg.hu.util.SessionJournal;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Opens real sessions against tools/fake_phone.py running on the development machine.
 *
 * adb shell am instrument -w -e sessions 20 -e class it.smg.hu.service.SessionLifecycleTest \
 *     it.smg.hu.test/androidx.test.runner.AndroidJUnitRunner
 */
@RunWith(AndroidJUnit4.class)
public class SessionLifecycleTest {
    private static final String DEVELOPMENT_MACHINE = "10.0.2.2";

    private Context context_;
    private int sessions_;

    @Before
    public void requireFakePhone() throws Exception {
        Bundle arguments = InstrumentationRegistry.getArguments();
        sessions_ = Integer.parseInt(arguments.getString("sessions", "0"));
        Assume.assumeTrue("needs tools/fake_phone.py and -e sessions N, -e exits N, -e reverse true or -e hold SECONDS",
                sessions_ > 0 || arguments.containsKey("exits") || arguments.containsKey("reverse")
                        || arguments.containsKey("hold"));
        context_ = InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        // The emulator image has no Wi-Fi to take the gateway from.
        Field address = WIFIManager.class.getDeclaredField("ipAddress_");
        address.setAccessible(true);
        address.set(WIFIManager.instance(), DEVELOPMENT_MACHINE);
    }

    @Test
    public void everySessionEndsAndReleasesWhatItUsed() {
        Assume.assumeTrue("needs -e sessions N", sessions_ > 0);
        InstrumentationRegistry.getInstrumentation().startActivitySync(
                new Intent(context_, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        int closedBefore = closedSessions();
        int threads = 0;
        int files = 0;
        for (int i = 1; i <= sessions_; i++) {
            onMain(() -> {
                ConnectionManager.instance().transportAvailable(ODAService.MODE_WIFI, "test");
                assertTrue(PlayerActivity.launch(context_, ODAService.MODE_WIFI));
            });
            assertTrue("session " + i + " never ended", waitForClosed(closedBefore + i));
            SystemClock.sleep(700);
            if (i == 2) {
                threads = count("task");
                files = count("fd");
            }
        }
        int threadGrowth = count("task") - threads;
        int fileGrowth = count("fd") - files;
        assertTrue("threads leaked: " + threadGrowth, threadGrowth <= 3);
        assertTrue("files leaked: " + fileGrowth, fileGrowth <= 3);
    }

    private static int count(String directory) {
        return new File("/proc/self/" + directory).list().length;
    }

    /** Keeps the projection open so a person can use it, with the fake phone or a real one. */
    @Test
    public void holdTheProjectionOpen() {
        String seconds = InstrumentationRegistry.getArguments().getString("hold");
        Assume.assumeTrue("needs -e hold SECONDS", seconds != null);
        onMain(() -> {
            ConnectionManager.instance().transportAvailable(ODAService.MODE_WIFI, "test");
            assertTrue(PlayerActivity.launch(context_, ODAService.MODE_WIFI));
        });
        long deadline = SystemClock.elapsedRealtime() + Integer.parseInt(seconds) * 1000L;
        SystemClock.sleep(2000);
        while (ODAService.isSessionOpen() && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(500);
        }
    }

    /** Run with the "stay" scenario: the car switches to the camera and back while Android Auto is open. */
    @Test
    public void theReverseCameraDoesNotEndTheSession() {
        Assume.assumeTrue("needs -e reverse true", InstrumentationRegistry.getArguments().containsKey("reverse"));
        int closedBefore = closedSessions();
        onMain(() -> {
            ConnectionManager.instance().transportAvailable(ODAService.MODE_WIFI, "test");
            assertTrue(PlayerActivity.launch(context_, ODAService.MODE_WIFI));
        });
        // The first round leaves in the middle of the handshake.
        for (int i = 0; i < 6; i++) {
            SystemClock.sleep(i == 0 ? 150 : 1200);
            context_.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SystemClock.sleep(i % 2 == 0 ? 100 : 1200);
            context_.startActivity(new Intent(context_, PlayerActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            SystemClock.sleep(800);
            assertTrue("session lost on round " + i, ODAService.isSessionOpen());
            assertTrue("projection did not come back on round " + i, PlayerActivity.isActive());
        }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        assertTrue("the driver could not leave", waitForClosed(closedBefore + 1));
        assertFalse(ConnectionManager.instance().autoStart().shouldStart(true));
    }

    /** Run with the "stay" scenario: leaving while messages are on their way must not kill the app. */
    @Test
    public void theDriverCanLeaveAndComeBack() {
        String exits = InstrumentationRegistry.getArguments().getString("exits");
        Assume.assumeTrue("needs -e exits N", exits != null);
        int closedBefore = closedSessions();
        for (int i = 1; i <= Integer.parseInt(exits); i++) {
            onMain(() -> {
                ConnectionManager.instance().transportAvailable(ODAService.MODE_WIFI, "test");
                assertTrue(PlayerActivity.launch(context_, ODAService.MODE_WIFI));
            });
            // A different point of the stream every time.
            SystemClock.sleep(1200 + i * 37 % 400);
            assertTrue("session " + i + " did not stay open", ODAService.isSessionOpen());
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            assertTrue("session " + i + " never ended", waitForClosed(closedBefore + i));
            SystemClock.sleep(400);
        }
    }

    /** The journal also catches sessions that fail too fast to be seen open. */
    private static int closedSessions() {
        int closed = 0;
        for (String line : SessionJournal.read()) {
            if (line.contains(SessionJournal.CLOSED)) {
                closed++;
            }
        }
        return closed;
    }

    private static boolean waitForClosed(int sessions) {
        long deadline = SystemClock.elapsedRealtime() + 45_000L;
        while (ODAService.isSessionOpen() || closedSessions() < sessions) {
            if (SystemClock.elapsedRealtime() > deadline) {
                return false;
            }
            SystemClock.sleep(50);
        }
        return true;
    }

    private static void onMain(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }
}
