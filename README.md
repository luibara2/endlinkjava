# EndlinkJava

Independent Minecraft: Java Edition frontend for Endlink.

> **Status:** architecture and protocol research. This repository does not yet produce a usable
> plugin.

This is a new Apache-2.0 implementation. It does not package, load, link, or derive implementation
code or mapping data from ViaProxy, ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, or ViaBedrock.
The legacy GPL implementation remains untouched in the separate `viaendlink/` repository.

The intended installation model is:

- `EndlinkJava.jar` provides the current Minecraft Java protocol.
- Optional compatibility jars in EndlinkJava's module directory add older Java protocols.
- EndlinkJava connects to Endlink through a direct frontend API, not a nested proxy jar or a loopback
  Bedrock/RakNet listener.
- Java accounts are always authenticated with Mojang's session service.
- Java player display names use `*` as their default prefix on the Bedrock network.

The implementation plan is in [docs/MASTER_PLAN.md](docs/MASTER_PLAN.md). The mandatory source and
data rules are in [docs/PROVENANCE_POLICY.md](docs/PROVENANCE_POLICY.md).

## Licence

Copyright 2026 luibara2

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE).
