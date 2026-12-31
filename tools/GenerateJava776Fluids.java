/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import net.minecraft.SharedConstants;
import net.minecraft.core.IdMapper;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class GenerateJava776Fluids {
    private GenerateJava776Fluids() {
    }

    public static void main(String[] arguments) throws Exception {
        if (arguments.length != 2 || !arguments[0].equals("--output")) {
            throw new IllegalArgumentException("usage: --output <file>");
        }
        SharedConstants.tryDetectVersion();
        SharedConstants.CHECK_DATA_FIXER_SCHEMA = false;
        Bootstrap.bootStrap();
        IdMapper<BlockState> registry = Block.BLOCK_STATE_REGISTRY;

        StringBuilder text = new StringBuilder();
        text.append("# EndlinkJava Java fluid facts. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateJava776Fluids.java\n");
        text.append("# Runs of block states that hold a fluid without a waterlogged property: first count.\n");
        text.append("version 26.2\n");
        text.append("protocol 776\n");
        text.append("states ").append(registry.size()).append('\n');

        int fluids = 0;
        int first = -1;
        for (int id = 0; id <= registry.size(); id++) {
            boolean always = false;
            if (id < registry.size()) {
                BlockState state = registry.byId(id);
                boolean fluid = !state.getFluidState().isEmpty();
                fluids += fluid ? 1 : 0;
                if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                    if (fluid != state.getValue(BlockStateProperties.WATERLOGGED)) {
                        throw new IllegalStateException("state " + id + " is waterlogged without its fluid");
                    }
                } else {
                    always = fluid;
                }
            }
            if (always && first < 0) {
                first = id;
            } else if (!always && first >= 0) {
                text.append("fluid ").append(first).append(' ').append(id - first).append('\n');
                first = -1;
            }
        }
        text.append("total ").append(fluids).append('\n');
        Files.write(Path.of(arguments[1]), text.toString().getBytes(StandardCharsets.UTF_8));
    }
}
