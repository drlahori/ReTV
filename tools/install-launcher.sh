#!/bin/bash
# ReTV Launcher installer — run on a Mac/PC with adb, TV on the same network with ADB enabled.
# Usage: ./install-launcher.sh 192.168.1.8
set -e
TV="${1:?Usage: $0 TV-IP}"
PKG=com.gillani.retv.launcher
URL=https://github.com/drlahori/retv/releases/download/latest/ReTVLauncher.apk

adb connect "$TV:5555"
echo "Downloading ReTV Launcher..."
curl -L -o /tmp/ReTVLauncher.apk "$URL"
adb -s "$TV:5555" install -r /tmp/ReTVLauncher.apk
echo "Granting settings permissions..."
adb -s "$TV:5555" shell pm grant $PKG android.permission.WRITE_SECURE_SETTINGS || true
adb -s "$TV:5555" shell appops set $PKG WRITE_SETTINGS allow || true
adb -s "$TV:5555" shell pm grant $PKG android.permission.READ_TV_LISTINGS || true
echo "Making ReTV the home screen..."
adb -s "$TV:5555" shell cmd package set-home-activity $PKG/.HomeActivity || true
adb -s "$TV:5555" shell input keyevent KEYCODE_HOME
echo "Done. Press HOME on the remote."
echo "Undo: adb shell cmd package set-home-activity com.cvte.tv.launcher.space/.MainActivity"
