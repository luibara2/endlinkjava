# EndlinkJava

Independent Minecraft: Java Edition frontend for Endlink.

> **Status:** build, module, and provenance foundation only. The produced jar is not yet a usable
> plugin and advertises no playable protocol capability.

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
- [source ledger and per-artifact manifests](provenance/README.md)

No protocol combination is described as supported until every applicable release gate has passed.

## Licence

Copyright 2026 luibara2

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE).
