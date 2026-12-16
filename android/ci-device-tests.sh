#!/usr/bin/env bash
set -euo pipefail

adb shell wm size 1080x2400
adb shell wm density 440
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

# Finish compilation before preparing the foreground UI. On a cold API 35 boot,
# the runner's unlock key can trigger a Launcher ANR before its window exists.
# Restart only the system launcher here; application ANRs remain test failures.
gradle assembleRelease assembleReleaseAndroidTest --stacktrace
# A cold emulator may leave a SystemUI startup ANR dialog over every app.
# Repair that identified system-only failure before installing/running tests;
# application ANRs during the test suite are never dismissed here.
if adb shell dumpsys window | grep 'Application Not Responding: com.android.systemui' >/dev/null; then
  adb shell am force-stop com.android.systemui
  adb shell am startservice -n com.android.systemui/.SystemUIService
fi
adb shell am force-stop com.android.launcher3
adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

test_status=0
# Check the two recently failing interactions before paying for the full suite.
# Keep the original assertions; a focused failure stops this run with its XML.
gradle connectedReleaseAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=ru.dharma.calendar.AppTest#timeEntryAdvancesToMinutesAndPadsHoursOnManualTransition,ru.dharma.calendar.AppTest#textSignalSwipeNeverLeavesSoundWithoutControls' --stacktrace || test_status=$?
if [ "$test_status" -eq 0 ]; then
  gradle connectedReleaseAndroidTest --stacktrace || test_status=$?
fi
if [ "$test_status" -ne 0 ]; then
  # Keep the complete failing assertion in the job log, even if artifact transfer fails.
  python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
for path in Path("app/build/outputs/androidTest-results").rglob("TEST-*.xml"):
    root = ET.parse(path).getroot()
    for case in root.findall("testcase"):
        for failure in case.findall("failure") + case.findall("error"):
            print(case.get("name"), failure.text or failure.get("message", ""))
PY
  mkdir -p ../device-diagnostics
  adb shell dumpsys window > ../device-diagnostics/window.txt || true
  adb shell dumpsys power > ../device-diagnostics/power.txt || true
  adb logcat -d > ../device-diagnostics/logcat.txt || true
fi
if ! adb pull /data/local/tmp/calendar-screenshots ../screenshots; then
  if [ "$test_status" -eq 0 ]; then test_status=1; fi
fi
exit "$test_status"
