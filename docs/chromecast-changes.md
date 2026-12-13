# Chromecast changes

Changes made to the Chromecast with Google TV (Android TV OS 14, 2 GB RAM) to make it faster, separate from TV Dash. Each one can be undone with the command beside it.

## Disabled apps

| App | Package | Why |
| --- | --- | --- |
| Google TV home screen | `com.google.android.apps.tv.launcherx` | Projectivy replaces it; both were running. |
| Ambient screensaver and smart home panel | `com.google.android.apps.tv.dreamx` | About 55 MB of RAM. |
| Photo screensaver | `com.google.android.backdrop` | Unused. |
| Play Games | `com.google.android.play.games` | Unused. |
| Google TV movies app | `com.google.android.videos` | Unused. |
| Calendar sync | `com.google.android.syncadapters.calendar` | 27 MB of RAM, no use on a TV. |
| Text-to-speech | `com.google.android.tts` | 37 MB of RAM; only used by accessibility read-aloud. |

```sh
adb shell pm disable-user --user 0 <package>   # disable
adb shell pm enable <package>                  # undo
```

Re-enabling the Google TV home screen makes it the home app again, together with Google TV's notification panel.

Projectivy is set as the home app:

```sh
adb shell cmd package set-home-activity com.spocky.projengmenu/.ui.home.MainActivity
```

## Settings

| Setting | Value | Undo |
| --- | --- | --- |
| Screensaver | off: `settings put secure screensaver_enabled 0` | `1` |
| Location | off: `settings put secure location_mode 0` | `3` |
| Animations | off: window, transition and animator scales at `0` | `1.0` |

All three can also be toggled from TV Dash.

## One-time cleanup

- Cleared Text-to-speech data (about 300 MB of voice packs) and all app caches. Free storage went from 1.4 GB to 2.0 GB.
- Ran app optimization (`cmd package bg-dexopt-job`).
- Uninstalled Kick.

## Still manual

Play Store auto-updates run in the background on about 90 MB of RAM. Turn them off in Play Store > Settings > Auto-update apps > Don't auto-update.
