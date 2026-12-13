# TV Dash

An Android TV app that shows RAM, storage, CPU load and temperature, and runs cleanup actions: free memory, stop all apps, clear caches, optimize apps. Built for a Chromecast with Google TV and used from Projectivy Launcher.

The RAM and storage cards open a breakdown by process and by app. Every action and setting opens a popup that says what it runs and how it affects performance, before anything happens.

Actions need shell privileges, which TV Dash gets through [Shizuku](https://github.com/RikkaApps/Shizuku). Without Shizuku running, TV Dash only shows RAM and storage.

## Build and install

Needs JDK 17 and the Android SDK (platform 35).

```sh
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

## After every reboot

Shizuku stops when the TV reboots. Wireless debugging, which starts it, only works on Wi-Fi.

1. Unplug the Ethernet cable.
2. In TV Dash, press Developer options and turn on Wireless debugging.
3. Back in TV Dash, press Start Shizuku. TV Dash returns once Shizuku is running.
4. Plug the Ethernet cable back in. Shizuku keeps running until the next reboot.

From a computer with adb on the same network, this does steps 2 and 3 instead and keeps adb reachable over Ethernet until the next reboot:

```sh
scripts/start-shizuku.sh <ip:port>   # address from the Wireless debugging screen
```

## More

- [First-time setup](docs/setup.md): install, pair Shizuku, grant permissions.
- [Chromecast changes](docs/chromecast-changes.md): apps and settings changed on the TV, and how to undo them.
