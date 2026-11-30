# Yogi Kaal (काल) ⏳

<img src="icon_preview.png" width="120" align="right" />

**Your clock measures time. Kaal measures how it *feels*.**

Every clock ever made measures real time. But nobody lives in real time: an hour in a waiting room and an hour with
friends are the same on the clock and completely different in your life. Yogi Kaal is a clock for that second,
felt time. It learns **what makes your time fly, what makes it drag, which hours stretch, and how long your days
really feel**. No ads, no account, and **no internet permission at all**.

## 🔔 How it works
1. Turn on chimes. Kaal rings at **random** moments in your waking hours (random, so you can't learn a rhythm).
2. When it rings, without looking at any clock, **turn the dial**: *how long since the last chime?*
   The notification hides its time stamp, and the answer screen hides the status-bar clock.
3. Tag what you were doing, your mood, whether you were bored or busy, and whether you were "lost in it".
4. Kaal reveals the real gap: *"You felt 50 min. It was really 1 h 12 min. Time flew 0.69×"* 🕊️

Honest by design: a chime that waits more than 30 minutes expires, an 8-hour gap (overnight) starts a new chain
instead of being asked about, and if you admit "I saw a clock", the answer isn't counted.

## ⏳ Now: the dual clock
A real clock with **gold** hands and a **violet felt-time clock** running at today's measured speed. The violet
wedge between them is your *time drift*. It also shows today's measured stretch against how long it felt.

## 📊 Insights: your personal map of time
* **Activities**, ranked from "flies" 🚀 to "drags" 🐌 (work, phone, travel, cooking, prayer, gaming… plus your own).
* **Hours of the day**: which hours stretch and which vanish.
* **Mood, pace and absorption**: how boredom, busyness and "flow" bend your time.
* 🌊 **Flow recipe**: when time flew *and* you were happy, and what you were doing.
* 🕳️ **Time thieves**: when time vanished and you *weren't* happy (often scrolling).
* **Last days** compared, and a **forecast** of which hours will drag for the rest of today.
* 🎂 **Felt age** (optional): how long a year feels to you now compared with age 10, and how to stretch time.
* Overall factor, typical guessing error, missed chimes; export everything as CSV.

## 🎯 Train: the clock inside your head
| Game | Measures |
|---|---|
| ✋ Hold | press and hold for exactly N seconds: **inner clock speed** (production) |
| 🔊 Copy the sound | hear a tone, hold for the same length: **memory for time** (reproduction) |
| 🫧 How long was that? | watch a breathing bubble, guess its seconds: **estimation** |
| 🥁 Your tempo | tap at your natural pace: your **personal beat** (BPM) and steadiness |

Result: *"Your inner clock runs 12% FAST"*, with its typical error.

## The science
Attention (the "watched pot"), emotion (fear and excitement speed the inner clock up), memory (the holiday paradox)
and age (Janet's idea that years shrink as life grows). Ratios are averaged geometrically, so 2× slow and 2× fast
balance out, and per-hour forecasts are shrunk towards your overall average until there's enough data.

## Building
Put this folder in its own GitHub repository. **Actions** runs the unit tests (`KaalTest.kt`), builds
**YogiKaal.apk** and publishes it as Release `vNN`.
* Package `com.yogi.kaal`, Android 6.0+, signed with the same key as the other Yogi apps.
* Only AndroidX core and appcompat. Permissions: notifications and starting after reboot (to keep chimes going).
