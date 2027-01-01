/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.packet.BossEventPacket;
import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The boss bars a backend has drawn, held as a Java client needs to be told them.
 *
 * <p>The two editions draw the same thing - a named bar across the top of the screen, some fraction
 * full, coloured and optionally notched - and name it differently. Bedrock keys a bar by a 64-bit
 * unique entity id and Java by a UUID, so one is derived from the other here and the same bar keeps
 * the same UUID for as long as the backend keeps sending about it.
 *
 * <p><b>The id is whatever the sender put there, and on Endstone that is the receiving player's own
 * unique id.</b> Its boss bar sends {@code payload.boss_id = handle.getOrCreateUniqueID()} of the
 * player, not of a bar - so two bars shown to one player carry the same id and the second replaces
 * the first, on Bedrock as much as here. Keying by the id is therefore not an approximation: it is
 * what the receiving client itself does.
 *
 * <p><b>The colours diverge at six.</b> Bedrock has eight - the seven Java has plus a rebecca purple
 * between purple and white - so Bedrock's white is 7 where Java's is 6. Passed through unchanged, a
 * white bar becomes a colour Java has no entry for and the client cannot decode the packet at all.
 * Read out of the game's own {@code BossBarColor}. The overlays are the same five in the same order
 * and need no mapping.
 *
 * <p><b>Nothing here darkens the sky.</b> The packet carried a darken flag until BDS 1.26.32 and
 * does not any more, so Java is told a bar with none of its three property bits set rather than
 * guessed ones.
 */
final class BedrockBossBars {
    /**
     * The high half of every bar's UUID, so a derived id can never be mistaken for a player's.
     *
     * <p>Bedrock's id is 64 bits and a UUID is 128, so the other half is free and this fills it with
     * something a log reader can recognise.
     */
    static final long BAR_NAMESPACE = 0x456e644a62617273L;   // "EndJbars"

    /** Bedrock's own bar colours, which are Java's with one extra purple in the middle. */
    static final int BEDROCK_COLOUR_REBECCA_PURPLE = 6;
    static final int BEDROCK_COLOUR_WHITE = 7;

    /** Java's own, from {@code BossEvent.BossBarColor}. */
    static final int JAVA_COLOUR_PURPLE = 5;
    static final int JAVA_COLOUR_WHITE = 6;
    static final int JAVA_COLOURS = 7;
    static final int JAVA_OVERLAYS = 5;

    /**
     * How many bars this will carry. A backend draws one, occasionally two; the cap is what stops
     * one that never removes a bar from growing this without limit.
     */
    static final int MAX_BARS = 32;

    private static final Pattern MOB_NAME = Pattern.compile("%?entity\\.([a-z_]+)\\.name");
    private static final String RAID = "%raid.name";

    /** What one backend boss-bar packet asks the Java client to do. */
    interface Change {
    }

    record BarAdded(UUID barId, Java776Text name, float progress, int colour, int overlay)
            implements Change {
    }

    record BarRemoved(UUID barId) implements Change {
    }

    record BarProgress(UUID barId, float progress) implements Change {
    }

    record BarName(UUID barId, Java776Text name) implements Change {
    }

    record BarStyle(UUID barId, int colour, int overlay) implements Change {
    }

    /** One bar as the backend last described it, so a re-join can be told about it whole. */
    private record Bar(UUID barId, Java776Text name, float progress, int colour, int overlay) {
    }

    private final Map<Long, Bar> bars = new LinkedHashMap<>();
    private final Map<Long, String> titles = new HashMap<>();

    /**
     * Reads one backend packet and says what the Java client should be told.
     *
     * <p>An operation about a bar that was never created is dropped rather than invented: Java
     * refuses an update naming a bar it has not been shown, and a bar built out of one nudge would
     * be nameless and empty.
     */
    List<Change> apply(BossEventPacket packet) {
        long id = packet.getBossUniqueEntityId();
        BossEventPacket.Action action = packet.getAction();
        if (action == null) {
            return List.of();
        }
        return switch (action) {
            case CREATE -> create(id, packet);
            case REMOVE -> remove(id);
            case UPDATE_PERCENTAGE -> progress(id, packet.getHealthPercentage());
            case UPDATE_NAME -> name(id, packet.getTitle());
            case UPDATE_STYLE -> style(id, packet.getColor(), packet.getOverlay());
            // Register and unregister say which player a bar is for, which a session that is one
            // player has no use for; properties carries nothing this protocol still sends.
            case REGISTER_PLAYER, UNREGISTER_PLAYER, UPDATE_PROPERTIES, QUERY -> List.of();
        };
    }

    private List<Change> create(long id, BossEventPacket packet) {
        if (bars.size() >= MAX_BARS && !bars.containsKey(id)) {
            return List.of();
        }
        Bar existing = bars.get(id);
        UUID barId = existing == null ? barIdOf(id) : existing.barId();
        Bar bar = new Bar(
                barId,
                titleOf(packet.getTitle()),
                clampProgress(packet.getHealthPercentage()),
                javaColour(packet.getColor()),
                javaOverlay(packet.getOverlay()));
        bars.put(id, bar);
        String title = String.valueOf(packet.getTitle());
        boolean renamed = !title.equals(titles.put(id, title));
        if (existing != null && !renamed && existing.colour() == bar.colour()
                && existing.overlay() == bar.overlay()) {
            return existing.progress() == bar.progress() ? List.of()
                    : List.of(new BarProgress(barId, bar.progress()));
        }
        List<Change> changes = new ArrayList<>(2);
        if (existing != null) {
            // Java keeps a bar it has already been shown and ignores a second add for it, so the
            // one it holds is taken down first and the new one put up in its place.
            changes.add(new BarRemoved(barId));
        }
        changes.add(new BarAdded(
                barId, bar.name(), bar.progress(), bar.colour(), bar.overlay()));
        return changes;
    }

    List<Change> remove(long id) {
        titles.remove(id);
        Bar bar = bars.remove(id);
        return bar == null ? List.of() : List.of(new BarRemoved(bar.barId()));
    }

    private List<Change> progress(long id, float progress) {
        Bar bar = bars.get(id);
        if (bar == null) {
            return List.of();
        }
        float clamped = clampProgress(progress);
        bars.put(id, new Bar(bar.barId(), bar.name(), clamped, bar.colour(), bar.overlay()));
        return List.of(new BarProgress(bar.barId(), clamped));
    }

    private List<Change> name(long id, String title) {
        Bar bar = bars.get(id);
        if (bar == null) {
            return List.of();
        }
        titles.put(id, String.valueOf(title));
        Java776Text name = titleOf(title);
        bars.put(id, new Bar(bar.barId(), name, bar.progress(), bar.colour(), bar.overlay()));
        return List.of(new BarName(bar.barId(), name));
    }

    private List<Change> style(long id, int colour, int overlay) {
        Bar bar = bars.get(id);
        if (bar == null) {
            return List.of();
        }
        int javaColour = javaColour(colour);
        int javaOverlay = javaOverlay(overlay);
        bars.put(id, new Bar(bar.barId(), bar.name(), bar.progress(), javaColour, javaOverlay));
        return List.of(new BarStyle(bar.barId(), javaColour, javaOverlay));
    }

    /** Every bar now up, as the additions that would draw them all from nothing. */
    List<Change> snapshot() {
        List<Change> changes = new ArrayList<>(bars.size());
        for (Bar bar : bars.values()) {
            changes.add(new BarAdded(
                    bar.barId(), bar.name(), bar.progress(), bar.colour(), bar.overlay()));
        }
        return changes;
    }

    /**
     * Takes every bar down and forgets them, which is what a backend switch means.
     *
     * <p>A bar belongs to the backend that drew it. Left alone it stays on the player's screen over
     * the next backend, which has never heard of it and will never take it down.
     */
    List<Change> clear() {
        List<Change> changes = new ArrayList<>(bars.size());
        for (Bar bar : bars.values()) {
            changes.add(new BarRemoved(bar.barId()));
        }
        bars.clear();
        titles.clear();
        return changes;
    }

    /** The UUID a Bedrock bar id becomes, which is the same one for as long as the bar lasts. */
    static UUID barIdOf(long bossUniqueEntityId) {
        return new UUID(BAR_NAMESPACE, bossUniqueEntityId);
    }

    /**
     * Bedrock's colour as Java's.
     *
     * <p>Its rebecca purple has no Java entry and becomes the purple beside it; its white is one
     * higher than Java's and is moved down onto it. Anything else is a colour neither edition
     * declares and is drawn purple rather than refused.
     */
    static int javaColour(int bedrockColour) {
        if (bedrockColour == BEDROCK_COLOUR_WHITE) {
            return JAVA_COLOUR_WHITE;
        }
        if (bedrockColour == BEDROCK_COLOUR_REBECCA_PURPLE) {
            return JAVA_COLOUR_PURPLE;
        }
        return bedrockColour >= 0 && bedrockColour < JAVA_COLOURS
                ? bedrockColour : JAVA_COLOUR_PURPLE;
    }

    /** Bedrock's overlay as Java's, which is the same five in the same order. */
    static int javaOverlay(int bedrockOverlay) {
        return bedrockOverlay >= 0 && bedrockOverlay < JAVA_OVERLAYS ? bedrockOverlay : 0;
    }

    private static float clampProgress(float progress) {
        if (!Float.isFinite(progress)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, progress));
    }

    private static Java776Text titleOf(String title) {
        String text = title == null ? "" : title;
        Matcher mob = MOB_NAME.matcher(text);
        if (mob.matches()) {
            String type = BedrockEntityTypes.javaIdentifier("minecraft:" + mob.group(1));
            if (type != null) {
                return Java776Text.translatable("entity." + type.replace(':', '.'), List.of());
            }
        }
        if (RAID.equals(text)) {
            return Java776Text.translatable("event.minecraft.raid", List.of());
        }
        return BedrockChatText.convert(text, "");
    }
}
