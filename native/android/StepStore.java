package com.workout.tracker;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.Locale;
import java.util.Calendar;

/** Keeps per-day step totals on the phone, fed by the hardware step counter. */
final class StepStore {
    static final String PREFS = "wt_steps";
    static final String ACTION = "com.workout.tracker.STEPS_UPDATED";
    private static final int KEEP_DAYS = 120;

    private StepStore() {}

    static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Local date, same format the web app uses (yyyy-mm-dd). */
    static String today() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static JSONObject hist(Context c) {
        try {
            return new JSONObject(sp(c).getString("hist", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static long todaySteps(Context c) {
        return hist(c).optLong(today(), 0);
    }

    /**
     * total = cumulative steps since boot from TYPE_STEP_COUNTER.
     * The difference to the last value is added to today's total, so steps
     * walked while the app was closed are still counted, and a reboot
     * (counter back to zero) is handled.
     */
    static synchronized long update(Context c, long total) {
        SharedPreferences p = sp(c);
        long last = p.getLong("last", -1);
        long delta = last < 0 ? 0 : (total >= last ? total - last : total);
        String day = today();
        JSONObject h = hist(c);
        try {
            h.put(day, h.optLong(day, 0) + delta);
            prune(h);
        } catch (Exception ignored) {
        }
        p.edit().putLong("last", total).putString("hist", h.toString()).apply();
        return h.optLong(day, 0);
    }

    private static void prune(JSONObject h) {
        if (h.length() <= KEEP_DAYS) return;
        ArrayList<String> keys = new ArrayList<>();
        Iterator<String> it = h.keys();
        while (it.hasNext()) keys.add(it.next());
        Collections.sort(keys);
        for (int i = 0; i < keys.size() - KEEP_DAYS; i++) h.remove(keys.get(i));
    }
}
