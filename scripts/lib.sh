# Shared helpers for the JDK-only build (used because Gradle/network are unavailable in some environments).
# Cross-compile for Java 17 (class file version 61) regardless of build JDK version.
JAVAC() { java -m jdk.compiler/com.sun.tools.javac.Main --release 17 -Xlint:-options -nowarn "$@"; }
# Convert /c/Users/... to C:\Users\... for Windows Java (backslashes to avoid C: being parsed as separator)
to_win_path() { echo "$1" | sed 's|^/\([a-z]\)/|\U\1:\\|; s|/|\\|g'; }
join_cp() {
  local IFS=";"
  echo "$*"
}
cp_to_win() {
  local cp="${1:-.}"
  local IFS=":"
  local result=""
  for p in $cp; do
    local wp=$(to_win_path "$p")
    if [ -z "$result" ]; then result="$wp"; else result="$result;$wp"; fi
  done
  echo "$result"
}
compile_module() { # name srcdirs... ; classpath in $CP
  local name=$1; shift
  local out="$ROOT/build/classes/$name"; rm -rf "$out"; mkdir -p "$out"
  local files; files=$(find "$@" -name "*.java" 2>/dev/null || true)
  [ -z "$files" ] && return 0
  local cp_win=$(cp_to_win "${CP:-.}")
  JAVAC -d "$out" -cp "$cp_win" $files || { echo "COMPILE FAILED: $name"; exit 1; }
  # Add to CP without trailing separator
  local win_out=$(to_win_path "$out")
  if [ -z "$CP" ]; then CP="$win_out"; else CP="$win_out:$CP"; fi
}
run_tests() { # name mainclass classpath-extra args...
  local name=$1 main=$2 extra=$3; shift 3
  echo "=== $name ==="; java -cp "$extra" "$main" "$@"
}
