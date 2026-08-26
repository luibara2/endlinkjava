/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.GameRuleData;
import org.cloudburstmc.protocol.bedrock.data.clock.InitializeRegistryData;
import org.cloudburstmc.protocol.bedrock.data.clock.SyncStateData;
import org.cloudburstmc.protocol.bedrock.data.clock.SyncWorldClockStateData;
import org.cloudburstmc.protocol.bedrock.data.clock.SyncWorldClocksPayload;
import org.cloudburstmc.protocol.bedrock.data.clock.WorldClockData;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.WorldClock;
import org.endstone.endlinkjava.protocol.latest.Java776ConfigurationCatalog;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * What time it is, translated between two editions that happen to model it the same way.
 *
 * <p>A Java client runs its own clock forward from whatever it was last told, so a client that is
 * never told anything starts at zero and watches night fall on a server where it is permanently
 * noon. That is the whole fault: the time was never sent, not sent wrongly.
 *
 * <p>Both editions have just been rebuilt around the same idea - a world has several named clocks
 * rather than one number - so the translation is nearly a rename. Bedrock's
 * {@code SyncWorldClocksPacket} carries a clock's name, its time and whether it is paused; Java's
 * {@code set_time} carries the same clock as a registry entry, its total ticks and the <em>rate</em>
 * it advances at. A paused Bedrock clock is a Java clock with a rate of zero, and that is what an
 * always-day server needs the Java client to be told, because a client given the hour but not the
 * rate simply walks on from it.
 *
 * <p>Bedrock names its clocks bare - {@code overworld} - where Java namespaces them, and Bedrock
 * numbers them per session while Java numbers them by their place in {@code minecraft:world_clock}.
 * Bedrock's own numbering is remembered here because a later state update names the clock by that
 * number and by nothing else.
 */
final class BedrockWorldClocks {
    /** The Java registry whose order gives each clock the number a Java client knows it by. */
    private static final String CLOCK_REGISTRY = "minecraft:world_clock";
    /** A running clock advances one tick per tick, which is what a rate of one means. */
    private static final float RUNNING = 1.0F;
    private static final float STOPPED = 0.0F;
    /**
     * The most clocks that will be remembered. Vanilla has two and this is not a place a backend
     * should be able to grow memory from.
     */
    private static final int MAX_CLOCKS = 32;
    /** The Bedrock game rule that says whether the sun moves at all. */
    private static final String DAYLIGHT_CYCLE = "dodaylightcycle";
    /** A whole Bedrock day, which is what a stopped-cycle time has to be inside to be one. */
    private static final int TICKS_IN_A_DAY = 24_000;

    private final Java776ConfigurationCatalog catalog;
    /** Bedrock's own clock id to the Java registry index it means. */
    private final Map<Long, Integer> registryIndices = new LinkedHashMap<>();
    /** The last state of each clock, by Java registry index, so a full set can always be sent. */
    private final Map<Integer, Known> state = new LinkedHashMap<>();
    /**
     * Whether the sun moves, from the backend's own game rule, or null while it has not said.
     *
     * <p>It overrules the clocks: a server with the cycle switched off has clocks that do not
     * advance, whatever a clock packet happens to say about being paused, and this hub's clock
     * says it is running while its sun stands still.
     */
    private Boolean daylightCycle;
    /** Whether the last time seen came from the clocks rather than from Start Game. */
    private boolean clocksSeen;

    BedrockWorldClocks(Java776ConfigurationCatalog catalog) {
        this.catalog = catalog;
    }

    /**
     * Takes one {@code SyncWorldClocksPacket} payload.
     *
     * @return every clock as the Java client should now be told them, or empty when the payload
     *         changed nothing this translates - a time marker, say, which Java has no counterpart for
     */
    List<WorldClock> apply(SyncWorldClocksPayload payload) {
        boolean changed = false;
        clocksSeen = true;
        if (payload instanceof InitializeRegistryData registry) {
            for (WorldClockData clock : registry.getClockData()) {
                changed |= learn(clock.getId(), clock.getName(), clock.getTime(), clock.isPaused());
            }
        } else if (payload instanceof SyncStateData sync) {
            for (SyncWorldClockStateData clock : sync.getClockData()) {
                changed |= update(clock.getClockId(), clock.getTime(), clock.isPaused());
            }
        }
        return changed ? snapshot() : List.of();
    }

    /**
     * One clock as the backend describes it, which is not quite what the Java client is told: the
     * rate it is sent at also depends on the daylight game rule, and a clock stopped by that rule
     * has to remember that it is not paused in its own right or it would never start again.
     */
    private record Known(int registryIndex, long totalTicks, boolean paused) {
    }

    /** The game time to send beside the clocks: the overworld's own, which is what drives the sky. */
    long gameTime() {
        Known overworld = state.get(registryIndex("minecraft:overworld").orElse(-1));
        if (overworld != null) {
            return overworld.totalTicks();
        }
        return state.values().stream().findFirst().map(Known::totalTicks).orElse(0L);
    }

    /** Every clock as the Java client should be told it, rate and all. */
    List<WorldClock> snapshot() {
        List<WorldClock> clocks = new ArrayList<>(state.size());
        for (Known clock : state.values()) {
            clocks.add(new WorldClock(clock.registryIndex(), clock.totalTicks(), 0.0F,
                    rate(clock.paused())));
        }
        return List.copyOf(clocks);
    }

    /** Whether anything has been learned at all, so a join does not send an empty clock set. */
    boolean isEmpty() {
        return state.isEmpty();
    }

    /**
     * What Start Game says about the time, which is the earliest and often the only statement of
     * it a backend makes.
     *
     * <p>{@code dayCycleStopTime} is the hour a stopped sun stands at. It is only meaningful
     * inside a day - a backend whose cycle runs puts a value outside one there - so it is taken
     * only when the game rule agrees that the cycle is off.
     *
     * @return every clock as the Java client should now be told them, or empty when nothing changed
     */
    List<WorldClock> applyStartGame(int dayCycleStopTime, List<GameRuleData<?>> gameRules) {
        boolean changed = readDaylightCycle(gameRules);
        if (Boolean.FALSE.equals(daylightCycle)
                && dayCycleStopTime >= 0 && dayCycleStopTime < TICKS_IN_A_DAY
                && !clocksSeen) {
            OptionalInt overworld = registryIndex("minecraft:overworld");
            if (overworld.isPresent()) {
                changed |= store(overworld.getAsInt(), dayCycleStopTime, true);
            }
        }
        return changed ? snapshot() : List.of();
    }

    /**
     * A later change to the game rules.
     *
     * @return every clock as the Java client should now be told them, or empty when nothing changed
     */
    List<WorldClock> applyGameRules(List<GameRuleData<?>> gameRules) {
        return readDaylightCycle(gameRules) ? snapshot() : List.of();
    }

    /** Whether the daylight rule is now different, in which case every clock's rate changed. */
    private boolean readDaylightCycle(List<GameRuleData<?>> gameRules) {
        if (gameRules == null) {
            return false;
        }
        for (GameRuleData<?> rule : gameRules) {
            if (rule == null || !DAYLIGHT_CYCLE.equalsIgnoreCase(rule.getName())
                    || !(rule.getValue() instanceof Boolean value)) {
                continue;
            }
            if (value.equals(daylightCycle)) {
                return false;
            }
            daylightCycle = value;
            // Every clock's rate is computed against this rule, so all of them just changed - or
            // none did, when none is known yet and there is nothing to tell the client.
            return !state.isEmpty();
        }
        return false;
    }

    /** A clock runs only when it is not paused and the backend's own daylight rule allows it. */
    private float rate(boolean paused) {
        return paused || Boolean.FALSE.equals(daylightCycle) ? STOPPED : RUNNING;
    }

    private boolean learn(long bedrockId, String name, int time, boolean paused) {
        OptionalInt index = registryIndex(javaName(name));
        if (index.isEmpty()) {
            return false;
        }
        if (registryIndices.size() >= MAX_CLOCKS && !registryIndices.containsKey(bedrockId)) {
            return false;
        }
        registryIndices.put(bedrockId, index.getAsInt());
        return store(index.getAsInt(), time, paused);
    }

    private boolean update(long bedrockId, int time, boolean paused) {
        Integer index = registryIndices.get(bedrockId);
        return index != null && store(index, time, paused);
    }

    private boolean store(int registryIndex, int time, boolean paused) {
        // Bedrock's time is an int and a long-lived world can carry it past what a signed int holds,
        // which arrives here negative. A negative total is not a time a Java client will take.
        Known clock = new Known(registryIndex, Integer.toUnsignedLong(time), paused);
        return !clock.equals(state.put(registryIndex, clock));
    }

    /** Bedrock names a clock bare; Java namespaces it. */
    private static String javaName(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        return name.indexOf(':') >= 0 ? name : "minecraft:" + name;
    }

    private OptionalInt registryIndex(String javaName) {
        if (javaName.isEmpty()) {
            return OptionalInt.empty();
        }
        return catalog.entryIndex(CLOCK_REGISTRY, javaName);
    }
}
