# ADR-001 — Build con solo JDK, Gradle non verificato
Contesto: l'ambiente di sviluppo non aveva Gradle, Kotlin né rete. Decisione: `scripts/build.sh` compila con `javac` (via `jdk.compiler`) e un mini test runner (`testkit`) al posto di JUnit. I file Gradle esistono ma sono **non verificati**. Conseguenza: i test sono eseguibili ovunque ci sia un JDK; la CI Gradle è da fare.
