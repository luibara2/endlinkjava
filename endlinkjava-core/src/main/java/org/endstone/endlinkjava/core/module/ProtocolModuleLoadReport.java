package org.endstone.endlinkjava.core.module;

import java.util.List;

/** Deterministic result of scanning one protocol-module directory. */
public record ProtocolModuleLoadReport(
        List<LoadedProtocolModule> loaded,
        List<RejectedProtocolModule> rejected
) {
    public ProtocolModuleLoadReport {
        loaded = List.copyOf(loaded);
        rejected = List.copyOf(rejected);
    }
}
