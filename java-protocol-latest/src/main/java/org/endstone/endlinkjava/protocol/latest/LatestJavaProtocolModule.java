package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.api.protocol.JavaProtocolAdapter;
import org.endstone.endlinkjava.api.protocol.JavaProtocolModule;

import java.util.List;

/** Built into {@code EndlinkJava.jar}; never loaded from an optional module jar. */
public final class LatestJavaProtocolModule implements JavaProtocolModule {
    private static final LatestJavaProtocolAdapter ADAPTER = new LatestJavaProtocolAdapter();

    @Override
    public String id() {
        return "java-latest";
    }

    @Override
    public String version() {
        return "0.1.0-foundation";
    }

    @Override
    public List<? extends JavaProtocolAdapter> adapters() {
        return List.of(ADAPTER);
    }
}
