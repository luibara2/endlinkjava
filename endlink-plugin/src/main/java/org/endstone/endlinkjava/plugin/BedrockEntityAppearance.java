/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;

/**
 * What a Bedrock entity looks like, out of the packet that says so.
 *
 * <p>{@code SetEntityDataPacket} - and the same map carried by the spawn itself - is what makes an
 * entity anything other than a shape. A name tag, whether that tag is shown, whether the thing is
 * on fire, crouching, invisible, falling: all of it is here and none of it was read, so every mob a
 * Java player saw was anonymous and every one of a server's own entities was nothing at all.
 *
 * <p><b>This reads and it does not decide.</b> Nothing here works out what an entity is <em>for</em>.
 * An earlier version did - it took a small bounding box to mean "this is floating text rather than a
 * thing" and drew no body for it - and that was an inference dressed up as a translation: it was
 * read off one server's habits, it was wrong the moment a server did something else, and it made
 * this side decide something the backend had not said. What the backend declares is carried across
 * and nothing more. A stand-in is chosen elsewhere, and by the operator if they care to.
 *
 * <p>Every field is optional in the wire sense: Bedrock sends only what changed, so a packet that
 * carries a name and nothing else must not be read as one that turned every flag off. Each field is
 * therefore nullable and null means "this packet said nothing about it".
 */
record BedrockEntityAppearance(
        String name,
        boolean nameSet,
        Float scale,
        Float width,
        Float height,
        Boolean canShowName,
        Boolean alwaysShowName,
        Boolean invisible,
        Boolean hasGravity,
        Boolean onFire,
        Boolean baby,
        Boolean silent,
        Boolean sneaking,
        Boolean sprinting,
        Boolean swimming,
        Boolean saddled,
        Boolean gliding,
        Byte color,
        Boolean sheared) {

    static final int FLAG_GLIDING = 0x80;

    /** Nothing was said about anything. */
    static final BedrockEntityAppearance NOTHING = new BedrockEntityAppearance(
            null, false, null, null, null, null, null, null, null, null, null, null, null, null,
            null, null, null, null, null);

    /** How long a name tag may be before it is cut, which is well past anything meant to be read. */
    private static final int MAX_NAME_LENGTH = 512;

    /**
     * Reads one entity data map.
     *
     * <p>A map that mentions nothing this understands comes back as {@link #NOTHING}, which is not
     * an error: most of what Bedrock puts in these is about a mob's own behaviour and means nothing
     * to a Java client.
     */
    static BedrockEntityAppearance read(EntityDataMap metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return NOTHING;
        }
        String name = null;
        boolean nameSet = false;
        CharSequence rawName = metadata.get(EntityDataTypes.NAME);
        if (rawName != null) {
            nameSet = true;
            String text = rawName.toString();
            name = text.length() > MAX_NAME_LENGTH ? text.substring(0, MAX_NAME_LENGTH) : text;
        }
        Byte alwaysShow = metadata.get(EntityDataTypes.NAMETAG_ALWAYS_SHOW);
        Float scale = metadata.get(EntityDataTypes.SCALE);
        Boolean alwaysShowFlag = flag(metadata, EntityFlag.ALWAYS_SHOW_NAME);
        return new BedrockEntityAppearance(
                name,
                nameSet,
                scale == null || !Float.isFinite(scale) || scale <= 0 ? null : scale,
                size(metadata.get(EntityDataTypes.WIDTH)),
                size(metadata.get(EntityDataTypes.HEIGHT)),
                flag(metadata, EntityFlag.CAN_SHOW_NAME),
                // The same statement twice on this wire: a flag and a byte beside it. Either is the
                // backend saying the tag stays up, so either counts. Boxed on purpose - a
                // conditional whose two arms are boolean and Boolean is a boolean, and unboxes the
                // null it is there to preserve.
                alwaysShow != null ? Boolean.valueOf(alwaysShow != 0) : alwaysShowFlag,
                flag(metadata, EntityFlag.INVISIBLE),
                flag(metadata, EntityFlag.HAS_GRAVITY),
                flag(metadata, EntityFlag.ON_FIRE),
                flag(metadata, EntityFlag.BABY),
                flag(metadata, EntityFlag.SILENT),
                flag(metadata, EntityFlag.SNEAKING),
                flag(metadata, EntityFlag.SPRINTING),
                flag(metadata, EntityFlag.SWIMMING),
                flag(metadata, EntityFlag.SADDLED),
                flag(metadata, EntityFlag.GLIDING),
                metadata.get(EntityDataTypes.COLOR),
                flag(metadata, EntityFlag.SHEARED));
    }

    /** A flag's value, or null when this packet said nothing about it. */
    private static Boolean flag(EntityDataMap metadata, EntityFlag flag) {
        return metadata.isFlagPresent(flag) ? metadata.getFlag(flag) : null;
    }

    /** A bounding-box dimension, or null for one this packet did not carry or could not mean. */
    private static Float size(Float value) {
        return value == null || !Float.isFinite(value) || value < 0 ? null : value;
    }

    /** Whether this says anything a Java client could be told. */
    boolean isNothing() {
        return !nameSet && scale == null && width == null && height == null && canShowName == null
                && alwaysShowName == null && invisible == null && hasGravity == null
                && onFire == null && baby == null && silent == null && sneaking == null
                && sprinting == null && swimming == null && saddled == null && gliding == null
                && color == null && sheared == null;
    }

    /** This, with everything the newer packet mentioned written over it. */
    BedrockEntityAppearance merge(BedrockEntityAppearance newer) {
        if (newer == null || newer.isNothing()) {
            return this;
        }
        return new BedrockEntityAppearance(
                newer.nameSet ? newer.name : name,
                nameSet || newer.nameSet,
                newer.scale != null ? newer.scale : scale,
                newer.width != null ? newer.width : width,
                newer.height != null ? newer.height : height,
                newer.canShowName != null ? newer.canShowName : canShowName,
                newer.alwaysShowName != null ? newer.alwaysShowName : alwaysShowName,
                newer.invisible != null ? newer.invisible : invisible,
                newer.hasGravity != null ? newer.hasGravity : hasGravity,
                newer.onFire != null ? newer.onFire : onFire,
                newer.baby != null ? newer.baby : baby,
                newer.silent != null ? newer.silent : silent,
                newer.sneaking != null ? newer.sneaking : sneaking,
                newer.sprinting != null ? newer.sprinting : sprinting,
                newer.swimming != null ? newer.swimming : swimming,
                newer.saddled != null ? newer.saddled : saddled,
                newer.gliding != null ? newer.gliding : gliding,
                newer.color != null ? newer.color : color,
                newer.sheared != null ? newer.sheared : sheared);
    }

    /** Whether there is a name tag worth drawing. */
    boolean hasName() {
        return name != null && !name.isBlank();
    }

    /**
     * Whether the backend wants this entity's name tag on the screen, or null when it did not say.
     *
     * <p>Read off the backend's own flags rather than decided here, and the two editions differ in a
     * way that has to be crossed. Bedrock draws a name tag for an entity that has a name and is
     * allowed to show one; Java draws one only when it is told the name is <em>visible</em>, and
     * otherwise hides it until the crosshair is on it. So a backend that says any of its three "show
     * this name" things is answered with a visible tag, and a backend that names an entity and says
     * none of them is answered with a hidden one - which is what each edition's own player sees.
     *
     * <p><b>An entity with no name is never answered with a visible tag, whatever the backend says
     * about showing one.</b> Java has no such thing: told to show a name it does not have, it draws
     * the entity's <em>type</em> instead. This backend sets "may show a name" on every stand-in it
     * spawns and gives none of them a name, so a plaza came out with forty labels on it, every one
     * of them reading "Armor Stand". Bedrock draws nothing for the same entity, because there is
     * nothing to draw.
     */
    Boolean wantsNameShown() {
        if (!hasName()) {
            // Still say so when the backend spoke, so that a name being taken away takes its tag
            // with it rather than leaving the type name standing where the name used to be.
            return alwaysShowName == null && canShowName == null ? null : Boolean.FALSE;
        }
        if (Boolean.TRUE.equals(alwaysShowName)) {
            return Boolean.TRUE;
        }
        if (alwaysShowName == null && canShowName == null) {
            return null;
        }
        return Boolean.FALSE;
    }

    /**
     * Whether the client should be told this entity does not fall, or null when the backend did not
     * say.
     *
     * <p>Bedrock states gravity as a flag on the entity, and the backend that owns the entity is the
     * one that decides. It is carried rather than assumed: a hub's NPC standing on a pedestal
     * declares no gravity and a walking guard declares it, and both are the backend's own word.
     */
    Boolean javaNoGravity() {
        return hasGravity == null ? null : !hasGravity;
    }

    boolean mentionsPose() {
        return sneaking != null || swimming != null || gliding != null;
    }

    int javaPose() {
        if (Boolean.TRUE.equals(gliding)) {
            return Java776ClientboundEncoder.POSE_GLIDING;
        }
        if (Boolean.TRUE.equals(swimming)) {
            return Java776ClientboundEncoder.POSE_SWIMMING;
        }
        return Boolean.TRUE.equals(sneaking) ? Java776ClientboundEncoder.POSE_CROUCHING
                : Java776ClientboundEncoder.POSE_STANDING;
    }

    /** Java's shared entity flags byte, out of Bedrock's own. */
    int javaSharedFlags() {
        int flags = 0;
        if (Boolean.TRUE.equals(onFire)) {
            flags |= 0x01;
        }
        if (Boolean.TRUE.equals(sneaking)) {
            flags |= 0x02;
        }
        if (Boolean.TRUE.equals(gliding)) {
            flags |= FLAG_GLIDING;
        }
        if (Boolean.TRUE.equals(sprinting)) {
            flags |= 0x08;
        }
        if (Boolean.TRUE.equals(swimming)) {
            flags |= 0x10;
        }
        if (Boolean.TRUE.equals(invisible)) {
            flags |= 0x20;
        }
        return flags;
    }

    /** Whether any of the flags Java carries in its shared byte were mentioned at all. */
    boolean mentionsSharedFlags() {
        return onFire != null || sneaking != null || sprinting != null || swimming != null
                || invisible != null || gliding != null;
    }
}
