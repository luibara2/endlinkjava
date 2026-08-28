/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerId;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.DropAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.PlaceAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.SwapAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.TakeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryActionData;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventorySource;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.ItemUseTransaction;
import org.cloudburstmc.protocol.bedrock.packet.AnimatePacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackRequestPacket;

/**
 * What a Bedrock client sends when a player uses, drops or clicks something.
 *
 * <p>Every packet built here was read off a real 1.26.44 client on this wire, beside this backend,
 * rather than reasoned out - and the reading corrected the thing the research had assumed. A modern
 * client does <em>not</em> hang item use off the {@code PlayerAuthInputPacket} it is already sending.
 * It sends its own packets, and only block breaking rides the input tick:
 *
 * <pre>
 * drawing a bow   InventoryTransactionPacket ITEM_USE actionType=1 trigger=PLAYER_INPUT
 *                 + START_USING_ITEM on that tick's input
 * loosing it      InventoryTransactionPacket ITEM_RELEASE actionType=0, head=(eye position)
 * using a block   InventoryTransactionPacket ITEM_USE actionType=0, block, face, click
 * dropping        InventoryTransactionPacket NORMAL with two actions: out of the slot, into the world
 * clicking a slot ItemStackRequestPacket with TAKE/PLACE/SWAP/DROP
 * breaking        the input tick's own playerActions, with PERFORM_BLOCK_ACTIONS raised
 * </pre>
 *
 * <p>{@code itemInHand} is always the backend's own {@link ItemData} rather than a translation of it.
 * A server decides what a use means from the item it handed out - its identifier, its tag, its
 * damage - and an item rebuilt from the Java side is not the one it sent.
 */
final class BedrockItemActions {
    /** {@code ITEM_USE} on a block. */
    static final int USE_CLICK_BLOCK = 0;
    /** {@code ITEM_USE} on nothing, which is what starts a bow drawing. */
    static final int USE_CLICK_AIR = 1;
    /** {@code ITEM_RELEASE} letting go, as opposed to finishing a consumption. */
    static final int RELEASE_LET_GO = 0;

    /**
     * The block face a real client sends for a use that hit nothing.
     *
     * <p>It is written as a signed varint and read back as 255 rather than -1, which is what the
     * capture shows: {@code block=(0, 0, 0) face=255}.
     */
    private static final int NO_BLOCK_FACE = 255;

    /**
     * The block a use on nothing names, which is no block at all.
     *
     * <p>The field is not nullable - the codec writes {@code getBlockDefinition().getRuntimeId()}
     * with no null check - so an air use carries a definition whose runtime id is zero, which is
     * what the capture shows for both the air case and this one.
     */
    private static final BlockDefinition NO_BLOCK = () -> 0;

    private BedrockItemActions() {
    }

    /** The arm swing, which is all Java's {@code swing} carries and all Bedrock wants for it. */
    static AnimatePacket swing(long runtimeEntityId) {
        AnimatePacket animate = new AnimatePacket();
        animate.setAction(AnimatePacket.Action.SWING_ARM);
        animate.setRuntimeEntityId(runtimeEntityId);
        return animate;
    }

    /**
     * Using the held item on nothing. This is what starts a bow drawing.
     *
     * <p>{@code clientInteractPrediction} is {@code FAILURE} because that is what a real client
     * sends here: it is the client saying it predicted no local result and the server should decide,
     * which is exactly this translation's position - it has no simulation of its own to predict with.
     */
    static InventoryTransactionPacket useOnAir(int hotbarSlot, ItemData item, Vector3f eyePosition) {
        InventoryTransactionPacket transaction = new InventoryTransactionPacket();
        transaction.setTransactionType(InventoryTransactionType.ITEM_USE);
        transaction.setActionType(USE_CLICK_AIR);
        transaction.setBlockPosition(Vector3i.ZERO);
        transaction.setBlockFace(NO_BLOCK_FACE);
        transaction.setHotbarSlot(hotbarSlot);
        transaction.setItemInHand(item == null ? ItemData.AIR : item);
        transaction.setPlayerPosition(eyePosition);
        transaction.setClickPosition(Vector3f.ZERO);
        transaction.setBlockDefinition(NO_BLOCK);
        transaction.setTriggerType(ItemUseTransaction.TriggerType.PLAYER_INPUT);
        transaction.setClientInteractPrediction(ItemUseTransaction.PredictedResult.FAILURE);
        return transaction;
    }

    /**
     * Using the held item on a block.
     *
     * <p>{@code clickPosition} is where on the block the ray landed, each axis from the block's own
     * corner. Java sends exactly that quantity in its block hit result, so it crosses unchanged.
     *
     * <p>The block definition is the one field of the capture this does not reproduce: a real client
     * names the block it believes it clicked, and this side has only the Java state it sent, not the
     * Bedrock runtime id behind it. It is the client's prediction rather than the instruction, and
     * the prediction here is {@code FAILURE} either way, so the server decides from the position and
     * the face - which are right.
     */
    static InventoryTransactionPacket useOnBlock(
            int hotbarSlot,
            ItemData item,
            Vector3f eyePosition,
            Vector3i blockPosition,
            int face,
            Vector3f clickPosition
    ) {
        InventoryTransactionPacket transaction = new InventoryTransactionPacket();
        transaction.setTransactionType(InventoryTransactionType.ITEM_USE);
        transaction.setActionType(USE_CLICK_BLOCK);
        transaction.setBlockPosition(blockPosition);
        transaction.setBlockFace(face);
        transaction.setHotbarSlot(hotbarSlot);
        transaction.setItemInHand(item == null ? ItemData.AIR : item);
        transaction.setPlayerPosition(eyePosition);
        transaction.setClickPosition(clickPosition);
        transaction.setBlockDefinition(NO_BLOCK);
        transaction.setTriggerType(ItemUseTransaction.TriggerType.PLAYER_INPUT);
        transaction.setClientInteractPrediction(ItemUseTransaction.PredictedResult.FAILURE);
        return transaction;
    }

    /**
     * Hitting or right-clicking another entity.
     *
     * <p>This is the shape the capture beside a real client shows for a left click on one of the
     * hub's NPCs: an {@code AnimatePacket} for the swing, which the Java client's own {@code swing}
     * already produces, and then this - the target named by the backend's own runtime id, with the
     * held item, because a server decides what a hit means from the item it handed out.
     *
     * @param attacking true for a hit, false for a right click
     * @param clickPosition where on the entity the click landed, from the entity's own position
     */
    static InventoryTransactionPacket useOnEntity(
            long targetRuntimeEntityId,
            boolean attacking,
            int hotbarSlot,
            ItemData item,
            Vector3f eyePosition,
            Vector3f clickPosition
    ) {
        InventoryTransactionPacket transaction = new InventoryTransactionPacket();
        transaction.setTransactionType(InventoryTransactionType.ITEM_USE_ON_ENTITY);
        transaction.setActionType(attacking ? ENTITY_ATTACK : ENTITY_INTERACT);
        transaction.setRuntimeEntityId(targetRuntimeEntityId);
        transaction.setHotbarSlot(hotbarSlot);
        transaction.setItemInHand(item == null ? ItemData.AIR : item);
        transaction.setPlayerPosition(eyePosition);
        transaction.setClickPosition(clickPosition == null ? Vector3f.ZERO : clickPosition);
        return transaction;
    }

    /** {@code ITEM_USE_ON_ENTITY} right-clicking something. */
    static final int ENTITY_INTERACT = 0;
    /** {@code ITEM_USE_ON_ENTITY} hitting it, which is what the capture shows for a left click. */
    static final int ENTITY_ATTACK = 1;

    /**
     * Letting go of a held item, which is what fires a drawn bow.
     *
     * <p>The position field this one carries is the <em>head</em> rather than the player: it is a
     * different field of the same packet, written by a different branch of the codec, and the capture
     * shows the player field empty and the head field holding the eye position.
     */
    static InventoryTransactionPacket release(int hotbarSlot, ItemData item, Vector3f eyePosition) {
        InventoryTransactionPacket transaction = new InventoryTransactionPacket();
        transaction.setTransactionType(InventoryTransactionType.ITEM_RELEASE);
        transaction.setActionType(RELEASE_LET_GO);
        transaction.setHotbarSlot(hotbarSlot);
        transaction.setItemInHand(item == null ? ItemData.AIR : item);
        transaction.setHeadPosition(eyePosition);
        return transaction;
    }

    /**
     * Dropping from the held slot - Java's {@code DROP_ITEM} and {@code DROP_ALL_ITEMS}, Bedrock's
     * Q key.
     *
     * <p>This is the one action that is still a legacy transaction on a modern client, and the
     * protocol's own documentation says so: {@code DropAction} is for dropping out of an open
     * inventory, and "the InventoryTransaction packet is still used" for the hotbar. The capture
     * agrees, and it is two actions rather than one - the stack leaving the slot, and the stack
     * arriving in the world:
     *
     * <pre>
     * action source=CONTAINER         container=0  flag=NONE      slot=8 from=arrowx1 to=empty
     * action source=WORLD_INTERACTION container=-1 flag=DROP_ITEM slot=0 from=empty   to=arrowx1
     * </pre>
     *
     * @param bedrockSlot the slot within the Bedrock carried inventory, hotbar first
     * @param held        what the backend says is in that slot
     * @param count       how many to drop, which is the whole stack for {@code DROP_ALL_ITEMS}
     */
    static InventoryTransactionPacket drop(int bedrockSlot, ItemData held, int count) {
        int dropped = Math.max(1, Math.min(count, held.getCount()));
        int remaining = held.getCount() - dropped;
        InventoryTransactionPacket transaction = new InventoryTransactionPacket();
        transaction.setTransactionType(InventoryTransactionType.NORMAL);
        transaction.setActionType(0);
        transaction.getActions().add(new InventoryActionData(
                InventorySource.fromContainerWindowId(ContainerId.INVENTORY),
                bedrockSlot,
                held,
                remaining <= 0 ? ItemData.AIR : held.toBuilder().count(remaining).build()));
        transaction.getActions().add(new InventoryActionData(
                InventorySource.fromWorldInteraction(InventorySource.Flag.DROP_ITEM),
                0,
                ItemData.AIR,
                held.toBuilder().count(dropped).build()));
        return transaction;
    }

    /**
     * One slot request wraps into one packet, the way a real client sends it.
     *
     * <p>Request ids are the client's own and it numbers them negative and descending - the capture
     * shows {@code -3} then {@code -5}. The server answers each by its id, so what matters is that
     * they never repeat.
     */
    static ItemStackRequestPacket request(int requestId, ItemStackRequestAction... actions) {
        ItemStackRequestPacket packet = new ItemStackRequestPacket();
        packet.getRequests().add(new ItemStackRequest(requestId, actions, new String[0]));
        return packet;
    }

    /**
     * Moving a stack out of one slot and into another.
     *
     * <p>Bedrock has two words for the same move and picks between them by where the stack is going:
     * {@code TAKE} when the destination is the cursor and {@code PLACE} everywhere else, which is
     * what a real client sends and is the only thing that distinguishes them. Shift-clicking is a
     * run of {@code PLACE}s from one slot into several, which is what {@code PlaceAction}'s own
     * documentation calls it.
     */
    static ItemStackRequestAction transfer(
            int count, ItemStackRequestSlotData source, ItemStackRequestSlotData destination) {
        return destination.getContainerName().getContainer() == ContainerSlotType.CURSOR
                ? new TakeAction(count, source, destination)
                : new PlaceAction(count, source, destination);
    }

    /** Exchanging two slots' stacks, which is one click on two different items. */
    static ItemStackRequestAction swap(
            ItemStackRequestSlotData source, ItemStackRequestSlotData destination) {
        return new SwapAction(source, destination);
    }

    /** Throwing a stack out of an open window, which is the request form rather than a transaction. */
    static ItemStackRequestAction drop(int count, ItemStackRequestSlotData source) {
        return new DropAction(count, source, false);
    }

    /** The cursor, which Bedrock addresses as a container of its own with one slot in it. */
    static ItemStackRequestSlotData cursor(int stackNetworkId) {
        return slot(ContainerSlotType.CURSOR, 0, stackNetworkId);
    }

    /**
     * One slot, named the way a request names it: by the kind of container rather than its id, by
     * the index within the Bedrock container, and by the stack network id the client believes is
     * there. The server refuses the whole request if any of the three disagrees with its own view.
     */
    static ItemStackRequestSlotData slot(ContainerSlotType container, int slot, int stackNetworkId) {
        return new ItemStackRequestSlotData(
                container, slot, stackNetworkId, new FullContainerName(container, NOT_DYNAMIC));
    }

    /**
     * The dynamic container id, which every container named here is <em>without</em>.
     *
     * <p>A {@code FullContainerName} carries an optional integer beside the kind, and the option is
     * on the wire: {@code writeOptionalNull} writes a present flag and then the value, so a
     * {@code dynamicId} of zero and no {@code dynamicId} at all are different bytes. It names one of
     * the containers a bundle opens inside another container - the only kind Bedrock numbers - and a
     * chest, a hotbar or the cursor has none.
     *
     * <p>This was a zero, which is a container the backend has never heard of rather than no
     * container at all, and it is what {@code FAILED_TO_VALIDATE_SRC_SLOT} was: the kind and the
     * index in the trace matched a real client's exactly, and this field is not printed by either.
     */
    private static final Integer NOT_DYNAMIC = null;
}
