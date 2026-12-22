/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class GenerateJava776BlockEntityStates {
    private static final List<String> COLOURS = List.of("white", "orange", "magenta", "light_blue",
            "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown",
            "green", "red", "black");
    private static final List<String> SKULLS = List.of("skeleton_skull", "wither_skeleton_skull",
            "zombie_head", "player_head", "creeper_head", "dragon_head", "piglin_head");
    private static final List<String> SHULKER_FACINGS =
            List.of("north", "east", "south", "west", "up", "down");

    private static final List<String> DRAWN = List.of("banner", "bed", "bell", "chest", "conduit",
            "copper_golem_statue", "decorated_pot", "end_gateway", "end_portal", "ender_chest",
            "hanging_sign", "shulker_box", "sign", "skull", "trapped_chest");

    private GenerateJava776BlockEntityStates() {
    }

    public static void main(String[] arguments) throws Exception {
        if (arguments.length != 2 || !arguments[0].equals("--output")) {
            throw new IllegalArgumentException("usage: --output <file>");
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        StringBuilder out = new StringBuilder()
                .append("# EndlinkJava Java block state runs that depend on block entity data. Generated: do not edit by hand.\n")
                .append("# Generator: tools/GenerateJava776BlockEntityStates.java\n")
                .append("version 26.2\nprotocol 776\n");
        for (int colour = 0; colour < COLOURS.size(); colour++) {
            String name = COLOURS.get(colour);
            out.append("banner ").append(colour).append(' ')
                    .append(run(name + "_banner", 16, "rotation", null)).append(' ')
                    .append(run(name + "_wall_banner", 4, null, null)).append('\n');
            out.append("bed ").append(colour).append(' ')
                    .append(run(name + "_bed", 16, null, null)).append('\n');
        }
        for (int colour = 0; colour <= COLOURS.size(); colour++) {
            String name = colour == COLOURS.size() ? "shulker_box" : COLOURS.get(colour) + "_shulker_box";
            out.append("shulker ").append(colour).append(' ')
                    .append(run(name, 6, "facing", SHULKER_FACINGS)).append('\n');
        }
        for (String skull : SKULLS) {
            out.append("skull ").append(run(skull, 32, "rotation", null)).append('\n');
        }
        Block note = block("note_block");
        int noteFirst = id(note.getStateDefinition().getPossibleStates().get(0));
        for (BlockState state : note.getStateDefinition().getPossibleStates()) {
            int instrument = ((Enum<?>) value(state, "instrument")).ordinal();
            int pitch = (Integer) value(state, "note");
            int powered = (Boolean) value(state, "powered") ? 0 : 1;
            if (id(state) != noteFirst + instrument * 50 + pitch * 2 + powered) {
                throw new IllegalStateException("note block states are not laid out as expected");
            }
        }
        out.append("note ").append(noteFirst).append(' ')
                .append(note.getStateDefinition().getPossibleStates().size()).append('\n');
        out.append("pot empty ").append(run("flower_pot", 1, null, null)).append('\n');
        for (Identifier key : BuiltInRegistries.BLOCK.keySet().stream().sorted().toList()) {
            if (key.getPath().startsWith("potted_")) {
                out.append("pot ").append(key.getPath().substring("potted_".length())).append(' ')
                        .append(run(key.getPath(), 1, null, null)).append('\n');
            }
        }
        for (String type : DRAWN) {
            drawn(out, type);
        }
        Files.writeString(Path.of(arguments[1]), out.toString(), StandardCharsets.UTF_8);
    }

    private static void drawn(StringBuilder out, String type) {
        Identifier key = Identifier.withDefaultNamespace(type);
        if (!BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(key)) {
            return;
        }
        BlockEntityType<?> kind = BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(key);
        int first = -1;
        int last = -1;
        for (int id = 0; id < Block.BLOCK_STATE_REGISTRY.size(); id++) {
            if (!kind.isValid(Block.BLOCK_STATE_REGISTRY.byId(id))) {
                continue;
            }
            if (id != last + 1 || first < 0) {
                if (first >= 0) {
                    out.append("drawn ").append(type).append(' ').append(first).append(' ').append(last).append('\n');
                }
                first = id;
            }
            last = id;
        }
        if (first >= 0) {
            out.append("drawn ").append(type).append(' ').append(first).append(' ').append(last).append('\n');
        }
    }

    private static int run(String name, int size, String property, List<String> order) {
        List<BlockState> states = block(name).getStateDefinition().getPossibleStates();
        if (states.size() != size) {
            throw new IllegalStateException(name + " has " + states.size() + " states, not " + size);
        }
        int first = id(states.get(0));
        for (int index = 0; index < states.size(); index++) {
            if (id(states.get(index)) != first + index) {
                throw new IllegalStateException(name + " is not one unbroken run");
            }
            if (property == null) {
                continue;
            }
            Object value = value(states.get(index), property);
            boolean expected = order == null
                    ? (Integer) value == index % 16
                    : order.get(index).equals(value.toString());
            if (!expected) {
                throw new IllegalStateException(name + " does not order " + property + " as expected");
            }
        }
        return first;
    }

    private static Block block(String name) {
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name));
        if (!BuiltInRegistries.BLOCK.getKey(block).getPath().equals(name)) {
            throw new IllegalStateException("no block " + name);
        }
        return block;
    }

    private static int id(BlockState state) {
        return Block.BLOCK_STATE_REGISTRY.getId(state);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object value(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(name)) {
                return state.getValue((Property) property);
            }
        }
        throw new IllegalStateException("no property " + name);
    }
}
