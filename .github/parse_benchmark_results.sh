#!/bin/bash
# Parse benchmark results from game tests and convert to JSON format
# This script reads the benchmark results file and converts it to JSON format
# for use with benchmark-action/github-action-benchmark

set -e

BENCH_FILE="benchmark_results.json"
RESULTS_FILE="runs/gameTestServer/logs/benchmark_results.txt"

echo "Parsing benchmark results..."

if [ ! -f "$RESULTS_FILE" ]; then
    echo "Benchmark results file not found at $RESULTS_FILE"
    exit 1;
fi

echo "[" > "$BENCH_FILE"

FIRST=true
emit() {
    local name=$1 unit=$2 value=$3
    if [ "$FIRST" = true ]; then
        FIRST=false
    else
        echo "," >> "$BENCH_FILE"
    fi
    cat >> "$BENCH_FILE" << EOF
  {
    "name": "${name}",
    "unit": "${unit}",
    "value": ${value}
  }
EOF
}

while IFS= read -r line; do
    if [ -z "$line" ]; then
        continue
    fi

    # Parse lines of the form: preset=<preset> size=<size> [<metric>=<value> ...]
    # Using sed instead of grep -oP for macOS compatibility
    preset=$(echo "$line" | sed -n 's/.*preset=\([^ ]*\).*/\1/p')
    size=$(echo "$line" | sed -n 's/.*size=\([0-9]*\).*/\1/p')
    networkTickTime=$(echo "$line" | sed -n 's/.*avgNetworkTickTime=\([0-9.]*\).*/\1/p')
    serverTickTime=$(echo "$line" | sed -n 's/.*avgServerTickTime=\([0-9.]*\).*/\1/p')
    operationTime=$(echo "$line" | sed -n 's/.*avgOperationTime=\([0-9.]*\).*/\1/p')
    serializedBytes=$(echo "$line" | sed -n 's/.*serializedBytes=\([0-9]*\).*/\1/p')

    if [ -z "$preset" ] || [ -z "$size" ]; then
        continue
    fi
    if [ -n "$networkTickTime" ]; then
        emit "NETWORK LOAD: ${preset}_size_${size}" "tick time (ms)" "$networkTickTime"
    fi
    if [ -n "$serverTickTime" ]; then
        emit "SERVER LOAD: ${preset}_size_${size}" "tick time (ms)" "$serverTickTime"
    fi
    if [ -n "$operationTime" ]; then
        emit "OPERATION: ${preset}_size_${size}" "operation time (ms)" "$operationTime"
    fi
    if [ -n "$serializedBytes" ]; then
        emit "FILE SIZE: ${preset}_size_${size}" "bytes" "$serializedBytes"
    fi
done < "$RESULTS_FILE"

echo "" >> "$BENCH_FILE"
echo "]" >> "$BENCH_FILE"

echo "✓ Benchmark results parsed successfully:"
echo ""
cat "$BENCH_FILE"
