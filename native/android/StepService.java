package com.workout.tracker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;

import java.util.Locale;

/** Foreground service that listens to the step counter so steps are counted with the app closed. */
public class StepService extends Service implements SensorEventListener {
    private static final String CHANNEL = "wt_steps_channel";
    private static final int NOTE_ID = 4711;
    private SensorManager sm;
    private long lastNote = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Step counter",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);
        }
        try {
            startForeground(NOTE_ID, build(StepStore.todaySteps(this)));
        } catch (Exception e) {
            stopSelf();
            return;
        }
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        Sensor s = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (s == null) {
            stopSelf();
            return;
        }
        // 10 s batching keeps the phone asleep more; steps are still all counted.
        sm.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL, 10000000);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            startForeground(NOTE_ID, build(StepStore.todaySteps(this)));
        } catch (Exception ignored) {
        }
        return START_STICKY;
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.values == null || e.values.length == 0) return;
        long today = StepStore.update(this, (long) e.values[0]);
        sendBroadcast(new Intent(StepStore.ACTION).setPackage(getPackageName()));
        long now = SystemClock.elapsedRealtime();
        if (now - lastNote > 15000) {
            lastNote = now;
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTE_ID, build(today));
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    public void onDestroy() {
        if (sm != null) sm.unregisterListener(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Notification build(long steps) {
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (open == null) open = new Intent();
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setSmallIcon(getApplicationInfo().icon)
                .setContentTitle("Steps today")
                .setContentText(String.format(Locale.US, "%,d steps", steps))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi);
        return b.build();
    }
}
