# NETTV Remote

An Android phone app that controls a WorldLink NETTV box, or another Android TV box, over your home
Wi-Fi. No ads, no account, no cloud: the phone talks to the box directly.

It uses the box's own USB debugging (network adb, port 5555), switched on with
[Method 1](https://833m0l3.github.io/NETTV/pages/method1.html). That is a remote shell like SSH, but
built into Android, so no SSH server or PC is needed.

- **Remote**: arrows (hold to repeat), OK, Back, Home, volume, play/pause. Your pinned apps are on
  top, SmartTube and Firefox to begin with. The **…** key has mute, rewind, forward, menu, channels,
  numbers, TV settings and power.
- **Touchpad**: one finger moves the pointer, tap clicks, two fingers scroll, a tap with two fingers
  is Back, hold and then move to drag. In **Swipe** mode, swipes press the arrow keys and a tap is
  OK, which suits SmartTube better.
- **Apps**: everything on the box. Hold an app to pin or unpin it. **Install APK** copies an APK
  from the phone to the box and installs it.
- **Search**: one box for searches and links. Searches and YouTube links open in SmartTube, other
  links in Firefox. It shows where before you send, and you can switch. You can also share a link or
  text to NETTV Remote from any other app.
- **Keyboard** (on Remote and Touchpad): types on the TV while you type on the phone, or all at once.

## Install

1. Open the newest green run under **Actions → Build APK** (sign in to GitHub first), and download
   **NettvRemote-apk** at the bottom of the page.
2. Unzip it and open `NettvRemote.apk` on the phone. Allow "install unknown apps" when asked.
3. On the box, turn on **Developer options → USB debugging**.
4. Open the app. The first time, the TV asks **Allow USB debugging?** Tick **Always allow from this
   computer** and choose OK.

The box's address is built in (`nettv.boxIp` in `gradle.properties`). If it changes, enter the new one
in the app under **Settings → TV box**; the app remembers it. Reserving a fixed address for the box in
your router avoids this.

Method 1 does not work on boxes with firmware `020809` or `020409`; see the guide's Method 3. Turn USB
debugging off on the box if you stop using the app.

## Updates

Android only installs an update if it is signed with the same key as the installed app. Without a
key of your own, every build on GitHub gets a new temporary one, and you have to uninstall the old app
first. To set up a permanent key, once, on a computer with Java (JDK 17 or newer):

1. Create the key. It asks you to choose a password and to repeat it.

   ```bash
   keytool -genkeypair -keystore nettv.keystore -storetype PKCS12 -alias nettv -keyalg RSA -keysize 4096 -validity 20000 -dname "CN=NETTV Remote"
   ```

2. Turn it into text. On Windows, in PowerShell:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\nettv.keystore")) | Set-Content nettv.b64
   ```

   On Linux or macOS:

   ```bash
   base64 < nettv.keystore > nettv.b64
   ```

3. On GitHub, open this repository's **Settings → Secrets and variables → Actions** and add two
   **repository secrets**:

   | Name | Value |
   | --- | --- |
   | `SIGNING_KEY_BASE64` | everything in `nettv.b64` |
   | `SIGNING_KEY_PASSWORD` | the password |

4. Run the build again: **Actions → Build APK**, open the newest run, **Re-run all jobs**. Its summary
   says which key was used.
5. Keep `nettv.keystore` and the password somewhere safe and private, and delete `nettv.b64`. If the
   key is lost, the next update needs an uninstall again. Never add it to this repository: it is public.

Uninstall the app one last time before installing the first build with the permanent key.

## If something doesn't work

| The app says | What it means |
| --- | --- |
| Can't reach the TV box | Nothing answers at that address. The box is off, on another network, or has a new address. |
| The TV box says no | The box is there, but USB debugging is off. |
| The TV box is stuck | The port is open, but adb behind it doesn't answer. Unplug the box, wait ten seconds, plug it in. |
| The TV hasn't allowed this phone | Nobody chose OK on the TV. Try again. |

**The pointer doesn't move?** Under **Settings → Touchpad** you can choose how it works. TV apps made
for a remote often ignore the mouse, or need one click to select and another to open.

**Other languages:** searches work in any language. The keyboard types English characters; other text
is pasted, which not every app on the TV accepts.

## How it works

`app` contains a small adb client. On connecting it copies `helper` (20 KB) to `/data/local/tmp` on
the box and keeps it running, because Android's own `input keyevent` command starts a new process for
every key press and is slow on these boxes. The helper stops when the phone disconnects, or after 75
seconds without a sign of life. The phone disconnects 20 seconds after you leave the app. Root is used
if adb happens to have it, but nothing needs it, and the app never asks for it.

Android 7 has no command to move a pointer, so the helper tries these in order:

1. **A virtual USB mouse** through `/dev/uhid`. Android 7.1 normally reserves that for root. (Android's
   own `hid` command does the same, but the one in 7.1 crashes before it gets that far.)
2. **An input device the box already has** that reports movement and a left button, by writing events
   to `/dev/input/event*`. The adb user may do that on Android 7.1. Amlogic boxes have one called
   `aml_keypad`.
3. **Mouse events handed to the app on screen**, with a pointer that the helper draws itself.

Links from outside are treated as untrusted: only http and https are accepted, they are taken apart
and rebuilt, and everything is quoted for the box's shell.

## Build it yourself

Needs JDK 17 and the Android SDK:

```bash
./gradlew testDebugUnitTest :app:assembleRelease
```

The font is [Lexend](https://www.lexend.com), under the [SIL Open Font License](licenses/Lexend-OFL.txt).
