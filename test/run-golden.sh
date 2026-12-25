#!/bin/bash
# Compares the Java port against the original Python engine, sample for sample.
#
#   ./run-golden.sh /path/to/freetts_py_parent /path/to/data
#
# The first argument is the directory that contains the freetts_py package (the one from the
# freeTTS NVDA add-on). The second is the data directory with the .bin and .txt files.
set -e

HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/.." && pwd)
PY_PARENT=${1:?usage: run-golden.sh <dir containing freetts_py> <data dir>}
DATA=${2:?usage: run-golden.sh <dir containing freetts_py> <data dir>}
OUT=${OUT_DIR:-/tmp/freetts-golden}

if [ -z "$JAVA_HOME" ]; then
    JAVA_HOME=$(dirname "$(dirname "$(readlink -f "$(which javac)")")")
fi
export JAVA_HOME
PATH=$JAVA_HOME/bin:$PATH
export PATH

rm -rf "$OUT"
mkdir -p "$OUT/classes"

echo "== compiling the engine and the harness"
javac -nowarn -d "$OUT/classes" \
    $(find "$ROOT/src/com/freetts/core" -name '*.java') \
    $(find "$HERE/src" -name '*.java')

run() {
    local voice=$1 rate=$2 pitch=$3 range=$4 cases=$5 tag=$6
    python3 "$HERE/golden.py" "$DATA" "$voice" "$cases" "$OUT/py_$tag" "$rate" "$pitch" "$range" > /dev/null
    java -cp "$OUT/classes" com.freetts.test.Golden \
        "$DATA" "$voice" "$cases" "$OUT/jv_$tag" "$rate" "$pitch" "$range" > /dev/null
    python3 "$HERE/cmp.py" "$OUT/py_$tag" "$OUT/jv_$tag" "$tag"
}

echo "== 51 sentences, four configurations"
run kevin16 150 100 11 "$HERE/cases.txt" "kevin16 natural"
run kevin   150 100 11 "$HERE/cases.txt" "kevin natural"
run kevin16 260 135 22 "$HERE/cases.txt" "kevin16 fast high"
run kevin    90  85  6 "$HERE/cases.txt" "kevin slow low"

echo "== 23 edge cases, both voices"
run kevin16 150 100 11 "$HERE/edge.txt" "edge 16k"
run kevin   150 100 11 "$HERE/edge.txt" "edge 8k"

echo "== a 5,783 character text, and the same text through the streaming path"
python3 "$HERE/golden.py" "$DATA" kevin16 "$HERE/long.txt" "$OUT/py_long" 150 100 11 > /dev/null
java -cp "$OUT/classes" com.freetts.test.Golden "$DATA" kevin16 "$HERE/long.txt" "$OUT/jv_long" 150 100 11 > /dev/null
python3 "$HERE/cmp.py" "$OUT/py_long" "$OUT/jv_long" "long text"
java -cp "$OUT/classes" com.freetts.test.StreamTest "$DATA" "$HERE/long.txt" "$OUT/stream.pcm" 4096 4
if cmp -s "$OUT/stream.pcm" "$OUT/py_long/case_000.pcm"; then
    echo "streaming path: byte-identical to the Python reference"
else
    echo "streaming path: MISMATCH"
    exit 1
fi
