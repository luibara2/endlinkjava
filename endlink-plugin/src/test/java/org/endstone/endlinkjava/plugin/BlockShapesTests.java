/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Chunk;
import org.endstone.endlinkjava.protocol.latest.Java776Connections;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.protocol.latest.Java776Shapes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class BlockShapesTests {
    private static final int NORTH = 144;
    private static final int SOUTH = 3;
    private static final int WEST = 1;
    private static final int EAST = 432;
    private static final int UP = 0;
    private static final int SIDE = 1;
    private static final int NONE = 2;

    private BlockShapesTests() {
    }

    static void redstoneWire() throws Exception {
        World world = new World();
        int wire = block("minecraft:redstone_wire", "redstone_signal", 0);

        int lone = world.put(8, 1, 8, wire).resolve().get(8, 1, 8);
        sides(lone, SIDE, SIDE, SIDE, SIDE, "a lone wire is a cross");

        world = new World();
        world.put(7, 1, 8, wire);
        world.put(8, 1, 8, wire);
        world.resolve();
        sides(world.get(8, 1, 8), NONE, NONE, SIDE, SIDE, "two wires in a row make a line");

        world = new World();
        world.put(8, 1, 8, wire);
        world.put(9, 1, 8, world.stone);
        world.put(9, 2, 8, wire);
        world.resolve();
        sides(world.get(8, 1, 8), NONE, NONE, SIDE, UP, "a wire climbs a solid block");
        sides(world.get(9, 2, 8), NONE, NONE, SIDE, SIDE, "and the one on top comes down to it");

        world.put(8, 2, 8, world.stone);
        world.resolve();
        sides(world.get(8, 1, 8), SIDE, SIDE, SIDE, SIDE, "a conductor above cuts the climb");
    }

    static void liveRedstone() throws Exception {
        World world = new World();
        int wire = block("minecraft:redstone_wire", "redstone_signal", 0);
        int powered = block("minecraft:redstone_wire", "redstone_signal", 7);
        world.put(15, 1, 8, wire);
        world.resolve();

        List<String> moved = new ArrayList<>();
        BlockSink sink = (x, y, z, state) -> moved.add(x + "," + y + "," + z);
        int placed = world.shapes.place(world, 16, 1, 8, wire);
        world.shapes.settleAround(world, 16, 1, 8, sink);
        sides(placed, NONE, NONE, SIDE, SIDE, "the placed wire points at the one across the seam");
        equal(List.of("15,1,8"), moved, "and only that one changes");
        sides(world.get(15, 1, 8), NONE, NONE, SIDE, SIDE, "it turns into a line");

        int repowered = world.shapes.place(world, 16, 1, 8, powered);
        sides(repowered, NONE, NONE, SIDE, SIDE, "a power change keeps the shape");

        moved.clear();
        world.shapes.place(world, 16, 1, 8, world.air);
        world.shapes.settleAround(world, 16, 1, 8, sink);
        sides(world.get(15, 1, 8), SIDE, SIDE, SIDE, SIDE, "breaking it restores the cross");
    }

    static void otherShapes() throws Exception {
        World world = new World();
        int tripwire = block("minecraft:trip_wire", "attached_bit", false, "disarmed_bit", false,
                "powered_bit", false, "suspended_bit", false);
        int hook = block("minecraft:tripwire_hook", "attached_bit", false, "direction", 1,
                "powered_bit", false);
        world.put(2, 1, 2, tripwire);
        world.put(3, 1, 2, hook);
        world.resolve();
        int joined = world.get(2, 1, 2) - 9599;
        equal(List.of(1, 1, 1, 0), List.of(joined / 8 % 2, joined / 2 % 2, joined % 2, joined / 16 % 2),
                "tripwire reaches the hook facing it and nothing else");

        int chorus = block("minecraft:chorus_plant");
        world.put(5, 0, 5, block("minecraft:end_stone"));
        world.put(5, 1, 5, chorus);
        world.put(5, 2, 5, block("minecraft:chorus_flower", "age", 0));
        world.resolve();
        int arms = world.get(5, 1, 5) - 14642;
        equal(List.of(0, 0), List.of(arms / 2 % 2, arms / 32 % 2), "chorus reaches up and down");
        equal(List.of(1, 1, 1, 1), List.of(arms / 8 % 2, arms / 4 % 2, arms % 2, arms / 16 % 2),
                "and nowhere sideways");

        int kelp = block("minecraft:kelp", "kelp_age", 3);
        world.put(7, 1, 7, kelp);
        world.put(7, 2, 7, kelp);
        world.resolve();
        equal(15088, world.get(7, 1, 7), "kelp with kelp above it is the stem");
        equal(kelp, world.get(7, 2, 7), "the tip stays the tip");
        world.shapes.place(world, 7, 2, 7, world.air);
        world.shapes.settleAround(world, 7, 2, 7, (x, y, z, state) -> { });
        equal(15062, world.get(7, 1, 7), "breaking the tip makes a new one");

        int grass = block("minecraft:grass_block");
        world.put(9, 1, 9, grass);
        world.put(9, 2, 9, block("minecraft:snow_layer", "covered_bit", false, "height", 0));
        world.resolve();
        equal(grass - 1, world.get(9, 1, 9), "grass under snow is snowy");

        int fire = block("minecraft:fire", "age", 0);
        world.put(12, 2, 12, fire);
        world.put(13, 2, 12, block("minecraft:oak_planks"));
        world.resolve();
        equal(false, world.get(12, 2, 12) == fire, "fire over air clings to the planks beside it");

        int vine = block("minecraft:vine", "vine_direction_bits", 0);
        world.put(12, 1, 3, vine);
        world.put(12, 2, 3, world.stone);
        world.resolve();
        equal(false, world.get(12, 1, 3) == vine, "a vine under stone has a top face");

        BedrockLiveBlockEntities live = new BedrockLiveBlockEntities(world.air);
        live.remember(1, 2, 3, org.cloudburstmc.nbt.NbtMap.builder().putString("id", "Lectern")
                .putCompound("book", org.cloudburstmc.nbt.NbtMap.EMPTY).build());
        int lectern = block("minecraft:lectern", "minecraft:cardinal_direction", "north", "powered_bit", false);
        equal(false, live.adjust(1, 2, 3, lectern) == lectern, "a lectern shows its book");
    }

    static void doubleChest() throws Exception {
        Java776Shapes shapes = Java776Shapes.load();
        int north = block("minecraft:chest", "minecraft:cardinal_direction", "north");
        int left = shapes.pairedChest(north, 1, 0);
        int right = shapes.pairedChest(north, -1, 0);
        equal(List.of(2, 4), List.of(left - north, right - north), "partner side picks the half");
        equal(north, shapes.pairedChest(left, 0, 0), "an unpaired chest is single");
        BedrockLiveBlockEntities live = new BedrockLiveBlockEntities(0);
        org.cloudburstmc.nbt.NbtMap single =
                org.cloudburstmc.nbt.NbtMap.builder().putString("id", "Chest").build();
        org.cloudburstmc.nbt.NbtMap paired =
                single.toBuilder().putInt("pairx", 5).putInt("pairz", 6).build();
        equal(true, live.remember(4, 5, 6, single), "a new chest is drawn");
        equal(north, live.adjust(4, 5, 6, north), "a chest with no partner stays single");
        equal(true, live.remember(4, 5, 6, paired), "a chest that gains a partner is drawn again");
        equal(left, live.adjust(4, 5, 6, north), "the block entity pairs the chest");
        equal(false, live.remember(4, 5, 6, paired), "the same block entity again changes nothing");
        equal(true, live.remember(4, 5, 6, single), "a chest that loses its partner is drawn again");
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        equal(block("minecraft:barrier"), mapping.javaStateForNetworkId(
                BedrockBlockHash.of("minecraft:invisible_bedrock", Map.of())),
                "invisible bedrock is solid to a Java client");
    }

    private static final class World implements BlockShapes.Columns {
        private final Map<Integer, int[][]> columns = new LinkedHashMap<>();
        private final BlockShapes shapes;
        private final int air;
        private final int stone;

        World() throws Exception {
            Java776Facts facts = Java776Facts.load();
            air = facts.requireBlockStateId("minecraft:air");
            stone = facts.requireBlockStateId("minecraft:stone");
            shapes = new BlockShapes(facts.blockStates(), Java776Connections.load(), Java776Shapes.load(), air);
            for (int chunkX = 0; chunkX < 2; chunkX++) {
                int[][] sections = {new int[Java776Chunk.SECTION_BLOCKS]};
                Arrays.fill(sections[0], air);
                columns.put(chunkX, sections);
            }
        }

        @Override
        public ColumnNeighbourhood apply(Integer chunkX, Integer chunkZ) {
            int[][] sections = chunkZ == 0 ? columns.get(chunkX) : null;
            return sections == null ? null : new ColumnNeighbourhood(sections, null, null,
                    columns.get(chunkX - 1), columns.get(chunkX + 1));
        }

        World put(int x, int y, int z, int state) {
            columns.get(x >> 4)[0][ColumnNeighbourhood.index(x & 15, y, z)] = state;
            return this;
        }

        int get(int x, int y, int z) {
            return columns.get(x >> 4)[0][ColumnNeighbourhood.index(x & 15, y, z)];
        }

        World resolve() {
            for (int chunkX : columns.keySet()) {
                shapes.resolve(apply(chunkX, 0));
            }
            return this;
        }
    }

    private static int block(String name, Object... pairs) throws Exception {
        Map<String, Object> states = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            states.put((String) pairs[index], pairs[index + 1]);
        }
        int state = BedrockBlockMapping.load().javaStateForNetworkId(BedrockBlockHash.of(name, states));
        if (state == BedrockBlockMapping.UNMAPPED) {
            throw new AssertionError("no Java state for " + name + states);
        }
        return state;
    }

    private static void sides(int state, int north, int south, int west, int east, String detail) {
        int at = state - 4011;
        equal(List.of(north, south, west, east),
                List.of(at / NORTH % 3, at / SOUTH % 3, at / WEST % 3, at / EAST % 3), detail);
    }

    private static void equal(Object expected, Object actual, String detail) {
        if (!expected.equals(actual)) {
            throw new AssertionError(detail + ": expected " + expected + " but was " + actual);
        }
    }
}
