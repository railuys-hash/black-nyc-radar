#!/usr/bin/env bash
set -euo pipefail
# Keep the location injector and its cleanup in the same shell.
(while true; do adb emu geo fix -73.979 40.785 >/dev/null 2>&1 || true; sleep 3; done) </dev/null >/dev/null 2>&1 &
gps_pid=$!
cleanup() { kill "$gps_pid" 2>/dev/null || true; wait "$gps_pid" 2>/dev/null || true; }
trap cleanup EXIT
gradle --no-daemon :app:connectedDebugAndroidTest
mkdir -p screenshots
adb pull /sdcard/Android/data/com.blacknyc.radar/files/radar-home.png screenshots/ || true
adb pull /sdcard/Android/data/com.blacknyc.radar/files/radar-voice.png screenshots/ || true
