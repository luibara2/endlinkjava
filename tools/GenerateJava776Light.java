/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import net.minecraft.SharedConstants;
import net.minecraft.core.IdMapper;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Project-owned deterministic extractor for how each Java block state carries light.
 *
 * <p>Bedrock transmits no light at all - its client works light out locally - so a Java client is
 * sent light this proxy computed itself, and computing it needs three facts per block state that no
 * packet and no data report carries: how much light the block takes out of what crosses it, whether
 * sunlight falls straight through it undiminished, and how much light it gives off.
 *
 * <p>Without them every non-air block has to be treated as fully opaque, which is what made a
 * translated world put a hard shadow under every flower, blacken every pane of glass, and render
 * every chest and sign pitch black: a block entity is lit by the light at its own position, and a
 * chest that stops light stores none.
 *
 * <p>The values are the game's own, read by running the official server's own code against its own
 * registries. Nothing is copied from a third-party mapping and nothing but numbers is emitted: the
 * output is one byte per block state and carries no identifier, property name or report structure.
 *
 * <p>The server jar's classes are built for a newer Java than this project targets, so this runs
 * under the JDK the Minecraft launcher installs alongside the game rather than under the project's
 * own toolchain.
 *
 * <pre>
 * java -cp "&lt;server-26.2.jar&gt;;&lt;libraries/*&gt;" tools/GenerateJava776Light.java \
 *     --output java-protocol-latest/src/main/resources/org/endstone/endlinkjava/protocol/latest/java-776-light.txt
 * </pre>
 *
 * <p>The inner jar and its libraries come out of the same hash-pinned official server artifact the
 * other generators use; neither is committed.
 */
public final class GenerateJava776Light {
    private static final String MINECRAFT_VERSION = "26.2";
    private static final int PROTOCOL_VERSION = 776;

    /** The largest value a light level fits in, and the reason one byte holds two of them. */
    private static final int MAX_LEVEL = 15;

    /** Hex characters per emitted line, so the file stays diffable rather than one enormous line. */
    private static final int HEX_LINE = 128;
    private static final int FACES_PER_LINE = 24;

    private GenerateJava776Light() {
    }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = parseOptions(arguments);
        Path output = Path.of(require(options, "--output"));

        // The registries have to exist before a block state does. This is the server's own start-up
        // path, not a reimplementation of it: the version has to be detected first, and the data
        // fixer's schema check turned off, exactly as the official data generator does before it
        // writes its reports.
        SharedConstants.tryDetectVersion();
        SharedConstants.CHECK_DATA_FIXER_SCHEMA = false;
        Bootstrap.bootStrap();

        IdMapper<BlockState> registry = Block.BLOCK_STATE_REGISTRY;
        int count = registry.size();
        if (count < 1) {
            throw new IllegalStateException("the block state registry is empty");
        }

        byte[] packed = new byte[count];
        StringBuilder faces = new StringBuilder();
        int onLine = 0;
        for (int stateId = 0; stateId < count; stateId++) {
            BlockState state = registry.byId(stateId);
            if (state == null) {
                throw new IllegalStateException("block state " + stateId + " is absent from the registry");
            }
            int dampening = state.getLightDampening();
            int emission = state.getLightEmission();
            if (dampening < 0 || dampening > MAX_LEVEL || emission < 0 || emission > MAX_LEVEL) {
                throw new IllegalStateException("block state " + stateId + " carries light values "
                        + dampening + "/" + emission + ", which do not fit a nibble");
            }
            // Sunlight falling straight through is not stored: this version says it happens exactly
            // where the block takes nothing out of the light, and the two are read from the same
            // object here so a version that changes its mind fails rather than emitting a guess.
            if (state.propagatesSkylightDown() != (dampening == 0)) {
                throw new IllegalStateException("block state " + stateId
                        + " passes sunlight down without being fully transparent, or the reverse;"
                        + " the packed form cannot express that and the reader derives one from the"
                        + " other");
            }
            packed[stateId] = (byte) ((dampening << 4) | emission);
            int covered = faceCoverage(state);
            if (covered != 0) {
                faces.append(onLine == 0 ? "faces " : " ").append(stateId).append(':')
                        .append(Integer.toHexString(covered));
                if (++onLine == FACES_PER_LINE) {
                    faces.append('\n');
                    onLine = 0;
                }
            }
        }
        if (onLine != 0) {
            faces.append('\n');
        }

        StringBuilder text = new StringBuilder(2 * count + 512);
        text.append("# EndlinkJava Java light facts. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateJava776Light.java\n");
        text.append("# One byte per block state, in state id order: high nibble is how much light\n");
        text.append("# the block takes out of what crosses it, low nibble is how much it gives off.\n");
        text.append("# A faces entry is state:mask, four bits per face in the order down, up, north,\n");
        text.append("# south, west, east: which quarters of that face stop light.\n");
        text.append("version ").append(MINECRAFT_VERSION).append('\n');
        text.append("protocol ").append(PROTOCOL_VERSION).append('\n');
        text.append("states ").append(count).append('\n');
        String hex = HexFormat.of().formatHex(packed);
        for (int at = 0; at < hex.length(); at += HEX_LINE) {
            text.append("light ").append(hex, at, Math.min(hex.length(), at + HEX_LINE)).append('\n');
        }

        text.append(faces);
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof DoorBlock) {
                text.append("door ").append(doorBase(block)).append('\n');
            }
        }

        Files.createDirectories(output.getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            writer.write(text.toString());
        }
        byte[] written = Files.readAllBytes(output);
        System.out.println("states " + count);
        System.out.println("wrote  " + output);
        System.out.println("size   " + written.length);
        System.out.println("sha256 " + sha256(written));
    }

    private static int doorBase(Block block) {
        int base = Block.BLOCK_STATE_REGISTRY.getId(block.getStateDefinition().getPossibleStates().get(0));
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            int facing = switch (state.getValue(DoorBlock.FACING)) {
                case NORTH -> 0;
                case SOUTH -> 1;
                case WEST -> 2;
                default -> 3;
            };
            int expected = facing * 16
                    + (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? 0 : 8)
                    + (state.getValue(DoorBlock.HINGE) == DoorHingeSide.LEFT ? 0 : 4)
                    + (state.getValue(DoorBlock.OPEN) ? 0 : 2)
                    + (state.getValue(DoorBlock.POWERED) ? 0 : 1);
            if (Block.BLOCK_STATE_REGISTRY.getId(state) - base != expected) {
                throw new IllegalStateException("door states are no longer laid out as expected");
            }
        }
        return base;
    }

    private static int faceCoverage(BlockState state) {
        if (!state.canOcclude() || !state.useShapeForLightOcclusion()) {
            return 0;
        }
        int covered = 0;
        for (Direction direction : Direction.values()) {
            List<AABB> boxes = state.getFaceOcclusionShape(direction).toAabbs();
            for (int quadrant = 0; quadrant < 4; quadrant++) {
                if (covers(boxes, direction.getAxis(), quadrant & 1, quadrant >> 1)) {
                    covered |= 1 << (direction.ordinal() * 4 + quadrant);
                }
            }
        }
        return covered;
    }

    private static boolean covers(List<AABB> boxes, Direction.Axis axis, int first, int second) {
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                double a = first * 0.5 + 0.125 + i * 0.25;
                double b = second * 0.5 + 0.125 + j * 0.25;
                boolean inside = false;
                for (AABB box : boxes) {
                    inside |= switch (axis) {
                        case X -> a > box.minY && a < box.maxY && b > box.minZ && b < box.maxZ;
                        case Y -> a > box.minX && a < box.maxX && b > box.minZ && b < box.maxZ;
                        case Z -> a > box.minX && a < box.maxX && b > box.minY && b < box.maxY;
                    };
                }
                if (!inside) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Map<String, String> parseOptions(String[] arguments) {
        Map<String, String> options = new java.util.LinkedHashMap<>();
        for (int index = 0; index + 1 < arguments.length; index += 2) {
            options.put(arguments[index], arguments[index + 1]);
        }
        return options;
    }

    private static String require(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null) {
            throw new IllegalArgumentException("missing required option " + name);
        }
        return value;
    }

    private static String sha256(byte[] data) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IOException(exception);
        }
    }
}
