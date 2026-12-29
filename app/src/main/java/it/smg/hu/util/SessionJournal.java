package it.smg.hu.util;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Debug;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import it.smg.libs.common.Log;

/**
 * Short connection history that survives a head unit reboot.
 *
 * Each line is synced to storage before the step it announces runs, so after a
 * spontaneous reboot the last line names what the app was doing.
 */
public final class SessionJournal {
    public static final String CLOSED = "session closed";

    private static final String TAG = "SessionJournal";
    private static final int MAX_LINES = 80;

    private static File file_;
    private static ActivityManager activityManager_;
    private static String rebootedDuring_;

    private SessionJournal() {}

    public static synchronized void init(Context context) {
        file_ = new File(context.getFilesDir(), "journal.txt");
        activityManager_ = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);

        List<String> lines = read();
        rebootedDuring_ = rebootedDuring(lines, file_.lastModified(),
                System.currentTimeMillis() - SystemClock.elapsedRealtime());
        if (lines.size() > MAX_LINES) {
            write(lines.subList(lines.size() - MAX_LINES / 2, lines.size()), false);
        }
        record(rebootedDuring_ == null ? "app start" : "!! rebooted during: " + rebootedDuring_);
    }

    /** The last step before a reboot that happened with a session open, or null. */
    static String rebootedDuring(List<String> lines, long lastWrite, long bootTime) {
        if (lines.isEmpty() || lastWrite >= bootTime) {
            return null;
        }
        String last = lines.get(lines.size() - 1);
        boolean sessionOpen = false;
        for (String line : lines) {
            if (line.contains("session opening")) {
                sessionOpen = true;
            } else if (line.contains(CLOSED) || line.contains("app start") || line.contains("!!")) {
                sessionOpen = false;
            }
        }
        return sessionOpen ? last : null;
    }

    public static synchronized void record(String event) {
        if (file_ == null) {
            return;
        }
        List<String> line = new ArrayList<>();
        line.add(new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(new Date()) + "  " + event);
        write(line, true);
        if (Log.isInfo()) Log.i(TAG, event);
    }

    /** Records free memory, so a leak during a long drive is visible afterwards. */
    public static void recordMemory(String event) {
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        activityManager_.getMemoryInfo(info);
        record(event + "  free " + (info.availMem >> 20) + "MB, app "
                + ((Debug.getNativeHeapAllocatedSize() + Runtime.getRuntime().totalMemory()
                - Runtime.getRuntime().freeMemory()) >> 20) + "MB");
    }

    public static synchronized String rebootedDuring() {
        return rebootedDuring_;
    }

    public static synchronized List<String> read() {
        List<String> lines = new ArrayList<>();
        if (file_ == null || !file_.exists()) {
            return lines;
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file_), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        } catch (Exception e) {
            Log.e(TAG, "cannot read journal", e);
        }
        return lines;
    }

    private static void write(List<String> lines, boolean append) {
        try (FileOutputStream out = new FileOutputStream(file_, append)) {
            for (String line : lines) {
                out.write((line + "\n").getBytes("UTF-8"));
            }
            out.flush();
            out.getFD().sync();
        } catch (Exception e) {
            Log.e(TAG, "cannot write journal", e);
        }
    }
}
