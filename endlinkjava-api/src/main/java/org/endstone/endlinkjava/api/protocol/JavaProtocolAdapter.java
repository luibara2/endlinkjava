package org.endstone.endlinkjava.api.protocol;

import java.util.Set;

/**
 * Describes one exact Minecraft: Java Edition wire protocol.
 *
 * <p>The executable codec/session hooks will be added to this SPI only when the canonical packet
 * model is settled. Keeping this first contract metadata-only prevents an early implementation
 * detail from becoming a permanent compatibility promise.</p>
 */
public interface JavaProtocolAdapter {

    /** Stable, lowercase identifier, unique across every installed adapter. */
    String id();

    /** The exact protocol integer sent in the Java handshake. */
    int protocolVersion();

    /** Human-readable Minecraft release name, such as {@code 26.2}. */
    String minecraftVersion();

    /** Immutable snapshot of release-tested behavior. */
    Set<ProtocolCapability> capabilities();
}
