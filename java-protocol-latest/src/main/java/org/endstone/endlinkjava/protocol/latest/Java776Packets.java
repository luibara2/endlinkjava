package org.endstone.endlinkjava.protocol.latest;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Typed protocol-776 packets used by the first listener/session implementation. */
public final class Java776Packets {
    private Java776Packets() {
    }

    public interface Serverbound {
    }

    public enum HandshakeIntent {
        STATUS,
        LOGIN
    }

    public record Handshake(
            int protocolVersion,
            String serverAddress,
            int serverPort,
            HandshakeIntent intent
    ) implements Serverbound {
        public Handshake {
            Objects.requireNonNull(serverAddress, "serverAddress");
            Objects.requireNonNull(intent, "intent");
            if (serverAddress.isEmpty() || serverAddress.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("serverAddress is empty or contains a control character");
            }
            if (serverPort < 0 || serverPort > 65_535) {
                throw new IllegalArgumentException("serverPort is outside unsigned-short range");
            }
        }
    }

    public record StatusRequest() implements Serverbound {
    }

    public record PingRequest(long payload) implements Serverbound {
    }

    public record LoginStart(String username, UUID claimedProfileId) implements Serverbound {
        public LoginStart {
            Objects.requireNonNull(username, "username");
            Objects.requireNonNull(claimedProfileId, "claimedProfileId");
        }
    }

    public record EncryptionResponse(byte[] encryptedSharedSecret, byte[] encryptedVerifyToken)
            implements Serverbound {
        public EncryptionResponse {
            encryptedSharedSecret = encryptedSharedSecret.clone();
            encryptedVerifyToken = encryptedVerifyToken.clone();
        }

        @Override
        public byte[] encryptedSharedSecret() {
            return encryptedSharedSecret.clone();
        }

        @Override
        public byte[] encryptedVerifyToken() {
            return encryptedVerifyToken.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof EncryptionResponse response
                    && Arrays.equals(encryptedSharedSecret, response.encryptedSharedSecret)
                    && Arrays.equals(encryptedVerifyToken, response.encryptedVerifyToken);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(encryptedSharedSecret) + Arrays.hashCode(encryptedVerifyToken);
        }
    }

    public record LoginAcknowledged() implements Serverbound {
    }

    public record ClientSettings(
            String locale,
            int viewDistance,
            int chatMode,
            boolean chatColors,
            int displayedSkinParts,
            int mainHand,
            boolean textFiltering,
            boolean serverListings,
            int particleStatus
    ) implements Serverbound {
        public ClientSettings {
            Objects.requireNonNull(locale, "locale");
        }
    }

    public record KnownPack(String namespace, String id, String version) {
        public KnownPack {
            Objects.requireNonNull(namespace, "namespace");
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(version, "version");
        }
    }

    public record SelectedKnownPacks(List<KnownPack> packs) implements Serverbound {
        public SelectedKnownPacks {
            packs = List.copyOf(packs);
        }
    }

    public record FinishConfiguration() implements Serverbound {
    }

    public record ConfigurationAcknowledged() implements Serverbound {
    }

    public record KeepAlive(long id) implements Serverbound {
    }

    public record TeleportConfirm(int teleportId) implements Serverbound {
    }

    public record ChunkBatchReceived(float effectiveChunksPerTick) implements Serverbound {
    }

    public record TickEnd() implements Serverbound {
    }

    public record Position(double x, double y, double z, boolean onGround, boolean horizontalCollision)
            implements Serverbound {
    }

    public record PositionRotation(
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            boolean onGround,
            boolean horizontalCollision
    ) implements Serverbound {
    }

    public record Rotation(float yaw, float pitch, boolean onGround, boolean horizontalCollision)
            implements Serverbound {
    }

    public record MovementStatus(boolean onGround, boolean horizontalCollision) implements Serverbound {
    }

    public record PlayerInput(int flags) implements Serverbound {
    }

    public record PlayerLoaded() implements Serverbound {
    }

    public enum EntityActionType {
        LEAVE_BED,
        START_SPRINTING,
        STOP_SPRINTING,
        START_HORSE_JUMP,
        STOP_HORSE_JUMP,
        OPEN_HORSE_INVENTORY,
        START_ELYTRA_FLIGHT
    }

    public record EntityAction(int entityId, EntityActionType action, int horseJumpBoost)
            implements Serverbound {
        public EntityAction {
            Objects.requireNonNull(action, "action");
        }
    }

    public record ChatAcknowledgment(int offset) implements Serverbound {
    }

    public record UnsignedCommand(String command) implements Serverbound {
        public UnsignedCommand {
            Objects.requireNonNull(command, "command");
        }
    }

    public record ArgumentSignature(String name, byte[] signature) {
        public ArgumentSignature {
            Objects.requireNonNull(name, "name");
            signature = signature.clone();
        }

        @Override
        public byte[] signature() {
            return signature.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ArgumentSignature value
                    && name.equals(value.name)
                    && Arrays.equals(signature, value.signature);
        }

        @Override
        public int hashCode() {
            return 31 * name.hashCode() + Arrays.hashCode(signature);
        }
    }

    public record SignedCommand(
            String command,
            long timestamp,
            long salt,
            List<ArgumentSignature> argumentSignatures,
            int acknowledgmentOffset,
            byte[] acknowledgmentBits,
            int checksum
    ) implements Serverbound {
        public SignedCommand {
            Objects.requireNonNull(command, "command");
            argumentSignatures = List.copyOf(argumentSignatures);
            acknowledgmentBits = acknowledgmentBits.clone();
        }

        @Override
        public byte[] acknowledgmentBits() {
            return acknowledgmentBits.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof SignedCommand value
                    && command.equals(value.command)
                    && timestamp == value.timestamp
                    && salt == value.salt
                    && argumentSignatures.equals(value.argumentSignatures)
                    && acknowledgmentOffset == value.acknowledgmentOffset
                    && Arrays.equals(acknowledgmentBits, value.acknowledgmentBits)
                    && checksum == value.checksum;
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(
                    command,
                    timestamp,
                    salt,
                    argumentSignatures,
                    acknowledgmentOffset,
                    checksum);
            return 31 * result + Arrays.hashCode(acknowledgmentBits);
        }
    }

    public record ChatMessage(
            String message,
            long timestamp,
            long salt,
            byte[] signature,
            int acknowledgmentOffset,
            byte[] acknowledgmentBits,
            int checksum
    ) implements Serverbound {
        public ChatMessage {
            Objects.requireNonNull(message, "message");
            signature = signature == null ? null : signature.clone();
            acknowledgmentBits = acknowledgmentBits.clone();
        }

        @Override
        public byte[] signature() {
            return signature == null ? null : signature.clone();
        }

        @Override
        public byte[] acknowledgmentBits() {
            return acknowledgmentBits.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ChatMessage value
                    && message.equals(value.message)
                    && timestamp == value.timestamp
                    && salt == value.salt
                    && Arrays.equals(signature, value.signature)
                    && acknowledgmentOffset == value.acknowledgmentOffset
                    && Arrays.equals(acknowledgmentBits, value.acknowledgmentBits)
                    && checksum == value.checksum;
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(message, timestamp, salt, acknowledgmentOffset, checksum);
            result = 31 * result + Arrays.hashCode(signature);
            return 31 * result + Arrays.hashCode(acknowledgmentBits);
        }
    }

    public record ChatSessionUpdate(
            UUID sessionId,
            long expiresAtEpochMillis,
            byte[] publicKey,
            byte[] signature
    ) implements Serverbound {
        public ChatSessionUpdate {
            Objects.requireNonNull(sessionId, "sessionId");
            publicKey = publicKey.clone();
            signature = signature.clone();
        }

        @Override
        public byte[] publicKey() {
            return publicKey.clone();
        }

        @Override
        public byte[] signature() {
            return signature.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ChatSessionUpdate value
                    && sessionId.equals(value.sessionId)
                    && expiresAtEpochMillis == value.expiresAtEpochMillis
                    && Arrays.equals(publicKey, value.publicKey)
                    && Arrays.equals(signature, value.signature);
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(sessionId, expiresAtEpochMillis);
            result = 31 * result + Arrays.hashCode(publicKey);
            return 31 * result + Arrays.hashCode(signature);
        }
    }

    public record DecodedServerbound(int packetId, Serverbound packet) {
        public DecodedServerbound {
            Objects.requireNonNull(packet, "packet");
        }
    }

    public record ProfileProperty(String name, String value, String signature) {
        public ProfileProperty {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(value, "value");
        }
    }

    public record LoginProfile(
            UUID profileId,
            String profileName,
            List<ProfileProperty> properties,
            UUID sessionId
    ) {
        public LoginProfile {
            Objects.requireNonNull(profileId, "profileId");
            Objects.requireNonNull(profileName, "profileName");
            properties = List.copyOf(properties);
            Objects.requireNonNull(sessionId, "sessionId");
        }
    }
}
