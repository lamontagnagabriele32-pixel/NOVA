#!/usr/bin/env bash
# JDK-only build (no Gradle). Produces build/classes/<module> and build/jars/<module>.jar.  Usage: scripts/build.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; export ROOT
. "$ROOT/scripts/lib.sh"
cd "$ROOT"
CP=""
compile_module nova-protocol   nova-protocol/src/main/java
compile_module nova-api        nova-api/src/main/java
compile_module testkit         testkit/src/main/java
compile_module nova-compiler   nova-compiler/src/main/java

# Add Gson to CP for modules that need it (must be before nova-runtime)
CP="$CP:$(to_win_path "$ROOT/build/libs/gson-2.10.1.jar")"

compile_module nova-runtime    nova-runtime/src/main/java

# Compile nova-adapter (needs ASM on classpath)
ASM_CP=$(cp_to_win "build/libs/asm-9.7.jar;build/libs/asm-commons-9.7.jar;build/libs/asm-analysis-9.7.jar;build/libs/asm-tree-9.7.jar;build/libs/asm-util-9.7.jar;$CP")
# Temporarily add ASM to CP for nova-adapter compilation
OLD_CP="$CP"
CP="$ASM_CP"
compile_module nova-adapter   nova-adapter/src/main/java
CP="$OLD_CP"
CP="$(to_win_path "$ROOT/build/classes/nova-adapter"):${CP:-}"

compile_module nova-launcher   nova-launcher/src/main/java

# Add JavaFX to CP for nova-devtools
JAVAFX_CP=$(cp_to_win "build/libs/javafx.base.jar;build/libs/javafx.controls.jar;build/libs/javafx.fxml.jar;build/libs/javafx.graphics.jar;build/libs/javafx.media.jar;build/libs/javafx.web.jar;$CP")

# Temporarily add JavaFX to CP for compile_module
OLD_CP="$CP"
CP="$JAVAFX_CP"

# Compile nova-devtools using compile_module (finds all .java files automatically)
compile_module nova-devtools   nova-devtools/src/main/java

# Restore CP and add nova-devtools
CP="$OLD_CP:$(to_win_path "$ROOT/build/classes/nova-devtools")"

# Copy resources
mkdir -p "build/classes/nova-devtools"
cp -r nova-devtools/src/main/resources/* "build/classes/nova-devtools/" 2>/dev/null || true

# Create JARs for all modules to avoid long classpath issues
mkdir -p "$ROOT/build/jars"
for m in nova-protocol nova-api testkit nova-compiler nova-runtime nova-adapter nova-launcher nova-devtools; do
    if [ -d "$ROOT/build/classes/$m" ]; then
        echo "Creating JAR for $m..."
        if [ "$m" = "nova-adapter" ]; then
            # Create agent JAR with proper manifest for javaagent
            AGENT_MANIFEST="$ROOT/build/jars/nova-adapter-agent.mf"
            echo "Manifest-Version: 1.0" > "$AGENT_MANIFEST"
            echo "Premain-Class: dev.nova.adapter.agent.NovaAgent" >> "$AGENT_MANIFEST"
            echo "Agent-Class: dev.nova.adapter.agent.NovaAgent" >> "$AGENT_MANIFEST"
            echo "Can-Redefine-Classes: true" >> "$AGENT_MANIFEST"
            echo "Can-Retransform-Classes: true" >> "$AGENT_MANIFEST"
            jar -cfm "$ROOT/build/jars/$m.jar" "$AGENT_MANIFEST" -C "$ROOT/build/classes/$m" .
            rm "$AGENT_MANIFEST"
        else
            jar -cf "$ROOT/build/jars/$m.jar" -C "$ROOT/build/classes/$m" .
        fi
    fi
done

# Compile test modules (with adapter on classpath for generated code)
echo "Compiling tests..."
compile_tests() {
    local name=$1; shift
    local out="$ROOT/build/classes/tests-$name"; rm -rf "$out"; mkdir -p "$out"
    local files; files=$(find "$@" -name "*.java" 2>/dev/null || true)
    [ -z "$files" ] && return 0
    local cp_win=$(cp_to_win "${CP:-.}")
    JAVAC -d "$out" -cp "$cp_win" $files || { echo "TEST COMPILE FAILED: $name"; exit 1; }
}

compile_tests compiler nova-compiler/src/test/java
compile_tests integration integration-tests/src/test/java

echo "BUILD OK -> $ROOT/build/classes"
echo "JARs created -> $ROOT/build/jars"