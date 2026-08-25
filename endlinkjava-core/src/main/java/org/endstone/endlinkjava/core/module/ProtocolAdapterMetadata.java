package org.endstone.endlinkjava.core.module;

import org.endstone.endlinkjava.api.protocol.ProtocolCapability;

import java.util.Set;

/** Immutable adapter metadata captured while a module is validated. */
public record ProtocolAdapterMetadata(
        String id,
        int protocolVersion,
        String minecraftVersion,
        Set<ProtocolCapability> capabilities
) {
    public ProtocolAdapterMetadata {
        capabilities = Set.copyOf(capabilities);
    }
}
