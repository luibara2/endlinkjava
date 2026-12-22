/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.ScoreInfo;
import org.cloudburstmc.protocol.bedrock.packet.RemoveObjectivePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetDisplayObjectivePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetScorePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetScoreboardIdentityPacket;
import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;

/**
 * The scoreboard, held as a Java client needs to be told it rather than as the other edition sends
 * it.
 *
 * <p>The two editions agree on the shape - an objective, shown in one of three places, with a line
 * per scorer - and disagree on all three of the details that decide whether it looks the same.
 *
 * <p><b>An objective is declared by being shown.</b> Bedrock has no "create objective" packet at
 * all: {@code SetDisplayObjective} carries the objective's name, its title, its criteria and its
 * sort order, and putting it somewhere is what brings it into being. Java separates the two, and
 * refuses a score for an objective it has not been told about - so a line that arrives first is
 * held here until its objective does.
 *
 * <p><b>A line's identity is a number, not a name.</b> Bedrock names a scorer by a 64-bit
 * scoreboard id and carries the text beside it; Java's line <em>is</em> its owner string. Two hub
 * lines reading the same thing - two blank spacers, say - would collapse into one if the text were
 * used as the identity, so the id is what becomes the owner and the text is sent as the line's
 * display component. Where the scorer is a real player the owner is that player's own profile name
 * instead, because that is what the tab list and the below-name slot match against.
 *
 * <p><b>The sort order is the backend's to choose and Java's is fixed.</b> Bedrock sorts a sidebar
 * ascending or descending as the objective says; Java always draws the highest score at the top.
 * So an ascending objective is sent with its scores negated - which sorts identically - and each
 * line carries a fixed number format holding the real number, so what is drawn is still what the
 * backend said. A descending objective needs neither.
 */
final class BedrockScoreboard {
    /** Bedrock's {@code ObjectiveSortOrder}: lowest score at the top. */
    static final int SORT_ASCENDING = 0;

    /** Java's {@code DisplaySlot} ids. Everything past the third is a team colour. */
    static final int SLOT_LIST = 0;
    static final int SLOT_SIDEBAR = 1;
    static final int SLOT_BELOW_NAME = 2;

    /**
     * How many objectives and lines this will carry. A hub scoreboard is one objective and a dozen
     * lines; the caps are what stop a backend that never removes anything from growing this without
     * limit.
     */
    static final int MAX_OBJECTIVES = 32;
    static final int MAX_LINES = 512;

    /** What one backend scoreboard packet asks the Java client to do, in the order it must happen. */
    interface Change {
    }

    /** Declare an objective, or restate the title of one already declared. */
    record ObjectiveShown(String objectiveId, Java776Text title, boolean alreadyDeclared)
            implements Change {
    }

    /** Take an objective away. Java drops its lines with it. */
    record ObjectiveRemoved(String objectiveId) implements Change {
    }

    /** Put an objective in one of the three places a Java client draws one. */
    record ObjectiveDisplayed(int slot, String objectiveId) implements Change {
    }

    /**
     * One line.
     *
     * @param sortValue what the client sorts by, which is the real score negated for an ascending
     *                  objective
     * @param drawnValue the real number where it differs from {@code sortValue}, else null
     */
    record LineSet(
            String owner,
            String objectiveId,
            int sortValue,
            Java776Text display,
            Java776Text drawnValue
    ) implements Change {
    }

    /** Take one line away, from one objective or - when the id is null - from every objective. */
    record LineReset(String owner, String objectiveId) implements Change {
    }

    /** One objective as the other edition declared it. */
    private static final class Objective {
        private final String objectiveId;
        private Java776Text title;
        private int sortOrder;
        private boolean declared;

        private Objective(String objectiveId, Java776Text title, int sortOrder) {
            this.objectiveId = objectiveId;
            this.title = title;
            this.sortOrder = sortOrder;
        }
    }

    /** One scorer's line in one objective. */
    private record Line(String owner, String objectiveId, int score, Java776Text display) {
    }

    private final Map<String, Objective> objectives = new LinkedHashMap<>();
    /** Java display slot to the objective shown in it, so a re-join can be told the whole board. */
    private final Map<Integer, String> displayed = new LinkedHashMap<>();
    /** Keyed by the scoreboard id and the objective, which is what makes a line unique. */
    private final Map<String, Line> lines = new LinkedHashMap<>();
    /** A scoreboard id the backend has bound to an entity, from {@code SetScoreboardIdentity}. */
    private final Map<Long, Long> boundEntities = new LinkedHashMap<>();
    /** A unique entity id to the profile name the Java client knows that player by, or null. */
    private final LongFunction<String> playerNames;

    private final boolean numbersHidden;

    BedrockScoreboard(LongFunction<String> playerNames) {
        this(playerNames, false);
    }

    BedrockScoreboard(LongFunction<String> playerNames, boolean numbersHidden) {
        this.playerNames = playerNames;
        this.numbersHidden = numbersHidden;
    }

    /**
     * The other edition declaring an objective and showing it at once.
     *
     * <p>A backend that restates an objective it has already shown - which is how a hub changes a
     * title - must not re-declare it: Java clears an objective's lines when it is added again.
     */
    List<Change> apply(SetDisplayObjectivePacket packet) {
        String objectiveId = packet.getObjectiveId();
        int slot = javaSlot(packet.getDisplaySlot());
        if (slot < 0) {
            return List.of();
        }
        if (objectiveId == null || objectiveId.isEmpty()) {
            return displayed.remove(slot) == null
                    ? List.of() : List.of(new ObjectiveDisplayed(slot, ""));
        }
        Java776Text title = BedrockChatText.convert(text(packet.getDisplayName()), null);
        Objective objective = objectives.get(objectiveId);
        if (objective == null) {
            if (objectives.size() >= MAX_OBJECTIVES) {
                return List.of();
            }
            objective = new Objective(objectiveId, title, packet.getSortOrder());
            objectives.put(objectiveId, objective);
        }
        boolean sortOrderChanged = objective.sortOrder != packet.getSortOrder();
        boolean firstDeclaration = !objective.declared;
        boolean numbersChanged = numbersHidden
                && (slot == SLOT_SIDEBAR) != objectiveId.equals(displayed.get(SLOT_SIDEBAR));
        displayed.put(slot, objectiveId);
        objective.title = title;
        objective.sortOrder = packet.getSortOrder();
        objective.declared = true;

        List<Change> changes = new ArrayList<>();
        changes.add(new ObjectiveShown(objectiveId, title, !firstDeclaration));
        if (firstDeclaration || sortOrderChanged || numbersChanged) {
            // Lines held while the objective did not exist, and lines whose sort key the new order
            // has just changed. Java drops nothing here, so restating a line is enough.
            for (Line line : lines.values()) {
                if (line.objectiveId.equals(objectiveId)) {
                    changes.add(lineSet(objective, line));
                }
            }
        }
        changes.add(new ObjectiveDisplayed(slot, objectiveId));
        return changes;
    }

    /** The other edition taking an objective away. */
    List<Change> apply(RemoveObjectivePacket packet) {
        String objectiveId = packet.getObjectiveId();
        if (objectiveId == null || objectives.remove(objectiveId) == null) {
            return List.of();
        }
        lines.entrySet().removeIf(entry -> entry.getValue().objectiveId.equals(objectiveId));
        displayed.values().removeIf(objectiveId::equals);
        return List.of(new ObjectiveRemoved(objectiveId));
    }

    /**
     * Lines set and lines taken away.
     *
     * <p>Since v2168 a removal is not the packet's own action but a scorer type of its own -
     * {@code INVALID} - carried per entry, so one packet can set some lines and remove others.
     */
    List<Change> apply(SetScorePacket packet) {
        if (packet.getInfos() == null || packet.getInfos().isEmpty()) {
            return List.of();
        }
        List<Change> changes = new ArrayList<>();
        for (ScoreInfo info : packet.getInfos()) {
            if (info == null) {
                continue;
            }
            if (info.getType() == ScoreInfo.ScorerType.INVALID) {
                removeLines(info, changes);
            } else {
                setLine(info, changes);
            }
        }
        return changes;
    }

    /**
     * The backend binding scoreboard ids to entities.
     *
     * <p>Nothing is drawn by this on its own; it is what lets a later score for that id be given the
     * player's own name as its owner, which is what the tab list and below-name slots match against.
     */
    void apply(SetScoreboardIdentityPacket packet) {
        if (packet.getEntries() == null) {
            return;
        }
        for (SetScoreboardIdentityPacket.Entry entry : packet.getEntries()) {
            if (entry == null) {
                continue;
            }
            if (packet.getAction() == SetScoreboardIdentityPacket.Action.REMOVE) {
                boundEntities.remove(entry.getScoreboardId());
            } else if (boundEntities.size() < MAX_LINES) {
                boundEntities.put(entry.getScoreboardId(), entry.getPlayerId());
            }
        }
    }

    /** The whole board, for a Java client that was not there when any of it was said. */
    List<Change> snapshot() {
        List<Change> changes = new ArrayList<>();
        for (Objective objective : objectives.values()) {
            if (!objective.declared) {
                continue;
            }
            changes.add(new ObjectiveShown(objective.objectiveId, objective.title, false));
            for (Line line : lines.values()) {
                if (line.objectiveId.equals(objective.objectiveId)) {
                    changes.add(lineSet(objective, line));
                }
            }
        }
        for (Map.Entry<Integer, String> entry : displayed.entrySet()) {
            changes.add(new ObjectiveDisplayed(entry.getKey(), entry.getValue()));
        }
        return changes;
    }

    /** Everything shown, taken away, for a player who has just been moved to another backend. */
    List<Change> clear() {
        List<Change> changes = new ArrayList<>();
        for (Objective objective : objectives.values()) {
            if (objective.declared) {
                changes.add(new ObjectiveRemoved(objective.objectiveId));
            }
        }
        objectives.clear();
        displayed.clear();
        lines.clear();
        boundEntities.clear();
        return changes;
    }

    boolean isEmpty() {
        return objectives.isEmpty() && lines.isEmpty();
    }

    private void setLine(ScoreInfo info, List<Change> changes) {
        String objectiveId = info.getObjectiveId();
        if (objectiveId == null || objectiveId.isEmpty()) {
            return;
        }
        String key = key(info.getScoreboardId(), objectiveId);
        if (!lines.containsKey(key) && lines.size() >= MAX_LINES) {
            return;
        }
        Line line = new Line(
                owner(info),
                objectiveId,
                info.getScore(),
                BedrockChatText.convert(displayText(info), null));
        lines.put(key, line);
        Objective objective = objectives.get(objectiveId);
        if (objective == null || !objective.declared) {
            // Held until the objective is declared; Java refuses a score for one it does not know.
            return;
        }
        changes.add(lineSet(objective, line));
    }

    /**
     * A removal, which names a scoreboard id and may or may not name an objective.
     *
     * <p>With no objective named it means every objective at once, which is exactly Java's own reset
     * with no objective - but the owner still has to be worked out, and that is only known from a
     * line already held.
     */
    private void removeLines(ScoreInfo info, List<Change> changes) {
        String objectiveId = info.getObjectiveId();
        boolean everyObjective = objectiveId == null || objectiveId.isEmpty();
        String owner = null;
        List<String> removed = new ArrayList<>();
        for (Map.Entry<String, Line> entry : lines.entrySet()) {
            Line line = entry.getValue();
            if (!entry.getKey().equals(key(info.getScoreboardId(), line.objectiveId))) {
                continue;
            }
            if (!everyObjective && !line.objectiveId.equals(objectiveId)) {
                continue;
            }
            owner = line.owner;
            removed.add(entry.getKey());
        }
        for (String key : removed) {
            lines.remove(key);
        }
        if (owner == null) {
            return;
        }
        changes.add(new LineReset(owner, everyObjective ? null : objectiveId));
    }

    private LineSet lineSet(Objective objective, Line line) {
        boolean ascending = objective.sortOrder == SORT_ASCENDING;
        // Negating is what makes Java's fixed descending order agree with an ascending one. The real
        // number is then drawn by a fixed format, so the sort key never reaches the screen.
        int sortValue = ascending ? negate(line.score) : line.score;
        if (numbersHidden && objective.objectiveId.equals(displayed.get(SLOT_SIDEBAR))) {
            return new LineSet(line.owner, line.objectiveId, sortValue, line.display, Java776Text.literal(""));
        }
        Java776Text drawnValue = ascending ? Java776Text.literal(Integer.toString(line.score)) : null;
        return new LineSet(line.owner, line.objectiveId, sortValue, line.display, drawnValue);
    }

    /** {@code -Integer.MIN_VALUE} is itself, so the one score that cannot be negated is clamped. */
    private static int negate(int score) {
        return score == Integer.MIN_VALUE ? Integer.MAX_VALUE : -score;
    }

    /**
     * The Java owner string for one scorer.
     *
     * <p>A real player is owned by their own profile name, which is what the tab list and the
     * below-name slot match against. Anything else - a fake player, an entity this side never drew -
     * is owned by its scoreboard id, which is unique by construction and never drawn, because the
     * line carries its text as a display component instead.
     */
    private String owner(ScoreInfo info) {
        long entityId = entityOf(info);
        if (entityId != 0) {
            String name = playerNames.apply(entityId);
            if (name != null) {
                return name;
            }
        }
        return SYNTHETIC_OWNER + info.getScoreboardId();
    }

    /**
     * What a line owned by nobody is addressed to, before its scoreboard id.
     *
     * <p>Not {@code #}: a Java client hides every sidebar line whose owner begins with one -
     * {@code PlayerScoreEntry.isHidden} is that test and nothing else - which is how a datapack
     * keeps a working value off the screen. A whole board sent that way arrives, is accepted, and
     * draws its title over six lines of nothing. The character only has to be one no Java profile
     * name can hold, and {@code $} is outside that alphabet as surely as {@code #} is.
     */
    private static final String SYNTHETIC_OWNER = "$";

    /** The text a line draws: a fake player's own name, and a real player's gamertag. */
    private String displayText(ScoreInfo info) {
        if (info.getType() == ScoreInfo.ScorerType.FAKE) {
            return info.getName() == null ? "" : info.getName();
        }
        long entityId = entityOf(info);
        String name = entityId == 0 ? null : playerNames.apply(entityId);
        return name == null ? "" : name;
    }

    /**
     * Which entity this line belongs to, or zero for none.
     *
     * <p>A player or entity line names it outright. A fake one does not, but the backend may still
     * have bound its scoreboard id to an entity in a {@code SetScoreboardIdentity} of its own.
     */
    private long entityOf(ScoreInfo info) {
        if (info.getType() == ScoreInfo.ScorerType.PLAYER
                || info.getType() == ScoreInfo.ScorerType.ENTITY) {
            return info.getEntityId();
        }
        return boundEntities.getOrDefault(info.getScoreboardId(), 0L);
    }

    private static String key(long scoreboardId, String objectiveId) {
        return scoreboardId + " " + objectiveId;
    }

    private static String text(CharSequence value) {
        return value == null ? "" : value.toString();
    }

    /** Bedrock names its three display slots; Java numbers them. */
    private static int javaSlot(String bedrockSlot) {
        if (bedrockSlot == null) {
            return -1;
        }
        return switch (bedrockSlot) {
            case "list" -> SLOT_LIST;
            case "sidebar" -> SLOT_SIDEBAR;
            case "belowname" -> SLOT_BELOW_NAME;
            default -> -1;
        };
    }
}
