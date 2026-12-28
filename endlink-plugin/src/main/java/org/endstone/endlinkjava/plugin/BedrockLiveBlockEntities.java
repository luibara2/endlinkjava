/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.endstone.endlinkjava.protocol.latest.Java776BlockEntityStates;
import org.endstone.endlinkjava.protocol.latest.Java776Shapes;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

final class BedrockLiveBlockEntities {
    private static final int MAX_REMEMBERED = 8_192;
    private static final Set<String> REMEMBERED = Set.of("Banner", "Bed", "Campfire", "Chest",
            "DecoratedPot", "EnderChest", "FlowerPot", "HangingSign", "Lectern", "MobSpawner", "PistonArm", "ShulkerBox",
            "Sign", "Skull");
    private static final Set<String> LIDDED = Set.of("Chest", "EnderChest", "ShulkerBox");
    private static final int[] SHULKER_FACING = {5, 4, 0, 2, 3, 1};
    private static final int[] BELL_DIRECTION = {3, 4, 2, 5};
    private static final int[] NOTE_INSTRUMENT =
            {0, 1, 2, 3, 4, 6, 5, 8, 7, 9, 10, 11, 12, 13, 14, 15};
    private static final String[] NOTE_SOUNDS = {
            "harp", "basedrum", "snare", "hat", "bass", "flute", "bell", "guitar", "chime", "xylophone",
            "iron_xylophone", "cow_bell", "didgeridoo", "bit", "banjo", "pling"};

    static Optional<String> noteSound(int bedrockInstrument) {
        OptionalInt instrument = javaInstrument(bedrockInstrument);
        return instrument.isPresent()
                ? Optional.of("minecraft:block.note_block." + NOTE_SOUNDS[instrument.getAsInt()])
                : Optional.empty();
    }

    static float notePitch(int note) {
        return (float) Math.pow(2, (note - 12) / 12.0);
    }

    private final Java776BlockEntityStates states;
    private final Java776Shapes shapes;
    private final int airStateId;
    private final Map<Position, NbtMap> tags = new LinkedHashMap<>();
    private final Set<Position> ringing = new HashSet<>();

    private final BedrockPistons pistons;

    BedrockLiveBlockEntities(int airStateId) throws JavaProtocolException {
        this(airStateId, null);
    }

    BedrockLiveBlockEntities(int airStateId, BedrockPistons pistons) throws JavaProtocolException {
        this.pistons = pistons;
        this.states = Java776BlockEntityStates.load();
        this.shapes = Java776Shapes.load();
        this.airStateId = airStateId;
    }

    record Position(int x, int y, int z) {
    }

    record BlockAction(int action, int parameter) {
    }

    synchronized boolean remember(int x, int y, int z, NbtMap tag) {
        if (!REMEMBERED.contains(tag.getString("id", ""))) {
            return false;
        }
        Position at = new Position(x, y, z);
        NbtMap before = tags.remove(at);
        tags.put(at, tag);
        if (tags.size() > MAX_REMEMBERED) {
            var oldest = tags.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        return !tag.equals(before);
    }

    synchronized Optional<NbtMap> tag(int x, int y, int z) {
        return Optional.ofNullable(tags.get(new Position(x, y, z)));
    }

    synchronized boolean hasLid(int x, int y, int z) {
        NbtMap tag = tags.get(new Position(x, y, z));
        return tag != null && LIDDED.contains(tag.getString("id", ""));
    }

    synchronized void forgetColumns(Set<Long> columns) {
        java.util.function.Predicate<Position> gone =
                at -> columns.contains(((long) (at.x() >> 4) << 32) | ((at.z() >> 4) & 0xFFFFFFFFL));
        tags.keySet().removeIf(gone);
        ringing.removeIf(gone);
    }

    synchronized void clear() {
        tags.clear();
        ringing.clear();
    }

    synchronized int adjust(int x, int y, int z, int state) {
        Position at = new Position(x, y, z);
        if (state == airStateId) {
            tags.remove(at);
            ringing.remove(at);
            return state;
        }
        NbtMap tag = tags.get(at);
        if (tag == null) {
            return state;
        }
        return switch (tag.getString("id", "")) {
            case "Banner" -> {
                if (tag.getInt("Type", 0) == 1) {
                    yield states.banner(state, 0);
                }
                yield tag.containsKey("Base") ? states.banner(state, 15 - (tag.getInt("Base") & 15)) : state;
            }
            case "Bed" -> tag.containsKey("color") ? states.bed(state, tag.getByte("color")) : state;
            case "ShulkerBox" -> {
                int facing = tag.getByte("facing", (byte) 1);
                yield facing >= 0 && facing < SHULKER_FACING.length
                        ? states.shulker(state, SHULKER_FACING[facing]) : state;
            }
            case "Chest" -> tag.get("pairx") instanceof Number pairX && tag.get("pairz") instanceof Number pairZ
                    ? shapes.pairedChest(state, pairX.intValue() - x, pairZ.intValue() - z) : state;
            case "Lectern" -> shapes.lectern(state, tag.containsKey("book"));
            case "Skull" -> skull(tag, state);
            case "PistonArm" -> pistons == null ? state : pistons.extended(state, tag.getByte("State") != 0);
            case "FlowerPot" -> states.pot(state, plant(tag));
            default -> state;
        };
    }

    void adjustColumn(int[][] sections, List<NbtMap> columnTags, int minimumY) {
        for (NbtMap tag : columnTags) {
            int x = tag.getInt("x", 0);
            int y = tag.getInt("y", 0);
            int z = tag.getInt("z", 0);
            remember(x, y, z, tag);
            int local = y - minimumY;
            int section = local >> 4;
            if (local < 0 || section >= sections.length || sections[section] == null) {
                continue;
            }
            int index = ColumnNeighbourhood.index(x & 15, local, z & 15);
            if (sections[section][index] != airStateId) {
                sections[section][index] = adjust(x, y, z, sections[section][index]);
            }
        }
    }

    private int skull(NbtMap tag, int state) {
        if (tag.get("Rotation") instanceof Number yaw) {
            return states.skull(state, (int) Math.floor(yaw.floatValue() * 16 / 360 + 0.5));
        }
        if (tag.get("Rot") instanceof Number segment) {
            return states.skull(state, segment.intValue());
        }
        return state;
    }

    static String plant(NbtMap tag) {
        String name = tag.getCompound("PlantBlock").getString("name", "");
        name = name.substring(name.indexOf(':') + 1);
        return switch (name) {
            case "" -> "empty";
            case "azalea" -> "azalea_bush";
            case "flowering_azalea" -> "flowering_azalea_bush";
            case "deadbush" -> "dead_bush";
            default -> name;
        };
    }

    synchronized Optional<BlockAction> bell(int x, int y, int z, NbtMap tag) {
        if (!"Bell".equals(tag.getString("id", ""))) {
            return Optional.empty();
        }
        Position at = new Position(x, y, z);
        if (!tag.getBoolean("Ringing", false)) {
            ringing.remove(at);
            return Optional.empty();
        }
        boolean started = ringing.add(at) || tag.getInt("Ticks", -1) == 0;
        if (ringing.size() > MAX_REMEMBERED) {
            ringing.clear();
        }
        if (!started) {
            return Optional.empty();
        }
        return Optional.of(new BlockAction(1, BELL_DIRECTION[tag.getInt("Direction", 0) & 3]));
    }

    static OptionalInt javaInstrument(int bedrockInstrument) {
        return bedrockInstrument >= 0 && bedrockInstrument < NOTE_INSTRUMENT.length
                ? OptionalInt.of(NOTE_INSTRUMENT[bedrockInstrument]) : OptionalInt.empty();
    }

    boolean isNoteBlock(int state) {
        return states.isNoteBlock(state);
    }

    int noteState(int state, int bedrockInstrument, int pitch) {
        OptionalInt instrument = javaInstrument(bedrockInstrument);
        return instrument.isPresent() ? states.note(state, instrument.getAsInt(), pitch) : state;
    }

    synchronized NbtMap editedSign(int x, int y, int z, boolean front, List<String> lines,
            String[][] shown) {
        NbtMap known = tags.get(new Position(x, y, z));
        if (known != null && !known.getString("id", "").endsWith("Sign")) {
            known = null;
        }
        NbtMapBuilder sign = known != null
                ? known.toBuilder()
                : NbtMap.builder().putString("id", "Sign").putInt("x", x).putInt("y", y).putInt("z", z);
        String side = front ? "FrontText" : "BackText";
        NbtMap face = known == null ? NbtMap.EMPTY : known.getCompound(side);
        int written = lines.size();
        while (written > 0 && lines.get(written - 1).isEmpty()) {
            written--;
        }
        boolean untouched = shown != null && Arrays.equals(lines.toArray(), shown[front ? 0 : 1]);
        String text = untouched ? face.getString("Text", "") : String.join("\n", lines.subList(0, written));
        String otherSide = front ? "BackText" : "FrontText";
        if (known == null || !known.containsKey(otherSide)) {
            sign.putCompound(otherSide, NbtMap.builder().putString("Text", "").build());
        }
        NbtMap edited = sign.putCompound(side, face.toBuilder().putString("Text", text).build()).build();
        remember(x, y, z, edited);
        return edited;
    }

    synchronized String[][] shownSignLines(int x, int y, int z) throws JavaProtocolException {
        NbtMap known = tags.get(new Position(x, y, z));
        if (known == null) {
            return null;
        }
        String[][] shown = new String[2][4];
        for (int face = 0; face < 2; face++) {
            String[] wrapped = BedrockBlockEntities.wrapSignText(
                    known.getCompound(face == 0 ? "FrontText" : "BackText").getString("Text", ""));
            for (int line = 0; line < 4; line++) {
                shown[face][line] = line < wrapped.length ? wrapped[line] : "";
            }
        }
        return shown;
    }
}
