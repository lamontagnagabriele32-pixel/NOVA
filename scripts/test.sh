#!/usr/bin/env bash
# Builds, then runs every test suite. Exit code != 0 if anything fails.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; export ROOT
. "$ROOT/scripts/lib.sh"
"$ROOT/scripts/build.sh" || exit 1
cd "$ROOT"
C="$ROOT/build/classes"
STATUS=0
mkdir -p build/classes/tests
for suite in $(cat scripts/suites.txt); do
  name=${suite%%:*}; rest=${suite#*:}; main=${rest%%:*}; srcdir=${rest#*:}
  out="$C/tests-$name"; rm -rf "$out"; mkdir -p "$out"
  JAVAC -d "$out" -cp "$(ls -d $C/* | tr "\n" ":")" $(find "$srcdir" -name "*.java") || { echo "TEST COMPILE FAILED: $name"; STATUS=1; continue; }
  java -cp "$(ls -d $C/* | tr '\n' ':')" "$main" "$ROOT" || STATUS=1
done
python3 scripts/check_wiki.py || STATUS=1
python3 scripts/lint_ps1.py || STATUS=1
[ $STATUS -eq 0 ] && echo "ALL SUITES PASSED" || echo "SOME SUITES FAILED"
exit $STATUS
