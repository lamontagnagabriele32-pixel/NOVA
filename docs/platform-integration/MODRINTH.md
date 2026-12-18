# Modrinth integration

Research checked 2026-11-27. The [loader catalog](https://docs.modrinth.com/api/operations/loaderlist/) is read-only for consumers. The [live API response](https://api.modrinth.com/v2/tag/loader) contained no exact Nova identifier during the read-only check. Modrinth’s documentation describes a [Minecraft metadata contribution project](https://docs.modrinth.com/contributing/minecraft-meta/). These surfaces provide no developer-facing promise of registration or app support.

Ordinary projects can enter project moderation, which is distinct from platform-level loader recognition. Ask Modrinth to clarify eligibility and whether loader recognition, project intake and launcher metadata require separate changes. Nova needs confirmation for file validation, compatibility filtering and a supported installation/profile contract. [Project API](https://docs.modrinth.com/api/operations/createproject/) · [Help Center](https://support.modrinth.com/en/)

[Request](MODRINTH_REQUEST.md) · [Submission checklist](MODRINTH_SUBMISSION.md) · [Technical requirements](MODRINTH_TECHNICAL_REQUIREMENTS.md) · [Compatibility](MODRINTH_COMPATIBILITY.md)
