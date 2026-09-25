/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.handshake.HandshakeProtocols;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.protocol.status.StatusProtocols;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Checks a EndlinkJava packet capture against the official game's own codecs.
 *
 * <p>Every clientbound packet must decode with the release's {@code GameProtocols} /
 * {@code ConfigurationProtocols} stream codecs and consume every byte; serverbound packets are decoded
 * too, which says what the client actually sent. The protocol phase is tracked the way a real client
 * and server track it. This is the check that found 26.3's light masks and entity position sync on
 * 2026-09-26 in one pass each, where a disconnect message names only the first failing packet.
 *
 * <p>It links against the official server jar and never ships: compile and run it locally against
 * the pinned jar a release's catalog was generated from, which {@code PROVENANCE_POLICY.md} permits.
 *
 * <pre>
 * # the bundled jar's nested version jar and META-INF/libraries/*.jar are the classpath
 * javac -cp &lt;server jars&gt; -d out tools/CodecOracle.java
 * java  -cp out;&lt;server jars&gt; CodecOracle &lt;capture file or directory&gt; [-v]
 * </pre>
 *
 * <p>Captures come from {@code capture-directory} in EndlinkJava's config, or from
 * {@code ENDLINKJAVA_CAPTURE_DIR} for a test run. They hold chat: keep them out of the repository.
 * Test-suite captures are mostly fragments and negative cases, so use a real session's.
 */
public final class CodecOracle {
    enum Phase { HANDSHAKE, STATUS, LOGIN, CONFIGURATION, PLAY }

    public static void main(String[] args) throws Exception {
        boolean verbose = List.of(args).contains("-v");
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryAccess.Frozen access = loadRegistries();
        GameProtocols.Context context = new GameProtocols.Context() {
            public boolean hasInfiniteMaterials() { return true; }
            public boolean canUseCommandBlocks() { return true; }
        };
        ProtocolInfo<?> playClient = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(access));
        ProtocolInfo<?> playServer = GameProtocols.SERVERBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(access), context);
        int totalFailures = 0;
        List<String> inputs = new java.util.ArrayList<>();
        for (String arg : args) {
            if (arg.startsWith("-")) continue;
            Path given = Path.of(arg);
            if (Files.isDirectory(given)) {
                try (var files = Files.list(given)) { files.sorted().forEach(f -> inputs.add(f.toString())); }
            } else inputs.add(arg);
        }
        for (String arg : inputs) {
            Phase client = Phase.HANDSHAKE, server = Phase.HANDSHAKE;
            Map<String, Integer> counts = new LinkedHashMap<>();
            int failures = 0, lineNo = 0;
            for (String line : Files.readAllLines(Path.of(arg))) {
                lineNo++;
                if (line.length() < 3) continue;
                boolean clientbound = line.charAt(0) == 'C';
                byte[] bytes = HexFormat.of().parseHex(line.substring(2));
                Phase phase = clientbound ? client : server;
                if (phase == Phase.HANDSHAKE && clientbound) {
                    phase = client = server; // no clientbound handshake packets exist
                }
                ProtocolInfo<?> info = switch (phase) {
                    case HANDSHAKE -> HandshakeProtocols.SERVERBOUND;
                    case STATUS -> clientbound ? StatusProtocols.CLIENTBOUND : StatusProtocols.SERVERBOUND;
                    case LOGIN -> clientbound ? LoginProtocols.CLIENTBOUND : LoginProtocols.SERVERBOUND;
                    case CONFIGURATION -> clientbound ? ConfigurationProtocols.CLIENTBOUND : ConfigurationProtocols.SERVERBOUND;
                    case PLAY -> clientbound ? playClient : playServer;
                };
                ByteBuf buf = Unpooled.wrappedBuffer(bytes);
                String name;
                try {
                    @SuppressWarnings("unchecked")
                    Packet<?> packet = ((ProtocolInfo<net.minecraft.network.PacketListener>) info).codec().decode(buf);
                    name = packet.type().id().toString();
                    if (buf.readableBytes() != 0) {
                        throw new IllegalStateException(buf.readableBytes() + " bytes left over");
                    }
                    if (verbose) System.out.println(phase + " " + (clientbound ? "C " : "S ") + packet);
                    // Phase transitions, exactly where each side switches.
                    switch (name) {
                        case "minecraft:intention" -> {
                            int intent = ((net.minecraft.network.protocol.handshake.ClientIntentionPacket) packet).intention().ordinal();
                            client = server = intent == 0 ? Phase.STATUS : Phase.LOGIN;
                        }
                        case "minecraft:login_finished" -> client = Phase.CONFIGURATION;
                        case "minecraft:login_acknowledged" -> server = Phase.CONFIGURATION;
                        case "minecraft:finish_configuration" -> {
                            if (clientbound) client = Phase.PLAY; else server = Phase.PLAY;
                        }
                        case "minecraft:start_configuration" -> client = Phase.CONFIGURATION;
                        case "minecraft:configuration_acknowledged" -> server = Phase.CONFIGURATION;
                        default -> { }
                    }
                } catch (Throwable t) {
                    failures++;
                    int id = bytes.length > 0 ? bytes[0] & 0xff : -1;
                    String head = HexFormat.of().formatHex(bytes, 0, Math.min(bytes.length, 48));
                    System.out.println("FAIL " + arg + ":" + lineNo + " " + phase + " " + (clientbound ? "C" : "S")
                            + " id=0x" + Integer.toHexString(id) + " len=" + bytes.length + " : " + t
                            + (t.getCause() != null ? " / cause " + t.getCause() : "") + "\n     " + head);
                    name = "FAILED 0x" + Integer.toHexString(id);
                }
                counts.merge(phase + " " + (clientbound ? "C " : "S ") + name, 1, Integer::sum);
            }
            totalFailures += failures;
            System.out.println("== " + arg + ": " + failures + " failures");
            counts.forEach((k, v) -> System.out.println("   " + v + "\t" + k));
        }
        System.out.println("TOTAL FAILURES " + totalFailures);
        System.exit(totalFailures == 0 ? 0 : 1);
    }

    private static RegistryAccess.Frozen loadRegistries() throws Exception {
        PackRepository repository = ServerPacksSource.createVanillaTrustedRepository();
        repository.reload();
        repository.setSelected(List.of("vanilla"));
        MultiPackResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, repository.openAllSelected());
        LayeredRegistryAccess<RegistryLayer> layers = RegistryLayer.createRegistryAccess();
        List<Registry.PendingTags<?>> staticTags = TagLoader.loadTagsForExistingRegistries(resources, layers.getLayer(RegistryLayer.STATIC));
        // 26.3 renamed WORLDGEN to WORLD, in both the layer and the loader's list.
        RegistryLayer worldLayer;
        try { worldLayer = RegistryLayer.valueOf("WORLD"); } catch (IllegalArgumentException e) { worldLayer = RegistryLayer.valueOf("WORLDGEN"); }
        java.lang.reflect.Field worldList;
        try { worldList = RegistryDataLoader.class.getField("WORLD_REGISTRIES"); } catch (NoSuchFieldException e) { worldList = RegistryDataLoader.class.getField("WORLDGEN_REGISTRIES"); }
        @SuppressWarnings("unchecked")
        List<RegistryDataLoader.RegistryData<?>> worldRegistries = (List<RegistryDataLoader.RegistryData<?>>) worldList.get(null);
        RegistryAccess.Frozen forWorld = layers.getAccessForLoading(worldLayer);
        List<HolderLookup.RegistryLookup<?>> worldLookups = TagLoader.buildUpdatedLookups(forWorld, staticTags);
        RegistryAccess.Frozen world = RegistryDataLoader.load(resources, worldLookups, worldRegistries, Runnable::run).join();
        layers = layers.replaceFrom(worldLayer, world);
        List<HolderLookup.RegistryLookup<?>> dimensionLookups = TagLoader.buildUpdatedLookups(layers.getAccessForLoading(RegistryLayer.DIMENSIONS), staticTags);
        RegistryAccess.Frozen dimensions = RegistryDataLoader.load(resources, dimensionLookups, RegistryDataLoader.DIMENSION_REGISTRIES, Runnable::run).join();
        layers = layers.replaceFrom(RegistryLayer.DIMENSIONS, dimensions);
        staticTags.forEach(Registry.PendingTags::apply);
        RegistryAccess.Frozen composite = layers.compositeAccess();
        // What the client does once registries arrive: give every item its default components,
        // without which no ItemStack can be decoded at all.
        net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(composite)
                .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        return composite;
    }
}
