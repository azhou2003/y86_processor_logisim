#!/bin/sh
set -eu

if [ "$#" -ne 1 ]; then
    echo "Usage: sh tools/build-site.sh /path/to/logisim-evolution-3.8.0-all.jar" >&2
    exit 2
fi

# Resolve the JAR before changing to the repository root.
jar=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
cd "$(dirname "$0")/.."

mkdir -p site/demo
for program in matrix_addition sorting_alg; do
    python3 yo2mem.py "examples/$program.yo" "site/demo/$program.mem"
    cmp "examples/$program.mem" "site/demo/$program.mem"
    cp "examples/$program.yo" site/demo/
done
cp y86_processor.circ site/demo/
java -Djava.awt.headless=true -cp "$jar" tools/ExportTrace.java
