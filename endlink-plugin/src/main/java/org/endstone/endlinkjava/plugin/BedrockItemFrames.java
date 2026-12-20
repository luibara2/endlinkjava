/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntSupplier;

import static org.endstone.endlinkjava.plugin.BedrockLiveBlockEntities.Position;

final class BedrockItemFrames {
    private static final int MAX_FRAMES = 4_096;
    private static final double FACE_INSET = 0.0625;

    record Shape(boolean glow, int facing) {
    }

    record Hit(Position at, int facing, int runtimeId, boolean filled) {
    }

    private record Frame(int entityId, int runtimeId, Shape shape) {
    }

    interface Out {
        void write(byte[] packet) throws IOException;
    }

    private final Map<Integer, Shape> hashed = new HashMap<>();
    private final Map<Integer, Shape> indexed = new HashMap<>();
    private final int[] hashedIds;
    private final int[] indexedIds;
    private final Java776ClientboundEncoder encoder;
    private final Out out;
    private final IntSupplier entityIds;
    private final Function<NbtMap, ItemStack> items;
    private final BooleanSupplier ready;
    private final Consumer<String> log;
    private final int frameType;
    private final int glowFrameType;
    private final Map<Position, Frame> frames = new LinkedHashMap<>();
    private final Map<Position, NbtMap> tags = new LinkedHashMap<>();

    BedrockItemFrames(BedrockBlockMapping mapping, Java776ClientboundEncoder encoder, int frameType,
            int glowFrameType, IntSupplier entityIds, Function<NbtMap, ItemStack> items,
            BooleanSupplier ready, Out out, Consumer<String> log) {
        this.encoder = encoder;
        this.frameType = frameType;
        this.glowFrameType = glowFrameType;
        this.entityIds = entityIds;
        this.items = items;
        this.ready = ready;
        this.out = out;
        this.log = log;
        for (String name : List.of("minecraft:frame", "minecraft:glow_frame")) {
            for (int facing = 0; facing < 6; facing++) {
                for (int bits = 0; bits < 4; bits++) {
                    Map<String, Object> states = new TreeMap<>();
                    states.put("facing_direction", facing);
                    states.put("item_frame_map_bit", (bits & 1) != 0);
                    states.put("item_frame_photo_bit", (bits & 2) != 0);
                    int id = BedrockBlockHash.of(name, states);
                    Shape shape = new Shape(name.endsWith("glow_frame"), facing);
                    hashed.put(id, shape);
                    int index = mapping.paletteIndex(id);
                    if (index >= 0) {
                        indexed.put(index, shape);
                    }
                }
            }
        }
        hashedIds = hashed.keySet().stream().mapToInt(Integer::intValue).sorted().toArray();
        indexedIds = indexed.keySet().stream().mapToInt(Integer::intValue).sorted().toArray();
    }

    Shape shape(int runtimeId, boolean hashedMode) {
        return Arrays.binarySearch(hashedMode ? hashedIds : indexedIds, runtimeId) < 0
                ? null : (hashedMode ? hashed : indexed).get(runtimeId);
    }

    static boolean isFrameTag(NbtMap tag) {
        String id = tag.getString("id", "");
        return id.equals("ItemFrame") || id.equals("GlowItemFrame");
    }

    static int rotation(NbtMap tag) {
        return tag.get("ItemRotation") instanceof Number degrees
                ? Math.floorMod(Math.round(degrees.floatValue() / 45F), 8) : 0;
    }

    synchronized void column(int chunkX, int chunkZ, int minimumY, int[][] sections,
            List<NbtMap> columnTags, boolean hashedMode) {
        forgetColumn(chunkX, chunkZ);
        tags.keySet().removeIf(at -> at.x() >> 4 == chunkX && at.z() >> 4 == chunkZ);
        for (NbtMap tag : columnTags) {
            if (isFrameTag(tag)) {
                keep(new Position(tag.getInt("x", 0), tag.getInt("y", 0), tag.getInt("z", 0)), tag);
            }
        }
        int[] wanted = hashedMode ? hashedIds : indexedIds;
        for (int section = 0; section < sections.length; section++) {
            int[] blocks = sections[section];
            if (blocks == null) {
                continue;
            }
            for (int offset = 0; offset < blocks.length; offset++) {
                if (Arrays.binarySearch(wanted, blocks[offset]) >= 0) {
                    Position at = new Position((chunkX << 4) + (offset & 15),
                            minimumY + (section << 4) + (offset >> 8 & 15),
                            (chunkZ << 4) + (offset >> 4 & 15));
                    add(at, blocks[offset], shape(blocks[offset], hashedMode));
                }
            }
        }
    }

    synchronized boolean block(int x, int y, int z, int runtimeId, boolean hashedMode) {
        Position at = new Position(x, y, z);
        Shape shape = shape(runtimeId, hashedMode);
        Frame known = frames.get(at);
        if (shape == null) {
            if (known != null) {
                remove(at);
                tags.remove(at);
            }
            return false;
        }
        if (known == null || !known.shape().equals(shape)) {
            remove(at);
            add(at, runtimeId, shape);
        } else if (known.runtimeId() != runtimeId) {
            frames.put(at, new Frame(known.entityId(), runtimeId, shape));
        }
        return true;
    }

    synchronized void blockEntity(NbtMap tag) {
        if (!isFrameTag(tag)) {
            return;
        }
        Position at = new Position(tag.getInt("x", 0), tag.getInt("y", 0), tag.getInt("z", 0));
        keep(at, tag);
        Frame frame = frames.get(at);
        if (frame != null && ready.getAsBoolean()) {
            furnish(at, frame);
        }
    }

    synchronized Optional<Hit> hit(int entityId) {
        for (Map.Entry<Position, Frame> entry : frames.entrySet()) {
            Frame frame = entry.getValue();
            if (frame.entityId() == entityId) {
                NbtMap tag = tags.get(entry.getKey());
                return Optional.of(new Hit(entry.getKey(), frame.shape().facing(), frame.runtimeId(),
                        tag != null && !tag.getCompound("Item").getString("Name", "").isEmpty()));
            }
        }
        return Optional.empty();
    }

    static double[] faceCentre(int facing) {
        double[] centre = {0.5, 0.5, 0.5};
        int axis = facing < 2 ? 1 : facing < 4 ? 2 : 0;
        centre[axis] = (facing & 1) == 1 ? FACE_INSET : 1 - FACE_INSET;
        return centre;
    }

    synchronized void redraw() {
        frames.forEach(this::spawn);
    }

    synchronized void clear() {
        frames.clear();
        tags.clear();
    }

    private void keep(Position at, NbtMap tag) {
        tags.remove(at);
        tags.put(at, tag);
        if (tags.size() > MAX_FRAMES) {
            var oldest = tags.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
    }

    private void add(Position at, int runtimeId, Shape shape) {
        if (frames.size() >= MAX_FRAMES) {
            remove(frames.keySet().iterator().next());
        }
        int entityId = entityIds.getAsInt();
        if (entityId < 0) {
            return;
        }
        Frame frame = new Frame(entityId, runtimeId, shape);
        frames.put(at, frame);
        if (ready.getAsBoolean()) {
            spawn(at, frame);
        }
    }

    private void spawn(Position at, Frame frame) {
        try {
            out.write(encoder.addEntity(frame.entityId(),
                    UUID.nameUUIDFromBytes(("endlinkjava:frame:" + frame.entityId())
                            .getBytes(StandardCharsets.UTF_8)),
                    frame.shape().glow() ? glowFrameType : frameType,
                    at.x(), at.y(), at.z(), 0F, 0F, 0F, frame.shape().facing()));
        } catch (IOException | RuntimeException exception) {
            log.accept("Could not draw an item frame: " + exception);
            return;
        }
        furnish(at, frame);
    }

    private void furnish(Position at, Frame frame) {
        NbtMap tag = tags.getOrDefault(at, NbtMap.EMPTY);
        try {
            out.write(encoder.itemFrame(frame.entityId(), items.apply(tag.getCompound("Item")),
                    rotation(tag)));
        } catch (IOException | RuntimeException exception) {
            log.accept("Could not fill an item frame: " + exception);
        }
    }

    private void forgetColumn(int chunkX, int chunkZ) {
        List<Position> gone = new ArrayList<>();
        for (Position at : frames.keySet()) {
            if (at.x() >> 4 == chunkX && at.z() >> 4 == chunkZ) {
                gone.add(at);
            }
        }
        gone.forEach(this::remove);
    }

    private void remove(Position at) {
        Frame frame = frames.remove(at);
        if (frame == null || !ready.getAsBoolean()) {
            return;
        }
        try {
            out.write(encoder.removeEntities(List.of(frame.entityId())));
        } catch (IOException | RuntimeException exception) {
            log.accept("Could not take away an item frame: " + exception);
        }
    }
}
