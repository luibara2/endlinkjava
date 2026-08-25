# Protocol and feature support matrix

Status date: 2026-08-25

This file is the only authoritative place for EndlinkJava compatibility claims. A higher game or
protocol number being available upstream does not automatically expand support.

## Status vocabulary

- **Target**: implementation or evidence is incomplete; users must not be told it works.
- **Experimental**: an opt-in build has passed automated tests but not all release gates.
- **Supported**: the exact pair has passed every applicable gate in
  [`RELEASE_GATES.md`](RELEASE_GATES.md) and appears in a released artifact manifest.
- **Unsupported**: EndlinkJava rejects the version. Superficial packet similarity does not alter this
  status.
- **Future**: desired scope with no compatibility promise or release date.

The repository currently contains a tested listener/authentication/direct-admission foundation, but
no Java client can enter playable state. No row is yet **Supported**.

## Java frontend

| Java Edition | Network protocol | Packaging | Status | Notes |
| --- | ---: | --- | --- | --- |
| 26.2 | 776 | Bundled in the default `EndlinkJava.jar` | Target | Initial authenticated client milestone |
| Any other 26.x protocol | varies | None | Unsupported | Requires an explicit reviewed protocol declaration |
| Older Java releases | varies | Optional compatibility jars | Future | Added by protocol families, newest first |

Java 26.2 is identified through Mojang's [26.2 release metadata](https://piston-meta.mojang.com/v1/packages/c75d82e7fa6eca5a043dab0c6cf77cb8317644f4/26.2.json).
Protocol 776 is verified from the pinned official artifact's `version.json` and independently checked
against the pinned permissive test oracle recorded in [`sources.toml`](../provenance/sources.toml).

## Bedrock backend through Endlink

EndlinkJava does not implement a second Bedrock transport. These rows describe the canonical backend
sessions and live registries supplied by Endlink's direct-frontend API.

| Bedrock Edition | Network protocol | EndlinkJava status | Reason |
| --- | ---: | --- | --- |
| 1.26.40 through 1.26.44 | 2168 | Target | Endlink's canonical initial milestone |
| 1.26.45 | 2169 | Unsupported | Newer protocol; requires a separate adapter, provenance review, and regression corpus |
| Earlier Bedrock protocols | varies | Unsupported | Not part of the initial Endlink API contract |
| Later Bedrock protocols | varies | Unsupported | No forward-compatibility inference is allowed |

Mojang's immutable protocol-doc releases identify [1.26.40 as protocol 2168](https://github.com/Mojang/bedrock-protocol-docs/releases/tag/v1.26.40),
[1.26.44 as protocol 2168](https://github.com/Mojang/bedrock-protocol-docs/releases/tag/v1.26.44),
and [1.26.45 as protocol 2169](https://github.com/Mojang/bedrock-protocol-docs/releases/tag/v1.26.45).
Those sources are reference-only under Mojang's terms; their schemas are not vendored.

“1.26.40 through 1.26.44” is an Endlink-supported canonical range, not permission to accept an
arbitrary version string within a numerical interval. Endlink must positively identify the backend
as one it supports with protocol 2168, and each released patch combination must appear in test
evidence.

## Initial feature matrix

| Capability | Java 26.2 -> Bedrock 2168 | Required before initial release |
| --- | --- | --- |
| Status and version rejection | Target | Yes |
| Mojang online authentication | Target | Yes; fail closed, no offline mode |
| Join and configuration | Target | Yes |
| Bedrock-facing Java name prefix | Target | Yes; exactly `*<authenticated-name>` |
| Initial terrain and live world updates | Target | Yes |
| Bidirectional chat and required commands | Target | Yes |
| Basic movement and server correction | Target | Yes |
| Respawn and dimension/backend transition needed by normal play | Target | Yes |
| Clean client/backend/proxy leave | Target | Yes |
| Inventory, crafting and complete gameplay parity | Future | No claim in the first milestone |
| Historical Java protocols | Future | Separate compatibility-module gates |
| Bedrock 2169 | Unsupported | Separate future milestone |

## Claim update procedure

A change from **Target** or **Experimental** to **Supported** requires one local change set containing:

1. an exact protocol-module declaration and backend descriptor check;
2. immutable source-ledger entries and approved per-artifact provenance manifests;
3. successful automated, differential, negative, and live integration evidence;
4. a reproducible artifact, inspected jar contents, SBOM, `NOTICE`, and dependency verification;
5. an updated matrix row naming exact game and protocol versions.

Changing “2168” to “2169,” accepting a version range, or reusing an old golden trace is not an
acceptable compatibility update.
