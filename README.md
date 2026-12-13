<div align="center">

# PulseNudge

**Interval wellness nudges for Wear OS paired with a Jetpack Compose & Room Android companion app.**

[![Version](https://img.shields.io/badge/Version-v2.3.0-60B8FF?style=for-the-badge)](https://github.com/dhirendrabhatta29-lab/PulseNudge/releases/tag/v2.3.0)
[![Platform](https://img.shields.io/badge/Platform-Android%20%2B%20Wear%20OS-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/wear)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-Phone%2026%20%7C%20Wear%2030-informational?style=for-the-badge)](https://developer.android.com/tools/releases/platforms)
[![AGP](https://img.shields.io/badge/AGP-8.7.3-0F9D58?style=for-the-badge)](https://developer.android.com/build)

[Features](#-features) • [Screenshots](#-screenshots) • [Architecture](#-architecture) • [Download APKs](#-downloads--installation) • [Build from Source](#-build-from-source)

</div>

---

## Overview

**PulseNudge** is a multi-module Android & Wear OS wellness companion built with **Jetpack Compose**, **Wear Compose**, **Wear OS Tiles**, **Room**, and the **Wearable Data Layer API**. It delivers timely, haptic interval nudges directly on your wrist—for hydration, standing, steps, 20-20-20 eye rest, posture checks, and stretching—while keeping your daily rings, calendar history, activity log, and schedule configuration synchronized with your phone.

---

## ✨ Features

- **⌚ Standalone Wear OS Nudge Engine**: Exact/alarm-driven interval scheduling (`NudgeScheduler`, `NudgeAlarmReceiver`, `BootReceiver`) with tactile haptics (`WearHaptics`) and a dedicated Wear OS Tile (`PulseNudgeTileService`).
- **📱 Material 3 Android Companion**: Four-tab phone experience (**Today**, **Calendar**, **Log**, **Settings**) backed by a local **Room** database (`PulseNudgeDatabase`).
- **🔄 Bidirectional Wearable Sync**: Real-time synchronization via Google Play Services Wearable `MessageClient` and `DataClient` (`SyncPaths`: `/pulsenudge/log_event`, `/pulsenudge/config`, `/pulsenudge/batch_logs`, `/pulsenudge/totals_sync`).
- **🌙 Quiet Hours & Engine Pause**: Configure quiet hours (default `22:00 – 07:00`) or pause the nudge engine from either the watch or the phone.
- **📊 Daily Rings & Deficit Calendar**: Track overall goal completion, streaks, per-habit progress, response latency, and monthly goal-met/partial/missed indicators.

### Built-in Habits

| Habit | Prompt | Increment | Default Interval | Daily Goal | Accent |
| :--- | :--- | :---: | :---: | :---: | :---: |
| **Water** | Drink Water | `+250 ml` | Every `45 min` | `2500 ml` | `#60B8FF` |
| **Stand** | Stand & Stretch | `+2 min` | Every `60 min` | `12 min` | `#F7C664` |
| **Steps** | Take Steps | `+150 steps` | Every `60 min` | `6000 steps` | `#5CE1A6` |
| **Eye Rest** | 20-20-20 Eye Rest | `+1 break` | Every `20 min` | `16 breaks` | `#B89CFF` |
| **Posture** | Posture Check | `+1 check` | Every `50 min` | `10 checks` | `#FF7E96` |
| **Stretch** | Neck & Wrist Stretch | `+3 min` | Every `120 min` | `12 min` | `#56D8C8` |

---

## 📸 Screenshots

### Android Companion App

<table>
  <tr>
    <td align="center" width="25%"><strong>Today Dashboard</strong></td>
    <td align="center" width="25%"><strong>Calendar & History</strong></td>
    <td align="center" width="25%"><strong>Activity Log</strong></td>
    <td align="center" width="25%"><strong>Settings & Sync</strong></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/phone-dashboard.png" alt="Phone Today Dashboard" width="100%"/></td>
    <td><img src="docs/screenshots/phone-calendar.png" alt="Phone Calendar Screen" width="100%"/></td>
    <td><img src="docs/screenshots/phone-activity.png" alt="Phone Activity Log" width="100%"/></td>
    <td><img src="docs/screenshots/phone-settings.png" alt="Phone Settings Screen" width="100%"/></td>
  </tr>
</table>

### Wear OS Watch App

<table>
  <tr>
    <td align="center" width="33%"><strong>Next Nudge Countdown</strong></td>
    <td align="center" width="33%"><strong>Daily Rings</strong></td>
    <td align="center" width="33%"><strong>Nudge Engine & Quick Log</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/watch-home.png" alt="Watch Next Nudge" width="240"/></td>
    <td align="center"><img src="docs/screenshots/watch-habits.png" alt="Watch Daily Rings" width="240"/></td>
    <td align="center"><img src="docs/screenshots/watch-engine.png" alt="Watch Nudge Engine" width="240"/></td>
  </tr>
</table>

---

## 🏗 Architecture

```mermaid
flowchart LR
    subgraph Common[":common (Shared Contract)"]
        SC["SyncContract.kt<br/>HabitType • ScheduleConfig • HabitLogEntry"]
    end

    subgraph Mobile[":mobile (Android Companion)"]
        MUI["Compose Material 3 UI<br/>Dashboard • Calendar • Log • Settings"]
        ROOM["Room Database<br/>PulseNudgeDatabase / HabitLogDao"]
        MSYNC["PhoneSyncManager &<br/>PhoneWearListenerService"]
        MUI --> ROOM
        MUI --> MSYNC
    end

    subgraph Wear[":wear (Wear OS App)"]
        WUI["Wear Compose Pager & NudgeActivity"]
        TILE["PulseNudgeTileService"]
        SCHED["NudgeScheduler & NudgeAlarmReceiver"]
        WSYNC["WearSyncManager &<br/>WearConfigListenerService"]
        WUI --> SCHED
        WUI --> WSYNC
        TILE --> WSYNC
    end

    SC --> Mobile
    SC --> Wear
    MSYNC <-->|"Wearable Data Layer<br/>MessageClient / DataClient"| WSYNC
```

---

## 📦 Downloads & Installation

Pre-built **Debug** and **Release** APKs for both **Phone** and **Wear OS** are published on the [**GitHub Releases (v2.3.0)**](https://github.com/dhirendrabhatta29-lab/PulseNudge/releases/tag/v2.3.0) page:

| Artifact | Target | Build Type | Notes |
| :--- | :--- | :--- | :--- |
| `PulseNudge-phone-v2.3.0-debug.apk` | Android Phone (API 26+) | Debug | Signed with debug key; ready to sideload |
| `PulseNudge-phone-v2.3.0-release-unsigned.apk` | Android Phone (API 26+) | Release | Unsigned release APK |
| `PulseNudge-wear-v2.3.0-debug.apk` | Wear OS Watch (API 30+) | Debug | Signed with debug key; ready to sideload |
| `PulseNudge-wear-v2.3.0-release-unsigned.apk` | Wear OS Watch (API 30+) | Release | Unsigned release APK |

> [!IMPORTANT]
> **Wearable Data Layer Sync Requirement**: Both the `:mobile` and `:wear` APKs share `applicationId = "com.pulsenudge.app"` and **must be signed with the same signing key** for `MessageClient` and `DataClient` sync to work between your phone and watch. For quick testing, install both `-debug.apk` files.

### Install via ADB

```bash
# 1. Install on your connected Android Phone
adb -s <PHONE_SERIAL> install -r PulseNudge-phone-v2.3.0-debug.apk

# 2. Install on your Wear OS Watch (via Wireless Debugging)
adb -s <WATCH_IP_OR_SERIAL> install -r PulseNudge-wear-v2.3.0-debug.apk
```

---

## 🛠 Build from Source

### Prerequisites
- **JDK 17**
- **Android SDK** (`compileSdk = 35`, `minSdk = 26` for phone, `minSdk = 30` for wear)
- **Gradle 8.11.1** (included via Gradle Wrapper)

### Build Commands

```bash
git clone https://github.com/dhirendrabhatta29-lab/PulseNudge.git
cd PulseNudge

# Build Debug & Release APKs for both Phone and Watch
./gradlew :mobile:assembleDebug :mobile:assembleRelease :wear:assembleDebug :wear:assembleRelease
```

Generated APKs are placed under:
- `mobile/build/outputs/apk/debug/` and `mobile/build/outputs/apk/release/`
- `wear/build/outputs/apk/debug/` and `wear/build/outputs/apk/release/`

---

## 📁 Project Structure

```text
PulseNudge/
├── common/                 # Shared Kotlin serialization models & sync paths (SyncContract.kt)
├── mobile/                 # Android companion app (Jetpack Compose, Material 3, Room, Sync)
├── wear/                   # Wear OS app (Wear Compose, Tiles, AlarmManager, Haptics, Sync)
├── docs/screenshots/       # Live device screenshots (Galaxy S23 & Galaxy Watch7)
├── gradle/                 # Version catalog (libs.versions.toml) & Gradle wrapper
├── build.gradle.kts
└── settings.gradle.kts
```
