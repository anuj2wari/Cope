# COPE

**Think before you scroll.** An Android app that asks why you want to open a distracting app, and decides whether you get in. It runs on your phone: no account, no ads, no internet permission.

## Features

### The gate
- Daily time limits per app, or one shared limit for a group
- Schedules (mornings, work, wind down, or your own)
- A breathing pause, then you give your reason
- A Guard that allows or refuses, and replies with attitude
- If you insist, a reality check and a short override that you have to type for

### The Guard
- Optional AI model that runs on the phone, with a built-in word judge as backup
- Learns from your ratings and the examples you teach it
- Personalities, five strictness levels, trusted and banned words, practice chat

### Staying locked in
- Focus and Pomodoro sessions with saved presets and a celebration when you finish
- Hard lock for chosen apps or every app, with no early unlock
- Rule lock: freeze your limits and settings for up to 30 days

### Growth
- Habit tracker with streaks and celebrations
- Daily tasks that adapt to what you finish
- Clean-day streak with relapse log and urge helper
- "The one thing today", shown at the gate
- A daily dose of humour

### Insights
- Weekly and monthly screen time, top apps and busiest hours
- Exportable report with charts and advice, plus CSV

### Look
- Animated day and night scenery
- Tap for blossoms in light mode, stars in dark mode

## Install
1. Fork or clone this repo. GitHub Actions builds the APK on each push.
2. Open **Actions**, pick the latest green run and download the APK under **Artifacts**.
3. Install it, then allow **usage access** and turn on the gate under **Accessibility**.
4. If Android blocks the switch: Settings > Apps > COPE > menu > **Allow restricted settings**.

Needs Android 10 or newer on an arm64 phone.

### Optional AI
Download a `.litertlm` model (for example Gemma 4 E2B, about 2.5 GB) and import it in the **Guard** tab. The model is not part of this repo; check its licence.

## Permissions and privacy
| Access | Why |
|---|---|
| Usage access | To measure screen time |
| Accessibility | To see which app is opened. It is set not to read screen content |

The internet permission is removed in the manifest. Your data stays on the phone unless you export it.

## Limitations
You can still turn the gate off in Android settings or uninstall the app. It adds friction; it is not parental control.

The signing key in this repo is a public debug key. Only install APKs you built yourself.

## Built with
Kotlin, Jetpack Compose, LiteRT-LM, GitHub Actions.

Some ideas were inspired by Threshold. Built with AI assistance (Claude).

## Licence
MIT. See `LICENSE`.
