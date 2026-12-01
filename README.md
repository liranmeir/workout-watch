# workout-watch

Wear OS app (Pixel Watch) for [workout-tracker](https://github.com/liranmeir/workout-tracker):
pick today's workout, walk through the sets on your wrist (supersets in order), change the weight
with −/+, mark a set with ✓, rest timer with vibration, timed holds. Everything syncs live with the
web app through its `/api/watch/*` API.

Kotlin + Compose for Wear OS. Standalone: the watch talks to the server directly (through the
phone's Bluetooth connection or Wi-Fi); no phone app needed.

## One-time setup

1. **Server token.** In Vercel → workout-tracker → Settings → Environment Variables add
   `WATCH_SECRET_LIRAN` = a random string of 24+ chars (e.g. `openssl rand -hex 20`), then redeploy.
2. **Get the APK.** Either download `workout-watch-apk` from the latest successful run under
   *Actions*, or open the project in Android Studio and build it.
3. **Enable debugging on the watch.** Settings → System → About → tap *Build number* 7 times.
   Then Settings → Developer options → turn on *ADB debugging* and *Wireless debugging*.
4. **Connect and install** (computer on the same Wi-Fi as the watch):
   ```sh
   adb pair <ip>:<pair-port>      # "Pair new device" on the watch shows the code and port
   adb connect <ip>:<port>
   adb install -r app-debug.apk
   ```
5. **Give the watch its token** (stored on the watch only, never built into the APK):
   ```sh
   adb shell am start -n com.liranmeir.workoutwatch/.MainActivity --es token <WATCH_SECRET_LIRAN>
   ```
   Optional: `--es baseUrl https://…` to use another deployment (default `https://workout.liranmeir.com`).

Updates: `adb install -r` the new APK. The debug key is fixed (`app/debug.keystore`), so updates
install over the old version and keep the token.

## Using it

- Home: today's workout first; "המשך" resumes a session opened in the last 12 hours (also one
  started on the phone).
- Set screen: ✓ marks the set (and saves the weight), −/+ changes the weight (2.5 kg from 20 kg
  up, 1 kg below), swipe to move between steps, ☰ for the full list and "סיים אימון".
- After a set the rest timer starts (60 s after a round; none between superset partners);
  +15 extends, ⏭ skips, the watch vibrates when it ends.
- Timed holds (פלאנק etc.): tap ▶ to start the countdown.

## Development

- `./gradlew testDebugUnitTest assembleDebug` (CI runs the same on every push/PR).
- Pure logic lives in `Logic.kt` with JUnit tests in `app/src/test`.
