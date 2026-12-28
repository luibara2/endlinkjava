package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.SoundEvent;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddItemEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddPlayerPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ChatPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundDataStorePacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundMusicPlaybackFailurePacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundOnlineMusicPlaybackResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.ServerboundDataStorePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.TextPacket;
import org.cloudburstmc.protocol.bedrock.packet.VirtualContainerClosePacket;
import org.cloudburstmc.protocol.bedrock.packet.VirtualContainerOpenPacket;
import org.endstone.proxy.protocol.ModernClientTo2225Translator;
import org.endstone.proxy.protocol.PacketTranslator;
import org.endstone.proxy.protocol.TranslationContext;
import org.endstone.proxy.protocol.block.BlockStateTranslation;

import java.util.Set;

public final class LegacyClientTo2259Translator implements PacketTranslator {

    public static final LegacyClientTo2259Translator INSTANCE = new LegacyClientTo2259Translator();

    private static final BlockStateTranslation BLOCKS = ModernClientTo2225Translator.blocks();
    private static final int NO_HEARTBEAT = 615;
    private static final int NEWER_NO_HEARTBEAT = 620;
    private static final Set<SoundEvent> NEWER_SOUNDS = Set.of(
            SoundEvent.CONVERT_TO_FROSTBITE, SoundEvent.CONVERT_TO_ZOMBIE, SoundEvent.CRACK,
            SoundEvent.ICE_BALL_THROW, SoundEvent.RECORD_FLURRY, SoundEvent.IMITATE_FROSTBITE);

    private LegacyClientTo2259Translator() {
    }

    @Override
    public BedrockPacket translateServerbound(BedrockPacket packet, TranslationContext context) {
        if (packet instanceof ServerboundDataStorePacket) {
            return null;
        }
        return BLOCKS.rewriteServerbound(packet, BLOCKS.toNewer());
    }

    @Override
    public BedrockPacket translateClientbound(BedrockPacket packet, TranslationContext context) {
        if (packet instanceof ChatPacket chat) {
            return text(chat);
        }
        if (packet instanceof ClientboundDataStorePacket
                || packet instanceof ClientboundOnlineMusicPlaybackResponsePacket
                || packet instanceof ClientboundMusicPlaybackFailurePacket
                || packet instanceof VirtualContainerOpenPacket
                || packet instanceof VirtualContainerClosePacket) {
            return null;
        }
        if (packet instanceof LevelSoundEventPacket sound && sound.getSound() != null
                && NEWER_SOUNDS.contains(sound.getSound())) {
            return null;
        }
        clearNewerHeartbeat(packet);
        return BLOCKS.rewriteClientbound(packet, BLOCKS.toOlder());
    }

    @Override
    public AvailableCommandsPacket translateCommandTree(AvailableCommandsPacket packet, TranslationContext context) {
        return packet;
    }

    private static TextPacket text(ChatPacket chat) {
        ChatPacket.SignedChat signed = chat.getSignedChat();
        if (signed == null || signed.getRedactedText() == null) {
            return null;
        }
        ChatPacket.Formatting formatting = chat.getFormatting();
        String author = signed.getAuthorName() == null ? "" : signed.getAuthorName();
        String message = signed.getRedactedText();
        if (formatting != null) {
            author = wrap(formatting.getNamePrefix(), author, formatting.getNamePostfix());
            message = wrap(formatting.getMessagePrefix(), message, formatting.getMessagePostfix());
        }
        TextPacket text = new TextPacket();
        text.setType(TextPacket.Type.CHAT);
        text.setNeedsTranslation(false);
        text.setSourceName(author);
        text.setMessage(message);
        text.setXuid("");
        text.setPlatformChatId("");
        text.setFilteredMessage("");
        return text;
    }

    private static String wrap(String before, String text, String after) {
        return (before == null ? "" : before) + text + (after == null ? "" : after);
    }

    private static void clearNewerHeartbeat(BedrockPacket packet) {
        EntityDataMap metadata = null;
        if (packet instanceof SetEntityDataPacket entityData) {
            metadata = entityData.getMetadata();
        } else if (packet instanceof AddEntityPacket entity) {
            metadata = entity.getMetadata();
        } else if (packet instanceof AddPlayerPacket player) {
            metadata = player.getMetadata();
        } else if (packet instanceof AddItemEntityPacket item) {
            metadata = item.getMetadata();
        }
        if (metadata == null || metadata.isEmpty()) {
            return;
        }
        Integer value = metadata.get(EntityDataTypes.HEARTBEAT_SOUND_EVENT);
        if (value != null && value == NEWER_NO_HEARTBEAT) {
            metadata.putType(EntityDataTypes.HEARTBEAT_SOUND_EVENT, NO_HEARTBEAT);
        }
    }
}
