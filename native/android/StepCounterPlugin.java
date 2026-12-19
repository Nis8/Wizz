package com.workout.tracker;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.util.ArrayList;

/** Bridge between the web app and the background step service. */
@CapacitorPlugin(
        name = "StepCounter",
        permissions = {
                @Permission(alias = "activity", strings = {Manifest.permission.ACTIVITY_RECOGNITION}),
                @Permission(alias = "notif", strings = {"android.permission.POST_NOTIFICATIONS"}),
                @Permission(alias = "camera", strings = {Manifest.permission.CAMERA})
        })
public class StepCounterPlugin extends Plugin {
    private BroadcastReceiver rx;

    @Override
    public void load() {
        rx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                JSObject o = new JSObject();
                o.put("today", StepStore.todaySteps(c));
                o.put("date", StepStore.today());
                notifyListeners("steps", o);
            }
        };
        ContextCompat.registerReceiver(getContext(), rx, new IntentFilter(StepStore.ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void handleOnDestroy() {
        try {
            getContext().unregisterReceiver(rx);
        } catch (Exception ignored) {
        }
    }

    private boolean sensorOk() {
        SensorManager sm = (SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
        return sm != null && sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null;
    }

    private boolean activityOk() {
        return Build.VERSION.SDK_INT < 29 || getPermissionState("activity") == PermissionState.GRANTED;
    }

    private JSObject info() {
        Context c = getContext();
        JSObject o = new JSObject();
        o.put("supported", sensorOk());
        o.put("permission", activityOk());
        o.put("running", StepStore.sp(c).getBoolean("on", false));
        o.put("today", StepStore.todaySteps(c));
        o.put("date", StepStore.today());
        try {
            o.put("hist", new JSObject(StepStore.hist(c).toString()));
        } catch (Exception ignored) {
        }
        return o;
    }

    private void startService() {
        Context c = getContext();
        ContextCompat.startForegroundService(c, new Intent(c, StepService.class));
    }

    /** Totals per day, and restarts the service if it was switched on but got killed. */
    @PluginMethod
    public void status(PluginCall call) {
        if (StepStore.sp(getContext()).getBoolean("on", false) && sensorOk() && activityOk()) {
            try {
                startService();
            } catch (Exception ignored) {
            }
        }
        call.resolve(info());
    }

    @PluginMethod
    public void start(PluginCall call) {
        if (!sensorOk()) {
            call.reject("This phone has no step sensor.");
            return;
        }
        ArrayList<String> need = new ArrayList<>();
        if (!activityOk()) need.add("activity");
        if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notif") != PermissionState.GRANTED) {
            need.add("notif");
        }
        // asked together now so nothing pops up later (barcode scanner uses the camera)
        if (getPermissionState("camera") != PermissionState.GRANTED
                && !StepStore.sp(getContext()).getBoolean("camAsked", false)) {
            StepStore.sp(getContext()).edit().putBoolean("camAsked", true).apply();
            need.add("camera");
        }
        if (!need.isEmpty()) {
            requestPermissionForAliases(need.toArray(new String[0]), call, "onPerms");
            return;
        }
        begin(call);
    }

    @PermissionCallback
    private void onPerms(PluginCall call) {
        if (!activityOk()) {
            call.reject("Physical activity permission is needed to count steps.");
            return;
        }
        begin(call);
    }

    private void begin(PluginCall call) {
        try {
            StepStore.sp(getContext()).edit().putBoolean("on", true).apply();
            startService();
            askBattery();
            call.resolve(info());
        } catch (Exception e) {
            call.reject("Could not start step counting: " + e.getMessage());
        }
    }

    /** Asks once to let the app run unrestricted so the phone does not stop step counting. */
    private void askBattery() {
        try {
            Context c = getContext();
            if (StepStore.sp(c).getBoolean("battAsked", false)) return;
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm == null || pm.isIgnoringBatteryOptimizations(c.getPackageName())) return;
            StepStore.sp(c).edit().putBoolean("battAsked", true).apply();
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception ignored) {
        }
    }

    @PluginMethod
    public void stop(PluginCall call) {
        Context c = getContext();
        // also forget the last sensor reading, so steps walked while counting is off are not added on restart
        StepStore.sp(c).edit().putBoolean("on", false).remove("last").apply();
        c.stopService(new Intent(c, StepService.class));
        call.resolve(info());
    }

    /** Opens the phone's battery optimisation list so the app can be set to "Unrestricted". */
    @PluginMethod
    public void batterySettings(PluginCall call) {
        try {
            Intent i = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        } catch (Exception e) {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getContext().getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(i);
            } catch (Exception ignored) {
            }
        }
        call.resolve();
    }
}
