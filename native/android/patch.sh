#!/usr/bin/env bash
# Adds the background step counter to the generated Android project.
# Run from the repo root after "npx cap add android".
set -euo pipefail
cd "$(dirname "$0")/../.."

dir=android/app/src/main/java/com/workout/tracker
mf=android/app/src/main/AndroidManifest.xml
[ -f "$mf" ] || { echo "Run npx cap add android first"; exit 1; }

mkdir -p "$dir"
cp native/android/*.java "$dir"/

python3 - "$mf" <<'PY'
import sys
p = sys.argv[1]
s = open(p, encoding="utf-8").read()
if "StepService" in s:
    print("manifest already patched")
    sys.exit(0)

perms = """
    <!-- Step counter -->
    <uses-permission android:name="android.permission.ACTIVITY_RECOGNITION" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_HEALTH" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />
    <uses-feature android:name="android.hardware.sensor.stepcounter" android:required="false" />
"""
comps = """
        <service
            android:name="com.workout.tracker.StepService"
            android:exported="false"
            android:foregroundServiceType="health" />
        <receiver
            android:name="com.workout.tracker.StepBootReceiver"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
            </intent-filter>
        </receiver>
"""
if "</application>" not in s or "</manifest>" not in s:
    sys.exit("unexpected manifest")
s = s.replace("</application>", comps + "    </application>", 1)
s = s.replace("</manifest>", perms + "</manifest>", 1)
open(p, "w", encoding="utf-8").write(s)
print("manifest patched")
PY

grep -n "StepService\|ACTIVITY_RECOGNITION\|StepBootReceiver" "$mf"
