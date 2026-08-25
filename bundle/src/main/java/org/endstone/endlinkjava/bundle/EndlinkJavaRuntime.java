package org.endstone.endlinkjava.bundle;

import org.endstone.endlinkjava.core.module.ProtocolModuleLoadReport;
import org.endstone.endlinkjava.core.module.ProtocolModuleLoader;
import org.endstone.endlinkjava.protocol.latest.LatestJavaProtocolAdapter;
import org.endstone.endlinkjava.protocol.latest.LatestJavaProtocolModule;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Minimal runtime foundation shared by the future Endlink plugin entry point.
 *
 * <p>The default module location is relative to the Endlink configuration directory. Calling code
 * supplies the resolved path so tests and non-default deployments never depend on the process
 * working directory.</p>
 */
public final class EndlinkJavaRuntime implements AutoCloseable {
    public static final Path DEFAULT_PROTOCOL_MODULE_DIRECTORY = Path.of("plugins", "EndlinkJava", "protocols");

    private final ProtocolModuleLoader moduleLoader;
    private final ProtocolModuleLoadReport loadReport;

    private EndlinkJavaRuntime(
            ProtocolModuleLoader moduleLoader,
            ProtocolModuleLoadReport loadReport
    ) {
        this.moduleLoader = moduleLoader;
        this.loadReport = loadReport;
    }

    public static EndlinkJavaRuntime load(Path protocolModuleDirectory) throws IOException {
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

    public ProtocolModuleLoader moduleLoader() {
        return moduleLoader;
    }

    public ProtocolModuleLoadReport loadReport() {
        return loadReport;
    }

    @Override
    public void close() {
        moduleLoader.close();
    }
}
