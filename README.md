# ![PylaAndroid](docs/pyla-banner.png)

<p align="center">
  <strong>On-device automation for Brawl Stars</strong><br>
  Android 8.0+ &nbsp;·&nbsp; No root &nbsp;·&nbsp; No ADB
</p>

<p align="center">
  <a href="#quick-start">Start</a> ·
  <a href="#floating-controls">Controls</a> ·
  <a href="#playstyles">Playstyles</a> ·
  <a href="#troubleshooting">Help</a> ·
  <a href="#build-from-source">Build</a>
</p>

PylaAndroid is a Kotlin port of **PylaAI**. It reads the game screen on your device and uses Android accessibility gestures to move, aim and attack. Set up your playstyle and brawler queue in the app, then use the floating menu to pause, resume or stop a session.

> **Current status · v4.1.1** — Supervise every session. Movement and brawler selection can be unreliable. After a reward, the bot may keep tapping unfamiliar screens for up to 45 seconds. [Known issues](docs/KNOWN_ISSUES.md)

## Quick start

Set **Brawl Stars to English** before you start. Use an Android phone or emulator that supports `arm64-v8a` or `x86_64`, screen capture and accessibility gestures.

1. **Install PylaAndroid.** Download a published APK from [GitHub Releases](https://github.com/Fetzi672/PylaAndroid/releases) and [verify it](VERIFY.md), or [build from source](#build-from-source).
2. **Enable gestures.** On **Home**, tap **Open settings** under **Accessibility is off**. Enable PylaAndroid under **Accessibility → Installed apps**, then return and tap **Refresh**.
3. **Choose a playstyle.** Open **Playstyles** and check the **Brawler queue**. For your first run, select the same brawler in the game and leave **Auto-pick brawler** off.
4. **Start the session.** Tap **Start bot** on **Home**. In Android’s capture dialog, choose **Entire screen** if prompted and confirm. PylaAndroid launches Brawl Stars and uses the live screen to recognize the lobby and match.
5. **End the session.** Tap **Stop bot** on **Home** or **Stop** in the floating menu. If input continues, disable the PylaAndroid service in Android’s accessibility settings.

<details>
<summary><strong>Android blocked the accessibility switch?</strong></summary>

Only proceed if you trust the APK. Open **Settings → Apps → PylaAndroid → ⋮ → Allow restricted settings**, then return to **Accessibility**. Menu names vary by device. This permission allows the app to perform taps and swipes.

</details>

## Floating controls

Tap **Overlay** on **Home** and allow PylaAndroid to display over other apps. Open the floating menu in the game to control the session.

| Control | What it does |
| :--- | :--- |
| **Start** | Starts a session and requests screen capture if needed. |
| **Pause / Resume** | Suspends or resumes bot input. |
| **Stop** | Ends the session and stops screen capture. |

**Screen capture is for live recognition.** PylaAndroid processes frames on your device. It does not save a video of the session or upload your screen.

## Playstyles

Choose a bundled playstyle or create your own with the [offline playstyle builder](tools/playstyle-builder/README.md). It runs in your browser without an account or a server.

1. Open [the builder](tools/playstyle-builder/index.html) locally in a browser. Pick a preset such as **Kiter** or **Rusher**, then adjust distance, strafing and abilities.
2. Click **Download .pyla**. Stop the bot and open **Playstyles → Import custom .pyla** on Android.
3. Select the imported playstyle. After starting, check **Event log** for its name and watch the first match. Recognition and input checks still apply to custom scripts.

Writing a script with an AI assistant? Start with the [playstyle authoring guide](tools/playstyle-builder/AGENTS.md).

## Device compatibility

Testing has covered a Galaxy S26 Ultra and a cloud Android 13 device configured for 16:9, 20:9 and 4:3. Physical tablets and unfolded phones have not been tested. On a slow CPU, a recognition cycle can take 0.7–1.1 seconds, delaying movement and attacks.

<details>
<summary><strong>Can I use an emulator?</strong></summary>

Yes, if the Android image supports one of the packaged architectures and lets you enable accessibility gestures and screen capture. If you use the floating menu, also allow the app to display over other apps.

</details>

## Troubleshooting

- **Stopped in the lobby?** Check that the game is in English and the selected brawler matches the queue. If selection times out, turn off **Auto-pick brawler** and select the brawler in the game before restarting.
- **Stuck on a result screen?** Stop the bot, return to the lobby manually and check the event log. Some Solo Showdown layouts are still unreliable.
- **Reporting a bug?** On **Home → Event log**, choose **Save log** or **Share log**. Include what you expected and when it went wrong.

PylaAndroid does not request internet access. Reports are plain text and include device model, screen size, capture resolution and timing. They are designed to exclude screenshots, raw OCR text and credentials, but redaction is not a guarantee. **Read the file before sharing it**, especially in a public issue. [Diagnostics and privacy](docs/DIAGNOSTICS.md)

## Build from source

Use **JDK 17** and the **Android SDK (API 34)**. From a clean checkout, run the same checks as [Android CI](docs/CI.md):

```sh
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

The debug APK is in `app/build/outputs/apk/debug/`. Its debug signature cannot update an owner-signed release. For signed releases, see the [verification guide](VERIFY.md).

## Credits and license

PylaAndroid is based on **PylaAI** by **AngelFire** and **iyordanov**. The Android port adapts their models, playstyles and logic for on-device use. PylaAI-derived material is licensed under [CC BY-NC 4.0](licenses/CC-BY-NC-4.0.txt). See [NOTICE](NOTICE) for attribution and details of the Android adaptations.

**Non-commercial only. PylaAndroid must never be sold.** See [LICENSE](LICENSE) for permissions and restrictions. This project is unofficial and is not endorsed by Supercell.