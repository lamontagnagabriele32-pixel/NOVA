# ADR-002 — Backend che genera Java
Decisione: AST → sorgente Java → `javax.tools` → classi. Pro: semplice, verificato dalla JVM. Contro: serve un JDK a runtime del compilatore (non del client: il client riceve solo classi), niente source map. Evoluzione possibile: bytecode diretto con ASM.
