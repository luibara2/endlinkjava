/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.Ability;
import org.cloudburstmc.protocol.bedrock.data.AbilityLayer;
import org.cloudburstmc.protocol.bedrock.data.GameType;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAbilitiesPacket;
import org.endstone.endlinkjava.protocol.latest.Java776Packets;

import java.util.List;
import java.util.Set;

/**
 * The game mode the backend has the player in, and what it lets them do.
 *
 * <p>The two editions say the same four things - a mode, whether the player may fly, whether they
 * are flying now, how fast - and neither the numbering nor the shape survives being passed through.
 *
 * <p><b>The game modes diverge at three.</b> Bedrock's own {@code GameType} is SURVIVAL, CREATIVE,
 * ADVENTURE, SURVIVAL_VIEWER, CREATIVE_VIEWER, DEFAULT, SPECTATOR - so its spectator is 6 - where
 * Java's is SURVIVAL, CREATIVE, ADVENTURE, SPECTATOR and stops at 3. Handing a Java client a 6 is
 * handing it a game mode it has no entry for, which is a packet it cannot decode rather than a
 * player drawn oddly, so nothing is passed through and every mode is named.
 *
 * <p><b>Bedrock's DEFAULT means the world's own mode, and Start Game states that too.</b> It is not
 * hypothetical and it is not rare: {@code survival} says {@code playerGameType=DEFAULT} and
 * {@code levelGameType=SURVIVAL} in the same packet, so a player whose own mode is DEFAULT is
 * resolved against the level's rather than guessed at. Only a level that is itself DEFAULT falls
 * back to survival, which is the answer the Java game gives when it has to pick one - its own
 * {@code GameType.DEFAULT_MODE} is survival, asked of the pinned 26.2 jar rather than assumed. The
 * two deprecated viewer modes are the spectator Bedrock had before it had a spectator, and are
 * mapped to it.
 *
 * <p><b>Bedrock's abilities are layers, not a set.</b> {@code UpdateAbilitiesPacket} carries a list
 * of {@link AbilityLayer}s - a base layer, and a spectator, commands, editor or loading-screen layer
 * over it - and what the player may do is all of them merged in the order they arrive, each layer
 * saying which abilities it decides ({@code abilitiesSet}) and what it decides them to be
 * ({@code abilityValues}). Reading the base layer alone is wrong for exactly the case this was
 * built for: a spectator's flight is granted by the layer above the base, not by the base.
 *
 * <p><b>The speeds cross unscaled.</b> An untouched player flies at {@code 0.05} and walks at
 * {@code 0.1} on both editions, which is what the pinned Java jar says its own {@code Abilities}
 * starts with. A layer's two float fields are read only when that layer says it decides them, so a
 * layer carrying a zero it never meant does not stop the player dead.
 *
 * <p><b>Whether the player may build reaches a Java client as the game mode.</b> Java's Player
 * Abilities has no field for it, so a survival player whose backend takes away both building and
 * mining is told adventure mode. The client then does not start on a block the backend refuses.
 */
final class BedrockAbilities {
    /**
     * A layer list longer than the layer types the format has is nonsense, and this is what is read
     * of one rather than however many a backend sends.
     */
    static final int MAX_LAYERS = 8;

    /** What the backend has the player able to do, as a Java client needs to be told it. */
    record State(int javaGameMode, int flags, float flyingSpeed, float walkingSpeed) {
    }

    private GameType gameType = GameType.SURVIVAL;
    private GameType levelGameType = GameType.SURVIVAL;
    private boolean abilitiesKnown;
    private boolean invulnerable;
    private boolean flying;
    private boolean mayFly;
    private boolean instabuild;
    private boolean handsOff;
    private float flyingSpeed = Java776Packets.DEFAULT_FLYING_SPEED;
    private float walkingSpeed = Java776Packets.DEFAULT_WALKING_SPEED;

    /**
     * The two modes Start Game states: the player's own, and the world's behind it.
     *
     * <p>The player's own is what the join carries, and dropping it is why a hub in adventure mode
     * was drawn as survival: the packet was read and this field of it was thrown away. The world's
     * is what a player whose own mode is {@code DEFAULT} means.
     *
     * @return true when the mode the Java client would be told changed
     */
    boolean applyStartGame(GameType playerType, GameType levelType) {
        int before = javaGameMode();
        levelGameType = levelType == null ? GameType.SURVIVAL : levelType;
        gameType = playerType == null ? GameType.SURVIVAL : playerType;
        return javaGameMode() != before;
    }

    /**
     * The backend putting the player in another mode, which is what {@code /gamemode} becomes.
     *
     * @return true when the mode the Java client would be told changed
     */
    boolean applyGameType(GameType type) {
        int before = javaGameMode();
        gameType = type == null ? GameType.SURVIVAL : type;
        return javaGameMode() != before;
    }

    /** The same, for the older packet that names the mode by its ordinal rather than by name. */
    boolean applyGameType(int gamemode) {
        return applyGameType(gameTypeOf(gamemode));
    }

    /**
     * The backend saying what the player may do, as the layers it decides it in.
     *
     * <p>A packet with no layers decides nothing and is left alone rather than read as a player
     * stripped of everything.
     *
     * @return true when anything the Java client would be told changed
     */
    boolean applyAbilities(UpdateAbilitiesPacket packet) {
        List<AbilityLayer> layers = packet.getAbilityLayers();
        if (layers == null || layers.isEmpty()) {
            return false;
        }
        boolean newInvulnerable = false;
        boolean newFlying = false;
        boolean newMayFly = false;
        boolean newInstabuild = false;
        boolean mayBuild = true;
        boolean mayMine = true;
        float newFlyingSpeed = Java776Packets.DEFAULT_FLYING_SPEED;
        float newWalkingSpeed = Java776Packets.DEFAULT_WALKING_SPEED;
        int read = 0;
        for (AbilityLayer layer : layers) {
            if (layer == null || ++read > MAX_LAYERS) {
                break;
            }
            Set<Ability> decided = layer.getAbilitiesSet();
            Set<Ability> values = layer.getAbilityValues();
            if (decided == null || values == null) {
                continue;
            }
            if (decided.contains(Ability.INVULNERABLE)) {
                newInvulnerable = values.contains(Ability.INVULNERABLE);
            }
            if (decided.contains(Ability.FLYING)) {
                newFlying = values.contains(Ability.FLYING);
            }
            if (decided.contains(Ability.MAY_FLY)) {
                newMayFly = values.contains(Ability.MAY_FLY);
            }
            if (decided.contains(Ability.INSTABUILD)) {
                newInstabuild = values.contains(Ability.INSTABUILD);
            }
            if (decided.contains(Ability.BUILD)) {
                mayBuild = values.contains(Ability.BUILD);
            }
            if (decided.contains(Ability.MINE)) {
                mayMine = values.contains(Ability.MINE);
            }
            if (decided.contains(Ability.FLY_SPEED)) {
                newFlyingSpeed = usableSpeed(
                        layer.getFlySpeed(), Java776Packets.DEFAULT_FLYING_SPEED);
            }
            if (decided.contains(Ability.WALK_SPEED)) {
                newWalkingSpeed = usableSpeed(
                        layer.getWalkSpeed(), Java776Packets.DEFAULT_WALKING_SPEED);
            }
        }
        boolean changed = !abilitiesKnown
                || newInvulnerable != invulnerable
                || newFlying != flying
                || newMayFly != mayFly
                || newInstabuild != instabuild
                || (!mayBuild && !mayMine) != handsOff
                || newFlyingSpeed != flyingSpeed
                || newWalkingSpeed != walkingSpeed;
        abilitiesKnown = true;
        invulnerable = newInvulnerable;
        flying = newFlying;
        mayFly = newMayFly;
        instabuild = newInstabuild;
        handsOff = !mayBuild && !mayMine;
        flyingSpeed = newFlyingSpeed;
        walkingSpeed = newWalkingSpeed;
        return changed;
    }

    /**
     * Forgets what the last backend said the player may do.
     *
     * <p>Called on Start Game, which is the one packet that only ever comes from a backend this
     * session has not spoken to before. The abilities a backend granted belong to that backend, the
     * same way its boss bars do: carried into the next world they are a player still flying because
     * the server they left let them.
     *
     * <p>The mode is not forgotten with them, because Start Game states it in the same breath.
     */
    void forgetAbilities() {
        abilitiesKnown = false;
        invulnerable = false;
        flying = false;
        mayFly = false;
        instabuild = false;
        handsOff = false;
        flyingSpeed = Java776Packets.DEFAULT_FLYING_SPEED;
        walkingSpeed = Java776Packets.DEFAULT_WALKING_SPEED;
    }

    /** Whether a backend has ever said what the player may do. */
    boolean abilitiesKnown() {
        return abilitiesKnown;
    }

    /** Whether the player is flying right now, which is what a toggle is measured against. */
    boolean flying() {
        return flying;
    }

    /** The Bedrock mode itself, for the log rather than for the wire. */
    GameType gameType() {
        return gameType;
    }

    /** The Java game mode the player is in, which the join and every respawn carry. */
    int javaGameMode() {
        int mode = javaGameMode(gameType == GameType.DEFAULT ? levelGameType : gameType);
        return handsOff && mode == Java776Packets.GAME_MODE_SURVIVAL
                ? Java776Packets.GAME_MODE_ADVENTURE : mode;
    }

    /** Everything a Java client has to be told, as one reading. */
    State state() {
        int flags = 0;
        if (invulnerable) {
            flags |= Java776Packets.ABILITY_INVULNERABLE;
        }
        if (flying) {
            flags |= Java776Packets.ABILITY_FLYING;
        }
        if (mayFly) {
            flags |= Java776Packets.ABILITY_MAY_FLY;
        }
        if (instabuild) {
            flags |= Java776Packets.ABILITY_INSTABUILD;
        }
        return new State(javaGameMode(), flags, flyingSpeed, walkingSpeed);
    }

    /**
     * Everything the backend last said, for one line of the log.
     *
     * <p>Worth having because the layer merge above is the part of this a capture settles and a
     * reading does not: which layer a real backend puts each ability in, and whether the speeds
     * really are the numbers the other edition uses.
     */
    static String describe(UpdateAbilitiesPacket packet) {
        StringBuilder line = new StringBuilder();
        line.append("uniqueEntityId=").append(packet.getUniqueEntityId())
                .append(" playerPermission=").append(packet.getPlayerPermission())
                .append(" commandPermission=").append(packet.getCommandPermission());
        List<AbilityLayer> layers = packet.getAbilityLayers();
        if (layers == null) {
            return line.append(" layers=none").toString();
        }
        for (AbilityLayer layer : layers) {
            if (layer == null) {
                continue;
            }
            line.append(" [").append(layer.getLayerType())
                    .append(" set=").append(layer.getAbilitiesSet())
                    .append(" values=").append(layer.getAbilityValues())
                    .append(" fly=").append(layer.getFlySpeed())
                    .append(" walk=").append(layer.getWalkSpeed())
                    .append(']');
        }
        return line.toString();
    }

    /** Bedrock's mode for one of its own ordinals, and survival for anything it does not name. */
    static GameType gameTypeOf(int gamemode) {
        GameType[] types = GameType.values();
        if (gamemode < 0 || gamemode >= types.length) {
            return GameType.SURVIVAL;
        }
        return types[gamemode];
    }

    /**
     * The Java mode for a Bedrock one.
     *
     * <p>Named rather than passed through, because the numbering only agrees for the first three.
     */
    @SuppressWarnings("deprecation")   // the two viewer modes, which a backend may still name
    static int javaGameMode(GameType type) {
        if (type == null) {
            return Java776Packets.GAME_MODE_SURVIVAL;
        }
        return switch (type) {
            case CREATIVE -> Java776Packets.GAME_MODE_CREATIVE;
            case ADVENTURE -> Java776Packets.GAME_MODE_ADVENTURE;
            case SPECTATOR, SURVIVAL_VIEWER, CREATIVE_VIEWER -> Java776Packets.GAME_MODE_SPECTATOR;
            // SURVIVAL, and a DEFAULT that even the level did not resolve: the Java game answers
            // the same question with survival.
            default -> Java776Packets.GAME_MODE_SURVIVAL;
        };
    }

    private static float usableSpeed(float speed, float fallback) {
        if (!Float.isFinite(speed) || speed < 0) {
            return fallback;
        }
        return speed;
    }
}
