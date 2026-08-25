package org.endstone.endlinkjava.core.module;

import java.nio.file.Path;
import java.util.List;

/** A validated module visible in the protocol catalog. */
public record LoadedProtocolModule(
        String id,
        String version,
        boolean builtIn,
        Path source,
        List<ProtocolAdapterMetadata> adapters
) {
    public LoadedProtocolModule {
        adapters = List.copyOf(adapters);
    }
}
