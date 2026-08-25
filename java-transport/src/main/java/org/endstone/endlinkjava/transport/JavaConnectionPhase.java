package org.endstone.endlinkjava.transport;

/** Direction-specific Java packet registry phase. */
public enum JavaConnectionPhase {
    HANDSHAKE,
    STATUS,
    LOGIN,
    CONFIGURATION,
    PLAY,
    CLOSED
}
