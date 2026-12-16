set -eu
adb install build/outputs/apk/debug/*.apk
adb shell am start -W dev.freefall/.Main
adb shell settings put secure enabled_accessibility_services dev.freefall/.Assistant
adb shell settings put secure accessibility_enabled 1
sleep 4
adb shell uiautomator dump /sdcard/freefall.xml
adb shell cat /sdcard/freefall.xml | grep -q Freefall
adb shell dumpsys accessibility | grep -q dev.freefall
adb shell pidof dev.freefall
