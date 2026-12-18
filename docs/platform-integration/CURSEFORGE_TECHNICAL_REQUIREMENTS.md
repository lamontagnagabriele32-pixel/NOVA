# CurseForge technical requirements

The [author file guide](https://support.curseforge.com/support/solutions/articles/9000197242-file-types-and-additional-fields) describes version selection, release channels and Minecraft loader tags. The [REST API](https://docs.curseforge.com/rest-api/) documents API-key authenticated discovery, loader enumeration, project IDs, file IDs, file hashes and relationships. Required dependency relationships are platform project references. Preserve Nova manifest ranges in the project and verify the mapping.

| File input | Proposed evidence |
| --- | --- |
| Game version | Minecraft `1.20.1` after artifact qualification |
| Loader/file tag | Platform-supplied identifier, pending |
| Release type | Alpha if applicable to approved preview distribution |
| File and changelog | Approved artifact type, clean install evidence and clear compatibility limits |
| Dependencies | Real approved project IDs and relationship type |
| Client/server | State exact verified environments in the description and use tags if supported |

The [pack submission guide](https://support.curseforge.com/support/solutions/articles/9000197908-exporting-a-modpack-for-curseforge-project-submission) calls for a supported exported profile, app-generated manifest and overrides. The [moderation policy](https://support.curseforge.com/support/solutions/articles/9000197279) governs pack contents and loader matching. Ask for the exact supported pack loader set and requirements, as the app’s available profile types and individual pack submission articles have different scope. Avoid manually synthesizing or reclassifying export metadata.
