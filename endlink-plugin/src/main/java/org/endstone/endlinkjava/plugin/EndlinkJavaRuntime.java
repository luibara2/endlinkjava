/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.core.module.ProtocolModuleLoadReport;
import org.endstone.endlinkjava.core.module.ProtocolModuleLoader;
import org.endstone.endlinkjava.protocol.latest.LatestJavaProtocolAdapter;
import org.endstone.endlinkjava.protocol.latest.LatestJavaProtocolModule;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** Owns the built-in and optional protocol modules for one plugin lifecycle. */
final class EndlinkJavaRuntime implements AutoCloseable {
    private final ProtocolModuleLoader moduleLoader;
    private final ProtocolModuleLoadReport loadReport;

    private EndlinkJavaRuntime(ProtocolModuleLoader moduleLoader, ProtocolModuleLoadReport loadReport) {
        this.moduleLoader = moduleLoader;
        this.loadReport = loadReport;
    }

    static EndlinkJavaRuntime load(Path protocolModuleDirectory) throws IOException {
        ProtocolModuleLoader loader = new ProtocolModuleLoader(
                List.of(new LatestJavaProtocolModule()),
                Set.of(LatestJavaProtocolAdapter.PROTOCOL_VERSION)
        );
        boolean accepted = false;
        try {
            ProtocolModuleLoadReport report = loader.loadDirectory(protocolModuleDirectory);
            EndlinkJavaRuntime runtime = new EndlinkJavaRuntime(loader, report);
            accepted = true;
            return runtime;
        } finally {
            if (!accepted) {
                loader.close();
            }
        }
    }

    ProtocolModuleLoader moduleLoader() {
        return moduleLoader;
    }

    ProtocolModuleLoadReport loadReport() {
        return loadReport;
    }

    @Override
    public void close() {
        moduleLoader.close();
    }
}
