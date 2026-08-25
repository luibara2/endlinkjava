package org.endstone.endlinkjava.api.protocol;

/**
 * Independently testable behavior exposed by a Java protocol adapter.
 *
 * <p>A capability is a release claim, not a hint. An adapter must not advertise one until that
 * behavior passes the support matrix for every exact protocol version the adapter exposes.</p>
 */
public enum ProtocolCapability {
    STATUS,
    ONLINE_AUTHENTICATION,
    JOIN,
    TERRAIN,
    CHAT,
    MOVEMENT,
    LEAVE
}
