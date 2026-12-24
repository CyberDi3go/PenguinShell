#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Run the same four JVM probes on the working tree or a local Git revision.
# All build products stay outside the checkout. The Android SDK is not needed.
set -euo pipefail
cd "$(dirname "$0")/.."
temp="$(mktemp -d)"
trap 'rm -rf -- "$temp"' EXIT

# Keep the timing probes identical in both runs. Compare just their outputs.
# CPU timings vary with system load, so only a change in results fails the run.
if [[ ${1:-} == --compare && $# == 2 ]]; then
    bash packaging/benchmarks.sh "$2" | tee "$temp/before"
    bash packaging/benchmarks.sh | tee "$temp/after"
    for run in before after; do
        grep -Eo '(resultados|checksum|pose)=[^[:space:]]+' "$temp/$run" > "$temp/$run.keys"
    done
    diff -u "$temp/before.keys" "$temp/after.keys"
    echo "Matching results: $(wc -l < "$temp/after.keys")"
    exit 0
fi
if (( $# > 1 )) || [[ ${1:-} == --compare ]]; then
    echo "Usage: $0 [[--compare] git-revision]" >&2
    exit 2
fi
base=app/src/main/java/org/nivoshell/penguinshell
src=$base
if (( $# )); then
    commit="$(git rev-parse --verify --end-of-options "$1^{commit}")"
    git archive "$commit" -- "$base" | tar -xf - -C "$temp"
    src="$temp/$base"
    echo "Revision $commit"
else
    echo "Working tree"
fi
mkdir "$temp/classes"
# Revisions before the rubber icons have no Squash.java.
mobile=("$src/ui/mobile/Flow.java")
if [[ -f "$src/ui/mobile/Squash.java" ]]; then mobile+=("$src/ui/mobile/Squash.java"); fi
javac --release 17 -d "$temp/classes" \
    "${mobile[@]}" packaging/FlowBenchmark.java \
    "$src/ui/desktop/"{DesktopWire,DesktopInput}.java packaging/DesktopWireBenchmark.java

# Some components lived in VtScreen.kt before the split.
terminal=()
for name in VtScreen AltScreenSplitter CsiParameters AnsiStripper SessionLineAssembler OutputBurst; do
    file="$src/ui/linux/$name.kt"
    if [[ -f "$file" ]]; then terminal+=("$file"); fi
done
kotlinc "${terminal[@]}" "$src/core/"{AppMatcher,AppGhost,AppPrefs,AppKey}.kt \
    packaging/{SearchBenchmark,TerminalBenchmark}.kt -include-runtime -d "$temp/probes.jar"

for probe in core.SearchBenchmark ui.linux.TerminalBenchmark ui.desktop.DesktopWireBenchmark ui.mobile.FlowBenchmark; do
    echo "== $probe =="
    java -XX:ActiveProcessorCount=1 -Xms256m -Xmx256m -cp "$temp/classes:$temp/probes.jar" \
        "org.nivoshell.penguinshell.$probe"
done
