# Independent implementation and provenance policy

Status: mandatory from the first commit
Policy version: 1
Date: 2026-08-25

## Purpose and limits

EndlinkJava is intended to be an Apache-2.0 implementation whose distributable does not incorporate
Via-family software/data or unapproved Minecraft content. Independence is established by controlling
inputs, separating factual protocol research from source expression, and recording how every runtime
datum and test vector was produced.

Changing language, package names, class layout, or build format does not make copied implementation
independent. Mechanical translation, paraphrased comments, schema-to-schema conversion, decompilation,
or rebuilding a copied table is still derivation.

This is an engineering provenance policy, not legal advice or a legal clean-room certification.
Contributors and the surrounding workspace may previously have encountered the legacy design, so the
project must use “independently implemented” rather than claiming a formally blind clean room. Legal
review is required before distributing data derived from Mojang artifacts or reports.

## Source classifications

Every external input has exactly one classification and an explicitly limited role:

| Classification | Meaning | Permitted use |
| --- | --- | --- |
| `authoritative-reference-only` | Official Mojang source under the Minecraft EULA or an all-rights-reserved notice | Confirm versions and wire behavior; no copied code, prose, schema, assets, reports, or generated source in the distribution |
| `permissive-reference` | Independently implemented source with a reviewed Apache-2.0/MIT/BSD-style licence | Pinned development/test oracle by default; copied expression only after explicit file-level approval and attribution |
| `generated-facts` | Minimal factual output produced by a project-owned deterministic extractor | Runtime inclusion only after reproducibility, minimization, provenance, and redistribution review |
| `runtime-service` | External service intrinsic to authenticated play | Bounded runtime request only; responses are ephemeral and are not distributed as project data |
| `project-observation` | Newly made black-box observation using properly licensed software | Sanitized factual specification or synthetic minimized fixture; never a raw credentialed capture |
| `blocked` | Licence, data origin, transitive inputs, or intended use is unresolved | No implementation, generation, testing, or distribution influence until reviewed |
| `rejected` | Prohibited by project policy regardless of technical convenience | No access or use for this implementation |

Approval is role-specific. For example, an MIT library approved as a test-only oracle is not thereby
approved for shading into the plugin, and an Apache-licensed repository containing extracted game
data is not automatically approved as a redistributable dataset.

## Current source decisions

The immutable details and status are maintained in [`provenance/sources.toml`](../provenance/sources.toml).
The decision summary is:

### Approved for a narrowly stated role

- Endlink's Apache-2.0 API/source may be used as the host API from the oldest supported release recorded
  in `provenance/sources.toml` onwards.
  It is installed separately and is not bundled in EndlinkJava.
- [Minestom `2026.07.22-26.2`](https://github.com/Minestom/Minestom/releases/tag/2026.07.22-26.2),
  Apache-2.0, may be a pinned Java 776 development/differential-test oracle. It is not a runtime
  dependency and its source structure is not an implementation template.
- [Gophertunnel `v1.58.1`](https://github.com/Sandertv/gophertunnel/releases/tag/v1.58.1),
  MIT, may be a pinned Bedrock 2168 differential-test oracle. It is not shipped.
- Mojang's session server may be contacted at runtime solely to verify an actual Java online-mode
  login. Responses are ephemeral; Microsoft account credentials and tokens are out of scope.

### Authoritative but reference-only

- Mojang's Java version manifest, Java 26.2 metadata/server artifact, release notes, and EULA establish
  release identity and authoritative local generator inputs. Mojang software and reports are not
  open-source project assets.
- Mojang's Bedrock protocol-doc tags establish that 1.26.40 and 1.26.44 use protocol 2168 and 1.26.45
  uses protocol 2169. Their all-rights-reserved JSON schemas, HTML, text, and diagrams are not vendored
  or mechanically converted into Apache-licensed source.

### Uncertain or blocked

- PrismarineJS `bedrock-protocol` is MIT code, but its schema dependency flows through
  `minecraft-data`, whose own README flags licence uncertainty for some extracted inputs. It remains
  blocked pending a transitive, file-level data review.
- CloudburstMC/Data is Apache-2.0 as a repository but describes itself as data gathered from Bedrock
  Edition. The repository licence alone does not prove Mojang-origin content was relicensed.
- Geyser mappings/generators are permissively licensed for contributor-authored work, but their
  notice does not relicense Minecraft/Mojang data. They may inform high-level generator architecture,
  not provide mapping values.

### Rejected

- ViaProxy, ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, ViaAprilFools, ViaBedrock, and any derived
  binaries, schemas, mappings, generated resources, tests, captures, patches, or copied behavior
  tables are rejected inputs.
- The legacy `viaendlink/bridge` tree is rejected as an implementation or fixture source.
- Copyleft, source-available, non-commercial, no-derivatives, unlicensed, or unclear sources are
  rejected unless a later written policy decision changes their status before access.

## Forbidden-source rule

Do not read, copy, adapt, translate, decompile, diff against, or use rejected sources as a test oracle.
Do not ask another agent or contributor to inspect a rejected source and relay its behavior. Do not
search code indexes for matching Via methods, packet tables, constants, mapping entries, or tests.

The adjacent legacy project may be referenced only for migration requirements already restated in
independent project documents, such as the product name and user-requested `*` name prefix. It is not
an implementation specification.

If rejected material is encountered accidentally:

1. stop reading it;
2. record the path/source, scope seen, date, and affected task in a private contamination note;
3. do not transcribe technical details into project issues or specifications;
4. have a maintainer decide whether the affected work must be reassigned or independently rederived;
5. never delete or rewrite shared history to conceal the event.

## Specification-to-implementation workflow

For each protocol area, use this sequence:

1. A researcher records wire facts from approved sources in a project specification. Each fact has a
   stable ID, exact source/revision, source role, and confidence or conflict note.
2. A reviewer removes copied expression, prose, naming/layout choices, and facts that rely only on a
   blocked source. Conflicts are resolved through an authoritative reference or new project-owned
   observation, not majority vote among libraries.
3. An implementer writes original code against the reviewed factual specification and Endlink API.
   External source files must not be open beside the implementation.
4. Tests are written from project specifications, synthetic vectors, or separately recorded
   observations. Upstream test code and fixtures are not translated.
5. Differential tests invoke approved pinned oracles externally/test-only and compare bytes or
   semantic results. Oracle libraries do not enter the runtime dependency graph.
6. Repository, dependency, licence, secret, and artifact-content scans run before review.
7. Generated outputs reproduce from immutable inputs; manifests and hashes are reviewed before they
   can enter the plugin.

Where practical, different people perform research/review and implementation. This strengthens
provenance but still does not justify a claim of formal legal clean-room certification.

## Factual and generated data

The project may locally run the exact hash-pinned official Java server data generator to inspect
registries, block states, commands, and item-component reports. That does not authorize committing
the server jar or its reports.

A candidate `generated-facts` artifact must satisfy all of these:

- contains only values needed by a named codec or translation rule, such as numeric IDs, namespaced
  identifiers, property domains, and defaults;
- excludes Mojang prose, assets, language strings, default datapacks, recipes/content not required by
  scope, ordering chosen only for presentation, and unused report structure;
- is transformed by a project-owned, reviewed, deterministic generator;
- records exact input URL/revision/digests, generator revision/command, transformation steps, and
  output SHA-256 in a source manifest;
- regenerates byte-for-byte in a clean environment;
- passes a maintainer/legal redistribution review before entering a runtime jar.

Direct code generation from Mojang's all-rights-reserved Bedrock schema is not approved. Manually
author the minimal codec from reviewed wire facts and validate it independently.

Bedrock numeric runtime palettes must normally come from the live Endlink/backend session. Store
semantic identifiers and normalized properties, not a copied permanent palette. Cross-edition
exceptions must be independently observed, minimal, reviewed, and individually traceable.

## Test vectors and black-box observations

Project-owned primitive vectors should cover VarInt/VarLong boundaries, malformed lengths, UTF-8,
positions, NBT limits/endianness, compression framing, Java encryption segmentation, nonce checking,
and signed server-hash formatting. Prefer small synthetic inputs whose expected bytes are calculated
and reviewed within the project.

Live observations must use properly licensed, disposable local clients/servers and a controlled
scenario. The record names versions, protocol numbers, tools, scenario, observation date, and raw and
sanitized hashes. Before anything is committed, remove account/access tokens, AES secrets, RSA
private keys, public IPs, UUIDs, XUIDs, names, skin/profile signatures, and private chat. Prefer
normalized Endlink-API events over raw encrypted Bedrock traffic.

Do not commit production logs or raw authenticated traces. Full authentication is a manual/local
release test using a user's paid account; CI uses a mock verifier and synthetic cryptographic vectors.
Production code has no offline-mode fallback. Any test-only verifier bypass must be impossible to
enable in a release artifact.

## Ledger and per-artifact manifests

[`provenance/sources.toml`](../provenance/sources.toml) is the source-decision ledger. It records every
external source, service, dataset, generator input, dependency, and oracle before that input can
influence work.

Every generated file, embedded table, golden vector set, packet-schema input, and copied/modified
third-party expression additionally needs a manifest conforming to
[`source-manifest.schema.json`](../provenance/source-manifest.schema.json). Copy
[`source-manifest.template.json`](../provenance/source-manifest.template.json), replace every template
value, and link only ledger entries already approved for the manifest's exact role.

An unresolved, blocked, rejected, mutable, unhashed, or missing entry blocks redistribution even if
local research can proceed without incorporating it.

## Dependency and notice policy

- Prefer the JDK and Endlink-provided API.
- Pin exact versions and verify artifacts and complete transitive closure.
- Test-only, build-only, optional, and annotation-processor dependencies are recorded too.
- Mutable snapshots cannot be release inputs.
- Preserve upstream copyright, licence, and `NOTICE` requirements for approved copied expression.
- Do not add an Apache-2.0 header to third-party material in a way that implies the project newly owns
  or relicenses it.
- Produce an SPDX SBOM and consolidated `NOTICE` from the inspected release artifact.

## Automated enforcement

CI and pre-release review must:

- reject Via-family namespaces, artifact names, copied licence markers, and forbidden binary/data
  signatures in source and jars;
- reject source manifests whose ledger source is absent or not approved for the declared role;
- require immutable revisions and digests for downloaded or generated inputs;
- verify dependency locks/checksums and deny incompatible or unknown licences;
- regenerate approved data byte-for-byte and validate manifest output hashes;
- scan for secrets and personal data;
- inspect every jar entry and ensure test-only oracles are not packaged;
- emit and compare the SBOM and `NOTICE`;
- require the gates in [`RELEASE_GATES.md`](RELEASE_GATES.md) before updating a support claim.

## Repository and history separation

This directory must have reviewable independent history and must not vendor files from the legacy
EndlinkJava project. Commits contain the implementation, its reviewed specifications/tests, and their
provenance records together. They never contain live credentials, unsanitized captures, build output,
or rejected-source extracts. Nothing is pushed unless the user separately authorizes it.
