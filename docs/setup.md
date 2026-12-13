# First-time setup

Do this once per TV, from a computer with adb on the same network. Afterwards, the TV only needs the reboot steps in the [README](../README.md).

## 1. Connect adb

1. On the TV, open Settings > System > About and press Android TV OS build 7 times to unlock Developer options.
2. Connect the TV to Wi-Fi. Wireless debugging turns itself off on Ethernet.
3. In Developer options, turn on Wireless debugging, open it, and choose Pair device with pairing code.
4. On the computer, pair, then connect to the address on the main Wireless debugging screen. The two ports differ.

```sh
adb pair <ip:pairing-port> <code>
adb connect <ip:port>
```

## 2. Install Shizuku and TV Dash

Download the Shizuku APK from its [releases page](https://github.com/RikkaApps/Shizuku/releases), then:

```sh
adb install -r shizuku.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

## 3. Start Shizuku and grant access

```sh
scripts/start-shizuku.sh <ip:port>
```

Open TV Dash and press Grant, then Allow all the time.

## 4. Pair Shizuku with Wireless debugging

Shizuku can only start itself on the TV after it is paired, and it asks for the pairing code in a notification with a reply box that Google TV can't show. TV Dash answers that notification instead.

1. Allow TV Dash to read notifications:

   ```sh
   adb shell cmd notification allow_listener com.andres.tvdash/com.andres.tvdash.ShizukuPairingListener
   ```

2. Open Shizuku and select Pairing.
3. In Wireless debugging, choose Pair device with pairing code and leave that screen open.
4. Send the code shown on the TV:

   ```sh
   adb shell am broadcast -n com.andres.tvdash/.PairShizukuReceiver --es code <code>
   ```

   The reply is `data="sent"`, and Shizuku's notification changes to Pairing successful.

Pairing survives reboots. Repeat this step only if the Wireless debugging pairings are cleared.

## 5. Let TV Dash press Start in Shizuku

Shizuku's screen can't be used with a remote: D-pad focus stops on its cards and never reaches the Start button. A TV Dash accessibility service presses Start when you choose Start Shizuku in TV Dash. It watches only the Shizuku app.

Accessibility services share one setting, so read it first and append to it:

```sh
adb shell settings get secure enabled_accessibility_services
adb shell settings put secure enabled_accessibility_services "<current value>:com.andres.tvdash/com.andres.tvdash.ShizukuStarterService"
adb shell settings put secure accessibility_enabled 1
```

If the first command prints `null`, use only the TV Dash entry. The service is listed as "TV Dash: start Shizuku" in the TV's accessibility settings.

## Limits

- Shizuku can't start without Wi-Fi. The Chromecast's USB-C port only takes power, and root isn't available, so Wireless debugging is the only way in.
- Anything that restarts adb on the TV stops Shizuku, such as `adb tcpip` or turning Wireless debugging off and on while it starts. The start script switches adb to port 5555 before it starts Shizuku for this reason.
- TV Dash calls a hidden Shizuku method (`newProcess`) through reflection. A Shizuku update can break it; that is the first place to look if actions stop working.
