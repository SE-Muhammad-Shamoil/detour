# Detour

**Scroll less, without quitting cold.**

Detour is an Android app that swaps the apps you overuse for ones you'd rather spend time on, half an hour at a time. Instead of blocking a social app outright, every 30 minutes Detour rolls the dice: sometimes the app opens, sometimes it's swapped for something better, and you never get to switch back.

<p align="center">
  <img src="docs/screenshots/welcome.png" width="260" alt="Welcome screen">
  &nbsp;&nbsp;
  <img src="docs/screenshots/how-it-works.png" width="260" alt="How it works screen">
</p>

> **Status:** early prototype. Works on a real device. Not on the Play Store yet.
>
> **[Download the latest APK](https://github.com/SE-Muhammad-Shamoil/detour/releases/latest)** (Android 10+)

## How it works

You make **pairs**: an app you want to scroll less (say, a social app), and one or more **swap apps** that can take its place (a reading app, a language app, anything). Each app in a pair gets a **share** of the half hours.

Every 30 minutes, Detour picks one app per pair, weighted by those shares:

| The roll lands on | What happens when you open the restricted app |
| --- | --- |
| **The restricted app** (an *open* half hour) | A short pause (10 s by default) before you can continue. You can switch to a swap app at any moment, but **switching is one way**: the restricted app stays locked for the rest of the half hour. |
| **A swap app** (a *swapped* half hour) | The restricted app stays closed. The only way forward is the swap app that won the roll. |

A few details make it hard to game:

- **Each half hour is rolled once.** The result comes from a fixed seed, the half hour and the pair, so reopening the app never re-rolls it.
- **The restricted app eases off over time.** Its share drops a couple of points a day (configurable), down to a floor, and the swap apps absorb the difference.
- **Rules are locked while Detour runs.** To edit a pair or the rules you have to pause first. That's a deliberate step, and it asks you to confirm.
- **A notification always shows the current half hour**, so there's no reason to open the app "just to check".

## Features

- **Pairs with percentage shares.** One restricted app can have several swap apps. Drag a slider and the others rebalance to keep 100%.
- **Onboarding.** Pick an app (installed social apps are suggested), add swap apps, set shares, grant permissions.
- **Three-tab app.** *Today* shows what each pair is doing right now, *Pairs* holds your setup, and *Settings* holds the rules and detection.
- **Walkthrough.** A first-run spotlight tour of the main screens. It can be replayed from Settings.
- **The gate screen.** A calm countdown ring, the swap apps as one-tap buttons, and no way back once you switch.
- **Light, quiet design.** Warm off-white surfaces, one accent colour, real app icons. No gradients or gimmicks.
- **No internet permission.** Detour never sends anything anywhere. Everything stays on the device.

## Detection: works without Accessibility

Many banking apps refuse to run while an Accessibility service is on, so people turn it off and forget to turn it back on. Detour is built so that **Accessibility is optional**:

| Mode | How it detects the app | Needs |
| --- | --- | --- |
| **Default** | Polls Android's usage events (about every 0.6 s, only while the screen is on) | Usage access, Display over other apps |
| **Instant detection** (optional) | Listens for window changes. It reads only the package name, never screen content, and never types or taps. | Accessibility, off by default |

Usage access **always runs underneath as the fallback**. If you turn Accessibility off for a banking app and forget about it, Detour keeps working, a split second slower.

## Permissions

| Permission | Why | Required |
| --- | --- | --- |
| Usage access | See which app is in front | Yes |
| Display over other apps | Allowed to bring the gate screen up from the background | Yes |
| Notifications | Show the current half hour | Recommended |
| Unrestricted battery | Stop the system from killing the background service | Recommended |
| Accessibility | Instant detection | Optional |

**On Xiaomi, Redmi and POCO phones** (MIUI/HyperOS), also turn on **Autostart** and **"Display pop-up windows while running in the background"**. The app links to both screens. MIUI blocks the gate silently without them.

## Build and run

Requirements: JDK 17 and the Android SDK (platform 36). No Android Studio needed.

```bash
git clone https://github.com/SE-Muhammad-Shamoil/detour.git
cd detour
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # point at your SDK
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Minimum Android version: 10 (API 29). Target: Android 16 (API 36).

## Project structure

The app has **no third-party dependencies**: plain Android framework and Kotlin, with views built in code.

```
app/src/main/kotlin/app/detour/
├── Schedule.kt                  # 30-minute blocks, weighted deterministic rolls, ease-off, share rebalancing
├── Settings.kt                  # Pairs (JSON in SharedPreferences), rules, stats, locks
├── Gatekeeper.kt                # Decides when to show the gate; shared by both detectors
├── WatcherService.kt            # Foreground service: Usage access polling + status notification
├── DetourAccessibilityService.kt# Optional instant detection
├── GateActivity.kt              # The screen shown over a restricted app
├── OnboardingActivity.kt        # First-run flow
├── MainActivity.kt              # Today / Pairs / Settings tabs, rule sheets, walkthrough hook
├── PairEditActivity.kt          # Create and edit a pair
├── ShareEditor.kt               # Sliders + stacked bar that always total 100%
├── AppPickerActivity.kt         # Searchable app list
├── PermissionsActivity.kt       # Permission status and shortcuts (incl. Xiaomi)
├── CoachMarks.kt                # Spotlight walkthrough overlay
├── Ui.kt, Views.kt              # Design system: colours, type, buttons, lists, ring and bar views
├── Perms.kt                     # Permission checks and settings intents
└── BootReceiver.kt              # Restart after reboot or update
```

## Known limitations

- In the default mode, the restricted app can flash for a fraction of a second before the gate covers it. Instant detection removes this.
- Some manufacturers (Xiaomi, Samsung, OnePlus and others) kill background services aggressively. The battery and Autostart settings matter.
- Tested on Android 12 (MIUI). Newer Android versions should work but are less tested.
- Google Play reviews Accessibility use strictly. A Play release will need a clear declaration for the optional detection mode.

## Roadmap

- [ ] Home-screen widget showing the current half hour
- [ ] Weekly stats: minutes moved from restricted apps to swap apps
- [ ] Schedules (for example, no restrictions on weekends)
- [ ] iOS version using the Screen Time APIs
