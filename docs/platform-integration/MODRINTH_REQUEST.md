# Modrinth support request draft

**Subject — Evaluate NOVA as an independent Minecraft loader**

Hello Modrinth team,

NOVA is an independent Minecraft: Java Edition mod loader in development. It validates project manifests, orders locally supplied dependencies and initializes compiled Nova programs before passing control to Minecraft. Our current evidence covers the offline 1.20.1 Windows client with Java 17.

Could you confirm whether Modrinth evaluates new independent loaders? If so, which team and process handle an identifier in the loader catalog, mod project and file eligibility, version pair metadata, and Modrinth App profile installation? What file format, launch metadata, integrity evidence and compatibility tests would you need? Is a separate review needed for MRPACK dependency identifiers and client/server behavior?

The current local workflow uses explicit source project directories and generated classes. We can provide a public source revision, installation steps and redacted smoke-test evidence when available. We would appreciate guidance on the right artifact format and on any eligible distribution option before loader support exists.

Thank you,<br>
NOVA maintainers

**Attachments when authorized:** [technical requirements](MODRINTH_TECHNICAL_REQUIREMENTS.md), [compatibility evidence](MODRINTH_COMPATIBILITY.md), public source link, verified manifest and redacted verdict.
