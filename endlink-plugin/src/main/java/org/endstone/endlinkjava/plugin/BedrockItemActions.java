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
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ConsumeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftGrindstoneAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftRecipeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftRecipeOptionalAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftResultsDeprecatedAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.DropAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.PlaceAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.SwapAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.TakeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryActionData;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventorySource;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.ItemUseTransaction;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.LegacySetItemSlotData;
import org.cloudburstmc.protocol.bedrock.packet.AnimatePacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackRequestPacket;

import java.util.ArrayList;
import java.util.List;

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
    static final int USE_AS_ATTACK = 3;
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
        transaction.setItemInHand(inHand(item));
        transaction.setPlayerPosition(eyePosition);
        transaction.setClickPosition(Vector3f.ZERO);
        transaction.setBlockDefinition(NO_BLOCK);
        transaction.setTriggerType(ItemUseTransaction.TriggerType.PLAYER_INPUT);
        transaction.setClientInteractPrediction(ItemUseTransaction.PredictedResult.FAILURE);
        return transaction;
    }

    static InventoryTransactionPacket stab(int hotbarSlot, ItemData item, Vector3f eyePosition) {
        InventoryTransactionPacket transaction = useOnAir(hotbarSlot, item, eyePosition);
        transaction.setActionType(USE_AS_ATTACK);
        return transaction;
    }

    /**
     * Using the held item on a block.
     *
     * <p>{@code blockPosition} is the block the ray hit and {@code clickedBlockRuntimeId} is the
     * backend's own id for it. The two go together: <b>a use that names a block the backend does
     * not agree is there is discarded whole</b> - silently, with the inventory and the blocks around
     * the position resent as though nothing had been asked. This side sent zero for that id, which
     * is no block at all, so every placement onto anything solid was thrown away.
     *
     * <p>That is what a player was seeing. Aim at the ground and nothing happens, because the ground
     * is named and the name is empty. Click twice fast and the first one lands, because the client
     * drew its own prediction a block up and the second click's ray hit that - and a position the
     * backend also thought was empty is a position it agrees about.
     *
     * <p>Where the block goes is then the backend's decision, not this one's: into the named block
     * when it is one a placement replaces - air, water, a plant, a snow layer - and onto the face
     * otherwise. It has a case per block that no table here would carry, and it is made against the
     * backend's own world rather than against a copy of it. A capture beside a real client shows
     * both halves in one run: dirt named onto a short grass twice, and then named onto the dirt
     * that had replaced it, stepping up.
     *
     * <p>The id cannot be derived from what a Java client sends. The block mapping runs from Bedrock
     * to Java and not back, and the states this side works out for itself - a stair's corner, a
     * fence's arms - were never in it either way. So the backend's own ids are kept beside the
     * translation for the columns around the player and read back here.
     *
     * <p>{@code clickPosition} is where on that block the ray landed, each axis from the block's own
     * corner. Java sends exactly that quantity in its block hit result, so it crosses unchanged.
     *
     * <p>The prediction is {@code SUCCESS}: a Java client only sends {@code use_item_on} for an
     * interaction it has already drawn locally, so it is a true statement about what the player's
     * own client did rather than an optimistic one.
     */
    static InventoryTransactionPacket useOnBlock(
            int legacyRequestId,
            int hotbarSlot,
            ItemData item,
            Vector3f eyePosition,
            Vector3i blockPosition,
            int clickedBlockRuntimeId,
            int face,
            Vector3f clickPosition
    ) {
        InventoryTransactionPacket transaction = new InventoryTransactionPacket();
        transaction.setTransactionType(InventoryTransactionType.ITEM_USE);
        transaction.setActionType(USE_CLICK_BLOCK);
        transaction.setBlockPosition(blockPosition);
        transaction.setBlockFace(face);
        transaction.setHotbarSlot(hotbarSlot);
        transaction.setItemInHand(inHand(item));
        transaction.setPlayerPosition(eyePosition);
        transaction.setClickPosition(clickPosition);
        transaction.setBlockDefinition(() -> clickedBlockRuntimeId);
        transaction.setTriggerType(ItemUseTransaction.TriggerType.PLAYER_INPUT);
        transaction.setClientInteractPrediction(ItemUseTransaction.PredictedResult.SUCCESS);
        if (placesABlock(item)) {
            declarePlacement(transaction, legacyRequestId, hotbarSlot, withoutAir(item));
        }
        return transaction;
    }

    /**
     * Whether a use of this item is going to take one of it out of the hand.
     *
     * <p>An item that carries a block definition is an item that is a block, which is the whole of
     * what separates a use that places something from a use that opens a door. It is the backend's
     * own field, filled in by the backend for exactly those items, so nothing is guessed here.
     *
     * <p>The distinction matters because only the placement half is changed. A door, a button and a
     * chest are opened by a use that has never carried a legacy request and has always worked, and
     * a use that claimed an inventory change where none happens would be a new way to be wrong.
     */
    static boolean placesABlock(ItemData item) {
        return item != null && !item.isNull() && item.getBlockDefinition() != null;
    }

    /**
     * Says, the way a real client says it, that this use is going to cost the player one of what
     * they are holding.
     *
     * <p>Three fields that this side sent empty and a real client never does. The capture is the
     * argument: every {@code ITEM_USE} the backend <em>applied</em> carried a legacy request id, one
     * slot and one action, and the ones it ignored carried none of the three - and this side sent
     * none of the three for every placement, including the ones the backend ignored.
     *
     * <p>What they are for is the inventory rather than the block. The backend runs a server
     * authoritative inventory ({@code inventoriesServerAuth=true} in its own Start Game), so a
     * transaction that would take something out of a slot has to name the slot it will come out of
     * and carry an id to be answered by. Without them the transaction asks the backend to place a
     * block and take nothing for it, which is not a thing the backend will do.
     *
     * <p>The id is the client's own and it numbers them negative, descending and even - the capture
     * shows {@code -292}, {@code -296}, {@code -300}. Even is not decoration: the codec writes the
     * slot list only when the id is both below {@code -1} and even, so an odd id is an id whose
     * slots never reach the wire.
     */
    private static void declarePlacement(
            InventoryTransactionPacket transaction, int legacyRequestId, int hotbarSlot, ItemData item) {
        transaction.setLegacyRequestId(legacyRequestId);
        transaction.getLegacySlots().add(new LegacySetItemSlotData(
                ContainerId.INVENTORY, new byte[]{(byte) hotbarSlot}));
        int remaining = item.getCount() - 1;
        transaction.getActions().add(new InventoryActionData(
                InventorySource.fromContainerWindowId(ContainerId.INVENTORY),
                hotbarSlot,
                item,
                remaining <= 0 ? ItemData.AIR : whatIsLeft(item, remaining)));
    }

    /**
     * What the slot holds after one has been taken out of it, named the way a client may name it.
     *
     * <p>The count is one lower and <em>the stack network id is gone</em>. That second half is the
     * whole of this method. A stack network id is the backend's name for a stack, handed out by the
     * backend and by nothing else - it went from 325 to 326 across the one placement that worked -
     * so a client that carries the old id into the stack that comes after it is telling the backend
     * that a stack it has never issued already exists.
     *
     * <p>The backend verifies the actions of a transaction against its own slots before it does
     * anything with the rest of it, and a verification that fails is answered by resending the whole
     * inventory and the blocks around the interaction rather than by an error. That answer - four
     * inventory containers, the hotbar and a column of blocks, on every refusal - is what was in
     * front of a player watching their blocks come straight back.
     *
     * <p>The stack going <em>in</em> keeps its id, because that one names a stack the backend really
     * did issue and is how it knows which stack is being spent.
     */
    private static ItemData whatIsLeft(ItemData item, int remaining) {
        return item.toBuilder().count(remaining).usingNetId(false).netId(0).build();
    }

    /**
     * The next legacy request id, which only has to be one nobody has used and one the codec will
     * write the slots of.
     *
     * <p>Descending from {@code -2} in twos, so every id is below {@code -1} and even. A session
     * that places two thousand million blocks wraps into the positives, where the slot list stops
     * being written, so it starts again rather than going quietly wrong.
     */
    static int nextLegacyRequestId(int previous) {
        int next = previous - 2;
        return next > -2 ? -2 : next;
    }

    /**
     * The held item as an item <em>use</em> carries it, which is without its stack network id.
     *
     * <p>Everywhere else the backend's own {@link ItemData} crosses untouched, network id and all,
     * because that is what identifies the stack in a slot request. A use is the exception, and the
     * capture is plain about it: a real client's {@code ITEM_USE} always names the item with
     * {@code netId=0}, on every use read here - a block being placed, a bow being drawn, a compass
     * opening a menu - while the very same stack in the very same slot carries its real id in every
     * inventory packet around it. A use names <em>what</em> is in the hand; a slot request names
     * <em>which</em> stack, and only the second one is answered by id.
     */
    private static ItemData inHand(ItemData item) {
        if (item == null || item.isNull()) {
            return ItemData.AIR;
        }
        return withoutAir(item).toBuilder().usingNetId(false).netId(0).build();
    }

    static ItemData named(ItemData item) {
        if (item == null) {
            return ItemData.AIR;
        }
        return item.getNetId() >= 0 ? item : item.toBuilder().usingNetId(false).netId(0).build();
    }

    static final int HASHED_AIR = -604749536;

    private static ItemData withoutAir(ItemData item) {
        if (item.getBlockDefinition() == null || item.getBlockDefinition().getRuntimeId() != HASHED_AIR) {
            return item;
        }
        return item.toBuilder().blockDefinition(null).build();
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
        transaction.setItemInHand(named(item));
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
        transaction.setItemInHand(named(item));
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
     * @param stack       what the backend says is in that slot
     * @param count       how many to drop, which is the whole stack for {@code DROP_ALL_ITEMS}
     */
    static InventoryTransactionPacket drop(int bedrockSlot, ItemData stack, int count) {
        ItemData held = named(stack);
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
        return request(requestId, NO_FILTER_STRINGS, actions);
    }

    /** A request with no text in it, which is every request but an anvil's and a cartography table's. */
    private static final String[] NO_FILTER_STRINGS = new String[0];

    /**
     * A request carrying text the server has to check before it will honour it.
     *
     * <p>The one text there is here is the name typed into an anvil. The backend filters it - a
     * server may refuse a word - and the action names it by its position in this list rather than
     * carrying it, so the two have to travel together.
     */
    static ItemStackRequestPacket request(
            int requestId, String[] filterStrings, ItemStackRequestAction... actions) {
        ItemStackRequestPacket packet = new ItemStackRequestPacket();
        packet.getRequests().add(new ItemStackRequest(requestId, actions, filterStrings));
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

    /**
     * Where a craft's result stands while it is being taken, which is one slot of a container of its
     * own.
     *
     * <p>Read off a real client crafting at a table on this wire: the result is always
     * {@code CREATED_OUTPUT[50]} and its stack network id is <em>the request's own id</em> rather
     * than any id the backend has issued - it names a stack that does not exist until the request
     * that makes it is answered.
     */
    static final int CREATED_OUTPUT_SLOT = 50;

    /**
     * The result of a craft, addressed the way the request that takes it addresses it.
     *
     * @param requestId the id of the very request this slot is named in
     */
    static ItemStackRequestSlotData createdOutput(int requestId) {
        return slot(ContainerSlotType.CREATED_OUTPUT, CREATED_OUTPUT_SLOT, requestId);
    }

    /**
     * Asking for a recipe, which is the first action of every craft.
     *
     * <p>The recipe is named by the backend's own network id and by nothing else. Nothing a Java
     * client sends carries it, and nothing here can derive it: it comes out of
     * {@code CraftingDataPacket}, which is why {@link BedrockRecipes} exists.
     */
    static ItemStackRequestAction craftRecipe(int recipeNetworkId, int crafts) {
        return new CraftRecipeAction(recipeNetworkId, crafts);
    }

    static ItemStackRequestAction craftGrindstone(int recipeNetworkId, int crafts) {
        return new CraftGrindstoneAction(recipeNetworkId, crafts, 0);
    }

    /**
     * The action an anvil's result is taken with, which is a craft with no recipe behind it.
     *
     * <p>Read off a real 1.26.44 client renaming an item on this wire. The whole request is three
     * actions and no more - there is no {@code CRAFT_RESULTS_DEPRECATED} echo here, which every
     * other craft carries:
     *
     * <pre>
     * CRAFT_RECIPE_OPTIONAL recipeNetworkId=0 filteredStringIndex=0
     * CONSUME count=1 from=ANVIL_INPUT[1] netId=116
     * PLACE   count=1 from=CREATED_OUTPUT[50] netId=-311 to=HOTBAR_AND_INVENTORY[5]
     * </pre>
     *
     * <p>The name is not in the action. It is in the <em>request</em>, in a list of its own, and the
     * action points at it by index - which is why {@link #request(int, String[],
     * ItemStackRequestAction...)} exists beside the ordinary one.
     */
    static ItemStackRequestAction craftRecipeOptional(int recipeNetworkId, int filteredStringIndex) {
        return new CraftRecipeOptionalAction(recipeNetworkId, filteredStringIndex);
    }

    /**
     * What the craft is expected to make, which the protocol calls deprecated and a real client
     * sends anyway.
     *
     * <p>It is in the capture on every craft, immediately after the recipe and before the first
     * ingredient is consumed, so it is sent. A backend that ignores it loses nothing; one that reads
     * it is being told the same thing it is about to work out.
     */
    static ItemStackRequestAction craftResults(ItemData result, int timesCrafted) {
        return new CraftResultsDeprecatedAction(new ItemData[]{result}, timesCrafted);
    }

    /**
     * One square of the grid being spent, which a craft names once per occupied square.
     *
     * <p>Not a move: the stack does not arrive anywhere. Each names the stack network id this side
     * holds for that square, and the backend refuses the whole request if one of them is stale.
     */
    static ItemStackRequestAction consume(int count, ItemStackRequestSlotData source) {
        return new ConsumeAction(count, source);
    }

    static ItemStackRequestPacket enchant(int requestId, int recipeNetworkId, ItemData enchanted,
            ItemStackRequestSlotData item, ItemStackRequestSlotData lapis, int price) {
        List<ItemStackRequestAction> actions = new ArrayList<>();
        actions.add(craftRecipe(recipeNetworkId, 1));
        actions.add(craftResults(enchanted, 1));
        actions.add(consume(1, item));
        actions.add(transfer(1, createdOutput(requestId),
                slot(item.getContainerName().getContainer(), item.getSlot(), requestId)));
        if (price > 0) {
            actions.add(consume(price, lapis));
        }
        return request(requestId, actions.toArray(new ItemStackRequestAction[0]));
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
