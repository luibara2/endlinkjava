# EndlinkJava

[![Build](https://github.com/luibara2/endlinkjava/actions/workflows/build.yml/badge.svg)](https://github.com/luibara2/endlinkjava/actions/workflows/build.yml)

Lets Minecraft: Java Edition players join the Bedrock servers behind an [Endlink](https://github.com/luibara2/endlink) proxy.

> **Status: beta.** Java 26.2, 26.3, 26.4 and 26.4.1 clients can play: world, blocks, entities, inventory, crafting, chat,
> commands, forms, scoreboards and switching between backends. See the [known issues](docs/KNOWN-ISSUES.md) before you use it.
> No version combination is called **Supported** until it has passed the [release gates](docs/RELEASE_GATES.md).

EndlinkJava is its own Apache-2.0 implementation. It is not part of the Via family: it does not package, load, link, or derive
implementation code or mapping data from ViaProxy, ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, or ViaBedrock. The earlier
GPL project `viaendlink` is a separate code base that this one does not use.

## Install

You need [Endlink](https://github.com/luibara2/endlink/releases) 0.9.0 or newer, and Java 17 or newer.

1. Download `EndlinkJava.jar` from the [releases](https://github.com/luibara2/endlinkjava/releases), put it in Endlink's
   `plugins` folder and start the proxy once.
2. Edit `plugins/EndlinkJava/config.properties`. Set `resource-pack-url` to an address your players can reach, for example
   `http://play.example.com:25566`.
3. Open TCP ports 25565 (game) and 25566 (resource pack), then restart the proxy.

Java accounts are always checked with Mojang's session service. To let in only some players while you test, set
`allowlist-enabled=true` and write their names in `plugins/EndlinkJava/allowlist.txt`, one per line.

## Bedrock text for Java clients

Some backend messages arrive as Bedrock translation keys that a Java client cannot look up. Copy the vanilla language file from
a Bedrock Dedicated Server (`resource_packs/vanilla/texts/en_US.lang`) to `plugins/EndlinkJava/lang/en_US.lang` to show them as
text. The file is Mojang's and is not part of this project.

## Problems and questions

Please use the [bug report form](https://github.com/luibara2/endlinkjava/issues/new/choose). Report security problems privately,
as described in [SECURITY.md](SECURITY.md).

## Build

You need JDK 21.

```sh
./gradlew check assemble
```

The plugin is written to `dist/EndlinkJava.jar`. It contains no Endlink, Cloudburst or Netty classes.

The build compiles against the newest [Endlink release](https://github.com/luibara2/endlink/releases), which it downloads.
If `../endlink/dist/Endlink.jar` exists, it uses that one. To name another jar, add `-PendlinkJar=path/to/Endlink.jar`. Any
Endlink from 0.9.0 with plugin API 2 works.

## Documentation

- [Known issues](docs/KNOWN-ISSUES.md)
- [Architecture and the Endlink API boundary](docs/ARCHITECTURE.md)
- [Protocol support matrix](docs/SUPPORT_MATRIX.md)
- [Java 26.2 / protocol 776 specification](docs/protocol/JAVA_776_MVP_SPEC.md)
- [Converting a Bedrock resource pack](tools/BEDROCK-TO-JAVA.md)
- [Release gates](docs/RELEASE_GATES.md)
- [Provenance policy](docs/PROVENANCE_POLICY.md) and [source records](provenance/README.md)

## Licence

Copyright 2026 luibara2

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE).
