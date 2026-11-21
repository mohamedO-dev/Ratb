#!/usr/bin/env bash
# Install the debug app + test APK, push the fetched samples, run the on-device
# Vosk benchmark, and pull the transcripts for scoring.
#
# Gradle's connectedDebugAndroidTest uninstalls the app first, which deletes the
# external files directory, so the APKs are installed explicitly and the test is
# started with `am instrument`.
#
# Usage: ANDROID_SERIAL=emulator-5554 ./tools/asr-bench/run_android.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SAMPLES_DIR="${SAMPLES_DIR:-$ROOT/tools/asr-bench/.samples}"
RESULTS_DIR="${RESULTS_DIR:-$ROOT/tools/asr-bench/.results}"
PACKAGE="com.sabbeh.app"
TEST_PACKAGE="$PACKAGE.test"
RUNNER="androidx.test.runner.AndroidJUnitRunner"
DEVICE_BENCH_DIR="files/asr-bench"

if [[ ! -f "$SAMPLES_DIR/manifest.json" ]]; then
  echo "No samples in $SAMPLES_DIR. Run:" >&2
  echo "  python3 tools/asr-bench/fetch_samples.py --out $SAMPLES_DIR" >&2
  exit 1
fi

cd "$ROOT"
./gradlew :app:installDebug :app:installDebugAndroidTest --console=plain

# Scoped storage does not let the app read a shell-created external directory,
# so samples are copied into app-private storage through run-as.
ADB_SERIAL_ARGS=()
if [[ -n "${ANDROID_SERIAL:-}" ]]; then
  ADB_SERIAL_ARGS=(-s "$ANDROID_SERIAL")
fi
adb "${ADB_SERIAL_ARGS[@]}" shell "run-as $PACKAGE mkdir -p $DEVICE_BENCH_DIR"
for sample in "$SAMPLES_DIR/manifest.json" "$SAMPLES_DIR"/*.wav; do
  name="$(basename "$sample")"
  adb "${ADB_SERIAL_ARGS[@]}" shell "run-as $PACKAGE sh -c 'cat > $DEVICE_BENCH_DIR/$name'" < "$sample"
done

mkdir -p "$RESULTS_DIR"
INSTRUMENTATION_LOG="$RESULTS_DIR/instrumentation.log"
set +e
adb "${ADB_SERIAL_ARGS[@]}" shell am instrument -w -r \
  -e class com.sabbeh.app.AsrBenchmarkTest \
  "$TEST_PACKAGE/$RUNNER" | tee "$INSTRUMENTATION_LOG"
STATUS=${PIPESTATUS[0]}
set -e

if ! grep -qE "OK \([0-9]+ tests?\)" "$INSTRUMENTATION_LOG" ||
  grep -qE "FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|INSTRUMENTATION_STATUS_CODE: -4" "$INSTRUMENTATION_LOG"; then
  echo "Instrumentation did not pass; see $INSTRUMENTATION_LOG" >&2
  exit 1
fi

adb "${ADB_SERIAL_ARGS[@]}" exec-out "run-as $PACKAGE cat $DEVICE_BENCH_DIR/vosk-android.json" \
  > "$RESULTS_DIR/vosk-android.json"

python3 "$ROOT/tools/asr-bench/score.py" \
  --manifest "$SAMPLES_DIR/manifest.json" \
  --results "$RESULTS_DIR/vosk-android.json" \
  --out "$RESULTS_DIR/summary-android.json" \
  --markdown "$RESULTS_DIR/summary-android.md"

exit "$STATUS"
