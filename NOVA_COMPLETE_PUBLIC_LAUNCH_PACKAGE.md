# NOVA public launch package

Start with the [maintainer handoff](PUBLIC_LAUNCH/README.md) and [readiness report](NOVA_PUBLIC_READINESS.md).

| Deliverable | Location |
| --- | --- |
| Website, build and host instructions | [website](website/README.md) |
| Branding | [branding](branding/ASSETS.md) |
| English and Italian introduction and docs | [English](README.md), [Italiano](README.it.md), [docs](docs/index.md) |
| Technical baseline and examples | [baseline](docs/architecture/BASELINE.md), [modding guide](MODDING_GUIDE.md) |
| Catalog | [mods](mods/README.md) |
| Platform submissions | [integration documents](docs/platform-integration/README.md) |
| CI and issue forms | [.github](.github/) |
| Artifact and release validation | [release preparation](PUBLIC_LAUNCH/RELEASE_PREPARATION/README.md) |
| Press, social and announcements | [press](PUBLIC_LAUNCH/PRESS_KIT/README.md), [social](PUBLIC_LAUNCH/SOCIAL_MEDIA/README.md), [announcements](PUBLIC_LAUNCH/ANNOUNCEMENTS/README.md) |
| Community | [community handoff](PUBLIC_LAUNCH/COMMUNITY/README.md) |

Existing sources changed for agent metadata, launcher classpath fallback, reload credential logging, build scripts, Gradle test wiring and wrapper hash. Existing documentation was revised for launch accuracy, and 17 remaining legacy local link and anchor problems were updated. The original root license is retained. The worktree included pre-existing tracked and untracked work. Stage intentionally.

## Implementation files changed

- [Launcher bootstrap](nova-launcher/src/main/java/dev/nova/launcher/GameMain.java) and [development launcher](nova-devtools/src/main/java/dev/nova/devtools/LaunchCommand.java).
- [Adapter JAR build](nova-adapter/build.gradle.kts), [Gradle integration test wiring](integration-tests/build.gradle.kts) and [wrapper configuration](gradle/wrapper/gradle-wrapper.properties).
- [Windows build script](scripts/build.ps1) and [Windows test script](scripts/test.ps1).

New verification tools are [example validation](scripts/verify-examples.ps1), [public docs check](scripts/check-public-docs.py), [catalog check](scripts/verify-catalog.py) and [candidate artifacts](scripts/launch-artifacts.py).
