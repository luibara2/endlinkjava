# EndlinkJava

Independent Minecraft: Java Edition frontend for Endlink.

> **Status:** a Java player can now join, stand on ground, walk and look around, and exchange chat
> and commands with the Bedrock backend. The jar contains the Java listener, status/ping, protocol-776
> online-mode encryption, Mojang session verification, the full configuration state, the generated
> Java 26.2 registry catalog, the join sequence, chunk and light encoding, keepalives, and the direct
> Endlink plugin lifecycle.
>
> A stock 26.2 client has connected once and exposed a real bug (fixed in `7347716`); the retry is
> still outstanding, so nothing past the configuration state has yet faced a real client.
>
> **The world you see is not the backend's world.** Terrain is a flat placeholder. Endlink delivers
> chunks as hashed Bedrock runtime block ids and protocol 2168 ships no semantic block-state palette,
> so EndlinkJava cannot yet say what a backend block *is*. Solving that is the next milestone. Until
> then this is a working end-to-end path, not a finished proxy, and no protocol combination is
> advertised as supported.

This is a new Apache-2.0 implementation. It does not package, load, link, or derive implementation
code or mapping data from ViaProxy, ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, or ViaBedrock.
The legacy GPL implementation remains untouched in the separate `viaendlink/` repository.

The intended installation model is:

- `EndlinkJava.jar` initially targets Minecraft Java 26.2, protocol 776.
- Optional compatibility jars in EndlinkJava's module directory add older Java protocols.
- EndlinkJava connects to Endlink through a direct frontend API, not a nested proxy jar or a loopback
  Bedrock/RakNet listener.
- Java accounts are always authenticated with Mojang's session service.
- Every Java player's Bedrock-facing display name begins with `*`; the suffix comes from the
  authenticated Java profile name.

The initial Endlink backend milestone is Bedrock 1.26.40 through 1.26.44, protocol 2168. Bedrock
1.26.45 uses the newer protocol 2169 and is deliberately **not** claimed as supported by this
milestone. See the [support matrix](docs/SUPPORT_MATRIX.md) for the precise status vocabulary.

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
`ec5c6930be5405632d2cd8e476b407de111d32ee`, plugin API 2, with `dist/Endlink.jar` SHA-256
`62a14c8470d5c2f8e5b8021ff3ec4e6b2f56e27142aa17b4bfcf590603c93ba4`. The build fails if the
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

## Licence

Copyright 2026 luibara2

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE).
