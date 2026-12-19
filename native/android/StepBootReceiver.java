package com.workout.tracker;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

/** Restarts step counting after a reboot or an app update, if the user turned it on. */
public class StepBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i == null ? null : i.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        if (!StepStore.sp(c).getBoolean("on", false)) return;
        if (Build.VERSION.SDK_INT >= 29 && ContextCompat.checkSelfPermission(c,
                Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return;
        try {
            ContextCompat.startForegroundService(c, new Intent(c, StepService.class));
        } catch (Exception ignored) {
        }
    }
}
