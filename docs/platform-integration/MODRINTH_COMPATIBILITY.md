# Modrinth compatibility evidence

See [Nova’s compatibility matrix](../../NOVA_COMPATIBILITY_MATRIX.md) and [verification record](../../NOVA_PUBLIC_READINESS.md). The checked pair is Minecraft 1.20.1 and Java 17 on Windows, with a mod initialized before Minecraft main. Nova uses project directories, explicit selection, its own manifest and precompiled classes. No Modrinth App installation, project file ingestion or MRPACK import was verified.

Proposed platform acceptance evidence includes a reproducible fresh profile, version selector, manifest/file validation, correct dependency ordering, client launch, and refusal of an incompatible loader or game version. Dedicated server evidence is a separate gate.
