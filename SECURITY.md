# Security policy

Check the [MDK and dependency trust boundaries](docs/developers/MDK.md). A hash only establishes agreement with a known digest. Review new sources before build, debug or launch. Studio invokes Java with your user permissions. Keep configuration, local game files and session information out of public reports.

Security fixes target the active development branch. Preview snapshots receive no maintenance commitment.

Report security problems through the public repository’s private vulnerability reporting channel once enabled, or through a private channel confirmed by the maintainer. Keep details out of public issues. The maintainer needs to enable and test a private channel before inviting security reports. Include the affected revision, impact, prerequisite and a minimal description. Remove credentials and personal data.

A Nova mod runs inside the game JVM under the current user’s permissions. Load projects and compiled classes from trusted sources. The reload server is designed for local authenticated development and uses a session file. Treat that file as a secret and keep raw logs private until reviewed. Earlier evidence may contain credentials.

The official Minecraft download path restricts hosts and checks published SHA-1 and sizes where supplied. The version manifest itself has no published digest in the launcher path. Existing cache, local overrides and third-party artifacts have different trust boundaries. Nova’s candidate SHA-256 manifest detects file changes when obtained from a trusted channel. See the [dependency inventory](docs/architecture/DEPENDENCIES.md) and [technical findings](docs/architecture/BASELINE.md).
