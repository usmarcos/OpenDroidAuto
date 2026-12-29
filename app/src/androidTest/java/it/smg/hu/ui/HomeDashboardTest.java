package it.smg.hu.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.preference.PreferenceManager;
import android.view.View;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import it.smg.hu.R;
import it.smg.hu.config.Settings;
import it.smg.hu.manager.ConnectionManager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Uses plain instrumentation: ActivityScenario needs a helper activity from the test
 * APK, which Android 4.0.4 cannot load when that APK has more than one dex file.
 */
@RunWith(AndroidJUnit4.class)
public class HomeDashboardTest {
    private final Instrumentation instrumentation_ = InstrumentationRegistry.getInstrumentation();
    private final Context context_ = instrumentation_.getTargetContext();
    private Activity activity_;

    @Before
    public void resetPreferences() {
        PreferenceManager.getDefaultSharedPreferences(context_).edit().remove("darkTheme").remove("language").commit();
        onMain(() -> ConnectionManager.instance().detached(""));
    }

    @After
    public void close() {
        onMain(activity_::finish);
        resetPreferences();
    }

    @Test
    public void waitingScreenOffersNoAction() {
        open();
        assertEquals(View.GONE, view(R.id.primaryBtn).getVisibility());
    }

    @Test
    public void theLongestMessageNeverCoversTheAction() {
        Settings.instance().appearance.set(Settings.Appearance.LANGUAGE, "pt");
        open();
        onMain(() -> ConnectionManager.instance().failed(
                activity_.getString(R.string.connection_wifi_endpoint_error, "192.168.100.100")));
        instrumentation_.waitForIdleSync();

        View action = view(R.id.primaryBtn);
        TextView detail = (TextView) view(R.id.statusDetail);
        assertEquals(View.VISIBLE, action.getVisibility());
        assertTrue("detail is cut", detail.getLineCount() <= 4 && detail.getLayout().getEllipsisCount(detail.getLineCount() - 1) == 0);
        assertTrue("title is cut", top(view(R.id.statusTitle)) >= top(view(R.id.sign)));
        assertTrue("detail covers the action", top(detail) + detail.getHeight() <= top(action));
        assertTrue("action leaves the sign", top(action) + action.getHeight() <= top(view(R.id.sign)) + view(R.id.sign).getHeight());
    }

    @Test
    public void theLanguageChosenInTheAppWins() {
        Settings.instance().appearance.set(Settings.Appearance.LANGUAGE, "pt");
        open();
        assertEquals("Conecte o celular", ((TextView) view(R.id.statusTitle)).getText().toString());
        onMain(activity_::finish);
        Settings.instance().appearance.set(Settings.Appearance.LANGUAGE, "en");
        open();
        assertEquals("Connect your phone", ((TextView) view(R.id.statusTitle)).getText().toString());
    }

    @Test
    public void theNightThemeIsKept() {
        open();
        onMain(() -> view(R.id.themeBtn).performClick());
        assertTrue(Settings.instance().appearance.darkTheme());
    }

    private void open() {
        activity_ = instrumentation_.startActivitySync(
                new Intent(context_, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation_.waitForIdleSync();
    }

    private View view(int id) {
        return activity_.findViewById(id);
    }

    private void onMain(Runnable action) {
        instrumentation_.runOnMainSync(action);
    }

    private static int top(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return location[1];
    }
}
