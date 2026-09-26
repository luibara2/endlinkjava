/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Facts;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;

/**
 * What Bedrock's Education Edition blocks are drawn as on Java, which has none of them.
 *
 * <p>They are in every vanilla palette and a server can build with them - PowerNukkitX's SkyGen walls
 * its world off with {@code border_block} - but the Java mapping is generated from Java's blocks, so
 * each of them had no counterpart and was drawn as air. A wall drawn as air is not a missing
 * decoration: it is a hole the Java player sees through and walks into, and the backend then pulls
 * them back.
 *
 * <p>So each gets the nearest real block. {@code border_block} is shaped like a wall - it reaches low
 * and tall to its neighbours and stands on a post - and every one of its states is drawn as the same
 * state of a real wall; {@code allow} and {@code deny} are solid cubes and are drawn as solid cubes.
 * The ids are keyed by the hash a hashing backend numbers the block by, worked out here from the
 * block's name and states.
 */
final class BedrockEducationBlocks {
    /** Bedrock's names for a wall side's reach, in the order the wall table indexes them. */
    private static final String[] HEIGHTS = {"none", "short", "tall"};

    private final Map<Integer, Integer> byHash = new HashMap<>();

    private BedrockEducationBlocks() {
    }

    static BedrockEducationBlocks from(Java776Facts facts) {
        BedrockEducationBlocks blocks = new BedrockEducationBlocks();
        for (int east = 0; east < 3; east++) {
            for (int north = 0; north < 3; north++) {
                for (int south = 0; south < 3; south++) {
                    for (int west = 0; west < 3; west++) {
                        for (int post = 0; post < 2; post++) {
                            int state = facts.borderWallState(east, north, south, west, post == 1);
                            if (state < 0) {
                                continue;
                            }
                            Map<String, Object> states = new HashMap<>();
                            states.put("wall_connection_type_east", HEIGHTS[east]);
                            states.put("wall_connection_type_north", HEIGHTS[north]);
                            states.put("wall_connection_type_south", HEIGHTS[south]);
                            states.put("wall_connection_type_west", HEIGHTS[west]);
                            states.put("wall_post_bit", post == 1);
                            blocks.byHash.put(BedrockBlockHash.of("minecraft:border_block", states), state);
                        }
                    }
                }
            }
        }
        blocks.solid(facts, "minecraft:allow", "minecraft:lime_concrete");
        blocks.solid(facts, "minecraft:deny", "minecraft:red_concrete");
        return blocks;
    }

    private void solid(Java776Facts facts, String bedrock, String java) {
        OptionalInt state = facts.blockStateId(java);
        if (state.isPresent()) {
            byHash.put(BedrockBlockHash.of(bedrock, Map.of()), state.getAsInt());
        }
    }

    /** The Java state a hashed id is drawn as, or {@link BedrockBlockMapping#UNMAPPED}. */
    int javaState(int hashedRuntimeId) {
        Integer state = byHash.get(hashedRuntimeId);
        return state == null ? BedrockBlockMapping.UNMAPPED : state;
    }
}
