# NETTV Remote

An Android phone app that is a remote control for WorldLink NETTV boxes, over your home Wi-Fi.

It uses the box's own USB debugging (network adb, port 5555), switched on with
[Method 1](https://833m0l3.github.io/NETTV/pages/method1.html). That is a remote shell like SSH,
but built into Android, so no SSH server or PC is needed.

- **Remote**: arrows (hold to repeat), OK, Back, Home, Menu, volume, channel, mute, play/pause,
  number pad, power, TV settings and a YouTube button.
- **Apps**: every app on the box with its icon; tap to open it on the TV. **Install APK** copies an
  APK from the phone to the box and installs it (`adb install`), e.g. SmartTube for YouTube.
- **Type**: write on the phone's keyboard and send it to a search box on the TV (English
  characters only, a limit of Android's key input).

## Set up

1. On the box, turn on **Developer options → USB debugging** (Method 1 above).
2. Put the phone on the same Wi-Fi as the box and open NETTV Remote. Choose the box it finds, or
   type its IP address.
3. The TV asks **Allow USB debugging?** Tick **Always allow from this computer** and press OK.

The APK is the `NettvRemote-apk` artifact of each GitHub Actions run, or build it yourself with
`./gradlew :app:assembleRelease` (needs JDK 17 and the Android SDK).

To build the box's address into the app, set `nettv.boxIp` in `gradle.properties`. The app then
connects to it without asking.

Method 1 does not work on boxes with firmware `020809` or `020409`; see the guide's Method 3.
Turn USB debugging off on the box if you stop using the app.

## How it works

`app` contains a small adb client. On connecting it copies `helper` (12 KB) to
`/data/local/tmp` on the box and keeps it running, because Android's own `input keyevent` command
starts a new process for every key press and is slow on these boxes. If the helper can't start,
the app falls back to that command. The helper stops when the phone disconnects.
