#!/usr/bin/env bash
set -euo pipefail

CSV="${1:-coverage-report/target/site/jacoco-aggregate/jacoco.csv}"
THRESHOLD="0.95"

if [[ ! -f "$CSV" ]]; then
  echo "Coverage report not found: $CSV" >&2
  exit 1
fi

awk -F, -v threshold="$THRESHOLD" '
  NR > 1 { missed += $8; covered += $9 }
  END {
    total = missed + covered
    if (total == 0) {
      print "No lines found in coverage report" > "/dev/stderr"
      exit 1
    }
    ratio = covered / total
    printf "Aggregate line coverage: %.2f%% (%d/%d lines)\n", ratio * 100, covered, total
    if (ratio > threshold) exit 0
    printf "Coverage must be greater than %.0f%%\n", threshold * 100 > "/dev/stderr"
    exit 1
  }
' "$CSV"