/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;

/**
 * What the other edition's entities are called on this side, and where they were last seen.
 *
 * <p>Three things have to be held for an entity to cross over at all.
 *
 * <p>The first is its name. Bedrock gives an entity two 64-bit ids - a runtime id, which its
 * movement packets carry, and a unique id, which its removal carries - and Java gives it one 32-bit
 * id. So both are mapped onto one Java id, and an entity that arrives twice keeps the id it already
 * had rather than being drawn twice.
 *
 * <p>The second is where it is. Bedrock's delta movement names only the axes that changed and leaves
 * the client to remember the rest, so the rest has to be remembered here; Java's position sync is
 * absolute and has to be told all three every time.
 *
 * <p>The third is the height. Bedrock anchors a player at its eyes and Java at its feet, the same
 * {@code MOVE-011} offset the local player already crosses, so every position is held here in Java's
 * own terms and converted once, on the way in.
 */
final class BedrockEntityTracker {
    /** Java's equipment slots: hands, feet, legs, chest, head, body and saddle. */
    static final int EQUIPMENT_SLOTS = 8;

    /**
     * How many of the other edition's entities may be drawn at once. A hub plaza runs to dozens; the
     * cap is what stops a backend that never removes anything from growing this without limit.
     */
    static final int MAX_ENTITIES = 512;

    /** No extra entities are needed for a name that is one line, which is nearly all of them. */
    static final int[] NO_NAME_LINES = new int[0];

    private final Map<Long, Tracked> byRuntimeId = new HashMap<>();
    private final Map<Long, Tracked> byUniqueId = new HashMap<>();
    private final Set<Tracked> hooks = new LinkedHashSet<>();
    private int nextEntityId;

    /** @param localEntityId the Java entity id of the player themself, which nothing else may be given */
    BedrockEntityTracker(int localEntityId) {
        this.nextEntityId = localEntityId + 1;
    }

    /** One entity of the other edition, in the terms this side draws it in. */
    static final class Tracked {
        private final int entityId;
        private final long runtimeEntityId;
        private final UUID entityUuid;
        private final int entityType;
        private final String javaIdentifier;
        private long uniqueEntityId;
        private Body body = new Body();
        private final BedState bed = new BedState();
        private BedrockEntityAppearance appearance = BedrockEntityAppearance.NOTHING;
        private String backendIdentifier;
        private String bedrockType;
        private final BedrockMobLooks looks = new BedrockMobLooks();
        private boolean textDisplay;
        private String itemDisplayModel;
        private float itemDisplayScale = 1.0F;
        private int[] nameLines = NO_NAME_LINES;
        /**
         * The box a player can point at, drawn beside this one, or -1 for an entity that needs none.
         *
         * <p>Only a display-drawn entity does. A display has no interaction shape of its own, so
         * without one of these a backend's shopkeeper is a shopkeeper nobody can click.
         */
        private int interactionEntityId = -1;
        private float interactionWidth;
        private float interactionHeight;
        /**
         * Whether this entity is drawn as a box and nothing else.
         *
         * <p>That is the translation of something whose own pack gives it no body but which a player
         * can still tap - an invisible click target on Bedrock is one on Java. The box is the entity
         * itself rather than one beside it, so its size lives in the two fields above and
         * {@link #interactionEntityId} stays unset.
         */
        private boolean boxOnly;
        private int itemCount;
        private ItemStack droppedStack;
        private BedrockPaintings.Hung painting;
        private Long hookOwner;
        private long biteEndsAtNanos;
        private boolean biting;
        private EntityEventType fishSign;
        private float fishX;
        private float fishZ;
        private float fishAngle;
        private double x;
        private double y;
        private double z;
        private float yaw;
        private float pitch;
        private float headYaw;
        private boolean onGround;
        /**
         * What it holds and wears, by Java's {@code EquipmentSlot} ordinal, as the backend last said.
         *
         * <p>Kept as the Bedrock item rather than the Java one so a rejoin translates it again, and
         * held at all because the backend says it once - at the spawn, or when it changes - while a
         * Java client that joins later, or respawns, has to be told again.
         */
        private final org.cloudburstmc.protocol.bedrock.data.inventory.ItemData[] equipment =
                new org.cloudburstmc.protocol.bedrock.data.inventory.ItemData[EQUIPMENT_SLOTS];

        private Tracked(int entityId, long runtimeEntityId, UUID entityUuid, int entityType,
                String javaIdentifier) {
            this.entityId = entityId;
            this.runtimeEntityId = runtimeEntityId;
            this.entityUuid = entityUuid;
            this.entityType = entityType;
            this.javaIdentifier = javaIdentifier;
        }

        int entityId() {
            return entityId;
        }

        String bedrockType() {
            return bedrockType;
        }

        void setBedrockType(String type) {
            bedrockType = type;
        }

        BedrockMobLooks looks() {
            return looks;
        }

        long uniqueEntityId() {
            return uniqueEntityId;
        }

        Body body() {
            return body;
        }

        void redraw() {
            Body fresh = new Body();
            fresh.speed = body.speed;
            fresh.jumpStrength = body.jumpStrength;
            body = fresh;
        }

        /** What is in one equipment slot, or null for nothing. */
        org.cloudburstmc.protocol.bedrock.data.inventory.ItemData equipment(int slot) {
            return equipment[slot];
        }

        /** Puts an item in a slot, and answers whether that changed anything. */
        boolean equip(int slot, org.cloudburstmc.protocol.bedrock.data.inventory.ItemData item) {
            org.cloudburstmc.protocol.bedrock.data.inventory.ItemData held =
                    item == null || item.isNull() ? null : item;
            if (java.util.Objects.equals(equipment[slot], held)) {
                return false;
            }
            equipment[slot] = held;
            return true;
        }

        /** The clickable box drawn beside this entity, or -1 for one that has none. */
        int interactionEntityId() {
            return interactionEntityId;
        }

        float interactionWidth() {
            return interactionWidth;
        }

        float interactionHeight() {
            return interactionHeight;
        }

        /**
         * The property values the backend has given this entity, by name, as of its last word.
         *
         * <p>What a rig's parts and a glyph line's characters are chosen by. Kept here because
         * values arrive as deltas, a few at a time, and the choice needs all of them.
         */
        private final Map<String, Number> properties = new HashMap<>();

        /** The extra displays standing on this one's spot, one per part a property chose. */
        private int[] partIds = new int[0];
        private String[] partModels = new String[0];

        /** How this entity's text is read out of its properties, or null for one that has none. */
        private EndlinkJavaContent.TextSpec textSpec;

        BedState bed() {
            return bed;
        }

        Map<String, Number> properties() {
            return properties;
        }

        int[] partIds() {
            return partIds;
        }

        String[] partModels() {
            return partModels;
        }

        void setParts(int[] ids, String[] models) {
            this.partIds = ids;
            this.partModels = models;
        }

        EndlinkJavaContent.TextSpec textSpec() {
            return textSpec;
        }

        void setTextSpec(EndlinkJavaContent.TextSpec spec) {
            this.textSpec = spec;
        }

        /** Whether this is drawn as a box and nothing else, which has no appearance to send. */
        boolean isBoxOnly() {
            return boxOnly;
        }

        /** Draw this entity as a box of this size and nothing else. */
        void setBoxOnly(float width, float height) {
            this.boxOnly = true;
            this.interactionWidth = width;
            this.interactionHeight = height;
        }

        /** Give this entity a box a player can point at, of the size its model occupies. */
        void setInteraction(int entityId, float width, float height) {
            this.interactionEntityId = entityId;
            this.interactionWidth = width;
            this.interactionHeight = height;
        }

        boolean nameOnBox() {
            return itemDisplayModel != null && interactionEntityId >= 0;
        }

        /** The backend's own id for this entity, which is what its later packets name it by. */
        long runtimeEntityId() {
            return runtimeEntityId;
        }

        UUID entityUuid() {
            return entityUuid;
        }

        /** The Java entity type this is drawn as. */
        int entityType() {
            return entityType;
        }

        /**
         * The Java identifier this is drawn as, which is what names its voice.
         *
         * <p>The numeric type is what the spawn packet carries and the identifier is what
         * {@link JavaEntitySounds} is keyed by, and there is no way back from one to the other: the
         * generated catalog resolves a name to a number and never the other way. So the name is kept
         * beside the number rather than recovered from it.
         */
        String javaIdentifier() {
            return javaIdentifier;
        }

        /**
         * How many are in the stack, for an item entity, and zero for anything that is not one.
         *
         * <p>Picking a stack up tells the client how many were taken so that it can shrink what is
         * left, and the count is only ever known here at the moment the stack was drawn.
         */
        int itemCount() {
            return itemCount;
        }

        ItemStack droppedStack() {
            return droppedStack;
        }

        void setDroppedStack(ItemStack stack) {
            droppedStack = stack;
            setItemCount(stack.count());
        }

        void setItemCount(int itemCount) {
            this.itemCount = Math.max(0, itemCount);
        }

        /**
         * What the backend has said this entity looks like, as of its last word on the subject.
         *
         * <p>Bedrock's entity data is a delta - one packet carries a name and nothing else, the next
         * carries a flag and nothing else - so what a Java client should be shown is the accumulation
         * rather than any single packet, and the accumulation has to live somewhere.
         */
        BedrockEntityAppearance appearance() {
            return appearance;
        }

        /** Folds a newer packet into what is known, and answers what is known afterwards. */
        BedrockEntityAppearance updateAppearance(BedrockEntityAppearance newer) {
            appearance = appearance.merge(newer);
            return appearance;
        }

        /**
         * The backend's own name for this kind of entity, or null for one both editions share.
         *
         * <p>Only set for a stand-in. It is what a log line and a mapping file need: the operator
         * has to be told which of their own entities is being drawn as something else.
         */
        String backendIdentifier() {
            return backendIdentifier;
        }

        void setBackendIdentifier(String identifier) {
            this.backendIdentifier = identifier;
        }

        /**
         * The Java entities that carry this one's name tag above its first line, top line last.
         *
         * <p>A Java name tag is one line. Nothing about the font or a resource pack changes that -
         * the renderer never splits, so a line break in a name arrives as the glyph a font has for a
         * character that is not printable, which is a small box. A backend that writes three lines
         * of floating text therefore needs three Java entities, and these are the two extra ones.
         *
         * <p>They are this side's own scaffolding rather than anything the backend spawned: they
         * carry a line each, they are invisible, and they stand a name tag's height apart above the
         * body, which carries the last line itself.
         */
        int[] nameLines() {
            return nameLines;
        }

        void setNameLines(int[] entityIds) {
            this.nameLines = entityIds == null ? NO_NAME_LINES : entityIds;
        }

        /** Whether this is drawn as Java's text display, which is furnished differently. */
        boolean isTextDisplay() {
            return textDisplay;
        }

        /** The item model this entity is drawn as, or null when it is not a Java item display. */
        BedrockPaintings.Hung painting() {
            return painting;
        }

        void setPainting(BedrockPaintings.Hung hung) {
            painting = hung;
        }

        Long hookOwner() {
            return hookOwner;
        }

        void fishSign(EntityEventType sign) {
            fishSign = sign;
        }

        EntityEventType takeFishSign(Float x, Float z, Float angle) {
            fishX = x == null ? fishX : x;
            fishZ = z == null ? fishZ : z;
            fishAngle = angle == null ? fishAngle : angle;
            EntityEventType sign = fishSign;
            fishSign = null;
            return sign;
        }

        float fishX() {
            return fishX;
        }

        float fishZ() {
            return fishZ;
        }

        float fishAngle() {
            return fishAngle;
        }

        void bite(long endsAtNanos) {
            biting = true;
            biteEndsAtNanos = endsAtNanos;
        }

        boolean biteEnded(long nowNanos) {
            if (!biting || nowNanos - biteEndsAtNanos < 0) {
                return false;
            }
            biting = false;
            return true;
        }

        String itemDisplayModel() {
            return itemDisplayModel;
        }

        /** How large that model is drawn, which is one unless the operator scaled it. */
        float itemDisplayScale() {
            return itemDisplayScale;
        }

        void setItemDisplay(String model, float scale) {
            this.itemDisplayModel = model;
            this.itemDisplayScale = scale;
        }

        void setTextDisplay(boolean value) {
            this.textDisplay = value;
        }

        double x() {
            return x;
        }

        double y() {
            return y;
        }

        double z() {
            return z;
        }

        float yaw() {
            return yaw;
        }

        float pitch() {
            return pitch;
        }

        float headYaw() {
            return headYaw;
        }

        boolean onGround() {
            return onGround;
        }
    }

    static final class Body {
        float scale = 1.0F;
        boolean baby;
        boolean saddled;
        boolean flower;
        final Map<Integer, org.endstone.endlinkjava.protocol.latest.EntityField> looks = new HashMap<>();
        float speed = -1F;
        float jumpStrength = -1F;
    }

    /**
     * Names a newly arrived entity, or answers null when it is already known or the cap is reached.
     *
     * @param feetY the entity's position in Java's terms, its feet rather than its eyes
     */
    Tracked spawn(
            long runtimeEntityId,
            long uniqueEntityId,
            UUID entityUuid,
            double x,
            double feetY,
            double z,
            float yaw,
            float pitch,
            float headYaw,
            int entityType,
            String javaIdentifier
    ) {
        if (byRuntimeId.containsKey(runtimeEntityId) || byUniqueId.containsKey(uniqueEntityId)) {
            return null;
        }
        if (byRuntimeId.size() >= MAX_ENTITIES || nextEntityId == Integer.MAX_VALUE) {
            return null;
        }
        Tracked tracked =
                new Tracked(nextEntityId++, runtimeEntityId, entityUuid, entityType, javaIdentifier);
        tracked.uniqueEntityId = uniqueEntityId;
        tracked.x = x;
        tracked.y = feetY;
        tracked.z = z;
        tracked.yaw = yaw;
        tracked.pitch = pitch;
        tracked.headYaw = headYaw;
        byRuntimeId.put(runtimeEntityId, tracked);
        byUniqueId.put(uniqueEntityId, tracked);
        return tracked;
    }

    /**
     * A Java entity id for something this side draws that the backend never spawned.
     *
     * <p>Only the extra lines of a multi-line name tag use one. It comes out of the same counter
     * every entity's id comes out of, so it cannot collide with one.
     *
     * @return the id, or -1 when there are none left
     */
    int allocateEntityId() {
        return nextEntityId == Integer.MAX_VALUE ? -1 : nextEntityId++;
    }

    Tracked byUniqueId(long uniqueEntityId) {
        return byUniqueId.get(uniqueEntityId);
    }

    /** The entity a movement packet is talking about, or null when it was never spawned here. */
    Tracked byRuntimeId(long runtimeEntityId) {
        return byRuntimeId.get(runtimeEntityId);
    }

    /**
     * The entity a Java client is talking about, or null for one it should not know.
     *
     * <p>The other direction: a Java client names what it hits by the id this side handed out, and
     * the backend only understands its own. Walking the entities is cheap next to what a hit costs -
     * a player can only hit what is drawn, and what is drawn is bounded.
     */
    Tracked byEntityId(int entityId) {
        for (Tracked tracked : byRuntimeId.values()) {
            // The interaction box counts as the entity it belongs to. It is the only part of a
            // display-drawn entity a client can point at, so every click on one names the box and
            // means the thing beside it; resolving it here is what lets the whole interact path
            // stay unaware that displays cannot be clicked.
            if (tracked.entityId() == entityId || tracked.interactionEntityId() == entityId) {
                return tracked;
            }
        }
        return null;
    }

    /**
     * Moves a tracked entity, naming only what changed.
     *
     * <p>A null coordinate or angle means the other edition left it out, which means it has not
     * changed - so what is held here stands. The answer is whether anything moved at all, which is
     * what keeps an unchanged repeat off the wire.
     */
    boolean move(
            Tracked tracked,
            Double x,
            Double feetY,
            Double z,
            Float yaw,
            Float pitch,
            Float headYaw,
            boolean onGround
    ) {
        boolean changed = tracked.onGround != onGround;
        if (x != null && x != tracked.x) {
            tracked.x = x;
            changed = true;
        }
        if (feetY != null && feetY != tracked.y) {
            tracked.y = feetY;
            changed = true;
        }
        if (z != null && z != tracked.z) {
            tracked.z = z;
            changed = true;
        }
        if (yaw != null && yaw != tracked.yaw) {
            tracked.yaw = yaw;
            changed = true;
        }
        if (pitch != null && pitch != tracked.pitch) {
            tracked.pitch = pitch;
            changed = true;
        }
        tracked.onGround = onGround;
        return changed;
    }

    /**
     * Turns a tracked entity's head, and answers whether it actually turned.
     *
     * <p>Separate from the body because Java carries it in its own packet, and because a player who
     * stands still and looks around sends nothing else.
     */
    boolean turnHead(Tracked tracked, Float headYaw) {
        if (headYaw == null || headYaw == tracked.headYaw) {
            return false;
        }
        tracked.headYaw = headYaw;
        return true;
    }

    /**
     * Forgets the entity a removal names and hands back what it forgot, or null when it was never
     * here.
     *
     * <p>What it forgot rather than only its id, because an entity may be drawn by more than one
     * Java entity - a multi-line name tag is one per line - and every one of them has to go with it.
     */
    Tracked remove(long uniqueEntityId) {
        Tracked tracked = byUniqueId.remove(uniqueEntityId);
        if (tracked == null) {
            return null;
        }
        byRuntimeId.remove(tracked.runtimeEntityId);
        hooks.remove(tracked);
        return tracked;
    }

    void hook(Tracked tracked, long ownerUniqueId) {
        tracked.hookOwner = ownerUniqueId;
        hooks.add(tracked);
    }

    Set<Tracked> hooks() {
        return hooks;
    }

    /** Everything being drawn, for a client that has only just joined and saw none of it arrive. */
    List<Tracked> all() {
        List<Tracked> ordered = new ArrayList<>(byRuntimeId.values());
        ordered.removeAll(hooks);
        ordered.addAll(hooks);
        return List.copyOf(ordered);
    }

    /**
     * Forgets every entity, for a player who has just been moved to another world.
     *
     * <p>A Java client destroys its whole level on a respawn, so everything drawn in the world being
     * left is gone from its side whether it is forgotten here or not. What makes this necessary
     * rather than tidy is a player who is on both servers: their body would still be known here, the
     * new backend's spawn for them would be taken for a repeat, and they would be the one player in
     * the new world with no body.
     *
     * <p>Java ids are not reused - {@code nextEntityId} keeps counting - so a stale id in a packet
     * still in flight names nothing rather than someone else.
     */
    void clear() {
        byRuntimeId.clear();
        byUniqueId.clear();
        hooks.clear();
    }

    int size() {
        return byRuntimeId.size();
    }

    static float spawnFacing(float yaw, float headYaw, float bodyYaw) {
        return headYaw == bodyYaw && headYaw != 0F ? bodyYaw : yaw;
    }

    static Float bodyTurn(Tracked tracked, Float yaw, Float headYaw) {
        return yaw == null && tracked.itemDisplayModel() != null ? headYaw : yaw;
    }
}
