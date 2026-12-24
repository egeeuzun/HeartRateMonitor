# Heart Rate Monitor

This is a very simple Android app to measure your heart rate, using your phone's heart rate sensor. Optionally, it can also save measurements to an internal database.

I mainly made this app because I wanted to get readings from the sensor without using Samsung Health. It should work with all phones that have an integrated heart rate sensor like the Samsung Galaxy S7, S8, S9, S10 and more.

## Stress measurement

The Stress tab estimates your stress level from heart rate variability (RMSSD) during a one minute measurement. This requires a sensor that reports single beats (`TYPE_HEART_BEAT`) or the raw optical signal; whether apps can access these depends on the phone and its firmware. If you set your age group and sex, the score compares you to typical values (Voss et al. 2015); these come from 5 minute ECG recordings, so this is an approximation. If the optical signal is too noisy or the finger moves too much, the measurement is rejected instead of showing a wrong score; this check was tuned with simulated signals only and is not possible for `TYPE_HEART_BEAT`. The score is a heuristic, not Samsung's algorithm, and not a medical diagnosis.

The original app is **unmaintained**, as I sadly no longer use a phone with a heart rate sensor. It is a very basic app, so it should still work fine for a long time.

## Modified version

This is a modified version of [HeartRateMonitor](https://github.com/Eco-Gaming/HeartRateMonitor) by Eco-Gaming, last changed in December 2026. In the app it is called Pulse (Nabız in Turkish, Puls in German). Changes:

- stress measurement based on heart rate variability
- new history with charts
- new design, icon and navigation
- Turkish translation

Like the original, it is licensed under [GPL-3.0](LICENSE).
