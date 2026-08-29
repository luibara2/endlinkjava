package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.api.protocol.JavaProtocolAdapter;
import org.endstone.endlinkjava.api.protocol.ProtocolCapability;

import java.util.Set;

/**
 * Reserved descriptor for the first independently implemented Java protocol.
 *
 * <p>No capabilities are advertised yet. Capability flags are added only with their tested packet
 * implementation, so this foundation cannot accidentally claim to be playable.</p>
 */
public final class LatestJavaProtocolAdapter implements JavaProtocolAdapter {
    public static final int PROTOCOL_VERSION = 776;
    public static final String MINECRAFT_VERSION = "26.2";

    @Override
    public String id() {
        return "java-26.2";
    }

    @Override
    public int protocolVersion() {
        return PROTOCOL_VERSION;
    }

    @Override
    public String minecraftVersion() {
        return MINECRAFT_VERSION;
    }

    @Override
    public Set<ProtocolCapability> capabilities() {
        return Set.of();
    }
}
