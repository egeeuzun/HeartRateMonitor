# Pulse – Heart Rate & Stress Monitor

[![Build](https://github.com/egeeuzun/HeartRateMonitor/actions/workflows/build.yml/badge.svg?branch=stress-measurement)](https://github.com/egeeuzun/HeartRateMonitor/actions/workflows/build.yml)

An open source Android app that measures your heart rate and stress with the heart rate sensor built into your phone. All measurements stay on your phone.

## Screenshots

| Heart rate | Measuring stress | Stress result |
|:---:|:---:|:---:|
| <img src="docs/screenshots/heart-rate.png" width="240" alt="Heart rate screen with the last measurements"> | <img src="docs/screenshots/stress-measuring.png" width="240" alt="Running one minute stress measurement"> | <img src="docs/screenshots/stress-result.png" width="240" alt="Stress score with variability and average"> |
| **History** | **Charts** | **Dark theme** |
| <img src="docs/screenshots/history.png" width="240" alt="List of all measurements"> | <img src="docs/screenshots/charts.png" width="240" alt="Stress chart of one day"> | <img src="docs/screenshots/stress-dark.png" width="240" alt="Stress result in the dark theme"> |

The screenshots show sample data.

## Features

- Heart rate measurement
- Stress score from a one minute measurement
- History with charts for day, week and month
- Light, dark and AMOLED theme, dynamic colors
- Opens in the language of your phone
- No internet permission, no account, no ads

## Requirements

- Android 7.0 or newer
- A phone with an integrated heart rate sensor, like the Samsung Galaxy S7, S8, S9 or S10
- For stress, the phone must give apps access to single heart beats (`TYPE_HEART_BEAT`) or to the raw optical signal. This depends on the phone and its firmware.

## How stress is measured

The score is calculated from heart rate variability (RMSSD): the less the time between your heartbeats varies, the higher the score. If you set your age group and sex, you are compared to typical values from 5 minute ECG recordings ([Voss et al. 2015](https://doi.org/10.1371/journal.pone.0118308)).

When the raw optical signal is used, recordings with too much noise or finger movement are rejected instead of showing a wrong score. This check was tuned with simulated signals and has not been compared to an ECG yet.

## Download

Every push is built by [GitHub Actions](https://github.com/egeeuzun/HeartRateMonitor/actions/workflows/build.yml). Open the latest successful run and download `pulse-debug-apk` under *Artifacts* (requires a GitHub account). Each build may be signed with a different key, so uninstall the previous one first. This deletes the saved measurements.

## Build

Requires JDK 17 or newer and the Android SDK.

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # run the tests
```

## Credits and license

This is a modified version of [HeartRateMonitor](https://github.com/Eco-Gaming/HeartRateMonitor) by Eco-Gaming, last changed in December 2026. Stress measurement, the history with charts, the design and translations were added or changed. The original app is no longer maintained.

Licensed under [GPL-3.0](LICENSE), like the original.
