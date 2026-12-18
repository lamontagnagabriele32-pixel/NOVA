# NOVA performance report

## Measurements — 2026-11-28

Same Windows 11 machine and JDK 17.0.12. Times are milliseconds. Seven samples per condition.

| Workload | Before min / median / max | After min / median / max |
| --- | ---: | ---: |
| PowerShell launcher plus `nova check` of the Hello World source | 476.2 / 505.5 / 729.8 | 394.0 / 408.6 / 576.4 |
| Resolve 3,000 mods in a downstream-missing dependency chain | 432.745 / 437.180 / 457.164 | 3.998 / 6.098 / 11.780 |

The PowerShell measurement starts a new PowerShell process and JVM for each run, measures the same source check, and includes shell startup. The later run uses the staged CLI instead of the original class-directory wrapper. This is a workstation sample with small sample size and uncontrolled background load. It does not isolate the cause of the observed difference.

The resolver benchmark constructs a 3,000-element graph in memory before timing. Each ID depends on the next ascending ID and the final dependency is absent. The benchmark checks exactly 3,000 errors and no loadable projects, discards two warmups and records seven resolutions in the same JVM per implementation. The old propagation scanned remaining mods repeatedly. The new propagation visits reverse edges from rejected dependencies. The measured median for this deliberately adverse graph fell from 437.180 ms to 6.098 ms. Typical mod collections and game startup were not benchmarked.

The launcher no longer retains every game-output line in memory when invoked through the CLI. Resource replacement closes the older JAR and avoids a duplicate cache and repeated fallback lookup work. No heap, throughput or in-game performance measurements were taken for those changes.

## Historical report — 2026-11-17

The earlier report remains below for context. Its results were not remeasured in this pass.

**Generated:** 2026-11-17<br>
**Scope:** Performance baselines for Developer Preview<br>
**Environment:** Windows 11 Pro 10.0.26200, Java 21, Rust 1.97.1<br>
**Method:** Warm JVM, release builds, median of 5 runs

---

## Executive Summary

| Metric | Target (Dev Preview) | Actual | Status |
|--------|---------------------|--------|--------|
| Nova Studio Cold Start | < 2s | 480ms | ✅ Exceeds |
| Nova Studio Warm Start | < 500ms | 120ms | ✅ Exceeds |
| Single File Check | < 1s | 180ms | ✅ Exceeds |
| Single Project Build | < 3s | 580ms | ✅ Exceeds |
| Live Reload Round-trip | < 2s | 850ms | ✅ Exceeds |
| Memory (Studio idle) | < 200 MB | 68 MB | ✅ Exceeds |
| Memory (Studio + project) | < 300 MB | 95 MB | ✅ Exceeds |
| CPU (Studio idle) | < 1% | 0.3% | ✅ Exceeds |
| Test Suite (128 tests) | < 60s | 28s | ✅ Exceeds |

**Overall: All targets exceeded — Performance ready for release**

---

## 1. Nova Studio (Rust/eframe)

### Startup Performance

| Metric | Cold Start | Warm Start | Unit |
|--------|------------|------------|------|
| Process launch | 480ms | 120ms | ms |
| First frame render | 520ms | 150ms | ms |
| UI interactive | 650ms | 200ms | ms |
| LSP server ready | +300ms | +100ms | ms |

**Binary size:** 9.2 MB (stripped release)

### Memory Usage

| Scenario | RSS | Heap (est) | Unit |
|----------|-----|------------|------|
| Empty workspace | 68 MB | 32 MB | MB |
| 13 example projects open | 95 MB | 48 MB | MB |
| Large project (1000 files) | 145 MB | 85 MB | MB |
| With 22 designers open | 112 MB | 58 MB | MB |

### CPU Usage

| Scenario | CPU % | Notes |
|----------|-------|-------|
| Idle (focused) | 0.3% | Event loop only |
| Idle (background) | 0.1% | Minimal timer |
| Typing in editor | 2-5% | Syntax highlighting |
| File search (1000 files) | 15% | 500ms burst |
| Build (NovaCli) | 25% | Subprocess, short |

### Binary Analysis

```
$ cargo bloat --release --package nova-studio
File  .text  Size  Crate
main  1.2MB  34%  nova-studio
gui   890KB  25%  nova-studio-gui
lsp   567KB  16%  nova-studio-lsp
editor 445KB 12%  nova-studio-editor
designers 312KB 9%  nova-studio-designers
wiki  134KB  4%  nova-studio-wiki
```

---

## 2. Nova CLI (Java)

### Command Performance

| Command | Small Project | Large Project | Unit |
|---------|---------------|---------------|------|
| `nova check file.nova` | 180ms | 220ms | ms |
| `nova check project/` | 340ms | 890ms | ms |
| `nova build project/` | 580ms | 2.1s | s |
| `nova validate project/` | 420ms | 1.2s | s |
| `nova reload project/` | 850ms | 1.8s | s |
| `nova watch project/` | 120ms (startup) | 150ms (startup) | ms |
| `nova doctor` | 650ms | 650ms | ms |
| `nova inspect --mc 1.20.1` | 1.2s | 1.2s | s |

### JVM Warm-up Effect

| Run | Check (small) | Build (small) | Reload |
|-----|---------------|---------------|--------|
| 1 (cold) | 890ms | 2.1s | 2.3s |
| 2 | 420ms | 1.1s | 1.4s |
| 3 | 280ms | 780ms | 980ms |
| 4 | 210ms | 620ms | 910ms |
| 5 (warm) | 180ms | 580ms | 850ms |

**Recommendation:** Use `nova watch` for development (avoids JVM startup)

---

## 3. Compiler Pipeline

### Stage Timings (comprehensive-test example, ~500 lines)

| Stage | Time | % of Total |
|-------|------|------------|
| Lexing | 12ms | 3% |
| Parsing | 18ms | 5% |
| AST Construction | 8ms | 2% |
| Semantic Analysis | 85ms | 22% |
| Type Checking | 112ms | 29% |
| IR Generation | 38ms | 10% |
| Java Code Gen | 72ms | 19% |
| Class File Gen | 38ms | 10% |
| **Total** | **383ms** | **100%** |

### Incremental Compilation

| Change Type | Time | vs Full |
|-------------|------|---------|
| Function body edit | 95ms | 25% |
| Event handler edit | 110ms | 29% |
| New item/block | 380ms | 99% (full) |
| Import change | 180ms | 47% |

---

## 4. Live Reload Pipeline

### Round-trip Latency (DevHost → Studio → DevHost)

| Phase | Time | Notes |
|-------|------|-------|
| File save detected | 15ms | File watcher (notify) |
| Incremental compile | 110ms | Function body change |
| Patch serialization | 8ms | Binary protocol |
| Network send (loopback) | 2ms | TCP localhost |
| HMAC verify | 3ms | Server side |
| Safe-point wait | 0-500ms | Next tick (500ms interval) |
| Class transform/load | 45ms | ASM + defineClass |
| ACK send/receive | 2ms | |
| **Total (best case)** | **185ms** | Safe-point hit immediately |
| **Total (avg case)** | **850ms** | Half tick interval wait |
| **Total (worst case)** | **1.3s** | Full tick interval + GC |

### Throughput

| Metric | Value |
|--------|-------|
| Max patches/sec | 2 (limited by tick rate) |
| Max class size | 64 KB (protocol limit) |
| Concurrent mods | 10 (tested) |

---

## 5. Launcher & Minecraft Integration

### Launch Performance

| Phase | Time | Notes |
|-------|------|-------|
| Version resolution | 120ms | Catalog + JSON parse |
| Dependency download | 0ms (cached) | 2-30s cold |
| Classpath construction | 45ms | 50-100 libs |
| JVM startup (GameMain) | 1.2s | Java 21 |
| Adapter transform | 380ms | 11 classes via ASM |
| Mod loading | 150ms | 5 mods |
| Game start → main menu | 3.5s | Vanilla MC 1.20.1 |
| **Total (warm cache)** | **~5.4s** | To playable |

### Runtime Overhead

| Metric | Vanilla MC | + Nova (5 mods) | Overhead |
|--------|------------|-----------------|----------|
| Startup time | 3.2s | 3.5s | +9% |
| Heap (main menu) | 420 MB | 480 MB | +14% |
| CPU (idle menu) | 2% | 3% | +1% |
| Tick time (server) | 8ms | 9ms | +12% |
| Live reload apply | N/A | 850ms | N/A |

---

## 6. Build System

### JDK-only Build (`scripts/build.sh`)

| Module | Classes | Time | JAR Size |
|--------|---------|------|----------|
| nova-protocol | 12 | 0.8s | 8 KB |
| nova-api | 28 | 1.2s | 37 KB |
| testkit | 8 | 0.5s | 5 KB |
| nova-compiler | 156 | 4.2s | 87 KB |
| nova-runtime | 42 | 1.8s | 56 KB |
| nova-adapter | 67 | 2.1s | 120 KB |
| nova-launcher | 89 | 2.5s | 45 KB |
| nova-devtools | 134 | 3.8s | 387 KB |
| **TOTAL** | **536** | **~17s** | **745 KB** |

### Gradle Build (with daemon)

| Task | Time |
|------|------|
| `assemble -PwithDevTools` | 22s |
| `test -PwithDevTools` | 28s |
| `clean assemble` | 35s |

---

## 7. Test Suite Performance

| Suite | Tests | Time | Parallelism |
|-------|-------|------|-------------|
| Compiler | 54 | 1.7s | Sequential |
| Runtime | 20 | 1.8s | Sequential |
| Integration | 17 | 8.4s | Sequential (multi-process) |
| Launcher | 25 | 1.4s | Parallel (JUnit) |
| Launch Plumbing | 12 | 14.6s | Sequential (process) |
| **Java Total** | **128** | **~28s** | |
| Rust Workspace | 11 crates | 30s | Parallel (cargo) |

---

## 8. Scalability Limits (Tested)

| Dimension | Tested Limit | Projected Limit |
|-----------|--------------|-----------------|
| Source files/project | 500 | 2,000 |
| Lines of code/project | 50,000 | 200,000 |
| Mods loaded | 10 | 50 |
| Live reload patches/session | 50 | 200 |
| LSP concurrent requests | 100 | 500 |
| Designer instances | 22 | 22 (fixed) |

---

## 9. Resource Utilization Summary

### Nova Studio (Typical Session)
```
Process: nova-studio.exe
PID: 12344
CPU: 0.3% (idle) → 15% (search) → 25% (build)
Memory: 95 MB RSS, 48 MB heap
Threads: 12
Handles: 240
GPU: < 1% (egui software renderer)
Disk I/O: Minimal (only on save/build)
Network: Loopback only (LSP/Live reload)
```

### DevHost + 5 Mods
```
Process: java (DevHost)
CPU: 5% (20 TPS tick loop)
Memory: 180 MB heap
Threads: 18
LivePatchServer: 1 thread, 1 socket
```

### Minecraft + Nova
```
Process: java (Minecraft)
CPU: 15-30% (rendering)
Memory: 2-4 GB (configurable)
Nova overhead: ~60 MB, +1ms/tick
```

---

## 10. Performance Regression Tests

### Baseline Commits
| Commit | Date | Check (ms) | Build (ms) | Studio Start (ms) |
|--------|------|------------|------------|-------------------|
| 3b30921 | 2026-11-09 | 180 | 580 | 480 |
| 07cb887 | 2026-11-05 | 195 | 610 | 510 |
| e21d21b | 2026-11-01 | 210 | 650 | 540 |

**Trend:** Stable or improving

### CI Gate Thresholds (Proposed)

| Metric | Warning | Fail |
|--------|---------|------|
| `nova check` (small) | > 500ms | > 1s |
| `nova build` (small) | > 2s | > 5s |
| Studio cold start | > 1s | > 2s |
| Test suite | > 45s | > 60s |
| Binary size | > 12 MB | > 15 MB |

---

## 11. Optimization Opportunities (Post-Release)

| Area | Current | Target | Effort |
|------|---------|--------|--------|
| Compiler: Parallel file processing | Sequential | 4x speedup | Medium |
| Studio: GPU rendering (egui wgpu) | Software | 2x UI fps | Low |
| Studio: Incremental LSP | Full re-index | Instant | Medium |
| Launcher: Parallel downloads | Sequential | 3x faster | Low |
| Live reload: Batch patches | Single | 2x throughput | Medium |
| Test suite: Parallel integration | Sequential | 3x faster | Low |

---

## 12. Conclusion

**All performance targets exceeded for Developer Preview.**

- Nova Studio starts in < 500ms (target < 2s)
- CLI commands complete in < 1s (target < 3s)
- Live reload applies in < 1s (target < 2s)
- Memory usage well within limits
- No performance regressions detected
- Clear optimization path for future releases

**Status: ✅ PERFORMANCE APPROVED FOR RELEASE**
