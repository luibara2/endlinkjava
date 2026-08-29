/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a click on a window actually moves, worked out from what the Java client says it will be.
 *
 * <p>Java and Bedrock describe an inventory click at opposite ends. Java says <em>what was
 * clicked</em> - this slot, this button, this kind of click - and leaves the rules to the server;
 * Bedrock says <em>what moves</em> - this many of that stack, out of here and into there. So a
 * translation has to turn one into the other, and the obvious way is to reimplement Java's rules:
 * {@code quickMoveStack} for a shift-click, the merge-then-fill of {@code moveItemStackTo}, the
 * half-stack rule of a right click, and a different set of all of them for every kind of window.
 *
 * <p><b>None of that is necessary, because the client has already done it and sends the answer.</b>
 * {@code MultiPlayerGameMode.handleInventoryMouseClick} snapshots the window, runs the click through
 * the menu's own code, and puts every slot that came out different into the packet beside what the
 * cursor ends up holding. So the packet carries the result, and what is left to do is to read it:
 * compare it against what this side believes the window holds, and the difference is a list of
 * moves. One piece of code then covers a shift-click, a number key, a drag, a double-click and an
 * ordinary pick-up, because the client applied its own rules to each of them before sending.
 *
 * <p>Nothing is created here. Every stack a slot gains has to be matched by the same item leaving
 * somewhere else in the same click, and an addition that cannot be paired refuses the whole click -
 * which is what makes reading the client's own claim safe: a client that asks for a diamond out of
 * nowhere is told no, and the backend, which validates every request anyway, is never asked.
 */
final class WindowClickPlan {
    /** The cursor, which is not a slot of any window but takes part in nearly every click. */
    static final int CURSOR = -1;
    /** Where a thrown stack goes, which is not a slot either. */
    static final int DROPPED = -2;

    /**
     * Where a craft's result comes from, which is no slot at all.
     *
     * <p>A move out of here is a recipe being made rather than a stack being carried: nothing was
     * ever in the result slot, and what comes out of it is created by the request that asks for it.
     * It is never produced by {@link #plan}, which only ever reads what a click moved - a craft is
     * recognised from the slot that was clicked and planned before the comparison is reached.
     */
    static final int CRAFTED = -3;

    /**
     * Wherever in the player's own slots a craft will fit, decided when the craft is sent rather
     * than when it is planned.
     *
     * <p>Shift-clicking a result crafts several times over, and each craft changes where the next
     * one can go: the slot the first one filled may be full by the third. So the destination of a
     * shift-craft is not a number a plan can carry.
     */
    static final int ANYWHERE = -4;

    private WindowClickPlan() {
    }

    /**
     * One stack as either side believes it: a Java item id and how many.
     *
     * <p>The item is named by its Java id because that is what both sides of the comparison have -
     * the client sends the id it believes is there, and this side holds the id it last drew.
     */
    record Stack(int itemId, int count) {
        static final Stack EMPTY = new Stack(0, 0);

        boolean isEmpty() {
            return count <= 0;
        }

        static Stack of(int itemId, int count) {
            return count <= 0 ? EMPTY : new Stack(itemId, count);
        }
    }

    /**
     * One move a click asks for: {@code count} of what is at {@code from} arrives at {@code to}.
     *
     * <p>A swap is a move that carries both ways at once, which is its own Bedrock action rather
     * than two moves - a stack cannot be put down where another one is standing.
     */
    record Move(int from, int to, int count, boolean swap) {
    }

    /**
     * What the click asks for, or the reason it cannot be honoured.
     *
     * <p>A refusal is not an error: it is a click this translation will not guess at, and the answer
     * to it is to send the window again so the client's own prediction is undone. The reason is
     * carried so the log can name what was refused rather than counting refusals.
     */
    record Plan(List<Move> moves, String refusal) {
        boolean refused() {
            return refusal != null;
        }

        static Plan of(List<Move> moves) {
            return new Plan(List.copyOf(moves), null);
        }

        static Plan refuse(String reason) {
            return new Plan(List.of(), reason);
        }
    }

    /**
     * Works out the moves that turn {@code before} into {@code after}.
     *
     * <p>Both maps are keyed by window slot, with {@link #CURSOR} for the cursor, and hold an entry
     * for every position the click touches - the caller reads {@code before} for exactly the
     * positions the client named. A position whose item changes outright counts as one stack leaving
     * and a different one arriving, which is what makes a swap fall out of the same comparison as a
     * partial pick-up.
     *
     * @param dropsAllowed whether a stack may leave the window without arriving anywhere, which is
     *                     true only for the clicks that really throw one: {@code THROW}, and a
     *                     pick-up outside the window
     */
    static Plan plan(Map<Integer, Stack> before, Map<Integer, Stack> after, boolean dropsAllowed) {
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(after, "after");
        List<Change> removals = new ArrayList<>();
        List<Change> additions = new ArrayList<>();
        for (Map.Entry<Integer, Stack> entry : after.entrySet()) {
            int position = entry.getKey();
            Stack now = entry.getValue();
            Stack was = before.getOrDefault(position, Stack.EMPTY);
            if (!was.isEmpty() && !now.isEmpty() && was.itemId() == now.itemId()) {
                if (now.count() > was.count()) {
                    additions.add(new Change(position, was.itemId(), now.count() - was.count()));
                } else if (now.count() < was.count()) {
                    removals.add(new Change(position, was.itemId(), was.count() - now.count()));
                }
                continue;
            }
            if (!was.isEmpty()) {
                removals.add(new Change(position, was.itemId(), was.count()));
            }
            if (!now.isEmpty()) {
                additions.add(new Change(position, now.itemId(), now.count()));
            }
        }
        List<Move> moves = new ArrayList<>();
        takeSwaps(removals, additions, moves);
        takeTransfers(removals, additions, moves);
        for (Change addition : additions) {
            if (addition.amount() > 0) {
                // An item arriving from nowhere. Nothing here will invent one, whether the client
                // asked out of a stale view or out of mischief.
                return Plan.refuse("a slot gained an item that left no other slot");
            }
        }
        for (Change removal : removals) {
            if (removal.amount() <= 0) {
                continue;
            }
            if (!dropsAllowed) {
                return Plan.refuse("a slot lost an item that arrived nowhere");
            }
            moves.add(new Move(removal.position(), DROPPED, removal.amount(), false));
        }
        return Plan.of(moves);
    }

    /**
     * Pairs the two halves of an exchange, which is one click on two different items.
     *
     * <p>An exchange looks like two removals and two additions until it is read as a pair: the item
     * that left the slot arrives on the cursor and the one that left the cursor arrives in the slot.
     * Reading it as four separate moves would put a stack down where another is standing, which no
     * container will accept.
     */
    private static void takeSwaps(List<Change> removals, List<Change> additions, List<Move> moves) {
        for (Change left : removals) {
            if (left.amount() <= 0) {
                continue;
            }
            Change arrivedElsewhere =
                    matchElsewhere(additions, left.itemId(), left.amount(), left.position());
            if (arrivedElsewhere == null) {
                continue;
            }
            Change right = removalAt(removals, arrivedElsewhere.position());
            if (right == null) {
                continue;
            }
            Change came = matchAt(additions, left.position(), right.itemId(), right.amount());
            if (came == null) {
                continue;
            }
            moves.add(new Move(left.position(), right.position(), left.amount(), true));
            arrivedElsewhere.take(arrivedElsewhere.amount());
            came.take(came.amount());
            left.take(left.amount());
            right.take(right.amount());
        }
    }

    /** Matches what each slot gained against what left another one, item for item. */
    private static void takeTransfers(
            List<Change> removals, List<Change> additions, List<Move> moves) {
        for (Change addition : additions) {
            for (Change removal : removals) {
                if (addition.amount() <= 0) {
                    break;
                }
                if (removal.amount() <= 0
                        || removal.itemId() != addition.itemId()
                        || removal.position() == addition.position()) {
                    continue;
                }
                int moved = Math.min(removal.amount(), addition.amount());
                moves.add(new Move(removal.position(), addition.position(), moved, false));
                removal.take(moved);
                addition.take(moved);
            }
        }
    }

    /** The same stack arriving at some other position, which is half of an exchange. */
    private static Change matchElsewhere(
            List<Change> changes, int itemId, int amount, int notAt) {
        for (Change change : changes) {
            if (change.amount() == amount && change.itemId() == itemId && change.position() != notAt) {
                return change;
            }
        }
        return null;
    }

    /** The stack arriving at one named position, which is the other half of an exchange. */
    private static Change matchAt(List<Change> changes, int position, int itemId, int amount) {
        for (Change change : changes) {
            if (change.position() == position && change.itemId() == itemId
                    && change.amount() == amount) {
                return change;
            }
        }
        return null;
    }

    /** What left one named position, if anything still unaccounted for did. */
    private static Change removalAt(List<Change> changes, int position) {
        for (Change change : changes) {
            if (change.position() == position && change.amount() > 0) {
                return change;
            }
        }
        return null;
    }

    /** How much of one item entered or left one position, counted down as it is accounted for. */
    private static final class Change {
        private final int position;
        private final int itemId;
        private int amount;

        Change(int position, int itemId, int amount) {
            this.position = position;
            this.itemId = itemId;
            this.amount = amount;
        }

        int position() {
            return position;
        }

        int itemId() {
            return itemId;
        }

        int amount() {
            return amount;
        }

        void take(int taken) {
            amount -= taken;
        }
    }

    /** A window's state as the planner compares it, built by the caller from either side's view. */
    static Map<Integer, Stack> positions() {
        return new LinkedHashMap<>();
    }
}
