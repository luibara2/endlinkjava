# Independent implementation and provenance policy

Status: mandatory from the first commit

## Purpose

EndlinkJava is intended to be an Apache-2.0 implementation whose distributable does not incorporate
GPL Via-family software or data. Technical independence is established through traceable inputs and
original implementation, not by renaming, mechanical translation, repackaging, shading, or changing
programming language.

This policy is an engineering control, not legal advice or a legal certification. The coordinating
work has already observed the legacy project's high-level architecture, and the adjacent workspace
contains its source. Therefore this project must not describe itself as a formally blind clean-room
effort. A formal clean-room opinion would require separate personnel and legal review.

## Forbidden implementation inputs

Do not read, copy, adapt, translate, decompile, diff against, or use as test-vector sources:

- ViaProxy source or binaries;
- ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, or ViaAprilFools source or binaries;
- ViaBedrock source or binaries;
- mappings, registries, resource packs, generated data, schemas, captures, or tests taken from those
  projects or from the legacy `viaendlink/bridge/` tree;
- legacy patches whose behavior is not independently established through an approved specification or
  a newly produced black-box observation;
- snippets from issues, pull requests, gists, or answers whose licence/provenance is absent or
  incompatible.

The adjacent legacy repository may be consulted only for migration-level facts already documented by
this plan, such as the old user-facing configuration and identity compatibility goal. It is not an
implementation reference.

## Potentially acceptable inputs

Every item still requires an entry in the provenance ledger before use:

- Endlink's Apache-2.0 public API and source;
- Java/JDK standards and APIs;
- official Mojang-published metadata, reports, server/client artifacts, and service documentation,
  subject to a recorded terms/licence review for the intended use;
- project-owned black-box packet captures made with properly licensed clients and servers, after
  personal data and credentials are removed;
- independently written factual protocol specifications with an explicit compatible licence;
- permissively licensed libraries or generators whose complete transitive dependency closure is
  compatible with Apache-2.0;
- original tests written from the approved specification or project-owned observations.

Public availability alone is not permission to redistribute.

## Required ledger

`provenance/sources.toml` records every external source, dependency, dataset, generator input, and
test-vector origin. Each entry must include:

- stable identifier and description;
- upstream URL;
- immutable version, commit, artifact checksum, or capture identifier;
- licence and the file/URL that establishes it;
- acquisition date;
- files/modules that use it;
- whether it is build-only, test-only, or redistributed;
- transformation/generation steps;
- reviewer and review status;
- notes about terms, attribution, or unresolved risk.

An unresolved entry blocks distribution, even if local development can continue without embedding
the material.

## Implementation workflow

1. Write a behavior/specification document citing only approved sources.
2. Review it for prohibited implementation details and ambiguous provenance.
3. Implement original code against that document and Endlink's API.
4. Add tests derived from the approved document or a separately recorded black-box observation.
5. Scan for suspicious package names, copied text, incompatible licences, secrets, and unrecorded
   binary/data files.
6. Record generated output hashes and prove clean regeneration.
7. Review the final jar and SBOM before release.

## Black-box observations

Captures must be newly generated for this project. The capture record must name:

- owned/licensed client and server versions;
- capture tool and version;
- scenario and expected behavior;
- whether encryption was terminated by a project-controlled endpoint;
- sanitization procedure;
- resulting file hash;
- confirmation that no account token, session secret, IP address, chat content, UUID, XUID, or player
  name remains unless a deliberately synthetic fixture value was used.

Do not commit raw production logs or live traffic.

## Dependency policy

- Prefer the JDK and Endlink-provided APIs.
- Pin exact versions and verify artifact checksums.
- Reject GPL, AGPL, SSPL, source-available, no-derivatives, non-commercial, or unclear dependencies.
- Review optional and transitive dependencies as strictly as direct ones.
- Test dependencies are still recorded, even when not redistributed.
- Do not use mutable snapshots for a release.
- Produce an SBOM and consolidated `NOTICE` for every distributable.

## Required repository separation

This repository must have its own Git history and must not vendor or copy files from the legacy
EndlinkJava repository. Commit history, build scripts, generated sources, and release artifacts must be
reviewable without checking out the legacy repository.
