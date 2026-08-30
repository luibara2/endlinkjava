/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

/**
 * What a fence, a wall, a pane or an iron bar is joined to, and where that is written in a state id.
 *
 * <p>Bedrock sends none of it: a fence there is one block state and its client works the arms out,
 * every frame, from what stands beside it. A Java client draws exactly the state it is sent, so a
 * translated world has every fence, wall, pane and bar standing alone with no arms unless the same
 * decision is made here - the same thing {@link Java776BlockStates} and {@code StairShapes} already
 * do for stair corners.
 *
 * <p>The rule itself is not carried. It was run - the official server's own {@code connectsTo} and
 * {@code attachsTo}, against its own registry, for every block state on every side - and what
 * survives is its answers: four <em>kinds</em> of joining block that the game's eighty-odd fences,
 * walls, panes and bars collapse into, and one bit per kind, per side, per state. The extraction is
 * {@code tools/GenerateJava776Connections.java} and it is recorded in
 * {@code provenance/java-776-generated-connections.source.json}.
 *
 * <p>A wall carries two more decisions that a fence does not, and both are settled by the block
 * standing on top of it rather than beside it: whether an arm is tall or low, and whether the post
 * rises. Those are the remaining bits of each state's third byte, and the post rule itself - which
 * looks at nothing but the four arms the wall already has - is tabulated over all eighty-one
 * arrangements of them.
 */
public final class Java776Connections {
    static final String RESOURCE = "java-776-connections.txt";

    /** Sides, numbered as {@link Java776BlockStates} numbers a stair's facing. */
    public static final int SIDE_NORTH = 0;
    public static final int SIDE_SOUTH = 1;
    public static final int SIDE_WEST = 2;
    public static final int SIDE_EAST = 3;
    public static final int SIDES = 4;

    /** An arm that is not there, one that reaches out low, and one that reaches out tall. */
    public static final int ARM_NONE = 0;
    public static final int ARM_LOW = 1;
    public static final int ARM_TALL = 2;

    /** How many joining kinds a side's four bits hold. */
    private static final int MAX_KINDS = 4;

    /** Arm arrangements a wall post rule covers: three states on each of four sides. */
    private static final int WALL_PATTERNS = 81;

    /** Bytes of packed fact per block state: two of joining, one of what it does to a wall below. */
    private static final int BYTES_PER_STATE = 3;

    private static final int ABOVE_RAISES_POST = 1 << 4;
    private static final int ABOVE_WALL_POST_UP = 1 << 5;

    private static final int MAX_LINE_CHARACTERS = 512;
    private static final int MAX_STATES = 1 << 20;
    private static final int MAX_BLOCKS = 1 << 12;

    private static volatile Java776Connections cached;

    /** Three bytes per state: joining bits high byte, joining bits low byte, wall-above facts. */
    private final byte[] packed;

    /** Two bits per arm arrangement: post up under a block that does not raise it, and under one that does. */
    private final byte[] post;

    /** One joining block per entry, ordered by {@code minimum}, which is what makes the search work. */
    private final int[] minimum;
    private final int[] stateCount;
    private final int[] kind;
    private final int[] levels;
    private final int[][] levelValue;
    private final int[][] sideStride;
    private final int[] postStride;

    private final int declaredStates;

    /**
     * How many Java block states there are in all, which the generated facts declare in their header.
     *
     * <p>Carried so that a state id from outside this project - an operator naming one in a mapping
     * file, which is the only way to reach a state no name reaches - can be checked against
     * something real rather than accepted because it is a number.
     */
    public int declaredStates() {
        return declaredStates;
    }

    private Java776Connections(
            int declaredStates,
            byte[] packed,
            byte[] post,
            int[] minimum,
            int[] stateCount,
            int[] kind,
            int[] levels,
            int[][] levelValue,
            int[][] sideStride,
            int[] postStride
    ) {
        this.declaredStates = declaredStates;
        this.packed = packed;
        this.post = post;
        this.minimum = minimum;
        this.stateCount = stateCount;
        this.kind = kind;
        this.levels = levels;
        this.levelValue = levelValue;
        this.sideStride = sideStride;
        this.postStride = postStride;
    }

    /** Loads and caches the generated joining facts. */
    public static Java776Connections load() throws JavaProtocolException {
        Java776Connections local = cached;
        if (local != null) {
            return local;
        }
        synchronized (Java776Connections.class) {
            if (cached == null) {
                cached = parse();
            }
            return cached;
        }
    }

    /** How many block states the table describes. */
    public int size() {
        return packed.length / BYTES_PER_STATE;
    }

    /** How many joining blocks the table describes. */
    public int blocks() {
        return minimum.length;
    }

    /** The joining block {@code stateId} belongs to, or -1 when it is not one. */
    private int blockAt(int stateId) {
        int at = Arrays.binarySearch(minimum, stateId);
        int index = at >= 0 ? at : -at - 2;
        if (index < 0 || stateId - minimum[index] >= stateCount[index]) {
            return -1;
        }
        return index;
    }

    /** Whether this state decides its own arms, and so has to be resolved rather than forwarded. */
    public boolean joins(int stateId) {
        return blockAt(stateId) >= 0;
    }

    /**
     * How many states an arm of this block has: two for a fence, a pane and a bar, three for a wall.
     *
     * <p>Returns 0 for a state that decides no arms at all.
     */
    public int armStates(int stateId) {
        int index = blockAt(stateId);
        return index < 0 ? 0 : levels[index];
    }

    /** Whether this block also has a post to raise, which is what makes it a wall. */
    public boolean hasPost(int stateId) {
        int index = blockAt(stateId);
        return index >= 0 && postStride[index] > 0;
    }

    /**
     * Whether the block that {@code stateId} belongs to reaches out towards a {@code neighbour}
     * standing on the {@code side} side of it.
     *
     * <p>{@code side} is named from the joining block: a neighbour to its north is asked about with
     * {@link #SIDE_NORTH}.
     */
    public boolean reaches(int stateId, int neighbour, int side) {
        int index = blockAt(stateId);
        if (index < 0 || neighbour < 0 || side < 0 || side >= SIDES) {
            return false;
        }
        int at = BYTES_PER_STATE * neighbour;
        if (at < 0 || at + 1 >= packed.length) {
            return false;
        }
        int joint = ((packed[at] & 0xff) << 8) | (packed[at + 1] & 0xff);
        return (joint & (1 << (side * MAX_KINDS + kind[index]))) != 0;
    }

    /** The same block with these arms, which are {@link #ARM_NONE}, {@code ARM_LOW} or {@code ARM_TALL}. */
    public int withArms(int stateId, int north, int south, int west, int east) {
        int index = blockAt(stateId);
        if (index < 0) {
            return stateId;
        }
        int[] wanted = {north, south, west, east};
        int state = stateId;
        for (int side = 0; side < SIDES; side++) {
            int level = wanted[side];
            if (level < 0 || level >= levels[index]) {
                continue;
            }
            int stride = sideStride[index][side];
            int current = (state - minimum[index]) / stride % levels[index];
            state += (levelValue[index][level] - current) * stride;
        }
        return state;
    }

    /** The same wall with its post raised or lowered; anything else is returned unchanged. */
    public int withPost(int stateId, boolean up) {
        int index = blockAt(stateId);
        if (index < 0 || postStride[index] == 0) {
            return stateId;
        }
        int stride = postStride[index];
        // The property is a boolean, and Java declares true before false, so a raised post is the
        // lower of the two ids.
        int current = (stateId - minimum[index]) / stride % 2;
        return stateId + ((up ? 0 : 1) - current) * stride;
    }

    /** Whether a wall standing under {@code aboveStateId} has its arm on {@code side} tall. */
    public boolean makesArmTall(int aboveStateId, int side) {
        return side >= 0 && side < SIDES && (above(aboveStateId) & (1 << side)) != 0;
    }

    /** Whether {@code aboveStateId} raises the post of a wall standing under it. */
    public boolean raisesPost(int aboveStateId) {
        return (above(aboveStateId) & ABOVE_RAISES_POST) != 0;
    }

    /**
     * Whether {@code stateId} is itself a wall whose post is up.
     *
     * <p>A wall under a wall whose post is up always raises its own, which is why this is asked
     * before anything else and why a column of walls has to be resolved from the top down.
     */
    public boolean isRaisedWallPost(int stateId) {
        return (above(stateId) & ABOVE_WALL_POST_UP) != 0;
    }

    /**
     * Whether a wall with these arms raises its post.
     *
     * @param raised whether the block above it is one that raises a post
     */
    public boolean postUp(int north, int south, int west, int east, boolean raised) {
        int pattern = ((north * 3 + south) * 3 + west) * 3 + east;
        if (pattern < 0 || pattern >= post.length) {
            return false;
        }
        return (post[pattern] & (raised ? 2 : 1)) != 0;
    }

    /** What a state does to a wall standing under it; nothing at all for one the table lacks. */
    private int above(int stateId) {
        int at = BYTES_PER_STATE * stateId + 2;
        if (stateId < 0 || at >= packed.length) {
            return 0;
        }
        return packed[at] & 0xff;
    }

    private static Java776Connections parse() throws JavaProtocolException {
        int declared = -1;
        int kinds = -1;
        StringBuilder postHex = new StringBuilder(2 * WALL_PATTERNS);
        StringBuilder jointHex = new StringBuilder(1 << 16);
        List<int[]> blocks = new ArrayList<>();
        try (InputStream stream = Java776Connections.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new JavaProtocolException("generated joining facts resource is missing");
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.length() > MAX_LINE_CHARACTERS) {
                    throw new JavaProtocolException("generated joining facts line " + lineNumber
                            + " exceeds " + MAX_LINE_CHARACTERS + " characters");
                }
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int space = line.indexOf(' ');
                if (space <= 0) {
                    throw new JavaProtocolException(
                            "malformed generated joining fact on line " + lineNumber);
                }
                String directive = line.substring(0, space);
                String value = line.substring(space + 1);
                switch (directive) {
                    case "version" -> {
                        if (!value.equals(Java776ClientboundEncoder.MINECRAFT_VERSION)) {
                            throw new JavaProtocolException(
                                    "generated joining facts describe " + value + " rather than "
                                            + Java776ClientboundEncoder.MINECRAFT_VERSION);
                        }
                    }
                    case "protocol" -> {
                        if (!value.equals(Integer.toString(Java776ClientboundEncoder.PROTOCOL_VERSION))) {
                            throw new JavaProtocolException(
                                    "generated joining facts describe protocol " + value);
                        }
                    }
                    case "states" -> declared = bounded(value, 1, MAX_STATES, lineNumber);
                    case "kinds" -> kinds = bounded(value, 1, MAX_KINDS, lineNumber);
                    case "joins" -> blocks.add(joiningBlock(value, kinds, lineNumber));
                    case "post" -> postHex.append(value);
                    case "joint" -> jointHex.append(value);
                    default -> throw new JavaProtocolException(
                            "unknown generated joining fact '" + directive + "' on line " + lineNumber);
                }
                if (blocks.size() > MAX_BLOCKS) {
                    throw new JavaProtocolException("generated joining facts describe too many blocks");
                }
            }
        } catch (IOException exception) {
            throw new JavaProtocolException("generated joining facts could not be read", exception);
        }

        if (declared < 1) {
            throw new JavaProtocolException("generated joining facts declare no state count");
        }
        if (blocks.isEmpty()) {
            throw new JavaProtocolException("generated joining facts describe no joining block");
        }
        if (jointHex.length() != 2 * BYTES_PER_STATE * declared) {
            throw new JavaProtocolException("generated joining facts carry "
                    + jointHex.length() / (2 * BYTES_PER_STATE) + " states rather than the "
                    + declared + " they declare");
        }
        if (postHex.length() != 2 * WALL_PATTERNS) {
            throw new JavaProtocolException("generated joining facts carry " + postHex.length() / 2
                    + " wall post answers rather than " + WALL_PATTERNS);
        }

        byte[] packed;
        byte[] post;
        try {
            packed = HexFormat.of().parseHex(jointHex);
            post = HexFormat.of().parseHex(postHex);
        } catch (IllegalArgumentException exception) {
            throw new JavaProtocolException("generated joining facts are not hexadecimal", exception);
        }

        blocks.sort((left, right) -> Integer.compare(left[0], right[0]));
        int[] minimum = new int[blocks.size()];
        int[] stateCount = new int[blocks.size()];
        int[] kind = new int[blocks.size()];
        int[] levels = new int[blocks.size()];
        int[][] levelValue = new int[blocks.size()][];
        int[][] sideStride = new int[blocks.size()][];
        int[] postStride = new int[blocks.size()];
        int previousEnd = 0;
        for (int index = 0; index < blocks.size(); index++) {
            int[] entry = blocks.get(index);
            minimum[index] = entry[0];
            stateCount[index] = entry[1];
            kind[index] = entry[2];
            levels[index] = entry[3];
            levelValue[index] = Arrays.copyOfRange(entry, 4, 4 + levels[index]);
            sideStride[index] = Arrays.copyOfRange(entry, 4 + levels[index], 8 + levels[index]);
            postStride[index] = entry[8 + levels[index]];
            if (minimum[index] < previousEnd) {
                throw new JavaProtocolException("generated joining facts overlap at state "
                        + minimum[index]);
            }
            if (minimum[index] + stateCount[index] > declared) {
                throw new JavaProtocolException("generated joining facts describe a block past state "
                        + declared);
            }
            for (int side = 0; side < SIDES; side++) {
                int stride = sideStride[index][side];
                if (stride < 1 || (long) stride * levels[index] > stateCount[index]) {
                    throw new JavaProtocolException(
                            "generated joining facts place an arm outside its own block");
                }
            }
            if (postStride[index] < 0 || (long) postStride[index] * 2 > stateCount[index]) {
                throw new JavaProtocolException(
                        "generated joining facts place a post outside its own block");
            }
            previousEnd = minimum[index] + stateCount[index];
        }
        return new Java776Connections(declared, packed, post, minimum, stateCount, kind, levels,
                levelValue, sideStride, postStride);
    }

    /** One {@code joins} fact: where a block's states are, and how its arms are written into them. */
    private static int[] joiningBlock(String value, int kinds, int lineNumber)
            throws JavaProtocolException {
        String[] fields = value.split(" ");
        if (fields.length < 4) {
            throw new JavaProtocolException("malformed joining block on line " + lineNumber);
        }
        int levels = parse(fields[3], lineNumber);
        if (levels != 2 && levels != 3) {
            throw new JavaProtocolException("a joining block on line " + lineNumber + " gives its arms "
                    + levels + " states");
        }
        if (fields.length != 9 + levels) {
            throw new JavaProtocolException("malformed joining block on line " + lineNumber);
        }
        int[] entry = new int[fields.length];
        for (int index = 0; index < fields.length; index++) {
            entry[index] = parse(fields[index], lineNumber);
        }
        if (kinds < 1) {
            throw new JavaProtocolException(
                    "a joining block on line " + lineNumber + " comes before the kind count");
        }
        if (entry[2] >= kinds) {
            throw new JavaProtocolException("a joining block on line " + lineNumber
                    + " is of kind " + entry[2] + ", and there are only " + kinds);
        }
        for (int level = 0; level < levels; level++) {
            if (entry[4 + level] >= levels) {
                throw new JavaProtocolException("a joining block on line " + lineNumber
                        + " writes an arm state it does not have");
            }
        }
        if (entry[1] < 1) {
            throw new JavaProtocolException("a joining block on line " + lineNumber + " has no states");
        }
        return entry;
    }

    private static int bounded(String value, int lowest, int highest, int lineNumber)
            throws JavaProtocolException {
        int parsed = parse(value, lineNumber);
        if (parsed < lowest || parsed > highest) {
            throw new JavaProtocolException(
                    "generated joining facts declare " + parsed + " on line " + lineNumber);
        }
        return parsed;
    }

    private static int parse(String value, int lineNumber) throws JavaProtocolException {
        int parsed;
        try {
            parsed = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new JavaProtocolException(
                    "malformed generated joining fact on line " + lineNumber, exception);
        }
        if (parsed < 0) {
            throw new JavaProtocolException(
                    "generated joining facts carry a negative value on line " + lineNumber);
        }
        return parsed;
    }
}
