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
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.io.BufferedWriter;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Project-owned deterministic extractor for how a fence, a wall, a pane or an iron bar decides what
 * it is joined to.
 *
 * <p>Bedrock carries none of it. A fence there is one block state with no neighbours in it, and its
 * client works out every join, every frame, from what stands beside it. A Java client draws exactly
 * the state it is sent, so a translated world has every fence, wall, pane and iron bar standing on
 * its own with no arms - the same fault {@code StairShapes} already fixes for stair corners, and the
 * same fix: make the decision here, with Java's own rule.
 *
 * <p>The rule is not reimplemented. It is read out of the game by calling the official server's own
 * {@code connectsTo} and {@code attachsTo} against its own block state registry, for every state, on
 * every side, for each joining block - and then checking that the answers collapse into a handful of
 * kinds, so what a proxy carries is a few bits per block state rather than a rule.
 *
 * <p>Three things this needs that a bare bootstrap does not give:
 *
 * <ul>
 *   <li>the block tags, because a fence joins a fence by tag and a wall raises its post over a torch
 *       by tag - they are loaded here from the game's own built-in pack with the game's own tag
 *       loader, and a bootstrap that leaves them empty silently produces a table in which no fence
 *       joins any other and no exception is thrown;</li>
 *   <li>the shape of the block <em>above</em> a wall, which is what makes a wall's arm tall rather
 *       than low and what raises its post;</li>
 *   <li>the post rule itself, which depends on nothing but the four arms the wall already has, so it
 *       is tabulated over all eighty-one arrangements of them rather than restated.</li>
 * </ul>
 *
 * <p>The server jar's classes are built for a newer Java than this project targets, so this runs
 * under the JDK the Minecraft launcher installs alongside the game rather than under the project's
 * own toolchain.
 *
 * <pre>
 * java -cp "&lt;server-26.2.jar&gt;;&lt;libraries&gt;" tools/GenerateJava776Connections.java \
 *     --output java-protocol-latest/src/main/resources/org/endstone/endlinkjava/protocol/latest/java-776-connections.txt
 * </pre>
 *
 * <p>The output is byte-for-byte reproducible and carries no identifier, property name, prose, asset
 * or report structure: it is a class number and a state run per joining block, and three bytes of
 * positional yes-or-no per block state.
 */
public final class GenerateJava776Connections {
    private static final String MINECRAFT_VERSION = "26.2";
    private static final int PROTOCOL_VERSION = 776;

    /** Hex characters per emitted line, so the file stays diffable rather than one enormous line. */
    private static final int HEX_LINE = 128;

    /**
     * The sides, in the order the rest of this project numbers them.
     *
     * <p>Java's own {@code facing} property declares north, south, west, east, and
     * {@code Java776BlockStates} already reads a stair's facing out of a state id with that
     * numbering, so everything positional here uses the same one.
     */
    private static final Direction[] SIDES = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    /** How many joining kinds the packed form has room for: four bits per side. */
    private static final int MAX_KINDS = 4;

    /** Arm states per side, and therefore how many arrangements a wall post rule has to cover. */
    private static final int WALL_LEVELS = 3;
    private static final int WALL_PATTERNS = WALL_LEVELS * WALL_LEVELS * WALL_LEVELS * WALL_LEVELS;

    /** Bits of the third fact byte, above the four that say which arm this state makes tall. */
    private static final int ABOVE_RAISES_POST = 1 << 4;
    private static final int ABOVE_WALL_POST_UP = 1 << 5;

    private static final Method UPDATE_SIDES;
    private static final Method SHOULD_RAISE_POST;

    static {
        try {
            UPDATE_SIDES = WallBlock.class.getDeclaredMethod("updateSides", BlockState.class,
                    boolean.class, boolean.class, boolean.class, boolean.class, VoxelShape.class);
            UPDATE_SIDES.setAccessible(true);
            SHOULD_RAISE_POST = WallBlock.class.getDeclaredMethod("shouldRaisePost", BlockState.class,
                    BlockState.class, VoxelShape.class);
            SHOULD_RAISE_POST.setAccessible(true);
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private GenerateJava776Connections() {
    }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = parseOptions(arguments);
        Path output = Path.of(require(options, "--output"));

        // The server's own start-up path, exactly as its own data generator runs it.
        SharedConstants.tryDetectVersion();
        SharedConstants.CHECK_DATA_FIXER_SCHEMA = false;
        Bootstrap.bootStrap();
        bindVanillaBlockTags();

        IdMapper<BlockState> registry = Block.BLOCK_STATE_REGISTRY;
        int count = registry.size();
        if (count < 1) {
            throw new IllegalStateException("the block state registry is empty");
        }
        BlockState[] states = new BlockState[count];
        for (int stateId = 0; stateId < count; stateId++) {
            BlockState state = registry.byId(stateId);
            if (state == null) {
                throw new IllegalStateException("block state " + stateId + " is absent from the registry");
            }
            states[stateId] = state;
        }

        List<Joiner> joiners = joiners(registry);
        Kinds kinds = classify(joiners, states);
        if (kinds.answers().size() > MAX_KINDS) {
            throw new IllegalStateException("the game distinguishes " + kinds.answers().size()
                    + " kinds of joining block, and the packed form has room for " + MAX_KINDS);
        }

        byte[] packed = new byte[3 * count];
        for (int stateId = 0; stateId < count; stateId++) {
            int joint = 0;
            for (int side = 0; side < SIDES.length; side++) {
                for (int kind = 0; kind < kinds.answers().size(); kind++) {
                    if (kinds.answers().get(kind)[side][stateId]) {
                        joint |= 1 << (side * MAX_KINDS + kind);
                    }
                }
            }
            packed[3 * stateId] = (byte) (joint >> 8);
            packed[3 * stateId + 1] = (byte) joint;
            packed[3 * stateId + 2] = (byte) aboveFacts(states[stateId]);
        }

        StringBuilder text = new StringBuilder(8 * count + 4_096);
        text.append("# EndlinkJava Java joining facts. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateJava776Connections.java\n");
        text.append("# Three bytes per block state, in state id order. The first two are sixteen\n");
        text.append("# bits, one per side and joining kind: whether a block of that kind standing on\n");
        text.append("# that side of this state joins it. The third says what this state does to a\n");
        text.append("# wall standing under it: which of the wall's arms it makes tall, whether it\n");
        text.append("# raises the wall's post, and whether it is a wall with a raised post itself.\n");
        text.append("version ").append(MINECRAFT_VERSION).append('\n');
        text.append("protocol ").append(PROTOCOL_VERSION).append('\n');
        text.append("states ").append(count).append('\n');
        text.append("kinds ").append(kinds.answers().size()).append('\n');
        for (int index = 0; index < joiners.size(); index++) {
            text.append("joins ").append(joiners.get(index).line(kinds.kindOf()[index])).append('\n');
        }
        appendHex(text, "post", wallPostRule());
        appendHex(text, "joint", packed);

        Files.createDirectories(output.getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            writer.write(text.toString());
        }
        byte[] written = Files.readAllBytes(output);
        System.out.println("states " + count);
        System.out.println("kinds  " + kinds.answers().size());
        System.out.println("blocks " + joiners.size());
        System.out.println("wrote  " + output);
        System.out.println("size   " + written.length);
        System.out.println("sha256 " + sha256(written));
    }

    /**
     * Loads the game's own block tags into its own registry.
     *
     * <p>A bare bootstrap leaves every tag empty, and an empty tag is not an error anywhere in the
     * rules read here - it is simply a fence that belongs to no fence family and a wall that is not
     * a wall, which produces a table where nothing joins anything and nothing is thrown.
     */
    @SuppressWarnings("unchecked")
    private static void bindVanillaBlockTags() {
        VanillaPackResources vanilla = ServerPacksSource.createVanillaPackSource();
        MultiPackResourceManager resources =
                new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla));
        TagLoader.ElementLookup<Holder<Block>> lookup = (TagLoader.ElementLookup<Holder<Block>>)
                TagLoader.ElementLookup.fromFrozenRegistry(BuiltInRegistries.BLOCK);
        Map<TagKey<Block>, List<Holder<Block>>> loaded =
                TagLoader.loadTagsForRegistry(resources, Registries.BLOCK, lookup);
        if (loaded.isEmpty()) {
            throw new IllegalStateException("the game's own pack carries no block tags");
        }
        ((MappedRegistry<Block>) BuiltInRegistries.BLOCK)
                .prepareTagReload(new TagLoader.LoadResult<>(Registries.BLOCK, loaded))
                .apply();
        if (!Blocks.OAK_FENCE.defaultBlockState().is(BlockTags.FENCES)
                || !Blocks.COBBLESTONE_WALL.defaultBlockState().is(BlockTags.WALLS)) {
            throw new IllegalStateException("the block tags did not bind");
        }
    }

    /** One block that decides its own arms: where its state run is, and how its arms are written. */
    private record Joiner(
            Block block,
            int minimum,
            int stateCount,
            int levels,
            int[] levelValue,
            int[] sideStride,
            int upStride,
            Method rule,
            boolean directional
    ) {
        /** Whether this block joins {@code neighbour} standing on the {@code side} side of it. */
        boolean joins(BlockState neighbour, Direction side) {
            // The rule is handed the neighbour's own face - the one pointing back - and the side
            // seen from the neighbour, which is what decides whether a fence gate lies across it.
            Direction back = side.getOpposite();
            boolean sturdy = neighbour.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, back);
            try {
                return directional
                        ? (Boolean) rule.invoke(block, neighbour, sturdy, back)
                        : (Boolean) rule.invoke(block, neighbour, sturdy);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("the game refused to answer its own joining rule",
                        exception);
            }
        }

        String line(int kind) {
            StringBuilder line = new StringBuilder();
            line.append(minimum).append(' ').append(stateCount).append(' ').append(kind)
                    .append(' ').append(levels);
            for (int value : levelValue) {
                line.append(' ').append(value);
            }
            for (int stride : sideStride) {
                line.append(' ').append(stride);
            }
            return line.append(' ').append(upStride).toString();
        }
    }

    /** The distinct sets of answers the joining blocks give, and which one each of them gives. */
    private record Kinds(List<boolean[][]> answers, int[] kindOf) {
    }

    /** Every block in the registry that decides its own arms, with its state run measured. */
    private static List<Joiner> joiners(IdMapper<BlockState> registry) throws Exception {
        Method fence = FenceBlock.class.getDeclaredMethod(
                "connectsTo", BlockState.class, boolean.class, Direction.class);
        fence.setAccessible(true);
        Method bars = IronBarsBlock.class.getDeclaredMethod(
                "attachsTo", BlockState.class, boolean.class);
        bars.setAccessible(true);
        Method wall = WallBlock.class.getDeclaredMethod(
                "connectsTo", BlockState.class, boolean.class, Direction.class);
        wall.setAccessible(true);

        List<Joiner> joiners = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Method rule;
            boolean directional;
            Map<Direction, ? extends Property<?>> byDirection;
            BooleanProperty up = null;
            if (block instanceof FenceBlock) {
                rule = fence;
                directional = true;
                byDirection = CrossCollisionBlock.PROPERTY_BY_DIRECTION;
            } else if (block instanceof IronBarsBlock) {
                rule = bars;
                directional = false;
                byDirection = CrossCollisionBlock.PROPERTY_BY_DIRECTION;
            } else if (block instanceof WallBlock) {
                rule = wall;
                directional = true;
                byDirection = WallBlock.PROPERTY_BY_DIRECTION;
                up = WallBlock.UP;
            } else {
                continue;
            }
            joiners.add(measure(registry, block, rule, directional, byDirection, up));
        }
        if (joiners.isEmpty()) {
            throw new IllegalStateException("the registry holds no fence, pane, bar or wall");
        }
        joiners.sort(Comparator.comparingInt(Joiner::minimum));
        return joiners;
    }

    /** Measures where one joining block's arms live inside its run of state ids. */
    private static Joiner measure(
            IdMapper<BlockState> registry,
            Block block,
            Method rule,
            boolean directional,
            Map<Direction, ? extends Property<?>> byDirection,
            BooleanProperty up
    ) {
        List<BlockState> possible = block.getStateDefinition().getPossibleStates();
        int minimum = Integer.MAX_VALUE;
        int maximum = Integer.MIN_VALUE;
        for (BlockState state : possible) {
            int id = registry.getId(state);
            minimum = Math.min(minimum, id);
            maximum = Math.max(maximum, id);
        }
        if (maximum - minimum + 1 != possible.size()) {
            throw new IllegalStateException(block + " does not occupy one unbroken run of state ids");
        }

        List<?> values = new ArrayList<>(byDirection.get(SIDES[0]).getPossibleValues());
        int levels = values.size();
        int[] levelValue = new int[levels];
        if (levels == 2) {
            // A boolean property declares true before false, and level zero is no arm at all.
            requireValues(block, values, List.of(Boolean.TRUE, Boolean.FALSE));
            levelValue[0] = 1;
            levelValue[1] = 0;
        } else if (levels == WALL_LEVELS) {
            requireValues(block, values, List.of(WallSide.NONE, WallSide.LOW, WallSide.TALL));
            levelValue[0] = 0;
            levelValue[1] = 1;
            levelValue[2] = 2;
        } else {
            throw new IllegalStateException(block + " gives its arms " + levels + " states");
        }

        int[] sideStride = new int[SIDES.length];
        for (int side = 0; side < SIDES.length; side++) {
            Property<?> property = byDirection.get(SIDES[side]);
            if (property == null) {
                throw new IllegalStateException(block + " has no arm towards " + SIDES[side]);
            }
            if (!new ArrayList<>(property.getPossibleValues()).equals(values)) {
                throw new IllegalStateException(block + " states its arms differently by side");
            }
            sideStride[side] = stride(registry, block, property);
        }
        int upStride = 0;
        if (up != null) {
            requireValues(block, new ArrayList<>(up.getPossibleValues()),
                    List.of(Boolean.TRUE, Boolean.FALSE));
            upStride = stride(registry, block, up);
        }
        return new Joiner(block, minimum, possible.size(), levels, levelValue, sideStride, upStride,
                rule, directional);
    }

    /**
     * The distance between two state ids of {@code block} differing only in {@code property}.
     *
     * <p>Java numbers a block's states by its properties sorted by name, each property's values in
     * declaration order, so that distance is the same between every consecutive pair - and this
     * refuses to emit a stride where it is not, rather than one that is right for the first pair
     * only.
     */
    private static <T extends Comparable<T>> int stride(
            IdMapper<BlockState> registry, Block block, Property<T> property) {
        BlockState base = block.defaultBlockState();
        List<T> values = new ArrayList<>(property.getPossibleValues());
        int first = registry.getId(base.setValue(property, values.get(0)));
        int stride = registry.getId(base.setValue(property, values.get(1))) - first;
        if (stride <= 0) {
            throw new IllegalStateException(block + " numbers " + property.getName() + " backwards");
        }
        for (int index = 2; index < values.size(); index++) {
            if (registry.getId(base.setValue(property, values.get(index))) - first != index * stride) {
                throw new IllegalStateException(
                        block + " does not number " + property.getName() + " evenly");
            }
        }
        return stride;
    }

    private static void requireValues(Block block, List<?> actual, List<?> expected) {
        if (!actual.equals(expected)) {
            throw new IllegalStateException(block + " declares " + actual + " rather than " + expected);
        }
    }

    /**
     * Groups the joining blocks by the answers they give.
     *
     * <p>Every fence in the game answers as every other fence of its own family does, and every wall
     * as every other wall, so what a translated column needs is not eighty rules but the handful
     * they collapse into. The collapse is measured here rather than assumed: a game that stops
     * agreeing with itself gets more kinds than the packed form holds and fails the generation,
     * instead of quietly losing a block's arms.
     */
    private static Kinds classify(List<Joiner> joiners, BlockState[] states) {
        List<boolean[][]> answers = new ArrayList<>();
        Map<String, Integer> seen = new LinkedHashMap<>();
        int[] kindOf = new int[joiners.size()];
        for (int index = 0; index < joiners.size(); index++) {
            Joiner joiner = joiners.get(index);
            boolean[][] table = new boolean[SIDES.length][states.length];
            StringBuilder fingerprint = new StringBuilder(SIDES.length * states.length);
            for (int side = 0; side < SIDES.length; side++) {
                for (int stateId = 0; stateId < states.length; stateId++) {
                    boolean joins = joiner.joins(states[stateId], SIDES[side]);
                    table[side][stateId] = joins;
                    fingerprint.append(joins ? '1' : '0');
                }
            }
            Integer kind = seen.get(fingerprint.toString());
            if (kind == null) {
                kind = answers.size();
                seen.put(fingerprint.toString(), kind);
                answers.add(table);
            }
            kindOf[index] = kind;
        }
        return new Kinds(answers, kindOf);
    }

    /** What one state does to a wall standing under it. */
    private static int aboveFacts(BlockState above) {
        VoxelShape face = above.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                .getFaceShape(Direction.DOWN);
        int facts = 0;
        BlockState armed = updateSides(face);
        for (int side = 0; side < SIDES.length; side++) {
            if (armed.getValue(WallBlock.PROPERTY_BY_DIRECTION.get(SIDES[side])) == WallSide.TALL) {
                facts |= 1 << side;
            }
        }
        if (above.getBlock() instanceof WallBlock && above.getValue(WallBlock.UP)) {
            facts |= ABOVE_WALL_POST_UP;
        }
        // Measured against a wall with four low arms, the one arrangement whose post is decided by
        // nothing but the block above it. A wall that raises a post of its own settles the question
        // before this bit is ever consulted, so its own value here is never read.
        if (shouldRaisePost(lowArmedWall(), above, face)) {
            facts |= ABOVE_RAISES_POST;
        }
        return facts;
    }

    /**
     * Whether a wall raises its post, over every arrangement of arms it can have.
     *
     * <p>Two bits per arrangement: whether the post is up under a block that does not raise it, and
     * whether it is up under one that does. That is the whole rule, because everything else it looks
     * at is one of those two bits or the arms themselves.
     */
    private static byte[] wallPostRule() {
        BlockState air = Blocks.AIR.defaultBlockState();
        VoxelShape none = faceShape(air);
        BlockState stone = Blocks.STONE.defaultBlockState();
        VoxelShape full = faceShape(stone);
        if (shouldRaisePost(lowArmedWall(), air, none) || !shouldRaisePost(lowArmedWall(), stone, full)) {
            throw new IllegalStateException("air and stone no longer tell a wall's post apart");
        }

        byte[] rule = new byte[WALL_PATTERNS];
        for (int pattern = 0; pattern < WALL_PATTERNS; pattern++) {
            BlockState wall = Blocks.COBBLESTONE_WALL.defaultBlockState();
            int remaining = pattern;
            for (int side = SIDES.length - 1; side >= 0; side--) {
                wall = wall.setValue(WallBlock.PROPERTY_BY_DIRECTION.get(SIDES[side]),
                        WallSide.values()[remaining % WALL_LEVELS]);
                remaining /= WALL_LEVELS;
            }
            int value = 0;
            if (shouldRaisePost(wall, air, none)) {
                value |= 1;
            }
            if (shouldRaisePost(wall, stone, full)) {
                value |= 2;
            }
            rule[pattern] = (byte) value;
        }
        return rule;
    }

    /** A wall with a low arm on every side: the arrangement whose post the block above decides. */
    private static BlockState lowArmedWall() {
        BlockState wall = Blocks.COBBLESTONE_WALL.defaultBlockState();
        for (Direction side : SIDES) {
            wall = wall.setValue(WallBlock.PROPERTY_BY_DIRECTION.get(side), WallSide.LOW);
        }
        return wall;
    }

    private static VoxelShape faceShape(BlockState state) {
        return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                .getFaceShape(Direction.DOWN);
    }

    /**
     * The game's own answer for how tall each arm of a wall is under {@code face}.
     *
     * <p>Every arm is asked for at once, so which argument names which side does not matter, and the
     * answer is read back off the properties by name.
     */
    private static BlockState updateSides(VoxelShape face) {
        try {
            return (BlockState) UPDATE_SIDES.invoke(Blocks.COBBLESTONE_WALL,
                    Blocks.COBBLESTONE_WALL.defaultBlockState(), true, true, true, true, face);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("the game refused to raise its own wall arms", exception);
        }
    }

    private static boolean shouldRaisePost(BlockState wall, BlockState above, VoxelShape face) {
        try {
            return (Boolean) SHOULD_RAISE_POST.invoke(Blocks.COBBLESTONE_WALL, wall, above, face);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("the game refused to raise its own wall post", exception);
        }
    }

    private static void appendHex(StringBuilder text, String directive, byte[] data) {
        String hex = HexFormat.of().formatHex(data);
        for (int at = 0; at < hex.length(); at += HEX_LINE) {
            text.append(directive).append(' ')
                    .append(hex, at, Math.min(hex.length(), at + HEX_LINE)).append('\n');
        }
    }

    private static Map<String, String> parseOptions(String[] arguments) {
        Map<String, String> options = new LinkedHashMap<>();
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
