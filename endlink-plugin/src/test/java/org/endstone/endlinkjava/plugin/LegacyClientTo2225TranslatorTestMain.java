/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.sound.SetVolumeSoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.StopSoundData;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundMatchmakingStatePacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundPlayAudioContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundUpdateSoundDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.MovePlayerPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetPassengerOfBlockPacket;

/** Exercises {@link LegacyClientTo2225Translator}: drops, sound-event split, passthrough. */
public final class LegacyClientTo2225TranslatorTestMain {
    private LegacyClientTo2225TranslatorTestMain() {
    }

    public static void main(String[] arguments) {
        LegacyClientTo2225Translator translator = LegacyClientTo2225Translator.INSTANCE;

        check(translator.translateClientbound(new ClientboundMatchmakingStatePacket(), null) == null,
                "ClientboundMatchmakingStatePacket must be dropped");
        check(translator.translateClientbound(new ClientboundPlayAudioContentPacket(), null) == null,
                "ClientboundPlayAudioContentPacket must be dropped");
        check(translator.translateClientbound(new SetPassengerOfBlockPacket(), null) == null,
                "SetPassengerOfBlockPacket must be dropped clientbound");

        ClientboundUpdateSoundDataPacket sound = new ClientboundUpdateSoundDataPacket();
        sound.setServerSoundHandle(42L);
        StopSoundData stop = new StopSoundData();
        sound.setEvent(stop);
        BedrockPacket result = translator.translateClientbound(sound, null);
        check(result == sound, "sound packet must pass through as itself");
        check(sound.getEvent() == null, "event must be cleared after the split");
        check(sound.getStop() == stop, "stop event must land in the stop field");

        ClientboundUpdateSoundDataPacket volumePacket = new ClientboundUpdateSoundDataPacket();
        SetVolumeSoundData volume = new SetVolumeSoundData(0.5f);
        volumePacket.setEvent(volume);
        translator.translateClientbound(volumePacket, null);
        check(volumePacket.getEvent() == null, "event must be cleared after the split");
        check(volumePacket.getVolume() == volume, "volume event must land in the volume field");

        ClientboundUpdateSoundDataPacket legacy = new ClientboundUpdateSoundDataPacket();
        legacy.setStop(stop);
        check(translator.translateClientbound(legacy, null) == legacy, "2193-shaped sound packet must pass through");
        check(legacy.getStop() == stop && legacy.getEvent() == null, "2193-shaped sound packet must stay untouched");

        MovePlayerPacket other = new MovePlayerPacket();
        check(translator.translateClientbound(other, null) == other, "other clientbound packets must pass through");
        check(translator.translateServerbound(other, null) == other, "other serverbound packets must pass through");

        System.out.println("LegacyClientTo2225TranslatorTestMain: all checks passed");
    }

    private static void check(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }
}
