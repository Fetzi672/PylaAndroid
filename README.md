# ![PylaAndroid](docs/pyla-banner.png)

<p align="center">
  <strong>On-device automation for Brawl Stars</strong><br>
  Android 8.0+ &nbsp;·&nbsp; No root &nbsp;·&nbsp; No ADB
</p>

<p align="center">
  <a href="#quick-start">Start</a> ·
  <a href="#floating-controls">Controls</a> ·
  <a href="#playstyles">Playstyles</a> ·
  <a href="#hardware-and-performance">Hardware</a> ·
  <a href="#troubleshooting">Help</a> ·
  <a href="#build-from-source">Build</a>
</p>

PylaAndroid is a Kotlin port of **PylaAI**. It reads the game screen on your device and uses Android accessibility gestures to move, aim and attack. Set up your playstyle and brawler queue in the app, then pause or record clips from the floating menu.

> **Current status · v4.3.0** — Try **Showdown Navigator** in **Playstyles** or choose a **Performance profile** in **Settings**. Supervise each session: player tracking can pause and automatic brawler selection can fail. [Test results](#device-testing)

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
| **Stop** | Ends the session and stops recording. |
| **Record / End REC** | Starts or finishes a silent MP4 while the game is in the foreground. The video includes the Pyla HUD, bubble and any open overlay controls. |

**Screen capture and recording are separate.** Live capture is required for recognition. Saving a video is optional and starts only when you tap **Record**. Find clips in `Movies/Pyla` on Android 10 or later, or in the app’s own Movies folder on Android 8–9. Pyla draws its own visible windows onto the video output, not onto the recognition buffer. Android may also include them in the original screen capture. Review clips before sharing: anything visible on screen may appear in the video.

## Playstyles

**Showdown Navigator** is an optional Solo Showdown script. Stop the bot, select it in **Playstyles**, then start the bot again. Updates leave the selected script and existing files alone. Navigator remembers its direction briefly, anticipates gas and checks short routes around detected obstacles. It considers nearby power cubes and crates only after matching visual cues on two recent frames. It can request a basic auto-aim attack on a crate when terrain is fresh, the path is clear, no enemy is detected and the brawler does not need to charge. These are visual heuristics, not a map or guaranteed pickups. Effects, bushes and badges can hide or mimic loot.

Choose a bundled playstyle or create your own with the [offline playstyle builder](tools/playstyle-builder/README.md). It runs in your browser without an account or a server.

1. Open [the builder](tools/playstyle-builder/index.html) locally in a browser. Pick a preset such as **Kiter** or **Rusher**, then adjust distance, strafing and abilities.
2. Click **Download .pyla**. Stop the bot and open **Playstyles → Import custom .pyla** on Android.
3. Select the imported playstyle. After starting, check **Event log** for its name and watch the first match. Recognition and input checks still apply to custom scripts.

Writing a script with an AI assistant? Start with the [playstyle authoring guide](tools/playstyle-builder/AGENTS.md).

## Hardware and performance

For longer sessions, aim for a **Snapdragon 8 Gen 2 or equivalent with at least 8 GB of RAM**. The game and recognition run on the same device. Sustained CPU speed matters more than peak speed: as the phone heats up, movement and attacks can lag even when the game still looks smooth.

- **Basic:** Snapdragon 720G or 730G with 4 GB RAM. Expect delays.
- **Recommended:** Snapdragon 8 Gen 1 or 8+ Gen 1, 6–8 GB RAM and Android 12 or later. Start at 1080p if your phone lets you choose the display resolution.
- **More headroom:** Snapdragon 8 Gen 2, 8 Gen 3, 8 Elite or newer, 8–12 GB RAM and Android 14 or later. For sustained performance, keep the phone well ventilated and turn off Battery Saver.

These are estimates, not tested minimums. PylaAndroid requires Android 8.0 or later and a supported 64-bit ABI. For a first test, leave recording off and compare the first match with a later one on the same device.

### Performance profiles

Choose **Settings → Performance profile**, then stop and start the bot. Your choice stays on this device. Changing it during a run does not interrupt that run.

- **Auto** (default) keeps the existing device tuning and respects your provider and thread settings.
- **Balanced** requests 2 detection threads and uses the same 180 ms detail budget as Auto.
- **Performance** requests 3 threads and allows 260 ms. Try this first on a high-end phone.
- **Ultra** requests 4 threads and allows 320 ms. More threads can increase heat and battery use without reducing delay. When four consecutive admitted frames each take at least 210 ms for the combined menu and entity checks, Ultra shares a menu reader while terrain inference is running and lowers the 640 → 512 budget to 180 ms for the next detector window decision. It still checks six detector samples for the normal step-down. With fresh terrain, Ultra can bring a refresh forward before the next check would consume the remaining slack, starting it after the guarded input batch on that frame. Eight consecutive checks at or below 180 ms restore normal scheduling, not a higher model resolution. These thresholds measure processing time, not end-to-end response time.

After a 640 → 512 step, Ultra can keep the previous detector in memory if its measured cost was at most 600 ms. If 512 loses the player just after an admitted observation, Ultra can use 640 for up to four subsequent fresh frames, with a cooldown. It never reuses a player box or lowers confidence. Input stops on a miss and still requires two fresh observations. If terrain is stale, Ultra can request another background sample after the configured delay, at least one second and twice the expected cost (101–999 ms).

In a host replay of the in-match menu checks (76 samples per build, alternating order), sharing the draw check reduced median time from 46.1 to 41.4 ms and p95 from 53.2 to 48.8 ms. This measures the menu check alone, not phone response time.

Manual profiles use XNNPACK with CPU fallback and request 2 terrain threads. Android may expose fewer cores. These choices override provider and thread settings for the run without rewriting your config. The budget only affects when detection steps down from 640 to 512 pixels wide. Thermal limits, input deadlines and playstyle decisions stay the same.

Compare the same mode after warm-up using **frame age at decision**, not thread count. The local diagnostics include the active profile, app CPU share across available cores and Android thermal status where available. Ultra also reports per-core frequency readings in kHz (`na` when unavailable), sampling cost and background terrain scheduling. These are snapshots, not proof of thermal throttling. Switch back to Auto if delays grow over time.

### Measured timings

| Metric | Galaxy S26 Ultra | VMOS |
| :--- | ---: | ---: |
| Entity detection | 105 ms | 1,076 ms |
| Processing loop | 230 ms | 1,192 ms |
| Frame age at decision | 248 ms | 1,237 ms |

**Frame age** tells you how old the screen image was when the bot decided what to do. It does not include the time until a touch takes effect. The rows overlap; do not add them together.

These are separate development runs, not a controlled benchmark. Capture sizes were 1560×720 on the phone and 1024×640 on the Android 13 cloud device. Both reported XNNPACK. Detection uses the median of logged samples; loop time and frame age use the median of reported window medians, rounded to milliseconds.

## Device testing

**Showdown Navigator · development build** — A recorded Solo Showdown match showed the new playstyle in action with Ultra enabled and the Pyla overlay visible in the saved video. Tracking paused briefly several times. Picking up power cubes in one match does not prove that the script reliably targets them. This is not a live test of the signed release APK.

**Development build · Android 13 cloud device** — Round 4 required an inactivity reconnect. With auto-pick disabled, rounds 5–9 finished without another disconnect, and round 10 started automatically. That sequence covered **8 min 45 s**, not a 30-minute endurance test. It did not verify every ability or the new MP4 recorder. Two separate auto-pick attempts stopped before play because the app could not confirm the selection.

[Device test summary](docs/VMOS_ACCEPTANCE.md) · [Known issues](docs/KNOWN_ISSUES.md)

<details>
<summary><strong>Which screens and devices have been tried?</strong></summary>

Across development builds, testing included a Galaxy S26 Ultra and a cloud Android 13 device configured for 16:9, 20:9 and 4:3. A simulated 4:3 layout does not establish support for physical tablets or unfolded phones. On a slow CPU, a recognition cycle can take 0.7–1.1 seconds, delaying movement and attacks.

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

The debug APK is in `app/build/outputs/apk/debug/`. Its debug signature cannot update an owner-signed release. See the [integration notes](docs/PYLA_0823.md) for the on-device models and recognition checks.

## Credits and license

PylaAndroid is based on **PylaAI** by **AngelFire** and **iyordanov**. The Android port adapts their models, playstyles and logic for on-device use. PylaAI-derived material is licensed under [CC BY-NC 4.0](licenses/CC-BY-NC-4.0.txt). See [NOTICE](NOTICE) for attribution and additional model license information.

**Non-commercial only. PylaAndroid must never be sold.** See [LICENSE](LICENSE) for permissions and restrictions. This project is unofficial and is not endorsed by Supercell.
