package org.endstone.endlinkjava.core.module;

import org.endstone.endlinkjava.api.protocol.JavaProtocolAdapter;
import org.endstone.endlinkjava.api.protocol.ProtocolCapability;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/** Capability gate used before an exact Java protocol is listed as MVP-supported. */
public final class ProtocolReleaseGate {
    public static final Set<ProtocolCapability> MVP_CAPABILITIES = Set.copyOf(EnumSet.of(
            ProtocolCapability.ONLINE_AUTHENTICATION,
            ProtocolCapability.JOIN,
            ProtocolCapability.TERRAIN,
            ProtocolCapability.CHAT,
            ProtocolCapability.MOVEMENT,
            ProtocolCapability.LEAVE
    ));

    private ProtocolReleaseGate() {
    }

    public static Set<ProtocolCapability> missingMvpCapabilities(JavaProtocolAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter");
        Set<ProtocolCapability> advertised = Objects.requireNonNull(
                adapter.capabilities(),
                "adapter capabilities"
        );
        EnumSet<ProtocolCapability> missing = EnumSet.copyOf(MVP_CAPABILITIES);
        missing.removeAll(advertised);
        return Set.copyOf(missing);
    }

    public static boolean meetsMvp(JavaProtocolAdapter adapter) {
        return missingMvpCapabilities(adapter).isEmpty();
    }
}
