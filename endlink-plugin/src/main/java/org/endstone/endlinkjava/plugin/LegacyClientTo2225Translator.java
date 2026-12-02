package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.sound.FadeSoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.PauseSoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.ResumeSoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.SeekToSoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.SetPitchSoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.SetVolumeSoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.SoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.StopSoundData;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundMatchmakingStatePacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundPlayAudioContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundStonecutterSetRecipePacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundUpdateSoundDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetPassengerOfBlockPacket;
import org.endstone.proxy.protocol.ModernClientTo2193Translator;
import org.endstone.proxy.protocol.PacketTranslator;
import org.endstone.proxy.protocol.TranslationContext;
import org.endstone.proxy.protocol.block.BlockStateTranslation;

/**
 * The 1.26.50 (protocol 2193) &rarr; 1.26.60 (protocol 2225) upgrade edge this addon registers, so a
 * Java player &mdash; presented to the proxy as 2169, one step below &mdash; can reach a 1.26.60
 * through 1.26.66 backend by chaining 2169 &rarr; 2193 &rarr; 2225.
 *
 * <p><b>Why it is safe.</b> The step is the proxy's own 2225 &rarr; 2193 downgrade
 * ({@link ModernClientTo2193Translator}), reversed, and everything that makes that one safe is
 * symmetric: the codecs reshape the seven changed packets in either direction already, the block
 * id table inverts exactly, and the packets one side has and the other does not are the ones named
 * below. The 2193 codec registers nothing that 2225 removed, so a 2193 client sends nothing a 2225
 * backend cannot parse.</p>
 *
 * <p><b>What it drops.</b> {@code ClientboundMatchmakingStatePacket} (353),
 * {@code ClientboundStonecutterSetRecipePacket} (355), {@code ClientboundPlayAudioContentPacket}
 * (359) and {@code SetPassengerOfBlockPacket} (357) are new at 1.26.60 and clientbound-relevant.
 * A 2193 codec has no id for any of them, so re-encoding one for a 1.26.50 player cannot produce
 * anything that client could read &mdash; they are dropped rather than forwarded. They carry
 * matchmaking UI state, a stonecutter recipe echo, audio content and a block-seating notice, not
 * gameplay. The 2225-only serverbound packets are dropped centrally by the proxy's relay handler.</p>
 *
 * <p><b>What it rewrites.</b> Sound updates: 1.26.60 carries exactly one event per packet, while
 * 1.26.50 sent each kind as its own optional field, so the single event is split back into the
 * field its type names. An event of a type this tree does not know is dropped rather than written
 * into the wrong field. Blocks going <em>down</em> to the player and <em>up</em> to the backend
 * use the same 2193/2225 table as the downgrade edge, read the other way.</p>
 */
public final class LegacyClientTo2225Translator implements PacketTranslator {

    public static final LegacyClientTo2225Translator INSTANCE = new LegacyClientTo2225Translator();

    /** The same table as the proxy's downgrade edge, read the other way. */
    private static final BlockStateTranslation BLOCKS = ModernClientTo2193Translator.blocks();

    private LegacyClientTo2225Translator() {
    }

    @Override
    public BedrockPacket translateServerbound(BedrockPacket packet, TranslationContext context) {
        return BLOCKS.rewriteServerbound(packet, BLOCKS.toNewer());
    }

    @Override
    public BedrockPacket translateClientbound(BedrockPacket packet, TranslationContext context) {
        if (packet instanceof ClientboundMatchmakingStatePacket
                || packet instanceof ClientboundStonecutterSetRecipePacket
                || packet instanceof ClientboundPlayAudioContentPacket
                || packet instanceof SetPassengerOfBlockPacket) {
            return null;
        }
        if (packet instanceof ClientboundUpdateSoundDataPacket sound) {
            return splitSoundEvent(sound);
        }
        return BLOCKS.rewriteClientbound(packet, BLOCKS.toOlder());
    }

    @Override
    public AvailableCommandsPacket translateCommandTree(AvailableCommandsPacket packet, TranslationContext context) {
        return packet;
    }

    /** The mirror of the downgrade edge's single-sound-event collapse: one event becomes the one field its type names. */
    static BedrockPacket splitSoundEvent(ClientboundUpdateSoundDataPacket packet) {
        SoundData event = packet.getEvent();
        if (event == null) {
            return packet;
        }
        packet.setEvent(null);
        if (event instanceof StopSoundData stop) {
            packet.setStop(stop);
        } else if (event instanceof PauseSoundData pause) {
            packet.setPause(pause);
        } else if (event instanceof ResumeSoundData resume) {
            packet.setResume(resume);
        } else if (event instanceof SeekToSoundData seekTo) {
            packet.setSeekTo(seekTo);
        } else if (event instanceof FadeSoundData fade) {
            packet.setFade(fade);
        } else if (event instanceof SetVolumeSoundData volume) {
            packet.setVolume(volume);
        } else if (event instanceof SetPitchSoundData pitch) {
            packet.setPitch(pitch);
        } else {
            return null;
        }
        return packet;
    }
}
