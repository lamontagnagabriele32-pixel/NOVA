#!/usr/bin/env bash
# UNVERIFIED: never executed (no network, no Java 17, no display in the authoring environment).
# Linux/macOS variant of scripts/acceptance-real-minecraft.ps1. Needs JDK 17, internet, an owned license, and a display (or xvfb-run).
# Usage: scripts/acceptance-real-minecraft.sh [--java /path/to/java17] [--stop-on REGEX]
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JAVA_ARG=(); STOP="Backend library"
while [ $# -gt 0 ]; do case "$1" in --java) JAVA_ARG=(--java "$2"); shift 2;; --stop-on) STOP="$2"; shift 2;; *) echo "unknown $1"; exit 1;; esac; done
mkdir -p "$ROOT/evidence"; LOG="$ROOT/evidence/real-minecraft-$(date +%Y%m%d-%H%M%S).log"
"$ROOT/scripts/nova" launch --mc 1.20.1 --mod "$ROOT/examples/09-minecraft-hello" --stop-on "$STOP" --grace-ms 5000 --max-seconds 900 "${JAVA_ARG[@]}" 2>&1 | tee "$LOG"
fail=0
check() { if grep -Eq "$2" "$LOG"; then echo "PASS  $1" | tee -a "$LOG"; else echo "FAIL  $1" | tee -a "$LOG"; fail=$((fail+1)); fi; }
check "Java 17 effective"            '\[nova-bootstrap\] java 17\.'
check "Minecraft 1.20.1 selected"    'minecraft 1\.20\.1, main net\.minecraft\.client\.main\.Main'
check "Nova runtime initialized"     '\[nova-bootstrap\] runtime initialized'
check "Nova mod loaded"              '\[nova-bootstrap\] mod mc_hello: LOADED'
check "Mod message (compiled .nova)" '\[MOD mc_hello\] NOVA-MOD-LOADED'
check "Hand-over to Minecraft main"  'handing over to net\.minecraft\.client\.main\.Main'
check "Minecraft reached: $STOP"     "$STOP"
check "Graceful stop: game_stop ran" '\[MOD mc_hello\] NOVA-MOD-STOPPING'
check "Launcher exit recorded"       'EVIDENCE .* exit=0'
[ $fail -eq 0 ] && echo "ACCEPTANCE: PASSED - $LOG" || echo "ACCEPTANCE: FAILED ($fail) - $LOG"
exit $fail
