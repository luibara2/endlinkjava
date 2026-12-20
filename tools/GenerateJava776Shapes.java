/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class GenerateJava776Shapes {
    private static final int HEX_LINE = 128;
    private static final Direction[] SIDES = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };
    private static final List<String> FACINGS = List.of("north", "south", "west", "east");
    private static final List<String> FLAG = List.of("true", "false");

    private static IdMapper<BlockState> registry;

    private GenerateJava776Shapes() {
    }

    public static void main(String[] arguments) throws Exception {
        if (arguments.length != 2 || !arguments[0].equals("--output")) {
            throw new IllegalArgumentException("usage: --output <file>");
        }
        Path output = Path.of(arguments[1]);
        SharedConstants.tryDetectVersion();
        SharedConstants.CHECK_DATA_FIXER_SCHEMA = false;
        Bootstrap.bootStrap();
        bindVanillaBlockTags();
        registry = Block.BLOCK_STATE_REGISTRY;

        StringBuilder text = new StringBuilder(1 << 18);
        text.append("# EndlinkJava Java neighbour shape facts. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateJava776Shapes.java\n");
        text.append("version 26.2\n");
        text.append("protocol 776\n");
        text.append("states ").append(registry.size()).append('\n');

        List<String> wire = List.of("up", "side", "none");
        run(text, "wire", Blocks.REDSTONE_WIRE,
                stride(Blocks.REDSTONE_WIRE, "north", wire), stride(Blocks.REDSTONE_WIRE, "south", wire),
                stride(Blocks.REDSTONE_WIRE, "west", wire), stride(Blocks.REDSTONE_WIRE, "east", wire));
        run(text, "tripwire", Blocks.TRIPWIRE, flags(Blocks.TRIPWIRE, "north", "south", "west", "east"));
        run(text, "hook", Blocks.TRIPWIRE_HOOK, stride(Blocks.TRIPWIRE_HOOK, "facing", FACINGS));
        run(text, "chorus", Blocks.CHORUS_PLANT,
                flags(Blocks.CHORUS_PLANT, "north", "south", "west", "east", "up", "down"));
        run(text, "flower", Blocks.CHORUS_FLOWER);
        run(text, "fire", Blocks.FIRE, flags(Blocks.FIRE, "north", "south", "west", "east", "up"));
        run(text, "vine", Blocks.VINE, flags(Blocks.VINE, "north", "south", "west", "east", "up"));
        for (Block block : List.of(Blocks.GRASS_BLOCK, Blocks.MYCELIUM, Blocks.PODZOL)) {
            run(text, "snowy", block, stride(block, "snowy", FLAG));
        }
        run(text, "lectern", Blocks.LECTERN, stride(Blocks.LECTERN, "has_book", FLAG));
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof ChestBlock) {
                requireLeftIsClockwise(block);
                run(text, "chest", block, stride(block, "facing", FACINGS),
                        stride(block, "type", List.of("single", "left", "right")));
            }
        }
        plant(text, 1, Blocks.KELP, Blocks.KELP_PLANT, false);
        plant(text, 1, Blocks.TWISTING_VINES, Blocks.TWISTING_VINES_PLANT, false);
        plant(text, -1, Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT, false);
        plant(text, -1, Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT, true);

        String hex = HexFormat.of().formatHex(stateFlags());
        for (int at = 0; at < hex.length(); at += HEX_LINE) {
            text.append("flags ").append(hex, at, Math.min(hex.length(), at + HEX_LINE)).append('\n');
        }

        Files.createDirectories(output.getParent());
        byte[] written = text.toString().getBytes(StandardCharsets.UTF_8);
        Files.write(output, written);
        System.out.println("wrote  " + output);
        System.out.println("size   " + written.length);
        System.out.println("sha256 " + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(written)));
    }

    private static byte[] stateFlags() throws Exception {
        Method connects = RedStoneWireBlock.class.getDeclaredMethod(
                "shouldConnectTo", BlockState.class, Direction.class);
        connects.setAccessible(true);
        Method connectsAcross = RedStoneWireBlock.class.getDeclaredMethod("shouldConnectTo", BlockState.class);
        connectsAcross.setAccessible(true);
        Method burns = FireBlock.class.getDeclaredMethod("canBurn", BlockState.class);
        burns.setAccessible(true);
        byte[] packed = new byte[2 * registry.size()];
        for (int id = 0; id < registry.size(); id++) {
            BlockState state = registry.byId(id);
            int bits = 0;
            for (int side = 0; side < SIDES.length; side++) {
                if ((Boolean) connects.invoke(null, state, SIDES[side])) {
                    bits |= 1 << side;
                }
                if (sturdy(state, SIDES[side].getOpposite())) {
                    bits |= 1 << (7 + side);
                }
            }
            boolean up = sturdy(state, Direction.UP);
            bits |= (Boolean) connectsAcross.invoke(null, state) ? 1 << 4 : 0;
            bits |= state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 1 << 5 : 0;
            bits |= up || state.is(Blocks.HOPPER) || state.getBlock() instanceof TrapDoorBlock ? 1 << 6 : 0;
            bits |= (Boolean) burns.invoke(Blocks.FIRE, state) ? 1 << 11 : 0;
            bits |= up ? 1 << 12 : 0;
            bits |= state.is(BlockTags.SNOW) ? 1 << 13 : 0;
            bits |= state.is(BlockTags.SUPPORTS_CHORUS_PLANT) ? 1 << 14 : 0;
            bits |= MultifaceBlock.canAttachTo(EmptyBlockGetter.INSTANCE, Direction.UP, BlockPos.ZERO, state)
                    ? 1 << 15 : 0;
            packed[2 * id] = (byte) (bits >> 8);
            packed[2 * id + 1] = (byte) bits;
        }
        return packed;
    }

    private static boolean sturdy(BlockState state, Direction face) {
        return state.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face);
    }

    private static void plant(StringBuilder text, int grows, Block head, Block body, boolean berries) {
        BlockState headDefault = head.defaultBlockState();
        text.append("plant ").append(grows)
                .append(' ').append(minimum(head)).append(' ').append(count(head))
                .append(' ').append(registry.getId(headDefault))
                .append(' ').append(berries ? stride(head, "berries", FLAG) : 0)
                .append(' ').append(minimum(body)).append(' ').append(count(body))
                .append('\n');
        if (count(body) != (berries ? 2 : 1)) {
            throw new IllegalStateException(body + " has states this form does not describe");
        }
    }

    private static void requireLeftIsClockwise(Block block) {
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            if (!named(state, "type").equals("left")) {
                continue;
            }
            Direction facing = Direction.byName(named(state, "facing"));
            if (ChestBlock.getConnectedDirection(state) != facing.getClockWise()) {
                throw new IllegalStateException(block + " no longer pairs its left half clockwise");
            }
        }
    }

    private static void run(StringBuilder text, String kind, Block block, int... strides) {
        text.append(kind).append(' ').append(minimum(block)).append(' ').append(count(block));
        for (int stride : strides) {
            text.append(' ').append(stride);
        }
        text.append('\n');
    }

    private static int[] flags(Block block, String... names) {
        int[] strides = new int[names.length];
        for (int index = 0; index < names.length; index++) {
            strides[index] = stride(block, names[index], FLAG);
        }
        return strides;
    }

    private static int count(Block block) {
        return block.getStateDefinition().getPossibleStates().size();
    }

    private static int minimum(Block block) {
        int minimum = Integer.MAX_VALUE;
        int maximum = Integer.MIN_VALUE;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            minimum = Math.min(minimum, registry.getId(state));
            maximum = Math.max(maximum, registry.getId(state));
        }
        if (maximum - minimum + 1 != count(block)) {
            throw new IllegalStateException(block + " does not occupy one unbroken run of state ids");
        }
        return minimum;
    }

    private static String named(BlockState state, String name) {
        return value(state, state.getBlock().getStateDefinition().getProperty(name));
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property)).toLowerCase(Locale.ROOT);
    }

    private static int stride(Block block, String name, List<String> expected) {
        Property<?> property = block.getStateDefinition().getProperty(name);
        if (property == null) {
            throw new IllegalStateException(block + " has no " + name);
        }
        return strideOf(block, property, expected);
    }

    private static <T extends Comparable<T>> int strideOf(Block block, Property<T> property, List<String> expected) {
        List<T> values = new ArrayList<>(property.getPossibleValues());
        List<String> names = values.stream().map(v -> property.getName(v).toLowerCase(Locale.ROOT)).toList();
        if (!names.equals(expected)) {
            throw new IllegalStateException(block + " declares " + names + " rather than " + expected);
        }
        BlockState base = block.defaultBlockState();
        int first = registry.getId(base.setValue(property, values.get(0)));
        int stride = registry.getId(base.setValue(property, values.get(1))) - first;
        for (int index = 1; index < values.size(); index++) {
            if (stride <= 0 || registry.getId(base.setValue(property, values.get(index))) - first != index * stride) {
                throw new IllegalStateException(block + " does not number " + property.getName() + " evenly");
            }
        }
        return stride;
    }

    @SuppressWarnings("unchecked")
    private static void bindVanillaBlockTags() {
        VanillaPackResources vanilla = ServerPacksSource.createVanillaPackSource();
        MultiPackResourceManager resources =
                new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla));
        TagLoader.ElementLookup<Holder<Block>> lookup = (TagLoader.ElementLookup<Holder<Block>>)
                TagLoader.ElementLookup.fromFrozenRegistry(BuiltInRegistries.BLOCK);
        Map<TagKey<Block>, List<Holder<Block>>> loaded =
                TagLoader.loadTagsForRegistry(resources, Registries.BLOCK, lookup);
        ((MappedRegistry<Block>) BuiltInRegistries.BLOCK)
                .prepareTagReload(new TagLoader.LoadResult<>(Registries.BLOCK, loaded))
                .apply();
        if (!Blocks.SNOW.defaultBlockState().is(BlockTags.SNOW)
                || !Blocks.END_STONE.defaultBlockState().is(BlockTags.SUPPORTS_CHORUS_PLANT)) {
            throw new IllegalStateException("the block tags did not bind");
        }
    }
}
