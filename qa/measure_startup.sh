#!/usr/bin/env bash
# Run after LauncherFlowTest on a connected emulator with the debug app installed.
set -euo pipefail

component=com.minimalist.launcher.debug/com.minimalist.launcher.ui.launcher.LauncherActivity
samples=()
for attempt in {1..5}; do
    result=$(adb shell am start -S -W -a android.intent.action.MAIN \
        -c android.intent.category.HOME -n "$component" | tr -d '\r')
    status=$(awk '$1 == "Status:" {print $2}' <<< "$result")
    state=$(awk '$1 == "LaunchState:" {print $2}' <<< "$result")
    duration=$(awk '$1 == "TotalTime:" {print $2}' <<< "$result")
    if [[ "$status" != ok || ! "$duration" =~ ^[1-9][0-9]*$ || (-n "$state" && "$state" != COLD) ]]; then
        printf 'Invalid cold-start result on attempt %s:\n%s\n' "$attempt" "$result" >&2
        exit 1
    fi
    samples+=("$duration")
done

mapfile -t ordered < <(printf '%s\n' "${samples[@]}" | sort -n)
samples_csv=$(IFS=,; echo "${samples[*]}")
printf 'LAUNCHER_STARTUP samples_ms=%s median_ms=%s range_ms=%s..%s (informational only, process-cold debug emulator)\n' \
    "$samples_csv" "${ordered[2]}" "${ordered[0]}" "${ordered[4]}"
