# EndlinkJava

Independent Minecraft: Java Edition frontend for Endlink.

> **Status:** Java **26.4.1** (protocol 779), **26.4** (778), **26.3** (777) and **26.2** (776) clients play through Endlink on
> Bedrock backends: the backend's own world, blocks, entities, inventory, chat, commands, scoreboard
> and backend switches. Verified live on 2026-09-26 with real clients on a 1.26.44 Endstone hub and a
> vanilla 1.26.51 BDS, and by decoding every packet of those sessions with the official client's own
> codecs. See the [support matrix](docs/SUPPORT_MATRIX.md) for what each release changed on the wire.
>
> No combination is advertised as **Supported** yet: the release gates have not been run.

This is a new Apache-2.0 implementation. It does not package, load, link, or derive implementation
code or mapping data from ViaProxy, ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, or ViaBedrock.
The legacy GPL implementation remains untouched in the separate `viaendlink/` repository.

The intended installation model is:

- `EndlinkJava.jar` speaks Minecraft Java 26.4.1, 26.4, 26.3 and 26.2 (protocols 779, 778, 777 and 776).
  The code is written in 776's terms and renumbered for the newer ones where each number is written.
- Optional compatibility jars in EndlinkJava's module directory add older Java protocols.
- EndlinkJava connects to Endlink through a direct frontend API, not a nested proxy jar or a loopback
  Bedrock/RakNet listener.
- Java accounts are always authenticated with Mojang's session service.
- Every Java player's Bedrock-facing display name begins with `*`; the suffix comes from the
  authenticated Java profile name.

EndlinkJava presents itself to Endlink as a Bedrock 1.26.45 (protocol 2169) client, which Endlink
routes to 1.26.40-1.26.44 (2168) backends and, through its own upgrade edge, to 1.26.50-1.26.52
(2193) backends. See the [support matrix](docs/SUPPORT_MATRIX.md) for the precise status vocabulary.

Project documentation:

- [master implementation plan](docs/MASTER_PLAN.md)
- [runtime architecture and Endlink API boundary](docs/ARCHITECTURE.md)
- [protocol support matrix](docs/SUPPORT_MATRIX.md)
- [Java 26.2 / protocol 776 MVP specification](docs/protocol/JAVA_776_MVP_SPEC.md)
- [mandatory provenance policy](docs/PROVENANCE_POLICY.md)
- [release gates](docs/RELEASE_GATES.md)
- [current development handoff](docs/HANDOFF_2026-08-25.md)
- [source ledger and per-artifact manifests](provenance/README.md)

No protocol combination is described as supported until every applicable release gate has passed.

## Development build

EndlinkJava compiles against an exact sibling Endlink API jar but never bundles that jar or any of its
Cloudburst/Netty classes. Build the pinned Endlink source first, then EndlinkJava:

```powershell
cd ..\endlink
.\gradlew.bat standaloneJar test --offline --no-daemon

cd ..\endlinkjava
.\gradlew.bat clean check assemble --offline --no-daemon
```

The currently pinned host input is Endlink commit
`c4fef43` (Endlink `main`), plugin API 2, with `dist/Endlink.jar` SHA-256
`af9c0f7e01b47587cb50ed52cf98d1e77a24e81ea905bc289fa9123e34984cb8`. The build fails if the
sibling jar differs. The resulting flat plugin is `dist/EndlinkJava.jar`; Endlink remains a separate
installation and no Endlink, Cloudburst, Netty, or Via-family classes are copied into it.

The generated `config.properties` exposes listener capacity, per-address socket limits, absolute
handshake/login/configuration deadlines, compression limits, optional Mojang client-IP checking,
global/per-address authentication attempt buckets, and an upstream-rate-limit backoff. Defaults
remain online-only and cap Java players below 100.

The `check` lifecycle also validates provenance manifests against their JSON schema, enforces exact
ledger role/status/source metadata, resolves real artifact paths, requires every executable vector
harness and test resource to be manifested, and verifies sizes and SHA-256 values. Test-only
synthetic vectors are not packaged into `EndlinkJava.jar`.

## Bedrock text for Java clients

Some backend messages arrive as Bedrock translation keys that a Java client cannot look up. Copy the vanilla language file from
a Bedrock Dedicated Server (`resource_packs/vanilla/texts/en_US.lang`) to `plugins/EndlinkJava/lang/en_US.lang` to show them as
text. The file is Mojang's and is not part of this project.

## Licence

Copyright 2026 luibara2

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE).
