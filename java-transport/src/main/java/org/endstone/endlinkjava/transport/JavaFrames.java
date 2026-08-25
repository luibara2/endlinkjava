package org.endstone.endlinkjava.transport;

import java.util.Objects;

/** Stateless helpers for the outer VarInt-length packet frame. */
public final class JavaFrames {
    private JavaFrames() {
    }

    public static byte[] encode(byte[] packetData, int maxFrameBytes) throws JavaProtocolException {
        Objects.requireNonNull(packetData, "packetData");
        if (maxFrameBytes < 1 || maxFrameBytes > Integer.MAX_VALUE - 5) {
            throw new IllegalArgumentException("maxFrameBytes is outside the supported range");
        }
        if (packetData.length < 1 || packetData.length > maxFrameBytes) {
            throw new JavaProtocolException("Frame length must be between 1 and " + maxFrameBytes);
        }
        JavaPacketWriter output = new JavaPacketWriter(maxFrameBytes + 5);
        output.writeVarInt(packetData.length);
        output.writeBytes(packetData);
        return output.toByteArray();
    }
}
