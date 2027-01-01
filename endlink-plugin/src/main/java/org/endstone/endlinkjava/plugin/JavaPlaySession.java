/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.packet.ItemStackRequestPacket;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.TextProcessingEventOrigin;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOriginData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOriginType;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOutputMessage;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOutputType;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityLinkPacket;
import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.GameType;
import org.cloudburstmc.protocol.bedrock.data.AttributeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.EnchantData;
import org.cloudburstmc.protocol.bedrock.data.inventory.EnchantOptionData;
import org.cloudburstmc.protocol.bedrock.data.PredictionType;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.packet.BlockPickRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.DeathInfoPacket;
import org.cloudburstmc.protocol.bedrock.packet.EntityPickRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.RespawnPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetPlayerGameTypePacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAbilitiesPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAdventureSettingsPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAttributesPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdatePlayerGameTypePacket;
import org.cloudburstmc.protocol.bedrock.packet.BlockEntityDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.BlockEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.OpenSignPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateSubChunkBlocksPacket;
import org.cloudburstmc.protocol.bedrock.data.BlockChangeEntry;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerId;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseContainer;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseSlot;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponse;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseStatus;
import org.cloudburstmc.protocol.bedrock.data.PlayerActionType;
import org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData;
import org.cloudburstmc.protocol.bedrock.data.SubChunkData;
import org.cloudburstmc.protocol.bedrock.data.SubChunkRequestResult;
import org.cloudburstmc.protocol.bedrock.packet.ChangeDimensionPacket;
import org.cloudburstmc.protocol.bedrock.packet.ChunkRadiusUpdatedPacket;
import org.cloudburstmc.protocol.bedrock.packet.RequestChunkRadiusPacket;
import org.cloudburstmc.protocol.bedrock.packet.CorrectPlayerMovePredictionPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerActionPacket;
import org.cloudburstmc.protocol.bedrock.data.PlayerActionType;
import org.cloudburstmc.protocol.bedrock.packet.GameRulesChangedPacket;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.cloudburstmc.protocol.bedrock.packet.ContainerSetDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerEnchantOptionsPacket;
import org.cloudburstmc.protocol.bedrock.packet.InteractPacket;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryActionData;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventorySource;
import org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.ExplodePacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventGenericPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.SpawnParticleEffectPacket;
import org.cloudburstmc.protocol.bedrock.packet.StopSoundPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlaySoundPacket;
import org.cloudburstmc.protocol.bedrock.data.ModalFormCancelReason;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundCloseFormPacket;
import org.cloudburstmc.protocol.bedrock.packet.ModalFormRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.ModalFormResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.cloudburstmc.protocol.bedrock.packet.MobEquipmentPacket;
import org.cloudburstmc.protocol.bedrock.packet.MobArmorEquipmentPacket;
import org.cloudburstmc.protocol.bedrock.packet.AnimatePacket;
import org.cloudburstmc.protocol.bedrock.packet.MobEffectPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerSkinPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerHotbarPacket;
import org.cloudburstmc.protocol.bedrock.packet.SyncWorldClocksPacket;
import org.cloudburstmc.protocol.bedrock.packet.SyncEntityPropertyPacket;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityProperties;
import org.cloudburstmc.protocol.bedrock.packet.TakeItemEntityPacket;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataType;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityMotionPacket;
import org.cloudburstmc.protocol.bedrock.packet.SubChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.SubChunkRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.CommandRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddItemEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.EntityEventPacket;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType;
import org.cloudburstmc.protocol.bedrock.packet.AddPlayerPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkStackLatencyPacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityAbsolutePacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityDeltaPacket;
import org.cloudburstmc.protocol.bedrock.packet.MovePlayerPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkChunkPublisherUpdatePacket;
import org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.RemoveObjectivePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetDisplayObjectivePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetScorePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetScoreboardIdentityPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TextPacket;
import org.cloudburstmc.protocol.bedrock.packet.CommandOutputPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetTitlePacket;
import org.cloudburstmc.protocol.bedrock.packet.BossEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateSoftEnumPacket;
import org.endstone.proxy.frontend.FrontendConnection;
import org.endstone.endlinkjava.auth.AuthenticatedProfile;
import org.cloudburstmc.nbt.NbtMap;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.BlockEntity;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Column;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Dense;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Section;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Uniform;
import org.endstone.endlinkjava.protocol.latest.Java776ChunkEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemEnchantment;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.WorldClock;
import org.endstone.endlinkjava.protocol.latest.Java776Connections;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.protocol.latest.JavaWireVersion;
import org.endstone.endlinkjava.protocol.latest.Java776Light;
import org.endstone.endlinkjava.protocol.latest.Java776Shapes;
import org.endstone.endlinkjava.protocol.latest.Java776Packets;
import org.endstone.endlinkjava.protocol.latest.Java776Font;
import org.endstone.endlinkjava.protocol.latest.Java776TextRows;
import org.endstone.endlinkjava.protocol.latest.Java776Text;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ChatAcknowledgment;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ContainerClick;
import org.endstone.endlinkjava.protocol.latest.Java776Dialog;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ContainerClose;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.CustomClickAction;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.Swing;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.UseItem;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.UseItemOn;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ClientSettings;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ChatMessage;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ChatSessionUpdate;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.ChunkBatchReceived;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.DecodedServerbound;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.EntityAction;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.JoinGame;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.KeepAlive;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.MovementStatus;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PlayerInput;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.HeldSlot;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PlayerLoaded;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PluginMessage;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.Position;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.PositionRotation;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.Rotation;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.SignedCommand;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.SpawnInfo;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.TabListEntry;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.TeleportConfirm;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.TickEnd;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.UnhandledPacket;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.UnsignedCommand;
import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * The protocol-776 play state for one authenticated Java connection.
 *
 * <p>It sends the reference-compatible join sequence ({@code PLAY-027}), then relays terrain,
 * movement and chat between the Java client and the Endlink backend.
 */
final class JavaPlaySession {
    /** The initial teleport the client must acknowledge before movement is accepted ({@code PLAY-030}). */
    private static final int SPAWN_TELEPORT_ID = 1;
    /** No teleport is outstanding. Teleport ids are handed out from one upwards. */
    private static final int NO_TELEPORT = 0;

    private static final int SIMULATION_DISTANCE = 5;
    private static final int JAVA_ENTITY_ID = 1;
    /** Container zero is the player's own inventory, and it is always open. */
    private static final int PLAYER_WINDOW = 0;
    /** The slot a Java client names when the click was outside the window entirely. */
    private static final int OUTSIDE_THE_WINDOW = -999;
    /**
     * What a dialog's buttons name themselves, and therefore what comes back when one is pressed.
     *
     * <p>The whole answer is in the id - the form it belongs to and which choice it is - so showing a
     * dialog needs nothing kept about it beyond which form is outstanding.
     */
    private static final String FORM_ACTION = "endlinkjava:form/";
    /** The id a dialog's exit button carries, which an Escape produces as well. */
    private static final String FORM_CANCEL = "cancel";
    /**
     * How long a Java client's own guess about its inventory is left standing unanswered.
     *
     * <p>Backends answer every one of them in practice - a server that refuses a drop resends the
     * whole inventory within a tick or two - so this is the case that should never happen rather than
     * the usual path. It exists because the cost of being wrong is the player's items appearing to be
     * gone, and the cost of being needlessly right is one packet.
     */
    private static final long PREDICTED_INVENTORY_DEADLINE_MILLIS = 250L;
    /**
     * How many item-stack requests may be outstanding before their ids stop being remembered.
     *
     * <p>The set exists to tell a refusal of one of ours from an answer to something else, and a
     * client that clicked faster than the backend answered would otherwise grow it without bound.
     */
    /** No item-stack request is outstanding. A real request id is negative. */
    private static final int NO_ITEM_REQUEST = 0;
    /**
     * How many clicks may be waiting to be translated before they start being dropped.
     *
     * <p>One move is in flight at a time, so a client clicking faster than the backend answers would
     * otherwise grow this without bound. Dropping the click and sending the window back undoes the
     * client's own prediction, which is the honest answer to a click this side will not carry out.
     */
    private static final int MAX_QUEUED_CLICKS = 32;
    /**
     * How long a move may be in flight before the plan behind it is abandoned.
     *
     * <p>Every backend seen answers within a tick or two. What this guards against is one that never
     * does: the queue would stall, and every click after it would be silently swallowed.
     */
    private static final long ITEM_REQUEST_DEADLINE_MILLIS = 2_000L;
    private static final long KEEP_ALIVE_INTERVAL_MILLIS = TimeUnit.SECONDS.toMillis(10);
    private static final long KEEP_ALIVE_TIMEOUT_MILLIS = TimeUnit.SECONDS.toMillis(15);
    private static final int MAX_QUEUED_BEDROCK_PACKETS = 256;
    /** Blocks of height in one section, on both editions. */
    private static final int SECTION_HEIGHT = 16;
    /**
     * How many columns may be held waiting for a request slot: enough for the largest view,
     * with headroom for a backend that streams
     * ahead, and the cap is what stops one that never answers from growing this without limit.
     */
    private static final int MAX_PENDING_COLUMNS = 1100;
    /**
     * How many sub-chunk requests may be outstanding at once.
     *
     * <p>This is not a performance tuning knob: the host's direct frontend admits a bounded number
     * of packets in flight towards the backend and <em>closes the connection</em> when that is
     * exceeded. A backend streaming a whole view at once produced one request per column in a single
     * burst, which went over that bound and took the session down a few seconds after the player
     * joined. So the burst is spread instead - a request goes out as an earlier column completes -
     * and the bound is far enough below the host's that ordinary movement and chat still fit beside
     * it.
     */
    private static final int MAX_REQUESTS_IN_FLIGHT = 64;
    private static final long BACKEND_START_TIMEOUT_MILLIS = TimeUnit.SECONDS.toMillis(20);
    /**
     * Every world Join Game declares.
     *
     * <p>A Java client refuses to respawn into a world it was never told exists, and a hub sends
     * its players between backends by changing dimension - through a dimension picked for not being
     * the one they are in. Naming only the world the player joins in would make the first such
     * switch fatal, so all three are declared, exactly as a vanilla server does.
     */
    private static final List<String> EVERY_WORLD = List.of(
            BedrockDimension.OVERWORLD.javaDimensionType(),
            BedrockDimension.NETHER.javaDimensionType(),
            BedrockDimension.END.javaDimensionType());
    private static final String DIMENSION_TYPE_REGISTRY = "minecraft:dimension_type";
    private static final String BIOME_REGISTRY = "minecraft:worldgen/biome";
    private static final String OVERWORLD = "minecraft:overworld";
    private static final String DEFAULT_BIOME = "minecraft:plains";
    /** Bedrock anchors a player at eye height where Java uses the feet ({@code MOVE-011}). */
    private static final double BEDROCK_EYE_HEIGHT = BedrockFeet.EYE_HEIGHT;
    /**
     * How far the backend's own idea of the player may be from the client's before it is
     * worth saying so. The publisher centre is a block position and the backend lags the
     * client by a tick or two, so anything inside a chunk is ordinary.
     */
    private static final double BACKEND_POSITION_TOLERANCE = 16.0;
    /**
     * How far the backend's own simulation of the player may be from where the Java client has them
     * before the client is pulled back onto it, in blocks.
     *
     * <p>The two editions do not move alike and never will: a Java client predicts its own movement
     * with Java's rules and the backend simulates the same player with Bedrock's, so they disagree
     * a little all the time and the backend says so on nearly every tick. Acting on every one of
     * those would rubber-band the player constantly, and acting on none of them is what let a
     * running player's two bodies end up in different parts of the world. So the disagreement is
     * allowed to stand while it is small and is closed when it is not, which bounds it at roughly
     * this distance however long the player runs.
     *
     * <p>It has to clear the honest lag between the two - the backend answers a position the client
     * had a round trip ago, and a sprinting player covers about 0.28 blocks a tick - which is why it
     * is blocks rather than fractions of one. {@code -Dendlinkjava.movementTolerance=} overrides it
     * without a rebuild, because the right value is the sort of thing only a live server settles.
     */
    private static final double MOVEMENT_CORRECTION_TOLERANCE =
            positiveProperty("endlinkjava.movementTolerance", 2.0);
    private static final boolean EASE_CORRECTIONS =
            !"false".equals(System.getProperty("endlinkjava.easeCorrections"));
    /**
     * How many ticks of the player's own speed are added to that tolerance.
     *
     * <p><b>Two engines predicting the same player come apart at a rate proportional to how fast
     * that player is going</b>, so a distance that is a real disagreement for someone walking is the
     * ordinary state of affairs for someone at the top of a sprint-jump. A fixed distance has to be
     * one or the other and was both in the wrong direction: sixty-five seconds of deliberately
     * awkward movement - *"really heavily running around jumping sprinting and going on
     * launchpads"* - obeyed three corrections, and two of them were **2.1 blocks**, sitting a
     * tenth of a block over a two-block bound while the player was moving at about 0.6 blocks a
     * tick. A hard teleport, which stops the client's prediction dead, for a tenth of a block.
     *
     * <p>The scale is the player's own reported velocity, which is measured rather than assumed:
     * about 0.13 walking, 0.28 sprinting, 0.6 at the top of a sprint-jump. So a walking player is
     * still held to roughly two blocks and a sprint-jumping one is allowed nearly four, which is
     * what those two corrections needed and is still nowhere near the thirteen blocks a plate
     * flight produces.
     *
     * <p>What it costs is that another player may see this one further from where they really are
     * while they are moving fast, which is the same trade the fixed bound was already making and is
     * bounded in the same way.
     */
    private static final double CORRECTION_DIVERGENCE_TICKS =
            positiveProperty("endlinkjava.correctionDivergenceTicks", 3.0);
    /**
     * The fastest the player may be counted as going when that tolerance is worked out, in blocks
     * per tick.
     *
     * <p><b>The speed is the client's own, so without this the thing being checked would set the
     * size of the check.</b> A client that reports a leap of forty blocks in one tick reports a
     * speed of forty, which would buy it a hundred-and-twenty-block tolerance and with it silence
     * from the very correction that leap should have produced - each lie making the next one
     * cheaper. That is a bad shape whether or not anything ever walks through it, and the clamp
     * costs nothing: a sprint-jump is about 0.6 blocks a tick and this is well above anything a
     * player reaches on their own feet, so no honest movement is affected by it and no dishonest
     * one is worth more than an honest sprint-jump.
     *
     * <p>None of this is what stops a cheat - the backend simulates the player from the input and
     * ignores the position it is sent, which is a thing this project learned the hard way and wrote
     * down in *The movement fault*. Suppressing a correction only decides whether the Java client is
     * pulled back on its own screen. It is bounded anyway, because a bound nobody has to reason
     * about is worth more than one that is merely probably fine.
     */
    private static final double CORRECTION_SPEED_CEILING =
            positiveProperty("endlinkjava.correctionSpeedCeiling", 1.0);
    /**
     * The least time between two corrections of the player's own position, in milliseconds.
     *
     * <p>A correction is a hard teleport on the Java side - it stops the client's own prediction
     * dead - so a backend that disagrees persistently must not be able to turn that into a teleport
     * every tick. Four a second is enough to hold a player who is drifting and few enough to be
     * invisible when they are not.
     */
    private static final long MIN_CORRECTION_INTERVAL_MILLIS =
            (long) positiveProperty("endlinkjava.movementCorrectionIntervalMillis", 250.0);
    /**
     * How far a reposition has to move the player to be one at all, in blocks.
     *
     * <p>The hub teleports the player to where they already are, repeatedly. Obeying that is not
     * wrong so much as pointless, and it is not free: every one of them is a hard teleport that
     * stops the Java client's own prediction and asks it for an acknowledgment. Measured live -
     * {@code put the Java client where the backend has them (teleport TELEPORT), 0.0 blocks away}.
     */
    private static final double REPOSITION_DEADBAND = 0.1;
    /**
     * How long after a launch the two editions are left to disagree, in milliseconds.
     *
     * <p><b>A launch is applied by both sides and not at the same instant, and the backend is
     * always first.</b> Measured on the hub's plate, eight milliseconds apart:
     *
     * <pre>
     * 21:45:11.357  forwarded the backend's own velocity to the Java client: (0.000, 0.850, -2.717)
     * 21:45:11.365  put the Java client where the backend has them (movement correction):
     *               (0.50, 98.85, -9.58) rather than (0.50, 98.00, -7.02), 2.7 blocks apart
     * </pre>
     *
     * <p>That disagreement <em>is</em> the launch: 2.56 in Z and 0.85 in Y, which is one tick of the
     * very velocity on the line above it. The backend had already advanced its own simulation by a
     * tick and the Java client had not yet been handed the packet. Obeying it teleports the player
     * a tick's worth <em>forward</em> and then the velocity arrives and carries them the same tick
     * again - the launch applied twice - and for the rest of the flight the backend stays about a
     * tick ahead, which is outside the tolerance for the whole of it. Four hard teleports a second,
     * on the one manoeuvre in the game where the player is least able to absorb one. Reported as
     * "after the boost pad it's very unstable and corrects the movement a few times".
     *
     * <p>So a launch is left alone. The two editions' air physics are not the same and a player in
     * the air <em>must</em> come apart from a simulation of them; a hard teleport in the middle of
     * that also throws away the client's velocity, which makes the next tick's disagreement worse
     * rather than better. The landing is where they are put back together, in one correction rather
     * than a dozen.
     *
     * <p>This is the settling time, which covers the round trip and the first ticks and applies
     * whether or not the player has left the ground yet - at the moment the plate fires they are
     * still standing on it.
     */
    private static final long LAUNCH_SETTLE_MILLIS =
            (long) positiveProperty("endlinkjava.launchSettleMillis", 500.0);
    /**
     * The longest a launch may go on suppressing corrections, in milliseconds.
     *
     * <p>Past the settling time the suppression lasts only while the player is off the ground, so
     * this is the bound on a player who never lands - thrown into a hole, or a backend that stopped
     * answering. The hub's own plates are airborne for about 1.3 seconds.
     */
    private static final long LAUNCH_FLIGHT_MILLIS =
            (long) positiveProperty("endlinkjava.launchFlightMillis", 4_000.0);
    /**
     * How fast the player must still be going for a launch to count as going on, in blocks a tick.
     *
     * <p>A grounded client reports the gravity it had before the floor took it, which is 0.0784, and
     * a walk is 0.13. This sits between the two, so a player who has come to rest ends the launch
     * window whatever they claim about the ground under them.
     */
    private static final double LAUNCH_MOVING_BLOCKS_PER_TICK =
            positiveProperty("endlinkjava.launchMovingBlocksPerTick", 0.1);
    /**
     * How often the reposition log may repeat, so a persistent disagreement is visible but bounded.
     *
     * <p>One a second rather than one every five. At five seconds a burst of corrections shows only
     * its first, and the burst is the interesting thing: the launch-plate session logged one line
     * out of the four corrections it obeyed in that window, and the 41-block one that mattered most
     * was among the three that were not printed. A correction firing four times a second still
     * cannot write more than one line a second.
     */
    private static final long REPOSITION_LOG_INTERVAL_MILLIS = 1_000L;
    /**
     * How often the movement summary is written, in milliseconds.
     *
     * <p>Long enough that the input rate it prints is a rate rather than a sample - a hundred ticks
     * go into each line - and short enough that one lap of a hub is several of them.
     */
    private static final long MOVEMENT_REPORT_INTERVAL_MILLIS = 5_000L;
    /**
     * How many teleports are traced by id, sent and confirmed.
     *
     * <p>A teleport the client never confirms is invisible without this, and it is worth naming: it
     * is the difference between a correction that lands and one that is sent again a second later.
     */
    private static final int MAX_TELEPORT_TRACES = 12;
    /**
     * The largest velocity that will be handed to the Java client, in blocks per tick per axis.
     *
     * <p>The backend's own launchers are well inside this - the hub's plates are about 2.7 - and it
     * exists so that a nonsense value from a backend cannot throw a Java client across the world.
     */
    private static final double MAX_VELOCITY_BLOCKS_PER_TICK = 10.0;
    /**
     * Relative-position bits for a Java teleport: {@code X | Y | Z | Y_ROT | X_ROT}.
     *
     * <p>With every position and rotation bit relative and the three delta bits absolute, the packet
     * moves the player nowhere and sets their velocity outright, which is how a backend's knockback
     * or launch reaches a Java client without also teleporting them.
     */
    private static final int RELATIVE_EXCEPT_DELTA = 0x1f;
    private static final int RELATIVE_ENTIRELY = 0xff;
    private static final int WATER_LEVELS = 16;

    /** The Java socket operations this session borrows from its owning connection. */
    interface Channel {
        void write(byte[] packet) throws IOException;

        DecodedServerbound read() throws IOException;

        void readTimeout(long millis) throws IOException;
    }

    private final BlockBatchChannel channel;
    private final Java776Facts facts;
    private final Java776ClientboundEncoder encoder;
    private final BedrockWorldEvents worldEvents;
    private final JavaChunkView view;
    private boolean columnsOpen;
    private static final long LIGHT_SETTLE_NANOS = TimeUnit.MILLISECONDS.toNanos(200);
    private static final long LIGHT_SETTLE_LATEST_NANOS = TimeUnit.MILLISECONDS.toNanos(1500);
    private static final int LIGHT_SETTLES_PER_PACKET = 1;
    private static final int MAX_HOT_COLUMNS = 48;
    private final java.util.LinkedHashSet<SentColumn> hotColumns = new java.util.LinkedHashSet<>();
    private final java.util.LinkedHashSet<Long> lightDirty = new java.util.LinkedHashSet<>();
    private long lastColumnArrivedAt;
    private long lightDirtySince;
    private BedrockDimension lightDimension;

    private final Java776ChunkEncoder chunkEncoder;
    private final Java776Connections joints;
    private final BlockShapes blockShapes;
    /**
     * Columns the client already has, kept until the seam on each of their four sides has been
     * settled against a delivered neighbour. One at the edge of the view never gets all four, so
     * the map is capped as well.
     */
    /**
     * The Java state last sent for a block by a single block update, per column.
     *
     * <p>What makes a repeated update recognisable as one. It is keyed by what the Java client was
     * told rather than by the backend's id for the block, because the two id spaces a backend switch
     * crosses are not the same for every block, and a comparison in the backend's terms missed
     * exactly the stairs and walls a restating backend repeats. A column sent again replaces the
     * client's copy of every block in it, so it forgets that column's entries.
     */
    private final Map<Long, Map<Long, Integer>> blockUpdatesSent = new java.util.HashMap<>();
    private final int waterStateId;

    private final java.util.LinkedHashMap<Long, SentColumn> sentColumns =
            new java.util.LinkedHashMap<>();
    private final java.util.HashMap<Long, PackedColumn> bedrockColumns = new java.util.HashMap<>();
    /**
     * The displays drawing the backend's own blocks, by the column they stand in.
     *
     * <p>A backend's block is not a Java block state: it is an item display carrying a model, with
     * an invisible block underneath for the player to walk into. So something has to remember which
     * entities are drawing which column, and take them away again when that column goes - a display
     * left behind is a crate floating where the ground used to be.
     *
     * <p>Keyed the same way {@link #bedrockColumns} is and emptied beside it, so the two cannot
     * disagree about which columns this side is holding.
     */
    private final java.util.HashMap<Long, java.util.HashMap<Long, DrawnBlock>> blockDisplays =
            new java.util.HashMap<>();
    /**
     * What each of the backend's block ids is drawn as, or null for one that is drawn as a state.
     *
     * <p>The same shape as {@link #customBlockStates} and filled at the same time: resolving a
     * runtime id means reading the backend's declaration and the operator's mapping, and neither
     * changes for the life of a backend.
     */
    private final java.util.Map<Integer, BlockDisplay> customBlockDisplays =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** A model to hang on a display where one of the backend's blocks stands, and its turn. */
    private record DrawnBlock(int entityId, BlockDisplay display) {
    }

    private record BlockDisplay(String model, int yaw) {
    }

    private final BedrockBlockMapping blockMapping;
    /** The Education Edition blocks, which the generated mapping has no Java block for. */
    private final BedrockEducationBlocks educationBlocks;
    /** The player's own effects, held under {@link #bedrockLock}; see {@link #onMobEffect}. */
    private final BedrockMobEffects effects = new BedrockMobEffects();
    /**
     * The last legacy request id a placement was sent under, which never repeats within a session.
     *
     * <p>Held under {@link #bedrockLock} because a use reads the held slot under it already, and the
     * id and the slot it names have to be the same pair the backend is answered about.
     */
    private int legacyRequestId;
    private final int airStateId;
    private final int biomeId;
    private final AuthenticatedProfile profile;
    private final FrontendConnection frontend;
    private final Consumer<String> logger;
    private final int maximumPlayers;
    private final String namePrefix;

    private final BedrockClientHandshake handshake;
    private static final long COLUMN_OVERDUE_NANOS = 40_000_000L;
    private static final long COLUMN_LONGEST_REST_NANOS = 250_000_000L;
    private long columnRestNanos = COLUMN_OVERDUE_NANOS;

    private record QueuedColumn(int chunkX, int chunkZ, BedrockDimension dimension, PackedColumn decoded,
            PackedColumn bedrockDecoded, List<NbtMap> blockEntities) {
    }

    private final Map<Long, QueuedColumn> queuedColumns = new LinkedHashMap<>();
    private final Map<Long, List<Runnable>> heldForColumn = new java.util.HashMap<>();
    private static final int MAX_HELD_PER_COLUMN = 65_536;
    private volatile boolean columnsDeferred;
    private long columnBuiltAt;
    static volatile long columnBuildDelayMillis;

    private final Object bedrockLock = new Object();
    private final Deque<Java776Text> queuedMessages = new ArrayDeque<>();
    private final BedrockTabList tabList = new BedrockTabList();
    private final BedrockEntityTracker entities = new BedrockEntityTracker(JAVA_ENTITY_ID);
    private final BedrockRiding riding;
    /**
     * The scoreboard team each listed player is put in to draw their backend name tag above their
     * head, guarded by {@link #bedrockLock}.
     *
     * <p>A Java client draws a player's name tag as team prefix + profile name + team suffix - the
     * tab list's display name is not drawn above a player's head, and neither is the entity's own
     * custom name - so a backend name tag only reaches the head through a team.
     */
    private final Map<UUID, PlayerTeam> playerTeams = new java.util.HashMap<>();

    /**
     * Name tags that arrived before their body did, by runtime entity id, guarded by
     * {@link #bedrockLock}. An idle player's tag is sent once, at the spawn, and never again.
     */
    private final Map<Long, String> pendingNames = new java.util.HashMap<>();

    /** The team a listed player is in, and the profile name they are known by. */
    private record PlayerTeam(String team, String profileName) {
    }
    /**
     * The scoreboard, guarded by {@link #bedrockLock} like the tab list it borrows names from.
     *
     * <p>A line whose scorer is a real player is owned by that player's Java profile name, so the
     * board is given the same lookup the tab list was built from rather than one of its own.
     */
    private final BedrockScoreboard scoreboard;
    /**
     * The boss bars up right now, guarded by {@link #bedrockLock}: filled from the backend thread
     * and read again when the Java client is ready to be told, which is the other one.
     */
    private final BedrockBossBars bossBars = new BedrockBossBars();
    private final BedrockLocatorBar locatorBar = new BedrockLocatorBar();
    /** The backend's command list, guarded by {@link #bedrockLock} for the same reason. */
    private final BedrockCommandTree commandTree = new BedrockCommandTree();
    /**
     * The game mode and the abilities the backend has given the player, guarded by
     * {@link #bedrockLock} for the same reason as the bars above it: the backend says all of it
     * before the Java client can be told any of it.
     */
    private final BedrockAbilities abilities = new BedrockAbilities();
    /**
     * The Java profile name of every player drawn, by the unique entity id the other edition names
     * them by. Bounded by the entity tracker's own cap, because it is filled from the same packet.
     */
    private final Map<Long, String> profileNames = new LinkedHashMap<>();
    /**
     * The player's own inventory, guarded by {@link #bedrockLock}: it is filled from the backend
     * thread and read when the Java client is told about it, which can be either thread.
     */
    private final BedrockInventory inventory;
    private final BedrockWorldClocks clocks;
    /** The clock rates already reported, so a start or a stop is logged and a tick is not. */
    private final java.util.Set<String> loggedClockRates =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.concurrent.atomic.AtomicInteger inventoryStateId =
            new java.util.concurrent.atomic.AtomicInteger();
    private final int playerEntityType;
    /** What a stack lying on the ground is drawn as, which is an entity of its own on both sides. */
    private final int itemEntityType;
    /** The damage a client is told about when the other edition does not say what did it. */
    private final int genericDamageTypeId;
    /** The noise a hit makes, which neither edition's wire carries and both clients expect. */
    private static final BedrockSounds.Sound ATTACK_SOUND =
            new BedrockSounds.Sound("minecraft:entity.player.attack.strong", BedrockSounds.PLAYERS);
    private static final String DAMAGE_TYPE_REGISTRY = "minecraft:damage_type";
    private final java.util.Set<String> unhandledLogged =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private volatile boolean joined;
    private final Object radiusLock = new Object();
    private int radiusSent = -1;
    private volatile boolean terrainReady;
    /** Whether the player has been told what they are known as, which is worth saying once. */
    private volatile boolean announced;
    /**
     * Whether the world being loaded is the one the backend itself declared, rather than a world
     * the player is only passing through.
     *
     * <p>A handover inside one dimension is sent as two changes - one to a dimension picked for
     * being the wrong one, then one to the real target - and only arriving in the second of those
     * is arriving. Ending the loading screen on the first is not merely early: the host reads that
     * as the acknowledgment for the whole handover and finishes it before the real world has been
     * named. Measured, once this was sent on every arrival: {@code Completed backend switch reset
     * for tntrun} thirty milliseconds <em>before</em> {@code moved the Java client into
     * minecraft:overworld}.
     */
    private volatile boolean arrivingInBackendWorld;
    private volatile long bedrockRuntimeEntityId;
    /**
     * The player's own unique entity id, which is what the backend names its abilities packets by.
     *
     * <p>Not the runtime id beside it: the two are different numbers for the same player, and an
     * abilities packet carries this one.
     */
    private volatile long bedrockUniqueEntityId;
    /**
     * Whether the Java client is flying, as the last thing either side said about it.
     *
     * <p>Both halves are needed and taking only the client's own toggle was wrong. A backend says
     * nothing when a flight <em>starts</em> - that is the client's toggle and nothing else - but it
     * does carry {@code FLYING} in the abilities of a player who is <em>already</em> flying, which
     * is what arrives on a join or a backend switch. A player who came back still flying therefore
     * never toggled anything, and everything hung off the toggle silently did not happen to them.
     */
    private volatile boolean javaFlying;
    /** Whether a walking key was held on the previous tick, guarded by {@link #positionLock}. */
    private boolean wasHoldingDirection;
    private volatile BedrockDimension dimension;
    private volatile int backendDimensionId;
    private volatile BedrockChunkReader chunkReader;
    private final BedrockBlockEntities blockEntities;
    private final BedrockLiveBlockEntities liveBlockEntities;
    private final BedrockPistons pistons;
    private final Map<UUID, Integer> multiRecipes = new java.util.HashMap<>();
    private final BedrockItemFrames itemFrames;
    private volatile Vector3i timedBreak;
    private int timedBreakFace;
    private long timedBreakAt;
    private volatile Vector3i emptyFrameBreak;
    private int emptyFrameFace;
    private long emptyFrameBreakAt;
    private volatile String[][] signShown;
    private volatile SignToOpen signToOpen;
    private volatile boolean noteActionsSeen;
    private static final Set<String> STATE_ONLY_BLOCK_ENTITIES = Set.of("Bed", "FlowerPot",
            "ItemFrame", "GlowItemFrame");
    private static final int BEDROCK_LID_EVENT = 1;
    /** What the operator says the backend's own content should look like. Never null. */
    private final EndlinkJavaContent content;
    /** What the backend's own entity types declare as properties, learnt at join. */
    private final BedrockEntityProperties entityProperties = new BedrockEntityProperties();
    /**
     * The blocks this backend declares for itself, out of its own Start Game.
     *
     * <p>Replaced whole at every Start Game, which is every backend switch: the next server's blocks
     * are not this one's, and a hash left over from the last one would draw the wrong thing rather
     * than nothing.
     */
    private volatile BedrockCustomBlocks customBlocks = BedrockCustomBlocks.NONE;
    /**
     * The Java state each of this backend's own block ids resolves to, worked out once each.
     *
     * <p>A chunk asks for the same handful of ids thousands of times and the answer runs through a
     * mapping lookup and a placeholder resolution, so it is worth remembering. Cleared with the
     * declarations it was derived from.
     */
    private final Map<Integer, Integer> customBlockStates = new ConcurrentHashMap<>();
    /** The backend item identifiers already named in the log, so each is named once. */
    private final Set<String> reportedPlaceholderItems = ConcurrentHashMap.newKeySet();
    /** Java own interaction entity: a box and nothing else, which is what a display has not got. */
    private final OptionalInt interactionEntityType;
    /** Java item display, which is what one of the backend's own blocks is drawn as. */
    private final OptionalInt itemDisplayEntityType;
    /** Java's text display, which is what a Bedrock hologram becomes, or empty if the catalog lacks it. */
    private final OptionalInt textDisplayEntityType;
    /** The address of the pack last pushed to this client, so a switch does not push it again. */
    private volatile String pushedResourcePackUrl;
    /** The same, for the pack EndlinkJava ships rather than the operator's own. */
    private volatile String pushedShippedPackUrl;
    /** The addresses of the operator's own served packs already pushed, so none is pushed twice. */
    private final Set<String> pushedServedPackUrls = ConcurrentHashMap.newKeySet();
    /** Which pack the fonts are in, so another pack's answer is not read as an answer about it. */
    private volatile UUID shippedPackId;

    private final Set<UUID> servedPacksMissing = ConcurrentHashMap.newKeySet();

    private volatile boolean servedPackMissing;

    private final Set<UUID> requiredPacks = ConcurrentHashMap.newKeySet();
    /**
     * Whether this client has said the operator's pack is loaded and its fonts are live.
     *
     * <p>Nothing is drawn on more than one line until it has. Without the pack the shifted fonts do
     * not exist, so the rows fall back to the client's default font and draw on top of one another
     * while the winding-back still applies - which is worse than the one flattened line the client
     * would otherwise get.
     */
    private volatile boolean packLoaded;
    /**
     * Columns whose block data has been asked for but not yet delivered, keyed by packed chunk
     * coordinate. Bounded because the entries are created by the backend, not by this session.
     */
    private final Map<Long, PendingColumn> pendingColumns = new LinkedHashMap<>();
    /** Columns the backend has sent that are waiting for a request slot. */
    private final Deque<ColumnRequest> deferredColumns = new ArrayDeque<>();

    private static final long COLUMN_TEND_NANOS = 50_000_000L;
    private static final long COLUMN_ANSWER_NANOS = 3_000_000_000L;
    private static final long COLUMN_MISSING_NANOS = 1_000_000_000L;
    private static final long COLUMN_RETRY_NANOS = 250_000_000L;
    private static final long COLUMN_RETRY_LONGEST_NANOS = 60_000_000_000L;
    private static final int COLUMN_ATTEMPTS = 6;
    private static final long LATENCY_HOLD_NANOS = 2_000_000_000L;
    private static final double STALE_POSITION_BLOCKS = 8.0;
    private static final long STALE_POSITION_NANOS = 5_000_000_000L;

    private record ColumnRetry(long at, int attempts) {
    }

    private record HeldLatency(long timestamp, long deadline) {
    }

    private final Map<Long, ColumnRetry> columnRetries = new LinkedHashMap<>();
    private final Deque<HeldLatency> heldLatency = new ArrayDeque<>();
    private volatile boolean columnsAreRequested;
    private long columnsTendedAt;
    private long teleportSentAt;

    /** One column still to be asked for, once there is room in flight for it. */
    private record ColumnRequest(int chunkX, int chunkZ) {
    }

    /**
     * Guards the player's own position and the input built from it.
     *
     * <p>Two threads write it: the Java reader, from what the client says, and Endlink's backend
     * thread, when the backend puts the player somewhere. Taking it on both sides is what stops a
     * correction from landing between reading the position and reporting it, which would send the
     * backend an input tick half in each place.
     */
    private final Object positionLock = new Object();

    private boolean teleportAcknowledged;
    private boolean spawnTeleportSent;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private boolean onGround;
    private boolean horizontalCollision;
    /**
     * What the client last said it is holding, which is nothing until it says otherwise.
     *
     * <p>A Java client sends {@code player_input} when its keys change and not otherwise, so this is
     * a latch rather than a per-tick reading - and a player nudged before their first key press is
     * not walking.
     */
    private BedrockMovementInput.Keys heldKeys = BedrockMovementInput.Keys.of(0);
    /**
     * The next item-stack request id, which counts down rather than up.
     *
     * <p>A real client's are negative and descending - the capture shows {@code -3} then {@code -5}.
     * What the server needs of them is only that they never repeat, because it answers each request
     * by the id the request carried.
     */
    private int nextItemRequestId = -1;
    /**
     * Whether the backend has been told the player's inventory is open.
     *
     * <p>A Bedrock backend validates an item-stack request against a container it believes is open,
     * and a real client opens the player's own inventory with an {@code InteractPacket} before it
     * ever clicks a slot in it. Java never says so - there is no packet for opening your own
     * inventory, only one for closing it - so the first click is what says it, and Java's own
     * {@code container_close} is what takes it back.
     */
    private boolean backendInventoryOpen;
    /** Whether that packet is still owed to the host, which is never sent under the lock. */
    private boolean openInventoryOwed;

    private int backendInventoryWindowId = ContainerId.INVENTORY;
    /**
     * When the Java client last changed its own inventory on its own authority, or zero.
     *
     * <p>A Java client does not wait to be told what a drop did: it empties the slot itself and
     * expects the server to correct it if it was wrong. So "the backend has not changed anything
     * since it last spoke" is <em>not</em> the same as "the client already knows", and treating them
     * as the same is what left a player with nothing after four drops a server had given straight
     * back - its answer matched this side's view exactly, so nothing was sent, and the client
     * went on believing its own guess. Any other action resent the whole window and everything
     * reappeared, which is what made it look intermittent.
     */
    private long clientPredictedInventoryAt;
    /**
     * The form the player is being shown, or zero for none.
     *
     * <p>A backend waits for an answer to every form it sends, so this is also what says an answer
     * is still owed: a Bedrock server waits for an answer to every form it sends, for ever, so a
     * player who walks away from one leaves it still asking.
     */
    private int openFormId;
    /** Whether that form's answer is a yes/no rather than a button index. */
    private boolean openFormIsModal;
    private BedrockForms.CustomForm openCustomForm;
    /** How many of the window's slots are buttons, the rest being the player's own inventory. */
    private int openFormButtons;
    /**
     * The container the backend has opened in front of the player, or null for none.
     *
     * <p>Only one at a time, which is what both editions allow: a player has their own window and at
     * most one other thing open.
     */
    private BedrockContainerWindow openWindow;
    private Vector3i beaconAt;
    private final BedrockHorseScreen horseScreen = new BedrockHorseScreen();
    private final BedrockHud hud = new BedrockHud();
    private final BedrockTrading trading = new BedrockTrading();
    private BedrockStationRecipes stationRecipes = BedrockStationRecipes.NONE;
    private int pendingTradeSelection = -1;
    private int pendingHandSwaps;
    private boolean closeInventoryWhenSettled;
    private boolean stationRecipesSent;
    /**
     * The last name typed into an anvil, which is remembered rather than sent - see
     * {@link #onJavaRenameItem}. Cleared with the window, because a name belongs to the window it
     * was typed into.
     */
    private String typedItemName = "";
    /**
     * The three offers the open enchanting table is showing, kept because a button click names one
     * by position and the request names it by the offer's own network id.
     */
    private List<org.cloudburstmc.protocol.bedrock.data.inventory.EnchantOptionData> enchantOptions =
            List.of();
    /**
     * Where the barrels and shulker boxes are, because the packet that opens one calls it a chest.
     * See {@link #rememberChestlike}.
     */
    private final java.util.LinkedHashMap<Long, BedrockContainerWindow.Chestlike> chestlikeBlocks =
            new java.util.LinkedHashMap<>();

    /** How many chest-shaped blocks are remembered at once, which is far more than a player opens. */
    private static final int MAX_REMEMBERED_CHESTLIKE = 4096;
    /**
     * A container the backend has opened whose contents have not arrived yet.
     *
     * <p>How many slots it has is not in {@code ContainerOpenPacket} - a chest and a double chest
     * are both {@code CONTAINER} - and Java has a different menu per size, so the window cannot be
     * opened until the backend has said. It says it in the very next packet.
     */
    private PendingContainer pendingContainer;
    /** Clicks the client has made and this side has not finished translating. */
    private final Deque<ContainerClick> queuedClicks = new ArrayDeque<>();
    /**
     * What the backend says can be made, which is the only thing that fills a result slot.
     *
     * <p>Empty until the backend sends its list, which it does once at join and again on a switch.
     * A grid matched against an empty list makes nothing, which is what a Java player saw for the
     * whole time this was not read.
     */
    private BedrockRecipes recipes = BedrockRecipes.EMPTY;
    /** The window the current plan is about. */
    private JavaWindow currentWindow;
    /**
     * The moves the current click asked for, grouped into the requests that will carry them.
     *
     * <p>A batch is one request. Most are one move - a click moves one stack, and the next move has
     * to name the stack network ids the backend hands back for this one. Laying a recipe book entry
     * out is the exception and the reason this is a list of lists: it fills every square of the grid
     * at once, and doing that a square at a time meant a round trip to the backend for each, which
     * a player timed against vanilla and found wanting.
     */
    private List<List<WindowClickPlan.Move>> currentMoves = List.of();
    private int currentMove;
    /** The request the backend has not answered, or {@link #NO_ITEM_REQUEST}. */
    private int outstandingRequestId = NO_ITEM_REQUEST;
    /** What that request moved, as it was before, so a refusal can put it back. */
    private ItemRequestUndo outstandingUndo;
    /** When that request went out, which is what a backend that never answers is caught by. */
    private long itemRequestSentAt;
    /**
     * Whether anything has moved since the windows were last sent.
     *
     * <p>A plan is several moves and the client is told once, at the end: it has drawn its own
     * prediction of the whole click already, and sending a half-finished window in the middle would
     * take that away and put it back.
     */
    private boolean itemRequestsMovedSomething;

    /** What one position of a window held before the move that is in flight. */
    private record PositionBefore(int position, ItemData item) {
    }

    /** One move's worth of undo: the window it was in, and what it moved as it was before. */
    private record ItemRequestUndo(JavaWindow window, List<PositionBefore> positions) {
    }

    /** A backend container waiting for the contents that say how big it is. */
    private record PendingContainer(int bedrockContainerId, ContainerType type,
            BedrockContainerWindow.Chestlike block, String title, String blockName, long openedAt) {
    }
    /**
     * The chunk the Java client has been told to keep its world around, packed x and z.
     *
     * <p>Not a cache and not an optimisation. A Java client keeps a square of columns centred on
     * whatever {@code set_chunk_cache_center} last named and <b>silently discards every chunk that
     * arrives outside it</b> - {@code ClientChunkCache.replaceWithPacketData} drops it with one
     * line in the client's own log and nothing on screen. So the centre has to follow the player,
     * or terrain simply stops arriving once they are further from it than the view distance.
     *
     * <p>This is what made TNT Run's arena a void: the player was teleported 2,900 blocks, the
     * backend sent all 115 columns of the arena, this side translated and forwarded every one of
     * them, and the client threw all 115 away because the centre still named the lobby. The hub
     * never showed it because nobody walks five chunks from its spawn.
     */
    private long centreChunk = Long.MIN_VALUE;
    /**
     * The player's condition as the backend last stated it.
     *
     * <p>Bedrock keeps all three as named attributes rather than in a packet of their own, so this
     * is where they are gathered before Java's single {@code set_health} can be built from them.
     */
    private float health = FULL_HEALTH;
    private int food = FULL_FOOD;
    private float saturation = FULL_FOOD;
    /**
     * How much health the backend says the player may have, which is not always twenty.
     *
     * <p>Bedrock does not send this on its own either - it is the {@code maximum} of the same
     * {@code minecraft:health} attribute the value above comes from, so it costs nothing to read
     * and everything to ignore. Java clamps the heart bar to it and draws half a heart per point,
     * so a backend whose whole premise is a changing maximum was drawn ten unchanging hearts until
     * this was carried across.
     */
    private float maximumHealth = FULL_HEALTH;
    /**
     * The experience level and how far across the bar the player is, as the backend last said.
     *
     * <p>Two more of the same attributes, and the only two Java draws that this side used to throw
     * away entirely: a Java player had no bar, no number and no green at all, however much a
     * backend had given them. That is not only a missing decoration - an enchanting table states
     * its three offers as level costs, so a player who cannot see their level cannot read the only
     * numbers the table gives them.
     */
    private boolean conditionKnown;
    private int experienceLevel;
    private float experienceProgress;
    /** Whether the player is dead, which is the difference between a respawn and a world change. */
    private boolean dead;
    /** When the health reached zero, while the message that names the death is still awaited. */
    private long diedAt;
    /** No interaction is waiting to be acknowledged. A real sequence is not negative. */
    private static final int NO_SEQUENCE = -1;
    /**
     * How long an acknowledgement waits for the block it is about to change.
     *
     * <p>Long enough for a backend a tick or two away, short enough that an interaction which
     * changes nothing does not hold the client's next prediction.
     */
    private static final long BLOCK_ACK_DEADLINE_MILLIS = 300L;
    /** The interaction whose acknowledgement is waiting on a block, guarded by positionLock. */
    private int heldAckSequence = NO_SEQUENCE;
    private long heldAckBlock;
    /** The other block one interaction can change: the face a placed block lands against. */
    private long heldAckAlsoBlock;
    private long heldAckAt;

    /**
     * Where a block placed against each face lands, in Java's own face order.
     *
     * <p>{@code DOWN, UP, NORTH, SOUTH, WEST, EAST} - which is Bedrock's numbering too, so the face
     * itself crosses unchanged and only this offset is needed.
     */
    private static final int[] FACE_X = {0, 0, 0, 0, -1, 1};
    private static final int[] FACE_Y = {-1, 1, 0, 0, 0, 0};
    private static final int[] FACE_Z = {0, 0, -1, 1, 0, 0};
    /** The teleport the client has yet to confirm, or {@link #NO_TELEPORT}. */
    private int pendingTeleportId = SPAWN_TELEPORT_ID;
    private int lastTeleportId = SPAWN_TELEPORT_ID;
    private long lastCorrectionAt;
    private long lastRepositionLoggedAt;
    private int teleportTraces;

    /**
     * What the last few seconds of the player's own movement looked like, from both directions.
     *
     * <p>The rate of these packets is the clock a backend runs the player's physics on and the
     * corrections are what that clock being wrong looks like, so the two belong in one line: an
     * input rate that is not twenty a second, or a stream of corrections while the player is doing
     * nothing unusual, is the difference between "it feels laggy" and a number. Every one of them is
     * written under {@link #positionLock} by whichever side is reporting, and the line is built
     * under it and said outside it.
     *
     * <p>It exists because the last three faults here - forty ticks a second, a correction measured
     * against the wrong tick, and a placement waiting a second on the host's executor - were all
     * invisible until something counted them, and all three were found by comparing this side
     * against a real Bedrock client rather than by reading either.
     */
    private long movementWindowStartedNanos;
    private long lastInputTickNanos;
    private int inputTicksSent;
    private long tickGapTotalNanos;
    private long tickGapWorstNanos;
    private int correctionsSeen;
    private int correctionsObeyed;
    private int correctionsInsideTolerance;
    private int correctionsTooSoon;
    private int correctionsEased;
    private final EasedCorrection easing = new EasedCorrection();
    private boolean easedEchoDue;
    private volatile GearAttributes gearSent = GearAttributes.NONE;
    private int correctionsMidLaunch;
    private int correctionsUnmatched;
    private double correctionWorstApart;
    private double worstToleranceApplied;
    private int launchesForwarded;
    /** When the backend last threw the player, or zero. See {@link #LAUNCH_SETTLE_MILLIS}. */
    private long lastLaunchAt;
    private boolean knockedOnly;
    private final LaunchMatch launchMatch = new LaunchMatch();

    private long keepAliveId;
    private long keepAliveSentAt;
    private boolean keepAliveOutstanding;

    private volatile int skinParts;

    JavaPlaySession(
            Channel channel,
            Java776Facts facts,
            Java776ClientboundEncoder encoder,
            AuthenticatedProfile profile,
            FrontendConnection frontend,
            int maximumPlayers,
            String namePrefix,
            JavaChunkView view,
            int skinParts,
            Consumer<String> logger
    ) throws JavaProtocolException {
        this.skinParts = skinParts;
        this.channel = new BlockBatchChannel(
                Objects.requireNonNull(channel, "channel"), Objects.requireNonNull(encoder, "encoder"));
        this.facts = Objects.requireNonNull(facts, "facts");
        this.encoder = Objects.requireNonNull(encoder, "encoder");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.frontend = Objects.requireNonNull(frontend, "frontend");
        this.maximumPlayers = maximumPlayers;
        this.namePrefix = Objects.requireNonNull(namePrefix, "namePrefix");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.view = Objects.requireNonNull(view, "view");
        this.handshake = new BedrockClientHandshake(frontend::sendToProxy, view.wanted(), logger);

        this.biomeId = facts.catalog().entryIndex(BIOME_REGISTRY, DEFAULT_BIOME).orElseThrow(
                () -> new JavaProtocolException("generated catalog has no " + DEFAULT_BIOME + " biome"));
        int biomeCount = facts.catalog().entryCount(BIOME_REGISTRY).orElseThrow(
                () -> new JavaProtocolException("generated catalog has no biome registry"));
        this.airStateId = facts.requireBlockStateId("minecraft:air");
        this.waterStateId = facts.requireBlockStateId("minecraft:water");
        this.blockMapping = BedrockBlockMapping.load();
        this.worldEvents = new BedrockWorldEvents(
                encoder,
                channel::write,
                this::javaStateForWorldEvent,
                handshake::blockNetworkIdsHashed,
                () -> joined,
                this::javaPositionOfUnique,
                this::logOnce,
                System::nanoTime);
        this.educationBlocks = BedrockEducationBlocks.from(facts);
        this.blockEntities = new BedrockBlockEntities(facts);
        this.pistons = BedrockPistons.from(blockMapping);
        this.liveBlockEntities = new BedrockLiveBlockEntities(airStateId, pistons);
        this.chunkEncoder = new Java776ChunkEncoder(
                JavaClientSession.UNCOMPRESSED_BYTES,
                airStateId,
                biomeCount,
                Java776Light.load()
        );
        // The same release the rest of this connection speaks: terrain is built in 776's states and
        // renumbered as it is written.
        this.chunkEncoder.useWire(encoder.wire());
        this.joints = Java776Connections.load();
        this.blockShapes = new BlockShapes(facts.blockStates(), joints, Java776Shapes.load(), airStateId);
        this.playerEntityType = facts.requireEntityTypeId("minecraft:player");
        this.itemEntityType = facts.requireEntityTypeId("minecraft:item");
        this.genericDamageTypeId = facts.catalog()
                .entryIndex(DAMAGE_TYPE_REGISTRY, "minecraft:generic")
                .orElseThrow(() -> new JavaProtocolException(
                        "generated catalog has no minecraft:generic damage type"));
        this.content = EndlinkJavaContent.active();
        this.scoreboard = new BedrockScoreboard(this::profileNameOf, content.sidebarNumbersHidden());
        this.textDisplayEntityType = facts.entityTypeId("minecraft:text_display");
        // The box that gives a display back the click it has not got. Looked up once, because a
        // build whose catalog lacks it can still draw everything - it just cannot be pointed at.
        this.interactionEntityType = facts.entityTypeId("minecraft:interaction");
        this.itemDisplayEntityType = facts.entityTypeId("minecraft:item_display");
        this.inventory = new BedrockInventory(facts, content, this::safeLog);
        if (!encoder.wire().isNative()) {
            Java776Facts own = Java776Facts.forWire(encoder.wire());
            this.ownEntities = own::entityTypeId;
            this.inventory.knowsLaterItems(identifier -> own.itemId(identifier).isPresent());
        }
        this.clocks = new BedrockWorldClocks(facts.catalog());
        this.riding = new BedrockRiding(bedrockLock, entities, encoder, JAVA_ENTITY_ID,
                () -> bedrockUniqueEntityId, () -> joined, channel::write,
                frontend::sendToProxy, this::safeLog);
        handshake.vehicleInput(riding::decorate);
        riding.space((blockX, blockY, blockZ) -> openBelow(blockX + 0.5, blockY, blockZ + 0.5, 0));
        this.itemFrames = new BedrockItemFrames(blockMapping, encoder,
                facts.requireEntityTypeId("minecraft:item_frame"),
                facts.requireEntityTypeId("minecraft:glow_item_frame"),
                () -> {
                    synchronized (bedrockLock) {
                        return entities.allocateEntityId();
                    }
                },
                this::framedItem, () -> joined, channel::write, this::safeLog);
    }

    /**
     * Sends Join Game once the backend has said where the player is. Terrain is not produced here:
     * it arrives from the backend and is forwarded as it comes.
     */
    void join() throws IOException {
        try {
            if (!handshake.awaitStartGame(BACKEND_START_TIMEOUT_MILLIS)) {
                throw new JavaProtocolException(
                        "Endlink backend never sent Start Game: " + handshake.progressReport());
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new JavaProtocolException("interrupted while waiting for the backend", exception);
        }

        BedrockDimension bedrockDimension = BedrockDimension.of(handshake.dimension());
        backendDimensionId = handshake.dimension();
        dimension = bedrockDimension;
        int dimensionTypeId = facts.catalog()
                .entryIndex(DIMENSION_TYPE_REGISTRY, bedrockDimension.javaDimensionType())
                .orElseThrow(() -> new JavaProtocolException(
                        "generated catalog has no " + bedrockDimension.javaDimensionType()));

        x = handshake.spawnPosition().getX();
        y = BedrockFeet.fromEyes(handshake.spawnPosition().getY());
        z = handshake.spawnPosition().getZ();
        yaw = handshake.spawnRotation().getY();
        pitch = handshake.spawnRotation().getX();

        int javaGameMode;
        synchronized (bedrockLock) {
            // Taken from the handshake rather than waited for. Start Game releases the latch above
            // before the packet's own translation has put its two game types into the abilities, and
            // those are two different threads - so a join that won that race read the default and
            // drew a creative or adventure backend as survival, intermittently and for no visible
            // reason. Applying it here is idempotent: whichever side gets to it first, the other
            // finds nothing to change and announces nothing.
            abilities.applyStartGame(handshake.playerGameType(), handshake.levelGameType());
            javaGameMode = abilities.javaGameMode();
        }
        int heldBack = channel.open(encoder.joinGame(new JoinGame(
                JAVA_ENTITY_ID,
                false,
                EVERY_WORLD,
                maximumPlayers,
                view.radius(),
                SIMULATION_DISTANCE,
                false,
                true,
                false,
                new SpawnInfo(
                        dimensionTypeId,
                        bedrockDimension.javaDimensionType(),
                        0L,
                        javaGameMode,
                        Java776Packets.GAME_MODE_ABSENT,
                        false,
                        false,
                        0,
                        bedrockDimension.seaLevel()
                ),
                true,
                false
        )));
        if (heldBack > 0) {
            safeLog("EndlinkJava held back " + heldBack + " packet(s) the backend sent before Join Game");
        }
        channel.write(encoder.changeDifficulty(2, false));
        writeChunkCacheRadius();
        channel.write(encoder.setSimulationDistance(SIMULATION_DISTANCE));
        writeChunkCentre(chunkOf(x), chunkOf(z));

        // An absolute initial teleport: no relative flags, zero delta (PLAY-030).
        synchronized (positionLock) {
            channel.write(encoder.positionAndLook(SPAWN_TELEPORT_ID, x, y, z, 0, 0, 0, yaw, pitch, 0));
            spawnTeleportSent = true;
        }
        channel.write(encoder.playerSkinParts(JAVA_ENTITY_ID, skinParts));
        List<TabListEntry> roster;
        List<BedrockEntityTracker.Tracked> tracked;
        List<WorldClock> worldClocks;
        List<BedrockScoreboard.Change> board;
        List<BedrockBossBars.Change> bars;
        List<BedrockLocatorBar.Change> waypoints;
        long gameTime;
        int heldHotbarSlot;
        boolean inventoryKnown;
        synchronized (bedrockLock) {
            joined = true;
            // Taken under the same lock that sets the flag, so a player who joins the backend at this
            // moment is either in this roster or in an update that follows it, and never in both.
            roster = tabList.snapshot();
            tracked = entities.all();
            worldClocks = clocks.snapshot();
            gameTime = clocks.gameTime();
            heldHotbarSlot = inventory.heldHotbarSlot();
            inventoryKnown = inventory.isKnown();
            board = scoreboard.snapshot();
            bars = bossBars.snapshot();
            waypoints = locatorBar.snapshot();
        }
        writeChunkCacheRadius();
        flushQueuedMessages();
        sendTabListAdditions(roster);
        sendTrackedEntities(tracked);
        drawBlockDisplaysMissedBeforeJoin();
        itemFrames.redraw();
        synchronized (bedrockLock) {
            // A player whose name tag was learned before the client was ready gets their team here.
            for (BedrockEntityTracker.Tracked one : tracked) {
                TabListEntry entry = one.entityType() == playerEntityType
                        ? tabList.listed(one.entityUuid()) : null;
                if (entry != null && one.appearance().hasName()) {
                    syncPlayerTeam(entry.playerId(), entry.name(), one.appearance().name());
                }
            }
        }
        // All of these arrive from the backend before the Java client is ready to be told, so
        // what was learned in the meantime is delivered here rather than lost. What was never
        // said is not sent: an empty inventory and hotbar slot zero are what the client already
        // believes, and saying them again is a packet spent saying nothing.
        if (inventoryKnown) {
            sendWholeInventory();
            channel.write(encoder.setHeldSlot(heldHotbarSlot));
        }
        if (!worldClocks.isEmpty()) {
            sendWorldClocks(gameTime, worldClocks);
        }
        writeScoreboard(board);
        writeBossBars(bars);
        writeWaypoints(waypoints);
        writeAllEffects();
        writeCondition();
        // Join Game already carried the game mode, and the client has derived that mode's own
        // abilities from it. This is only what the backend has said on top of that - a granted
        // flight, a changed speed - and it says nothing at all if the backend never did.
        writePlayerAbilities();
        writeCompassTarget();
        // The command list and the recipe list both arrive long before the client is ready to be
        // told about them.
        sendCommandTree();
        sendRecipeBook();
        sendStationRecipes();
        requestMaps();
        pushResourcePack();
    }

    /**
     * What the client did with the pack it was pushed.
     *
     * <p>Only one answer matters and only for one thing: a client that has loaded the pack has the
     * fonts that draw a second line, and one that has not must never be sent a component naming
     * them. Every other answer - declined, failed, discarded - leaves this side drawing one line,
     * which is what it drew before any of this existed.
     */
    private void onJavaResourcePackStatus(Java776Packets.ResourcePackStatus status)
            throws JavaProtocolException {
        if (status.action() == Java776Packets.ResourcePackStatus.DECLINED
                && requiredPacks.contains(status.packId())) {
            throw new JavaProtocolException(PACKS_ARE_REQUIRED);
        }
        UUID ours = shippedPackId;
        if (ours == null || !ours.equals(status.packId())) {
            // An answer about a pack of the operator's own. It may carry anything at all and it
            // says nothing about whether the fonts are there.
            if (status.action() == Java776Packets.ResourcePackStatus.SUCCESSFULLY_LOADED) {
                servedPacksMissing.remove(status.packId());
            } else if (status.action() == 1 || status.action() == 2 || status.action() > 4) {
                servedPacksMissing.add(status.packId());
                logOnce("served packs missing",
                        "could not load a pack this proxy serves, so its items are drawn as vanilla ones");
            }
            drawWithLoadedPacks();
            return;
        }
        boolean loaded =
                status.action() == Java776Packets.ResourcePackStatus.SUCCESSFULLY_LOADED;
        if (loaded != packLoaded) {
            packLoaded = loaded;
            logOnce("resource pack " + loaded,
                    loaded
                            ? "loaded the EndlinkJava resource pack, so more than one line can be"
                                    + " drawn where Java draws one"
                            : "is not carrying the EndlinkJava resource pack, so anything of several"
                                    + " lines is drawn on one");
            // A name tag is drawn one way with the pack and another without it, and the answer
            // arrives after the world does - so everything already on screen is drawn again to the
            // rule that now applies. Without this a player stands in front of the tags that were
            // there when they joined, still stacked entity on entity, until something else moves.
            for (BedrockEntityTracker.Tracked tracked : entities.all()) {
                sendAppearance(tracked, tracked.appearance());
            }
        }
    }

    private static final String PACKS_ARE_REQUIRED =
            "This server needs its resource packs. Set Server Resource Packs to Enabled"
                    + " for this server and join again.";

    private void drawWithLoadedPacks() {
        boolean missing = EndlinkJavaContent.packsUnavailable() || !servedPacksMissing.isEmpty();
        if (missing != servedPackMissing) {
            servedPackMissing = missing;
            encoder.usePackContent(!missing);
            redrawItems();
        }
    }

    private void redrawItems() {
        sendOpenWindows();
        for (BedrockEntityTracker.Tracked tracked : entities.all()) {
            try {
                if (tracked.itemDisplayModel() != null) {
                    channel.write(entityItemDisplay(tracked, tracked.entityId(), tracked.itemDisplayModel()));
                }
                int[] parts = tracked.partIds();
                String[] models = tracked.partModels();
                for (int index = 0; index < parts.length && index < models.length; index++) {
                    if (parts[index] >= 0) {
                        channel.write(entityItemDisplay(tracked, parts[index], models[index]));
                    }
                }
                sendEquipment(tracked, allEquipmentSlots());
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not draw an entity's items again: " + exception);
            }
        }
        List<DrawnBlock> blocks = new ArrayList<>();
        synchronized (blockDisplays) {
            blockDisplays.values().forEach(column -> blocks.addAll(column.values()));
        }
        try {
            int carrier = blocks.isEmpty() ? 0 : displayCarrierItemId();
            for (DrawnBlock block : blocks) {
                channel.write(encoder.itemDisplay(block.entityId(), carrier, block.display().model(), 1.0F,
                        blockDisplayTurn(block.display().yaw())));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not draw the backend's blocks again: " + exception);
        }
    }

    /**
     * Points the Java client at the pack the operator hosts, if there is one.
     *
     * <p>Sent after the join rather than during configuration deliberately: a pack the client cannot
     * fetch stalls its own accept dialog, and a player already in the world can read a hub and walk
     * around while that resolves. Nothing about the join depends on it.
     *
     * <p>Pushed once per address. A backend switch does not re-push the same pack - the client
     * already has it, and pushing again is a second download and a second dialog for the same file.
     */
    private void pushResourcePack() {
        EndlinkJavaContent.ShippedPack shipped = EndlinkJavaContent.shipped();
        if (shipped != null && !shipped.url().equals(pushedShippedPackUrl)) {
            try {
                if (shipped.required()) {
                    requiredPacks.add(shipped.id());
                }
                channel.write(encoder.resourcePackPush(
                        shipped.id(),
                        shipped.url(),
                        shipped.sha1(),
                        shipped.required(),
                        Java776Text.literal(SHIPPED_PACK_PROMPT)));
                shippedPackId = shipped.id();
                pushedShippedPackUrl = shipped.url();
                logOnce("shipped pack", shipped.required()
                        ? "was sent the EndlinkJava resource pack, which they cannot play without"
                        : "was offered the EndlinkJava resource pack");
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not send the EndlinkJava resource pack: " + exception);
            }
        }
        for (EndlinkJavaContent.ServedPack served : EndlinkJavaContent.served()) {
            if (!pushedServedPackUrls.add(served.url())) {
                continue;
            }
            try {
                if (shipped != null && shipped.required()) {
                    requiredPacks.add(served.id());
                }
                servedPacksMissing.add(served.id());
                channel.write(encoder.resourcePackPush(
                        served.id(),
                        served.url(),
                        served.sha1(),
                        shipped != null && shipped.required(),
                        Java776Text.literal(SERVED_PACK_PROMPT)));
                logOnce("served pack " + served.fileName(),
                        "was sent " + served.fileName() + ", which this proxy is serving");
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not send " + served.fileName() + ": " + exception);
            }
        }
        drawWithLoadedPacks();
        EndlinkJavaContent.ResourcePack pack = content.resourcePack().orElse(null);
        if (pack == null || pack.url().equals(pushedResourcePackUrl)) {
            return;
        }
        try {
            channel.write(encoder.resourcePackPush(
                    // Named after the address so that re-pushing a changed pack replaces the old one
                    // rather than stacking a second on top of it.
                    UUID.nameUUIDFromBytes(("endlinkjava:pack:" + pack.url())
                            .getBytes(StandardCharsets.UTF_8)),
                    pack.url(),
                    pack.sha1(),
                    pack.required(),
                    pack.prompt() == null ? null : Java776Text.literal(pack.prompt())));
            pushedResourcePackUrl = pack.url();
            logOnce("resource pack", "was offered the operator's resource pack");
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not offer the resource pack: " + exception);
        }
    }

    /**
     * What the accept dialog says about the pack EndlinkJava ships.
     *
     * <p>Says what it is for rather than asking for trust: a player who is about to be disconnected
     * for refusing something deserves to know what the something does.
     */
    /** What the accept dialog says about a pack the operator put in {@code packs/}. */
    private static final String SERVED_PACK_PROMPT =
            "This server has content of its own that a Java client cannot draw without this pack.";

    private static final String SHIPPED_PACK_PROMPT =
            "This server is running Minecraft: Bedrock Edition. "
                    + "The pack lets your client draw what Bedrock draws and nothing else.";

    /**
     * Forwards one backend chunk to the Java client. The client stays on its loading screen until the
     * column it is standing in arrives, so delivering that column is what releases it.
     */
    private void onLevelChunk(LevelChunkPacket packet) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null || packet.getData() == null) {
            return;
        }
        if (packet.isCachingEnabled()) {
            logUnhandled("blob-cached chunk, which carries no inline block data");
            return;
        }
        if (view.shouldAskAgain()) {
            requestChunkRadius();
        }
        if (packet.isRequestSubChunks()) {
            // Modern Bedrock does not put block data in this packet at all: it carries the biomes and
            // a height map, and the client is expected to ask for the sections it wants. A proxy that
            // reads only the inline sections therefore renders an empty world - a sky, a hotbar and
            // nothing to stand on - which looks like a broken chunk encoder rather than a request
            // that was never sent.
            columnsAreRequested = true;
            onOfferedColumn(packet.getChunkX(), packet.getChunkZ(), bedrockDimension);
            return;
        }
        try {
            ByteBuf data = packet.getData().slice();
            // Biomes and border blocks follow the sections in this payload, so what comes after
            // them is not block entity NBT and is not read as any.
            BedrockChunkReader.Column decoded = chunkReader().read(
                    data,
                    Math.min(packet.getSubChunksLength(), bedrockDimension.sections()),
                    airStateId,
                    false);

            if (decoded.unmapped() > 0) {
                reportUnmapped(decoded, packet.getChunkX() << 4, bedrockDimension.minimumY(), packet.getChunkZ() << 4);
            }
            // The same column, whichever way the backend chose to deliver it: a stair corner and a
            // fence arm still have to be worked out, and its seams still have to be settled against
            // its neighbours.
            int[][] sections = new int[bedrockDimension.sections()][];
            System.arraycopy(decoded.sections(), 0, sections, 0,
                    Math.min(decoded.sections().length, sections.length));
            int[][] bedrockSections = new int[bedrockDimension.sections()][];
            System.arraycopy(decoded.bedrockSections(), 0, bedrockSections, 0,
                    Math.min(decoded.bedrockSections().length, bedrockSections.length));
            sendColumn(packet.getChunkX(), packet.getChunkZ(), bedrockDimension, sections,
                    bedrockSections, decoded.blockEntities());
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not translate a backend chunk: " + exception);
        }
    }

    /**
     * Asks the backend for every section of one column.
     *
     * <p>The whole dimension range is requested rather than the {@code subChunkLimit} the column
     * advertises: a section the backend does not have comes back with a result saying so, one entry
     * in a reply that is already being sent, while guessing that limit wrong costs terrain that
     * silently never appears.
     */
    /**
     * Asks the backend for one column's sections, or holds the column until there is room to.
     *
     * <p>A backend hands over a whole view of columns at once, and one request each would be a burst
     * the host's frontend refuses - see {@link #MAX_REQUESTS_IN_FLIGHT}. So only so many are in
     * flight at a time and the rest wait their turn, which costs nothing but the order they arrive
     * in.
     */
    private void onOfferedColumn(int chunkX, int chunkZ, BedrockDimension bedrockDimension) {
        long key = columnKey(chunkX, chunkZ);
        synchronized (pendingColumns) {
            columnRetries.remove(key);
            PendingColumn pending = pendingColumns.get(key);
            if (pending != null) {
                pending.superseded = true;
                return;
            }
        }
        requestSubChunks(chunkX, chunkZ, bedrockDimension);
    }

    private void retryColumnLater(long key) {
        synchronized (pendingColumns) {
            ColumnRetry before = columnRetries.get(key);
            int attempts = before == null ? 1 : before.attempts() + 1;
            long wait = Math.min(COLUMN_RETRY_LONGEST_NANOS,
                    COLUMN_RETRY_NANOS << Math.min(attempts - 1, 10));
            columnRetries.put(key, new ColumnRetry(System.nanoTime() + wait, attempts));
        }
    }

    private void tendColumns() {
        long now = System.nanoTime();
        if (now - columnsTendedAt < COLUMN_TEND_NANOS) {
            return;
        }
        columnsTendedAt = now;
        answerHeldLatency(now);
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null || !columnsAreRequested || !frontend.isOpen()) {
            return;
        }
        List<Long> due = new ArrayList<>();
        synchronized (pendingColumns) {
            List<Long> unanswered = new ArrayList<>();
            for (Map.Entry<Long, PendingColumn> entry : pendingColumns.entrySet()) {
                if (now - entry.getValue().askedAt >= COLUMN_ANSWER_NANOS) {
                    unanswered.add(entry.getKey());
                }
            }
            for (long key : unanswered) {
                pendingColumns.remove(key);
                retryColumnLater(key);
            }
        }
        List<Long> near = missingColumnsAroundThePlayer();
        synchronized (pendingColumns) {
            for (long key : near) {
                columnRetries.putIfAbsent(key, new ColumnRetry(now + COLUMN_MISSING_NANOS, 0));
            }
            for (Map.Entry<Long, ColumnRetry> entry : columnRetries.entrySet()) {
                ColumnRetry retry = entry.getValue();
                if (now - retry.at() >= 0 && !pendingColumns.containsKey(entry.getKey())
                        && (retry.attempts() <= COLUMN_ATTEMPTS || near.contains(entry.getKey()))) {
                    due.add(entry.getKey());
                }
            }
        }
        for (long key : due) {
            requestSubChunks(columnX(key), columnZ(key), bedrockDimension);
        }
        requestDeferredColumns(bedrockDimension);
    }

    private List<Long> missingColumnsAroundThePlayer() {
        int centreX;
        int centreZ;
        synchronized (positionLock) {
            if (!teleportAcknowledged) {
                return List.of();
            }
            centreX = chunkOf(x);
            centreZ = chunkOf(z);
        }
        List<Long> missing = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                missing.add(columnKey(centreX + dx, centreZ + dz));
            }
        }
        synchronized (sentColumns) {
            missing.removeIf(sentColumns::containsKey);
        }
        synchronized (queuedColumns) {
            missing.removeIf(queuedColumns::containsKey);
        }
        return missing;
    }

    private boolean columnsAroundThePlayerAreOnTheirWay() {
        int centreX;
        int centreZ;
        synchronized (positionLock) {
            centreX = chunkOf(x);
            centreZ = chunkOf(z);
        }
        synchronized (pendingColumns) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (pendingColumns.containsKey(columnKey(centreX + dx, centreZ + dz))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void answerHeldLatency(long now) {
        while (!heldLatency.isEmpty()) {
            HeldLatency held = heldLatency.peekFirst();
            if (now - held.deadline() < 0 && columnsAroundThePlayerAreOnTheirWay()) {
                return;
            }
            heldLatency.pollFirst();
            buildColumnsAroundThePlayer();
            handshake.answerLatency(held.timestamp());
        }
    }

    private void buildColumnsAroundThePlayer() {
        int centreX;
        int centreZ;
        synchronized (positionLock) {
            centreX = chunkOf(x);
            centreZ = chunkOf(z);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                buildColumnNow(centreX + dx, centreZ + dz);
            }
        }
    }

    private void requestSubChunks(int chunkX, int chunkZ, BedrockDimension bedrockDimension) {
        if (!frontend.isOpen()) {
            return;
        }
        boolean now;
        synchronized (pendingColumns) {
            if (pendingColumns.containsKey(columnKey(chunkX, chunkZ))) {
                return;
            }
            now = pendingColumns.size() < MAX_REQUESTS_IN_FLIGHT;
            if (now) {
                pendingColumns.put(columnKey(chunkX, chunkZ), newPendingColumn(bedrockDimension));
            } else {
                ColumnRequest request = new ColumnRequest(chunkX, chunkZ);
                if (deferredColumns.contains(request)) {
                    return;
                }
                // Dropping the oldest keeps the ones nearest the player, which are the ones still
                // being delivered; a dropped column simply never renders.
                if (deferredColumns.size() >= MAX_PENDING_COLUMNS) {
                    deferredColumns.pollFirst();
                }
                deferredColumns.addLast(request);
            }
        }
        if (now) {
            sendSubChunkRequest(chunkX, chunkZ, bedrockDimension);
        }
    }

    /**
     * Asks the backend for every column the player can see from where they are.
     *
     * <p>Nearest first, because the column the player is standing in is the one that ends the
     * loading screen and everything else is scenery. The request pipeline holds what it cannot send
     * at once, so this costs a burst of nothing: it fills the same queue an arriving view fills.
     */
    private void requestColumnsAround(BedrockDimension bedrockDimension) {
        int centreX;
        int centreZ;
        synchronized (positionLock) {
            centreX = chunkOf(x);
            centreZ = chunkOf(z);
        }
        int reach = view.radius();
        for (int radius = 0; radius <= reach; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        // Only the ring at this distance; the ones inside it have been asked for.
                        continue;
                    }
                    requestSubChunks(centreX + dx, centreZ + dz, bedrockDimension);
                }
            }
        }
    }

    /** Sends the requests that were held back, now that columns have completed. */
    private void requestDeferredColumns(BedrockDimension bedrockDimension) {
        while (frontend.isOpen()) {
            ColumnRequest next;
            synchronized (pendingColumns) {
                if (pendingColumns.size() >= MAX_REQUESTS_IN_FLIGHT) {
                    return;
                }
                next = deferredColumns.pollFirst();
                if (next == null) {
                    return;
                }
                pendingColumns.put(
                        columnKey(next.chunkX(), next.chunkZ()),
                        newPendingColumn(bedrockDimension));
            }
            sendSubChunkRequest(next.chunkX(), next.chunkZ(), bedrockDimension);
        }
    }

    private PendingColumn newPendingColumn(BedrockDimension bedrockDimension) {
        return new PendingColumn(
                new int[bedrockDimension.sections()][],
                new int[bedrockDimension.sections()][],
                bedrockDimension.sections());
    }

    private void sendSubChunkRequest(int chunkX, int chunkZ, BedrockDimension bedrockDimension) {
        int lowestSection = Math.floorDiv(bedrockDimension.minimumY(), SECTION_HEIGHT);
        SubChunkRequestPacket request = new SubChunkRequestPacket();
        request.setDimension(backendDimensionId);
        request.setSubChunkPosition(Vector3i.from(chunkX, 0, chunkZ));
        List<Vector3i> offsets = new ArrayList<>(bedrockDimension.sections());
        for (int index = 0; index < bedrockDimension.sections(); index++) {
            offsets.add(Vector3i.from(0, lowestSection + index, 0));
        }
        request.setPositionOffsets(offsets);
        frontend.sendToProxy(request);
    }

    /** Files one batch of sections into its column, and renders the column once they have all landed. */
    private void onSubChunk(SubChunkPacket packet) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null || packet.getCenterPosition() == null
                || packet.getDimension() != backendDimensionId) {
            return;
        }
        if (packet.isCacheEnabled()) {
            logUnhandled("blob-cached sub-chunk, which carries no inline block data");
            return;
        }
        int lowestSection = Math.floorDiv(bedrockDimension.minimumY(), SECTION_HEIGHT);
        // The reply carries the column in its centre and the absolute section index in each entry's
        // offset, with the centre's own Y at zero. Verified against BDS 1.26.44, which answers one
        // entry per requested section: SUCCESS with data, or SUCCESS_ALL_AIR for a section it has
        // nothing in.
        Vector3i center = packet.getCenterPosition();
        for (SubChunkData entry : packet.getSubChunks()) {
            Vector3i offset = entry.getPosition();
            if (offset == null) {
                continue;
            }
            int chunkX = center.getX() + offset.getX();
            int chunkZ = center.getZ() + offset.getZ();
            int sectionIndex = center.getY() + offset.getY() - lowestSection;
            long key = columnKey(chunkX, chunkZ);
            PendingColumn pending;
            synchronized (pendingColumns) {
                pending = pendingColumns.get(key);
            }
            if (pending == null || sectionIndex < 0 || sectionIndex >= pending.sections.length) {
                continue;
            }
            if (pending.answered.get(sectionIndex)) {
                continue;
            }
            pending.answered.set(sectionIndex);
            if (refused(entry.getResult())) {
                pending.refused++;
            }
            if (entry.getResult() == SubChunkRequestResult.SUCCESS && entry.getData() != null) {
                try {
                    BedrockChunkReader.Column decoded =
                            chunkReader().read(entry.getData().slice(), 1, airStateId, true);
                    pending.sections[sectionIndex] = decoded.sections()[0];
                    pending.bedrockSections[sectionIndex] = decoded.bedrockSections()[0];
                    pending.blockEntities.addAll(decoded.blockEntities());
                    if (decoded.unmapped() > 0) {
                        reportUnmapped(decoded, chunkX << 4,
                                bedrockDimension.minimumY() + (sectionIndex << 4), chunkZ << 4);
                    }
                } catch (JavaProtocolException | RuntimeException exception) {
                    safeLog("Could not translate a backend sub-chunk: " + exception);
                }
            }
            if (--pending.outstanding > 0) {
                continue;
            }
            boolean draw;
            synchronized (pendingColumns) {
                pendingColumns.remove(key);
                ColumnRetry retry = columnRetries.get(key);
                draw = !pending.superseded && (pending.refused == 0
                        || pending.refused < pending.sections.length
                                && retry != null && retry.attempts() >= COLUMN_ATTEMPTS);
                if (draw) {
                    columnRetries.remove(key);
                } else if (!pending.superseded) {
                    retryColumnLater(key);
                }
            }
            if (pending.superseded) {
                requestSubChunks(chunkX, chunkZ, bedrockDimension);
            }
            // A completed column is a free request slot, so whatever was waiting for one goes now.
            requestDeferredColumns(bedrockDimension);
            if (!draw) {
                continue;
            }
            sendColumn(chunkX, chunkZ, bedrockDimension, pending.sections,
                    pending.bedrockSections, pending.blockEntities);
        }
    }

    private static boolean refused(SubChunkRequestResult result) {
        return result != SubChunkRequestResult.SUCCESS
                && result != SubChunkRequestResult.SUCCESS_ALL_AIR
                && result != SubChunkRequestResult.INDEX_OUT_OF_BOUNDS;
    }

    void deferColumns() {
        columnsDeferred = true;
    }

    boolean buildQueuedColumn() {
        channel.collect();
        try {
            tendColumns();
            long startedAt = System.nanoTime();
            boolean worked = buildNearestColumn() || settleDirtyLight();
            if (worked) {
                columnBuiltAt = System.nanoTime();
                columnRestNanos = Math.min(COLUMN_LONGEST_REST_NANOS,
                        Math.max(COLUMN_OVERDUE_NANOS, columnBuiltAt - startedAt));
            }
            return worked;
        } finally {
            releaseBlocks();
        }
    }

    private void releaseBlocks() {
        try {
            channel.release();
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver block updates: " + exception);
        }
    }

    static final int DEEP_BACKLOG = 8_192;
    static final long BACKLOG_COLUMN_REST_NANOS = 500_000_000L;

    static long columnRest(long restNanos, int waiting) {
        return waiting < DEEP_BACKLOG ? restNanos : Math.max(restNanos, BACKLOG_COLUMN_REST_NANOS);
    }

    boolean columnOverdue(int waiting) {
        return System.nanoTime() - columnBuiltAt >= columnRest(columnRestNanos, waiting);
    }

    private void sendColumn(int chunkX, int chunkZ, BedrockDimension bedrockDimension, int[][] decoded,
            int[][] bedrockDecoded, List<NbtMap> bedrockBlockEntities) {
        QueuedColumn waiting = new QueuedColumn(chunkX, chunkZ, bedrockDimension,
                PackedColumn.of(decoded), PackedColumn.of(bedrockDecoded), bedrockBlockEntities);
        synchronized (queuedColumns) {
            long key = columnKey(chunkX, chunkZ);
            queuedColumns.put(key, waiting);
            heldForColumn.remove(key);
        }
    }

    private boolean holdUntilColumnIsBuilt(int x, int z, Runnable action) {
        long key = columnKey(chunkOf(x), chunkOf(z));
        synchronized (queuedColumns) {
            if (!queuedColumns.containsKey(key)) {
                return false;
            }
            List<Runnable> held = heldForColumn.computeIfAbsent(key, ignored -> new ArrayList<>());
            if (held.size() >= MAX_HELD_PER_COLUMN) {
                return false;
            }
            held.add(action);
            return true;
        }
    }

    private void applyHeldForColumn(long key) {
        List<Runnable> held;
        synchronized (queuedColumns) {
            held = heldForColumn.remove(key);
        }
        if (held == null) {
            return;
        }
        for (Runnable action : held) {
            action.run();
        }
    }

    private boolean buildNearestColumn() {
        long centre;
        synchronized (positionLock) {
            centre = centreChunk;
        }
        QueuedColumn next = null;
        synchronized (queuedColumns) {
            int best = Integer.MAX_VALUE;
            for (QueuedColumn column : queuedColumns.values()) {
                int distance = centre == Long.MIN_VALUE ? 0 : Math.max(
                        Math.abs(column.chunkX() - columnX(centre)),
                        Math.abs(column.chunkZ() - columnZ(centre)));
                if (distance < best) {
                    best = distance;
                    next = column;
                }
            }
            if (best > view.clientReach()) {
                return false;
            }
            if (next != null) {
                queuedColumns.remove(columnKey(next.chunkX(), next.chunkZ()));
            }
        }
        if (next == null) {
            return false;
        }
        encodeColumn(next);
        return true;
    }

    private void buildColumnNow(int chunkX, int chunkZ) {
        QueuedColumn queued;
        synchronized (queuedColumns) {
            queued = queuedColumns.remove(columnKey(chunkX, chunkZ));
        }
        if (queued != null) {
            encodeColumn(queued);
        }
    }

    private void encodeColumn(QueuedColumn column) {
        if (columnBuildDelayMillis > 0) {
            java.util.concurrent.locks.LockSupport.parkNanos(columnBuildDelayMillis * 1_000_000L);
        }
        encodeColumn(column.chunkX(), column.chunkZ(), column.dimension(), column.decoded().unpack(),
                column.bedrockDecoded().unpack(), column.blockEntities());
        columnBuiltAt = System.nanoTime();
        applyHeldForColumn(columnKey(column.chunkX(), column.chunkZ()));
    }

    /** Encodes one assembled column and hands it to the Java client. */
    private void encodeColumn(
            int chunkX,
            int chunkZ,
            BedrockDimension bedrockDimension,
            int[][] decoded,
            int[][] bedrockDecoded,
            List<NbtMap> bedrockBlockEntities
    ) {
        try {
            // Bedrock decides a stair's corner, and every fence, wall, pane and bar's arms, on its
            // own client from what stands around them, every time it draws. A Java client draws the
            // state it is sent, so the same decisions have to be made here or every corner in the
            // world is squared off and every fence line is a row of separate posts. Stairs go first:
            // whether a fence reaches out to a stair depends on the face that stair's corner leaves.
            long stagedAt = System.nanoTime();
            liveBlockEntities.adjustColumn(decoded, bedrockBlockEntities, bedrockDimension.minimumY());
            ColumnNeighbourhood around = neighbourhood(chunkX, chunkZ, decoded);
            StairShapes.resolve(around, facts.blockStates());
            // The same neighbourhood: it holds references to the sections rather than copies of
            // them, so the stairs it has just settled are what the joints are resolved against.
            BlockJoints.resolve(around, joints);
            DoorStates.resolve(around, Java776Light.load());
            blockShapes.resolve(around);
            stairAndJointNanos += System.nanoTime() - stagedAt;
            stagedAt = System.nanoTime();
            List<Section> sections = new ArrayList<>(bedrockDimension.javaSections());
            for (int index = 0; index < bedrockDimension.javaSections(); index++) {
                int[] blocks = index < decoded.length ? decoded[index] : null;
                sections.add(blocks == null
                        ? new Uniform(airStateId, biomeId)
                        : new Dense(blocks, biomeId));
            }
            Column column = new Column(chunkX, chunkZ, bedrockDimension.minimumY(), sections,
                    blockEntities.withMissing(
                            translateBlockEntities(bedrockBlockEntities), decoded, bedrockDimension.minimumY()));
            synchronized (blockUpdatesSent) {
                blockUpdatesSent.remove(columnKey(chunkX, chunkZ));
                liquids.remove(columnKey(chunkX, chunkZ));
            }
            channel.write(encoder.chunkBatchStart());
            // Lit against whatever is already beside it, so a wall with a sunlit street on the
            // other side of a chunk boundary is not simply black.
            channel.write(chunkEncoder.levelChunkWithLight(
                    column, lightAround(chunkX, chunkZ, decoded)));
            channel.write(encoder.chunkBatchFinished(1));
            lightAndEncodeNanos += System.nanoTime() - stagedAt;
            if (hasAnyBlock(decoded)) {
                releaseLoadingScreen(chunkX, chunkZ);
            }
            rememberBedrockColumn(chunkX, chunkZ, bedrockDecoded);
            itemFrames.column(chunkX, chunkZ, bedrockDimension.minimumY(), bedrockDecoded,
                    bedrockBlockEntities, handshake.blockNetworkIdsHashed());
            stagedAt = System.nanoTime();
            settleSeams(chunkX, chunkZ, bedrockDimension, decoded, bedrockDecoded);
            seamNanos += System.nanoTime() - stagedAt;
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not translate a backend chunk: " + exception);
        }
    }

    /** This column, with whatever the client has already been sent of the four around it. */
    private ColumnNeighbourhood neighbourhood(int chunkX, int chunkZ, int[][] decoded) {
        synchronized (sentColumns) {
            return new ColumnNeighbourhood(
                    decoded,
                    sectionsOf(chunkX, chunkZ - 1),
                    sectionsOf(chunkX, chunkZ + 1),
                    sectionsOf(chunkX - 1, chunkZ),
                    sectionsOf(chunkX + 1, chunkZ));
        }
    }

    private int[][] sectionsOf(int chunkX, int chunkZ) {
        SentColumn sent = sentColumns.get(columnKey(chunkX, chunkZ));
        return sent == null ? null : sent.read();
    }

    /**
     * Settles the seam between a column just sent and each neighbour the client already has.
     *
     * <p>A stair corner and a fence arm are decided from the blocks around them, and at a chunk
     * boundary one of those blocks lives in the next column. The column that arrives second can be
     * resolved against the first, but the first was already sent with a seam of blocks that had
     * nothing to reach out to. Those blocks - and only those - are worked out again here and sent as
     * single block updates, which is what lets a fence line cross a chunk boundary instead of
     * breaking every sixteen blocks.
     */
    private void settleSeams(
            int chunkX, int chunkZ, BedrockDimension bedrockDimension, int[][] decoded,
            int[][] bedrockDecoded) {
        long centre;
        synchronized (positionLock) {
            centre = centreChunk;
        }
        int centreX = centre == Long.MIN_VALUE ? chunkX : columnX(centre);
        int centreZ = centre == Long.MIN_VALUE ? chunkZ : columnZ(centre);
        List<Long> distant;
        synchronized (sentColumns) {
            SentColumn own = new SentColumn(decoded);
            columnsOpen = true;
            sentColumns.put(columnKey(chunkX, chunkZ), own);
            for (int side = 0; side < Java776Connections.SIDES; side++) {
                int neighbourX = chunkX + (side == Java776Connections.SIDE_WEST ? -1
                        : side == Java776Connections.SIDE_EAST ? 1 : 0);
                int neighbourZ = chunkZ + (side == Java776Connections.SIDE_NORTH ? -1
                        : side == Java776Connections.SIDE_SOUTH ? 1 : 0);
                long neighbourKey = columnKey(neighbourX, neighbourZ);
                SentColumn neighbour = sentColumns.get(neighbourKey);
                if (neighbour == null) {
                    continue;
                }
                int back = opposite(side);
                own.settled |= 1 << side;
                neighbour.settled |= 1 << back;
                settleFace(neighbourX, neighbourZ, back, bedrockDimension, neighbour.modify());
                columnsOpen = true;
                // That column was lit against a wall with nothing behind it, and now there is
                // something - but its other three sides may be about to arrive too. Lighting a
                // column is the dearest thing this side does, and a bulk load delivers every column
                // in a view at once, so doing it per neighbour lit each column up to four times
                // over and made a backend switch cost seconds this side does not have. Noted here
                // and done once, below, against every neighbour it will ever have.
            }
            lightDimension = bedrockDimension;
            long now = System.nanoTime();
            lastColumnArrivedAt = now;
            lightDirty.remove(columnKey(chunkX, chunkZ));
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    long key = columnKey(chunkX + dx, chunkZ + dz);
                    if ((dx != 0 || dz != 0) && sentColumns.containsKey(key)) {
                        if (lightDirty.isEmpty()) {
                            lightDirtySince = now;
                        }
                        lightDirty.add(key);
                    }
                }
            }
            distant = JavaChunkView.beyond(sentColumns.keySet(), centreX, centreZ, view.clientReach());
        }
        unloadColumns(distant);
    }

    private void unloadColumns(List<Long> distant) {
        synchronized (positionLock) {
            if (distant.isEmpty() || centreChunk == Long.MIN_VALUE) {
                return;
            }
        }
        Set<Long> gone = new java.util.HashSet<>(distant);
        synchronized (sentColumns) {
            sentColumns.keySet().removeAll(gone);
            lightDirty.removeAll(gone);
        }
        synchronized (bedrockColumns) {
            bedrockColumns.keySet().removeAll(gone);
        }
        synchronized (blockUpdatesSent) {
            blockUpdatesSent.keySet().removeAll(gone);
            liquids.keySet().removeAll(gone);
        }
        synchronized (chestlikeBlocks) {
            chestlikeBlocks.keySet().removeIf(block ->
                    gone.contains(columnKey((int) (block >> 42), (int) (block << 26 >> 42))));
        }
        liveBlockEntities.forgetColumns(gone);
        for (long key : distant) {
            forgetColumnBlockDisplays(key);
            try {
                channel.write(encoder.forgetLevelChunk(columnX(key), columnZ(key)));
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not unload a column: " + exception);
            }
        }
    }

    private void onBackendChunkPublisher(NetworkChunkPublisherUpdatePacket publisher) {
        Vector3i centre = publisher.getPosition();
        if (centre == null || publisher.getRadius() <= 0) {
            return;
        }
        int centreX = centre.getX() >> 4;
        int centreZ = centre.getZ() >> 4;
        int reach = JavaChunkView.publisherReach(publisher.getRadius());
        if (!aheadOfThePlayer(centreX, centreZ)) {
            List<Long> distant;
            synchronized (sentColumns) {
                distant = JavaChunkView.beyond(sentColumns.keySet(), centreX, centreZ, reach);
            }
            unloadColumns(distant);
        }
        synchronized (queuedColumns) {
            List<Long> dropped = JavaChunkView.beyond(queuedColumns.keySet(), centreX, centreZ, reach);
            queuedColumns.keySet().removeAll(dropped);
            heldForColumn.keySet().removeAll(dropped);
        }
        synchronized (pendingColumns) {
            pendingColumns.keySet().removeAll(
                    JavaChunkView.beyond(pendingColumns.keySet(), centreX, centreZ, reach));
            columnRetries.keySet().removeAll(
                    JavaChunkView.beyond(columnRetries.keySet(), centreX, centreZ, reach));
            deferredColumns.removeIf(request -> Math.max(Math.abs(request.chunkX() - centreX),
                    Math.abs(request.chunkZ() - centreZ)) > reach);
        }
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension != null) {
            requestDeferredColumns(bedrockDimension);
        }
    }

    private static final int CENTRE_JUMP_CHUNKS = 6;

    private boolean aheadOfThePlayer(int centreX, int centreZ) {
        long current;
        synchronized (positionLock) {
            current = centreChunk;
        }
        return current != Long.MIN_VALUE && Math.max(Math.abs(columnX(current) - centreX),
                Math.abs(columnZ(current) - centreZ)) >= CENTRE_JUMP_CHUNKS;
    }

    private void onBackendChunkRadius(ChunkRadiusUpdatedPacket packet) {
        if (view.grant(packet.getRadius())) {
            sendChunkCacheRadius();
        }
    }

    private void onJavaViewDistance(int distance) {
        if (!view.request(distance)) {
            return;
        }
        requestChunkRadius();
        sendChunkCacheRadius();
    }

    private void sendOwnSkinParts() {
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
        }
        try {
            channel.write(encoder.playerSkinParts(JAVA_ENTITY_ID, skinParts));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not show the player's own skin layers: " + exception);
        }
    }

    private void requestChunkRadius() {
        RequestChunkRadiusPacket request = new RequestChunkRadiusPacket();
        request.setRadius(view.wanted());
        request.setMaxRadius(JavaChunkView.MAXIMUM);
        frontend.sendToProxy(request);
    }

    private void writeChunkCacheRadius() throws IOException {
        synchronized (radiusLock) {
            int radius = view.radius();
            if (radius == radiusSent) {
                return;
            }
            channel.write(encoder.setChunkCacheRadius(radius));
            radiusSent = radius;
        }
    }

    private void sendChunkCacheRadius() {
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
        }
        try {
            writeChunkCacheRadius();
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not change the Java client's view distance: " + exception);
        }
    }

    private LightNeighbourhood lightAround(int chunkX, int chunkZ, int[][] own) {
        int[][][] columns = new int[9][][];
        synchronized (sentColumns) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    columns[LightNeighbourhood.slot(dx, dz)] = dx == 0 && dz == 0
                            ? own
                            : sectionsOf(chunkX + dx, chunkZ + dz);
                }
            }
        }
        return new LightNeighbourhood(columns);
    }

    private boolean settleDirtyLight() {
        long centre;
        synchronized (positionLock) {
            centre = centreChunk;
        }
        synchronized (sentColumns) {
            long now = System.nanoTime();
            if (lightDirty.isEmpty() || lightDimension == null) {
                if (columnsOpen && now - lastColumnArrivedAt >= LIGHT_SETTLE_NANOS) {
                    sentColumns.values().forEach(SentColumn::pack);
                    columnsOpen = false;
                }
                return false;
            }
            if (now - lastColumnArrivedAt < LIGHT_SETTLE_NANOS
                    && now - lightDirtySince < LIGHT_SETTLE_LATEST_NANOS) {
                return false;
            }
            for (int settled = 0; settled < LIGHT_SETTLES_PER_PACKET && !lightDirty.isEmpty(); settled++) {
                long key = nearestDirtyColumn(centre);
                lightDirty.remove(key);
                SentColumn column = sentColumns.get(key);
                if (column != null) {
                    long stagedAt = System.nanoTime();
                    settleLight(columnX(key), columnZ(key), lightDimension, column.read());
                    lightAndEncodeNanos += System.nanoTime() - stagedAt;
                    if (surrounded(key)) {
                        column.pack();
                    }
                }
            }
            if (!lightDirty.isEmpty()) {
                lightDirtySince = Math.min(lightDirtySince, now);
            }
            return true;
        }
    }

    private long nearestDirtyColumn(long centre) {
        long nearest = lightDirty.iterator().next();
        if (centre == Long.MIN_VALUE) {
            return nearest;
        }
        int best = Integer.MAX_VALUE;
        for (long key : lightDirty) {
            int distance = Math.max(Math.abs(columnX(key) - columnX(centre)),
                    Math.abs(columnZ(key) - columnZ(centre)));
            if (distance < best) {
                best = distance;
                nearest = key;
            }
        }
        return nearest;
    }

    private boolean surrounded(long key) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (!sentColumns.containsKey(columnKey(columnX(key) + dx, columnZ(key) + dz))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Resolves one edge of an already-sent column again, and sends whatever moved. */
    private void settleFace(
            int chunkX,
            int chunkZ,
            int face,
            BedrockDimension bedrockDimension,
            int[][] sections
    ) {
        ColumnNeighbourhood column = neighbourhood(chunkX, chunkZ, sections);
        int baseX = chunkX * ColumnNeighbourhood.WIDTH;
        int baseZ = chunkZ * ColumnNeighbourhood.WIDTH;
        int baseY = bedrockDimension.minimumY();
        int[] settled = new int[1];
        BlockSink moved = (x, y, z, stateId) -> {
            try {
                if (!noteBlockUpdate(baseX + x, baseY + y, baseZ + z, stateId)) {
                    return;
                }
                channel.block(baseX + x, baseY + y, baseZ + z, stateId);
                settled[0]++;
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not settle a chunk seam: " + exception);
            }
        };
        StairShapes.resolveEdge(column, facts.blockStates(), face, moved);
        BlockJoints.resolveEdge(column, joints, face, moved);
        blockShapes.resolveEdge(column, face, moved);
        if (settled[0] > 0) {
            // Once, so a session says whether this ran on real terrain at all rather than only in
            // its tests. A seam that settles nothing is the common case and says nothing.
            logOnce("chunk seam", "settled a chunk seam: " + settled[0]
                    + " block(s) on the " + sideName(face) + " side of " + chunkX + ", " + chunkZ);
        }
    }

    /**
     * Works out a column's light again now that one more of its neighbours is there, and sends it.
     *
     * <p>The light half of {@link #settleSeams}. A column that arrived before its neighbours was lit
     * against walls with nothing behind them, and no later packet corrects that on its own: a Java
     * client keeps the light it was given with the chunk until it is given different light. So the
     * whole column's light is computed again and sent as a light update, which is a fraction of a
     * chunk and does not re-mesh anything.
     */
    private void settleLight(
            int chunkX, int chunkZ, BedrockDimension bedrockDimension, int[][] sections) {
        try {
            List<Section> encoded = new ArrayList<>(bedrockDimension.javaSections());
            for (int index = 0; index < bedrockDimension.javaSections(); index++) {
                int[] blocks = index < sections.length ? sections[index] : null;
                encoded.add(blocks == null
                        ? new Uniform(airStateId, biomeId)
                        : new Dense(blocks, biomeId));
            }
            Column column = new Column(
                    chunkX, chunkZ, bedrockDimension.minimumY(), encoded, List.of());
            channel.write(chunkEncoder.lightUpdate(column, lightAround(chunkX, chunkZ, sections)));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not settle a chunk's light: " + exception);
        }
    }

    private static String sideName(int side) {
        return switch (side) {
            case Java776Connections.SIDE_NORTH -> "north";
            case Java776Connections.SIDE_SOUTH -> "south";
            case Java776Connections.SIDE_WEST -> "west";
            default -> "east";
        };
    }

    private static int opposite(int side) {
        return switch (side) {
            case Java776Connections.SIDE_NORTH -> Java776Connections.SIDE_SOUTH;
            case Java776Connections.SIDE_SOUTH -> Java776Connections.SIDE_NORTH;
            case Java776Connections.SIDE_WEST -> Java776Connections.SIDE_EAST;
            default -> Java776Connections.SIDE_WEST;
        };
    }

    private static final class SentColumn {
        private int[][] open;
        private PackedColumn packed;
        private int[][] hot;
        /** One bit per side whose seam has been settled against a delivered neighbour. */
        private int settled;

        private SentColumn(int[][] sections) {
            this.open = sections;
        }

        private int[][] read() {
            return open != null ? open : packed.unpack();
        }

        private int get(int section, int offset, int air) {
            if (open != null) {
                return section < open.length && open[section] != null ? open[section][offset] : air;
            }
            return packed.holds(section) ? packed.get(section, offset) : air;
        }

        private int[][] around(int section) {
            if (open != null) {
                return open;
            }
            if (hot == null) {
                hot = new int[packed.sectionCount()][];
            }
            int[][] view = new int[hot.length][];
            for (int index = Math.max(0, section - 1); index <= Math.min(hot.length - 1, section + 1); index++) {
                if (hot[index] == null) {
                    hot[index] = packed.unpackSection(index);
                }
                view[index] = hot[index];
            }
            return view;
        }

        private void store(int section, int offset, int state, int air) {
            if (open == null && packed.holds(section)) {
                packed.set(section, offset, state);
                if (hot != null && section < hot.length && hot[section] != null) {
                    hot[section][offset] = state;
                }
                return;
            }
            int[][] blocks = modify();
            if (section < 0 || section >= blocks.length) {
                return;
            }
            if (blocks[section] == null) {
                if (state == air) {
                    return;
                }
                blocks[section] = new int[ColumnNeighbourhood.WIDTH * ColumnNeighbourhood.WIDTH
                        * ColumnNeighbourhood.WIDTH];
                Arrays.fill(blocks[section], air);
            }
            blocks[section][offset] = state;
        }

        private int[][] modify() {
            if (open == null) {
                open = packed.unpack();
                packed = null;
                hot = null;
            }
            return open;
        }

        private void pack() {
            if (open != null) {
                packed = PackedColumn.of(open);
                open = null;
                hot = null;
            }
        }
    }

    private static long columnKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    /** The two halves of a column key, for the one caller that has the key and not the column. */
    private static int columnX(long key) {
        return (int) (key >> 32);
    }

    private static int columnZ(long key) {
        return (int) key;
    }

    /** One column of sections while the backend is still delivering them. */
    private static final class PendingColumn {
        private final int[][] sections;
        private final int[][] bedrockSections;
        /** Every section's block entities, gathered as the sections land. */
        private final List<NbtMap> blockEntities = new ArrayList<>();
        private final java.util.BitSet answered = new java.util.BitSet();
        private final long askedAt = System.nanoTime();
        private int outstanding;
        private int refused;
        private boolean superseded;

        private PendingColumn(int[][] sections, int[][] bedrockSections, int outstanding) {
            this.sections = sections;
            this.bedrockSections = bedrockSections;
            this.outstanding = outstanding;
        }
    }

    /**
     * Translates the column's block entities, keeping the ones Java draws with a renderer of its own.
     *
     * <p>A block entity that cannot be translated is left out rather than guessed at: the block
     * itself still renders from its state, and naming a type the client cannot resolve would cost
     * the whole column.
     */
    private List<BlockEntity> translateBlockEntities(List<NbtMap> tags) {
        if (tags.isEmpty()) {
            return List.of();
        }
        List<BlockEntity> translated = new ArrayList<>(tags.size());
        for (NbtMap tag : tags) {
            rememberChestlike(tag);
            try {
                Optional<BlockEntity> entity = blockEntities.translate(tag);
                if (entity.isPresent()) {
                    translated.add(entity.get());
                } else if (!STATE_ONLY_BLOCK_ENTITIES.contains(tag.getString("id", ""))) {
                    // Naming the id is what makes the next invisible block a five-minute problem
                    // rather than a hunt: it is either a block entity Java draws from its model, or
                    // one nothing here knows about yet.
                    logUnhandled("Bedrock block entity " + tag.getString("id", "with no id"));
                }
            } catch (JavaProtocolException | RuntimeException exception) {
                logUnhandled("Bedrock block entity that would not translate: " + exception);
            }
        }
        return translated;
    }

    /**
     * Remembers that a chest-shaped block at a position is really a barrel or a shulker box.
     *
     * <p>A chest, a barrel and a shulker box all open as {@code ContainerType.CONTAINER} of 27
     * slots and the open packet cannot tell them apart - but they are not the same on the wire, and
     * a barrel whose slots are named to the backend the way a chest's are is a click the backend has
     * no container for. The block entity standing there is what says which, and the backend states
     * its {@code id} outright.
     *
     * <p>Bounded, and by distance rather than by age: a player walks back to their own chest.
     */
    private void rememberChestlike(NbtMap tag) {
        Optional<BedrockContainerWindow.Chestlike> block =
                BedrockContainerWindow.Chestlike.ofBlockEntity(tag.getString("id", null));
        if (block.isEmpty()) {
            return;
        }
        long key = blockKey(tag.getInt("x", 0), tag.getInt("y", 0), tag.getInt("z", 0));
        synchronized (chestlikeBlocks) {
            chestlikeBlocks.put(key, block.get());
            if (chestlikeBlocks.size() > MAX_REMEMBERED_CHESTLIKE) {
                java.util.Iterator<Long> stale = chestlikeBlocks.keySet().iterator();
                stale.next();
                stale.remove();
            }
        }
    }

    /**
     * Which chest-shaped block stands at a position, defaulting to a chest.
     *
     * <p>A chest is the honest default: it is what every one of these was drawn as before any of
     * this, so a position nothing is remembered for behaves exactly as it used to rather than
     * differently and wrongly.
     */
    private BedrockContainerWindow.Chestlike chestlikeAt(Vector3i position) {
        if (position == null) {
            return BedrockContainerWindow.Chestlike.CHEST;
        }
        synchronized (chestlikeBlocks) {
            return chestlikeBlocks.getOrDefault(
                    blockKey(position.getX(), position.getY(), position.getZ()),
                    BedrockContainerWindow.Chestlike.CHEST);
        }
    }

    private static String whereIn(int[][] sections, int runtimeId, int x, int y, int z) {
        for (int section = 0; section < sections.length; section++) {
            int[] blocks = sections[section];
            for (int index = 0; blocks != null && index < blocks.length; index++) {
                if (blocks[index] == runtimeId) {
                    return " at " + (x + (index & 15)) + " " + (y + (section << 4) + (index >> 8))
                            + " " + (z + (index >> 4 & 15));
                }
            }
        }
        return ", in the liquid layer";
    }

    /**
     * Says which Bedrock blocks had no Java counterpart, once per id.
     *
     * <p>A block rendered as air is invisible by definition, so a count alone says that something is
     * missing and nothing about what. The runtime id does: it is the id the backend's own palette
     * gave the block, and reading it back out of that palette names the block outright. That is the
     * difference between "some blocks did not translate" and "every flowing level of water did".
     */
    private void reportUnmapped(BedrockChunkReader.Column decoded, int x, int y, int z) {
        for (int runtimeId : decoded.unmappedIds()) {
            logOnce("unmapped block " + runtimeId,
                    "has no Java block for the backend's block id " + runtimeId
                            + whereIn(decoded.bedrockSections(), runtimeId, x, y, z));
        }
    }

    /**
     * Whether a column holds anything but air.
     *
     * <p>A column of nothing is not the terrain a player arrives on, and releasing the loading screen
     * on one drops them through the world. Endlink's backend switch sends exactly that: it seeds
     * empty columns around the target so a Bedrock client can leave its dimension-change screen, and
     * replays the backend's real ones afterwards - harmless to a Bedrock client, which does not move
     * until it spawns, and a fall into the void for a Java one released on the empty column. That is
     * what a Java player switching into PowerNukkitX's SkyGen did, every time, landing at the bottom
     * of the world under the spawn hall. The real column that replaces it releases the screen; a
     * player really spawning over nothing waits out the client's own thirty-second limit instead.
     */
    private boolean hasAnyBlock(int[][] decoded) {
        for (int[] section : decoded) {
            if (section == null) {
                continue;
            }
            for (int state : section) {
                if (state != airStateId) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Ends the Java client's loading screen once the column it spawned in has been delivered. */
    private void releaseLoadingScreen(int chunkX, int chunkZ) throws IOException {
        if (terrainReady || chunkX != chunkOf(x) || chunkZ != chunkOf(z)) {
            return;
        }
        terrainReady = true;
        channel.write(encoder.gameEvent(Java776Packets.GAME_EVENT_LEVEL_CHUNKS_LOADED, 0));
        worldEvents.worldEntered();
        if (arrivingInBackendWorld) {
            // The backend is told the same thing at the same moment: the loading screen it was told
            // about is over. A backend switch reaches its new backend as an ordinary join, and a
            // join it never sees the end of is a player it holds at the spawn it chose.
            arrivingInBackendWorld = false;
            handshake.reportTerrainLoaded();
        }
        if (!announced) {
            // Said on arrival, not on every world the player is sent to afterwards.
            announced = true;
            sendSystemMessage("EndlinkJava: connected as " + prefixedName() + ".");
        }
    }

    private BedrockChunkReader chunkReader() {
        BedrockChunkReader reader = chunkReader;
        if (reader == null) {
            reader = new BedrockChunkReader(blockMapping, handshake.blockNetworkIdsHashed(),
                    facts.blockStates(), this::javaStateForCustomBlock);
            chunkReader = reader;
        }
        return reader;
    }

    /**
     * Reads what this backend says it has of its own, out of the packet that says so.
     *
     * <p>Start Game declares every custom block a server defines and the whole item palette, and
     * neither was read. That is why a hub's plaza arrived as an empty square: the blocks it is paved
     * with are all declared here, they are all absent from a mapping generated off the vanilla
     * palette, and everything absent from that mapping was drawn as air.
     *
     * <p>Called at every Start Game, which is every backend switch. What the last backend declared
     * is not what this one has, and a stale declaration draws the <em>wrong</em> block rather than
     * none, so it is replaced rather than added to.
     */
    private void learnBackendContent(StartGamePacket start) {
        BedrockCustomBlocks blocks;
        try {
            blocks = BedrockCustomBlocks.learn(start.getBlockProperties());
        } catch (RuntimeException exception) {
            // Presentation, from the wire, at join time. It may cost a plaza; it may not cost a join.
            safeLog("EndlinkJava could not read the backend's block declarations: " + exception);
            blocks = BedrockCustomBlocks.NONE;
        }
        customBlocks = blocks;
        customBlockStates.clear();
        // The reader holds the resolver, so it has to be rebuilt with the declarations.
        chunkReader = null;

        if (blocks.declared() > 0) {
            safeLog("The backend declares " + blocks.declared() + " blocks of its own, "
                    + blocks.stateCount() + " states in all"
                    + (blocks.skipped() == 0 ? "" : ", " + blocks.skipped() + " unreadable")
                    + "; unmapped ones are drawn as " + content.defaultBlock());
        }
        for (String note : blocks.notes()) {
            safeLog("EndlinkJava could not expand a backend block declaration: " + note);
        }
        learnBackendItems(itemDefinitionsOf(start));
    }

    /**
     * The item palette Start Game carries.
     *
     * <p>Deprecated in the host's packet model because a later protocol moves the palette into a
     * registry packet of its own. On 2168, which is the only protocol this speaks to, Start Game is
     * still where it is, and the deprecation is a forward warning rather than a statement that this
     * field is wrong here. Isolated in one method so the suppression covers one line rather than a
     * translation.
     */
    @SuppressWarnings("deprecation")
    private static List<ItemDefinition> itemDefinitionsOf(StartGamePacket start) {
        return start.getItemDefinitions();
    }

    /**
     * Counts the backend's items this side has no Java item for, and names the first of them.
     *
     * <p>Nothing is resolved from the palette here - every packet that carries an item names it -
     * but the whole palette up front is what lets an operator be told what they will need mapping
     * lines for, rather than the handful a player happened to be handed.
     */
    private void learnBackendItems(List<ItemDefinition> definitions) {
        trading.learn(definitions);
        if (definitions == null || definitions.isEmpty()) {
            // Said rather than passed over. This is the packet field the item half was built on, and
            // a backend that carries its palette somewhere else is the one thing that would make the
            // count below silently zero rather than wrong.
            logOnce("empty item palette",
                    "was sent no item palette in Start Game; the backend's own items are still drawn"
                            + " from the identifier each stack carries, but the whole list is unknown");
            return;
        }
        List<String> unnamed = new ArrayList<>();
        int custom = 0;
        for (ItemDefinition definition : definitions) {
            String identifier = definition == null ? null : definition.getIdentifier();
            if (identifier == null || identifier.isEmpty()) {
                continue;
            }
            String javaName = BedrockItemNames.javaIdentifier(identifier, 0);
            if (javaName != null && !javaName.isEmpty() && facts.itemId(javaName).isPresent()) {
                continue;
            }
            custom++;
            if (unnamed.size() < MAX_NAMED_CUSTOM_ITEMS) {
                unnamed.add(identifier);
            }
        }
        if (custom > 0) {
            safeLog("The backend's item palette holds " + definitions.size() + " items, " + custom
                    + " with no Java counterpart; they are drawn as " + content.defaultItem()
                    + " carrying their own name and lore. The first of them: "
                    + String.join(", ", unnamed));
        }
    }

    /** How many of a backend's own item identifiers one log line names. Enough to act on. */
    private static final int MAX_NAMED_CUSTOM_ITEMS = 24;

    /**
     * A Java state for one of the backend's own block ids, or {@link BedrockBlockMapping#UNMAPPED}.
     *
     * <p>Reached only after the generated mapping has already said it has never heard of the id,
     * which for a server's own blocks it never will. What answers is the backend's own declaration,
     * hashed the way the backend hashes it, and then whatever the operator asked that block be drawn
     * as - or the placeholder, which is a solid cube, because a block a player can see and not walk
     * through is a far smaller lie than a block that is not there.
     */
    private int javaStateForCustomBlock(int runtimeId) {
        Integer remembered = customBlockStates.get(runtimeId);
        if (remembered != null) {
            return remembered;
        }
        int education = educationState(runtimeId);
        if (education != BedrockBlockMapping.UNMAPPED) {
            return education;
        }
        BedrockCustomBlocks declarations = customBlocks;
        BedrockCustomBlocks.CustomBlock block = declarations.byRuntimeId(runtimeId);
        int state = BedrockBlockMapping.UNMAPPED;
        if (block != null) {
            String named = content.block(block.identifier(), block.describe()).value();
            state = javaStateOf(named);
            if (state == BedrockBlockMapping.UNMAPPED) {
                state = javaStateOf(EndlinkJavaContent.DEFAULT_BLOCK);
                // A mapping that names something this build cannot place is a mistake in the
                // mapping, not a choice, and the placeholder it falls back to is a solid cube that
                // swallows whatever display was meant to stand there. Said once per block, by name.
                if (named != null && !named.isBlank()) {
                    logOnce("unresolvable custom block " + block.identifier(),
                            "cannot place the Java block " + named + " the mapping gives "
                                    + block.describe() + " - this build knows a Java block by"
                                    + " state id or by one of a handful of names - so it is drawn"
                                    + " as the placeholder " + EndlinkJavaContent.DEFAULT_BLOCK);
                }
            }
            logOnce("custom block " + block.identifier(),
                    "is drawing the backend's own block " + block.describe()
                            + " as Java state " + state);
        }
        if (customBlockStates.size() < MAX_REMEMBERED_CUSTOM_BLOCK_STATES) {
            customBlockStates.put(runtimeId, state);
        }
        return state;
    }

    /** An Education Edition block's Java stand-in, for a backend that numbers blocks by hash. */
    private int educationState(int runtimeId) {
        return handshake.blockNetworkIdsHashed()
                ? educationBlocks.javaState(runtimeId)
                : BedrockBlockMapping.UNMAPPED;
    }

    /** How many resolutions are remembered, which is well past what any backend declares. */
    private static final int MAX_REMEMBERED_CUSTOM_BLOCK_STATES = 262_144;

    /**
     * The model one of the backend's block ids is drawn as, or null for one that is only a state.
     *
     * <p>Answered once per runtime id and remembered, because a column holds thousands of blocks
     * and every one of them asks.
     */
    private BlockDisplay blockDisplayFor(int runtimeId) {
        BlockDisplay remembered = customBlockDisplays.get(runtimeId);
        if (remembered != null) {
            return remembered == NO_BLOCK_DISPLAY ? null : remembered;
        }
        BedrockCustomBlocks.CustomBlock block = customBlocks.byRuntimeId(runtimeId);
        BlockDisplay resolved = NO_BLOCK_DISPLAY;
        if (block != null) {
            String model = content.blockModel(block.identifier(), block.describe());
            if (model != null) {
                resolved = new BlockDisplay(model,
                        content.blockYaw(block.identifier(), block.describe()));
            }
        }
        if (customBlockDisplays.size() < MAX_REMEMBERED_CUSTOM_BLOCK_STATES) {
            customBlockDisplays.put(runtimeId, resolved);
        }
        return resolved == NO_BLOCK_DISPLAY ? null : resolved;
    }

    /** Remembered for a block that is drawn as a state and nothing else, so it is asked once. */
    private static final BlockDisplay NO_BLOCK_DISPLAY = new BlockDisplay("", 0);

    /**
     * A Java block state from what an operator wrote: a block id this build knows, or a plain number.
     *
     * <p>The number is not a convenience. This build's catalog carries the default state of a
     * handful of blocks by name and nothing more, so a name is the only thing that reaches those and
     * a state id is the only thing that reaches a particular facing of a stair or a particular
     * fence. An operator who needs one gets it out of the game's own generated block report.
     */
    private int javaStateOf(String value) {
        if (value == null || value.isBlank()) {
            return BedrockBlockMapping.UNMAPPED;
        }
        String text = value.trim();
        if (text.chars().allMatch(Character::isDigit)) {
            try {
                int state = Integer.parseInt(text);
                return state >= 0 && state < joints.declaredStates()
                        ? state
                        : BedrockBlockMapping.UNMAPPED;
            } catch (NumberFormatException exception) {
                return BedrockBlockMapping.UNMAPPED;
            }
        }
        OptionalInt named = facts.blockStateId(text);
        return named.isPresent() ? named.getAsInt() : BedrockBlockMapping.UNMAPPED;
    }

    private static int chunkOf(double coordinate) {
        return Math.floorDiv((int) Math.floor(coordinate), 16);
    }

    /** Runs the play loop until the client leaves or the connection fails. */
    void run() throws IOException {
        channel.readTimeout(KEEP_ALIVE_TIMEOUT_MILLIS);
        keepAliveSentAt = System.nanoTime();
        while (true) {
            maintainKeepAlive();
            settlePredictedInventory();
            settleDeath();
            settleHeldAck();
            putBack(brokenGround.due(System.nanoTime()));
            settlePistons();
            openWaitingSign();
            settleEmptyFrameBreak();
            settleTimedBreak();
            worldEvents.tick();
            animateRigs();
            settleFishBites();
            DecodedServerbound decoded = channel.read();
            handle(decoded);
        }
    }

    private void maintainKeepAlive() throws IOException {
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - keepAliveSentAt);
        if (keepAliveOutstanding) {
            if (elapsed > KEEP_ALIVE_TIMEOUT_MILLIS) {
                throw new JavaProtocolException("Java client stopped answering keepalive");
            }
            return;
        }
        if (elapsed < KEEP_ALIVE_INTERVAL_MILLIS) {
            return;
        }
        keepAliveId = System.nanoTime();
        keepAliveOutstanding = true;
        keepAliveSentAt = System.nanoTime();
        channel.write(encoder.playKeepAlive(keepAliveId));
    }

    private void handle(DecodedServerbound decoded) throws IOException {
        Object packet = decoded.packet();
        if (packet instanceof TeleportConfirm confirm) {
            synchronized (positionLock) {
                traceTeleport("confirmed " + confirm.teleportId() + ", awaiting " + pendingTeleportId);
                if (confirm.teleportId() == pendingTeleportId) {
                    pendingTeleportId = NO_TELEPORT;
                    teleportAcknowledged = true;
                    handshake.settle();
                } else if (confirm.teleportId() < SPAWN_TELEPORT_ID
                        || confirm.teleportId() > lastTeleportId) {
                    throw new JavaProtocolException("Java client confirmed an unknown teleport");
                }
                matchLaunch(launchMatch.confirmed(confirm.teleportId(), onGround, handshake.inputTick()));
                EasedCorrection.Step landed = easing.confirmed(confirm.teleportId(), handshake.inputTick());
                if (landed != null) {
                    easedEchoDue = true;
                    handshake.shift(landed.x(), landed.y(), landed.z());
                    if (!easing.active()) {
                        handshake.settle();
                    }
                }
                // Anything else is a confirm for a teleport already superseded by a later one, or
                // for a reposition that only set the player's velocity. Both are answered by the
                // client and neither needs anything done with the answer.
                //
                // "Already superseded" is not rare and is not only a race: a backend switch sends
                // the player somewhere and then, within a tick or two, changes the world they are
                // in and sends them somewhere else. The first answer arrives after the second
                // teleport is already outstanding. Refusing it - which is what testing the
                // acknowledged flag instead of the id did - closed the connection on the player
                // mid-switch with "Java client confirmed an unknown teleport".
            }
        } else if (packet instanceof KeepAlive alive) {
            // One outstanding id, exact echo required (LEAVE-003).
            if (!keepAliveOutstanding || alive.id() != keepAliveId) {
                throw new JavaProtocolException("Java client answered an unexpected keepalive");
            }
            keepAliveOutstanding = false;
            keepAliveSentAt = System.nanoTime();
        } else if (packet instanceof PositionRotation move) {
            boolean echo;
            boolean ground;
            boolean collided;
            synchronized (positionLock) {
                echo = easedEchoDue;
                easedEchoDue = false;
                ground = echo ? onGround : move.onGround();
                collided = echo ? horizontalCollision : move.horizontalCollision();
            }
            updatePosition(move.x(), move.y(), move.z(), move.yaw(), move.pitch(), ground, collided);
        } else if (packet instanceof Position move) {
            updatePosition(move.x(), move.y(), move.z(), yaw, pitch,
                    move.onGround(), move.horizontalCollision());
        } else if (packet instanceof Rotation move) {
            updatePosition(x, y, z, move.yaw(), move.pitch(),
                    move.onGround(), move.horizontalCollision());
        } else if (packet instanceof MovementStatus status) {
            synchronized (positionLock) {
                onGround = status.onGround();
                horizontalCollision = status.horizontalCollision();
            }
        } else if (packet instanceof PlayerInput input) {
            // What the player is actually holding, which is the very thing a Bedrock backend
            // simulates from. Inferring it from how far they had moved could see neither sprint nor
            // the difference between walking and being launched.
            //
            // Every bit of it is a key rather than a state - read off KeyboardInput.tick in the
            // pinned 26.2 client, which builds this packet out of seven isDown() calls and nothing
            // else. That is exactly right for six of them and wrong for sprint; see
            // onJavaPlayerCommand.
            synchronized (positionLock) {
                heldKeys = BedrockMovementInput.Keys.of(input.flags());
            }
            riding.sneak(BedrockMovementInput.Keys.of(input.flags()).sneak());
            logOnce("player input", "is reading the Java client's own keys");
        } else if (packet instanceof Java776Packets.MoveVehicle vehicle) {
            riding.drive(vehicle.x(), vehicle.y(), vehicle.z(), vehicle.yaw(), vehicle.pitch(),
                    vehicle.onGround());
        } else if (packet instanceof Java776Packets.PaddleBoat paddle) {
            riding.paddle(paddle.left(), paddle.right());
        } else if (packet instanceof HeldSlot held) {
            onJavaHeldSlot(held.slot());
        } else if (packet instanceof Swing swing) {
            onJavaSwing(swing);
        } else if (packet instanceof UseItem use) {
            onJavaUseItem(use);
        } else if (packet instanceof Java776Packets.RenameItem rename) {
            onJavaRenameItem(rename);
        } else if (packet instanceof Java776Packets.EditBook book) {
            onJavaEditBook(book);
        } else if (packet instanceof Java776Packets.SetBeacon beacon) {
            onJavaSetBeacon(beacon);
        } else if (packet instanceof Java776Packets.SelectTrade trade) {
            onJavaSelectTrade(trade.index());
        } else if (packet instanceof Java776Packets.ContainerButtonClick button) {
            onJavaContainerButtonClick(button);
        } else if (packet instanceof Java776Packets.SignUpdate sign) {
            onJavaSignUpdate(sign);
        } else if (packet instanceof Java776Packets.SetCreativeSlot creative) {
            onJavaCreativeSlot(creative);
        } else if (packet instanceof UseItemOn use) {
            onJavaUseItemOn(use);
        } else if (packet instanceof Java776Packets.PlayerAction action) {
            onJavaPlayerAction(action);
        } else if (packet instanceof Java776Packets.PlaceRecipe place) {
            onJavaPlaceRecipe(place);
        } else if (packet instanceof ContainerClick click) {
            onJavaContainerClick(click);
        } else if (packet instanceof Java776Packets.Attack attack) {
            onJavaAttackEntity(attack.entityId(), true, null);
        } else if (packet instanceof Java776Packets.ResourcePackStatus status) {
            onJavaResourcePackStatus(status);
        } else if (packet instanceof Java776Packets.Interact interact
                && itemFrames.hit(interact.entityId()).isPresent()) {
            if (interact.hand() == Java776Packets.MAIN_HAND && frontend.isOpen()) {
                itemFrames.hit(interact.entityId()).ifPresent(frame -> onJavaItemFrame(frame, false));
            }
        } else if (packet instanceof Java776Packets.Interact interact) {
            onJavaAttackEntity(interact.entityId(), false,
                    Vector3f.from(interact.x(), interact.y(), interact.z()));
        } else if (packet instanceof Java776Packets.ClientCommand command) {
            onJavaClientCommand(command);
        } else if (packet instanceof ContainerClose close) {
            onJavaContainerClose(close);
        } else if (packet instanceof CustomClickAction click) {
            onCustomClickAction(click);
        } else if (packet instanceof ChatMessage chat) {
            sendChatToBackend(chat.message());
        } else if (packet instanceof Java776Packets.CommandSuggestion suggestion) {
            onCommandSuggestion(suggestion);
        } else if (packet instanceof UnsignedCommand command) {
            sendCommandToBackend(command.command());
        } else if (packet instanceof SignedCommand command) {
            sendCommandToBackend(command.command());
        } else if (packet instanceof TickEnd) {
            sendMovementToBackend();
        } else if (packet instanceof Java776Packets.PlayerAbilities toggled) {
            onJavaAbilities(toggled);
        } else if (packet instanceof Java776Packets.PickItemFromBlock pick) {
            onJavaPickBlock(pick);
        } else if (packet instanceof Java776Packets.PickItemFromEntity pick) {
            onJavaPickEntity(pick);
        } else if (packet instanceof EntityAction action) {
            onJavaPlayerCommand(action);
        } else if (packet instanceof ClientSettings settings) {
            onJavaViewDistance(settings.viewDistance());
            if (settings.displayedSkinParts() != skinParts) {
                skinParts = settings.displayedSkinParts();
                sendOwnSkinParts();
            }
        } else if (packet instanceof PlayerLoaded
                || packet instanceof ChunkBatchReceived
                || packet instanceof ChatAcknowledgment
                || packet instanceof ChatSessionUpdate) {
            // Accepted, bounded, and not yet translated. They are parsed so hostile values still fail.
            return;
        } else if (packet instanceof PluginMessage message) {
            logUnhandled("play plugin message on " + message.channel());
        } else if (packet instanceof UnhandledPacket unhandled) {
            // A vanilla client sends far more than the MVP translates. Refusing the first swing or
            // inventory click would end the session, so untranslated ids are logged once and dropped.
            logUnhandled("play packet 0x" + Integer.toHexString(unhandled.packetId()));
        } else {
            throw new JavaProtocolException(
                    "Unsupported play packet 0x" + Integer.toHexString(decoded.packetId()));
        }
    }

    private void logUnhandled(String detail) {
        if (unhandledLogged.add(detail)) {
            safeLog("EndlinkJava ignored an untranslated " + detail);
        }
    }

    /** Says something once per session, for what is otherwise true thousands of times or not at all. */
    private void logOnce(String key, String detail) {
        if (unhandledLogged.add(key)) {
            safeLog("EndlinkJava " + detail);
        }
    }

    private void updatePosition(double newX, double newY, double newZ, float newYaw, float newPitch,
            boolean ground, boolean collided) {
        synchronized (positionLock) {
            if (!movementAccepted()) {
                // Movement before the spawn teleport is confirmed is stale (PLAY-030), and so is
                // movement the client sent before it had seen a teleport it has yet to confirm.
                return;
            }
            if (pendingTeleportId != NO_TELEPORT
                    && System.nanoTime() - teleportSentAt < STALE_POSITION_NANOS
                    && square(newX - x) + square(newY - y) + square(newZ - z)
                            > square(STALE_POSITION_BLOCKS)) {
                return;
            }
            x = newX;
            y = newY;
            z = newZ;
            yaw = newYaw;
            pitch = newPitch;
            onGround = ground;
            horizontalCollision = collided;
        }
        brokenGround.moved(newX, newY, newZ);
        // Before the movement goes on: the backend answers a position with the columns around it,
        // and a client whose centre is still where it was throws those columns away.
        keepChunkCentre();
        // And nothing else. The tick this movement belongs to is reported by tick_end, once, which
        // is what makes the rate right - see sendMovementToBackend.
    }

    /**
     * Keeps the client's chunk centre on the chunk the player is in.
     *
     * <p>A Java server sends this whenever the player crosses a chunk boundary, and it is not
     * housekeeping: the client discards every column that arrives further from the centre than the
     * view distance, so a centre left behind is terrain that never appears however faithfully it
     * was translated. One tiny packet per boundary crossed.
     */
    private void keepChunkCentre() {
        int chunkX;
        int chunkZ;
        synchronized (positionLock) {
            chunkX = chunkOf(x);
            chunkZ = chunkOf(z);
            if (columnKey(chunkX, chunkZ) == centreChunk) {
                return;
            }
        }
        try {
            writeChunkCentre(chunkX, chunkZ);
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not move the Java client's chunk centre: " + exception);
        }
    }

    /** Tells the client where to keep its world, and remembers what it was told. */
    private void writeChunkCentre(int chunkX, int chunkZ) throws IOException {
        channel.write(encoder.setChunkCacheCenter(chunkX, chunkZ));
        synchronized (positionLock) {
            centreChunk = columnKey(chunkX, chunkZ);
        }
    }

    /**
     * Whether a position the client just sent is worth reporting to the backend.
     *
     * <p>Only the spawn teleport gates this ({@code PLAY-030}). A Java server also drops movement
     * between a later teleport and its acknowledgment, because a Java server puts the player where
     * the client says they are and a stale position would undo the teleport. **This backend does
     * not.** It simulates the player from the input and rewinds that; the position it is sent is a
     * report, not an instruction, and one tick of a stale one changes nothing.
     *
     * <p>Holding movement over that window did change something, and it was measured live: the
     * client's acknowledgment never arrived, the relay went silent for the whole deadline, the
     * backend's simulation drifted with nothing to rewind against, and it corrected - which
     * teleported the player again and started the same silence over. Two seconds frozen and one
     * second moving, for as long as the player stood there. The stale position was never the risk;
     * the silence was.
     */
    private boolean movementAccepted() {
        return teleportAcknowledged;
    }

    /**
     * Reports the player to the backend as one authoritative input tick.
     *
     * <p><b>Exactly once per client tick, from {@code tick_end} and nowhere else.</b> That is not
     * tidiness: a backend which declares no authoritative movement mode <em>simulates</em> the
     * player from these ticks, so their number is the clock it runs the player's physics on. This
     * was sent from every movement packet as well - and a Java client sends a position and a
     * {@code tick_end} in the same tick, so the backend was handed <b>forty ticks a second where a
     * real client sends twenty</b>, and ran gravity and momentum at twice real time. It disagreed
     * about where the player was roughly once a second, mostly in Y, and every disagreement is a
     * hard teleport that also interrupts whatever block was being broken.
     *
     * <p>Measured rather than reasoned about: forty a second from this side against twenty from a
     * real Bedrock client on the same proxy at the same moment.
     *
     * <p>{@code tick_end} is the right one of the two to keep. A client standing perfectly still
     * sends no movement packet at all and still ticks, and its absence would also read to the
     * backend as a client that has stopped answering.
     */
    private void sendMovementToBackend() {
        if (!frontend.isOpen()) {
            return;
        }
        if (glide.active() && glide.tick(mayGlide())) {
            handshake.queueInputFlag(PlayerAuthInputData.STOP_GLIDING);
            endGlide();
        }
        boolean letGo;
        String report;
        double[] seat = riding.seat();
        synchronized (positionLock) {
            if (!movementAccepted()) {
                return;
            }
            if (seat != null) {
                x = seat[0];
                y = seat[1];
                z = seat[2];
                onGround = false;
                horizontalCollision = false;
            }
            // Java Y is the feet position; Bedrock's player anchor sits at eye height (MOVE-011).
            Vector3i in = bed.lyingIn();
            if (in != null) {
                double lyingY = in.getY() + BedState.ANCHOR_HEIGHT;
                handshake.reseat(in.getX() + 0.5, lyingY, in.getZ() + 0.5);
                handshake.sendInput(in.getX() + 0.5, lyingY, in.getZ() + 0.5, yaw, pitch, true,
                        false, BedrockMovementInput.Keys.of(0));
            } else {
                handshake.sendInput(x, y + BEDROCK_EYE_HEIGHT, z, yaw, pitch, onGround,
                        horizontalCollision, reportedKeys());
            }
            boolean holding = heldKeys != null && heldKeys.anyDirection();
            letGo = javaFlying && wasHoldingDirection && !holding;
            wasHoldingDirection = holding;
            report = noteInputTick();
        }
        writeGear();
        easeTowardsBackend();
        if (report != null) {
            safeLog(report);
        }
        if (letGo) {
            stopTheFlightGlide();
        }
        keepChunkCentre();
    }

    private void writeGear() {
        GearAttributes worn;
        synchronized (bedrockLock) {
            worn = GearAttributes.of(
                    inventory.rawItem(BedrockInventory.JAVA_ARMOUR_START),
                    inventory.rawItem(BedrockInventory.JAVA_ARMOUR_START + 2),
                    inventory.rawItem(BedrockInventory.JAVA_ARMOUR_START + 3),
                    inventory.rawHotbarItem(inventory.heldHotbarSlot()));
        }
        if (worn.equals(gearSent)) {
            return;
        }
        try {
            channel.write(encoder.updateAttributes(JAVA_ENTITY_ID, worn.values()));
            gearSent = worn;
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver what the player's enchantments change: " + exception);
        }
    }

    private void easeTowardsBackend() {
        EasedCorrection.Step step;
        double fromX;
        double fromY;
        double fromZ;
        synchronized (positionLock) {
            step = easing.next();
            fromX = x;
            fromY = y;
            fromZ = z;
        }
        if (step == null) {
            return;
        }
        if (step.y() < 0 && !openBelow(fromX + step.x(), fromY, fromZ + step.z(),
                2 * handshake.reportedSpeed() - step.y())) {
            step = step.level();
        }
        synchronized (positionLock) {
            if (easing.next() == null) {
                return;
            }
            if (pendingTeleportId != NO_TELEPORT || riding.mounted()) {
                easing.cancel();
                return;
            }
            EasedCorrection.Push push = swimming() ? easing.takeSwimmingPush()
                    : easing.takePush(onGround && !heldJump(), !onGround);
            int teleportId = nextTeleportId();
            try {
                channel.write(encoder.positionAndLook(teleportId, step.x(), step.y(), step.z(),
                        push.x(), push.y(), push.z(), 0, 0, RELATIVE_ENTIRELY));
                easing.sent(teleportId, step);
            } catch (IOException | RuntimeException exception) {
                easing.cancel();
                safeLog("Could not ease the Java client towards the backend: " + exception);
            }
        }
    }

    private void matchLaunch(EasedCorrection.Push push) {
        if (push == EasedCorrection.Push.NONE || riding.mounted() || glide.active() || javaFlying) {
            return;
        }
        int teleportId = nextTeleportId();
        try {
            channel.write(encoder.positionAndLook(teleportId, 0, 0, 0,
                    push.x(), 0, push.z(), 0, 0, RELATIVE_ENTIRELY));
            traceTeleport(String.format("sent %d (launch matched, %.2f %.2f)", teleportId, push.x(), push.z()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not match a launch: " + exception);
        }
    }

    private boolean heldJump() {
        BedrockMovementInput.Keys held = heldKeys;
        return held != null && held.jump();
    }

    private boolean mayRegainSpeed() {
        return !onGround && !javaFlying && !glide.active() && !feetInWater();
    }

    private boolean swimming() {
        return !onGround && !javaFlying && !glide.active() && feetInWater();
    }

    private boolean feetInWater() {
        int state = javaStateAt((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        return state >= waterStateId && state < waterStateId + WATER_LEVELS;
    }

    private boolean stoodSince(long atTick, Vector3f reported) {
        Vector3f before = handshake.reportedPositionAt(atTick - 1);
        return onGround && before != null && before.getY() == reported.getY()
                && Math.abs(y - BedrockFeet.fromEyes(reported.getY())) < 1.0E-3;
    }

    private boolean openBelow(double atX, double feetY, double atZ, double depth) {
        for (int blockX = (int) Math.floor(atX - 0.3); blockX <= (int) Math.floor(atX + 0.3); blockX++) {
            for (int blockZ = (int) Math.floor(atZ - 0.3); blockZ <= (int) Math.floor(atZ + 0.3); blockZ++) {
                for (int blockY = (int) Math.floor(feetY - depth); blockY <= (int) Math.floor(feetY); blockY++) {
                    int state = javaStateAt(blockX, blockY, blockZ);
                    if (state != airStateId && (state < waterStateId || state >= waterStateId + WATER_LEVELS)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void reseatRider() {
        double[] seat = riding.seat();
        synchronized (positionLock) {
            if (seat != null) {
                x = seat[0];
                y = seat[1];
                z = seat[2];
            }
            handshake.reseat(x, y + BEDROCK_EYE_HEIGHT, z);
        }
        MovePlayerPacket early = seatedTeleport;
        seatedTeleport = null;
        double[] exit = riding.takeExit();
        if (seat == null && early != null && System.nanoTime() - seatedTeleportAt < STALE_SEAT_NANOS) {
            ignoredWhileSeated = true;
            try {
                onBackendTeleport(early);
            } finally {
                ignoredWhileSeated = false;
            }
        } else if (seat == null && exit != null) {
            applyBackendPosition(exit[0], exit[1], exit[2], null, null, null, true, null, false, "left the vehicle");
        }
    }

    private static final long STALE_SEAT_NANOS = TimeUnit.SECONDS.toNanos(1);
    private MovePlayerPacket seatedTeleport;
    private long seatedTeleportAt;
    private volatile boolean ignoredWhileSeated;

    /**
     * The Java client stating whether it is sprinting, which is not the same thing as its sprint key.
     *
     * <p>{@code player_input}'s seventh bit is {@code options.keySprint.isDown()} and nothing else -
     * that is what {@code KeyboardInput.tick} in the pinned 26.2 client builds the packet out of.
     * The player's <em>sprint</em> is a different thing, and the client says it separately:
     * {@code LocalPlayer.sendIsSprintingIfNeeded} sends {@code player_command START_SPRINTING} or
     * {@code STOP_SPRINTING} whenever {@code isSprinting()} changes. That packet was on the accepted-
     * but-untranslated list, so what reached the backend was the key.
     *
     * <p>The two disagree in <b>both</b> directions, and each way is a backend simulating a
     * different speed from the one the client is really moving at, for as long as it lasts:
     *
     * <ul>
     *   <li>Sprinting by double-tapping forward holds no sprint key at all. The client runs at
     *       5.6 m/s and the backend was told to walk the player at 4.3 - about a block and a third
     *       of drift a second, all of it forward, which the backend then corrects.</li>
     *   <li>Holding the key while sprinting is not possible - too hungry, sneaking, in a gap too
     *       narrow, using an item - is the same error the other way: the backend runs the player
     *       faster than the client does and pulls them back.</li>
     * </ul>
     *
     * <p>False until the client has said, which is a client that has not sprinted yet. The key is no
     * answer for it: held in shallow water it sprints nobody, and a backend told otherwise ran the
     * player at twice the speed they were wading at.
     */
    private boolean javaSprinting;

    /**
     * The Java client saying something about itself that its keys do not carry.
     *
     * <p>Sprint, an elytra launch and leaving a bed are acted on. The rest of this packet is a
     * horse's jump, which does not cross yet and is named once rather than dropped in silence.
     */
    private void onJavaPlayerCommand(EntityAction action) {
        switch (action.action()) {
            case START_SPRINTING, STOP_SPRINTING -> {
                boolean sprinting = action.action() == Java776Packets.EntityActionType.START_SPRINTING;
                synchronized (positionLock) {
                    javaSprinting = sprinting;
                }
                sprintCrossedSpeed(sprinting);
                logOnce("player sprint", "is reading the Java client's own sprint, not its key");
            }
            case OPEN_HORSE_INVENTORY -> openVehicleInventory();
            case START_ELYTRA_FLIGHT -> startGlide();
            case LEAVE_BED -> leaveBed();
            default -> logUnhandled("player command " + action.action());
        }
    }

    private final BedState bed = new BedState();
    private static final long STANDING_UP_NANOS = TimeUnit.SECONDS.toNanos(1);
    private volatile long gotUpAt;

    private void leaveBed() {
        if (!frontend.isOpen()) {
            return;
        }
        PlayerActionPacket leave = new PlayerActionPacket();
        leave.setRuntimeEntityId(bedrockRuntimeEntityId);
        leave.setAction(PlayerActionType.STOP_SLEEP);
        leave.setBlockPosition(Vector3i.ZERO);
        leave.setResultPosition(Vector3i.ZERO);
        leave.setFace(0);
        frontend.sendToProxy(leave);
    }

    private void onOwnBed(BedState.Change change) {
        if (change == BedState.Change.NONE) {
            return;
        }
        Vector3i in = bed.lyingIn();
        synchronized (positionLock) {
            easing.cancel();
            if (in == null) {
                gotUpAt = System.nanoTime();
                handshake.reseat(x, y + BEDROCK_EYE_HEIGHT, z);
            }
        }
        writeBed(JAVA_ENTITY_ID, in);
    }

    private void writeBed(int entityId, Vector3i in) {
        try {
            channel.write(in == null ? encoder.outOfBed(entityId)
                    : encoder.sleepingIn(entityId, in.getX(), in.getY(), in.getZ()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not say who is in a bed: " + exception);
        }
    }

    private boolean justGotUp() {
        long at = gotUpAt;
        return at != 0 && System.nanoTime() - at < STANDING_UP_NANOS;
    }

    private void onBackendFinishedUsing(
            org.cloudburstmc.protocol.bedrock.packet.CompletedUsingItemPacket packet) {
        if (packet.getType() != org.cloudburstmc.protocol.bedrock.data.inventory.ItemUseType.EAT
                && packet.getType() != org.cloudburstmc.protocol.bedrock.data.inventory.ItemUseType.CONSUME) {
            return;
        }
        try {
            channel.write(encoder.entityEvent(
                    JAVA_ENTITY_ID, Java776ClientboundEncoder.ENTITY_EVENT_FINISHED_USING_ITEM));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not finish the player's meal: " + exception);
        }
    }

    private final JavaGlide glide = new JavaGlide();

    private boolean mayGlide() {
        boolean grounded;
        synchronized (positionLock) {
            grounded = onGround;
        }
        if (grounded || riding.seat() != null) {
            return false;
        }
        synchronized (bedrockLock) {
            return inventory.wearsElytra();
        }
    }

    private void startGlide() {
        if (glide.start(mayGlide(), System.nanoTime())) {
            handshake.queueInputFlag(PlayerAuthInputData.START_GLIDING);
        } else {
            endGlide();
        }
    }

    private void endGlide() {
        boolean sprinting;
        synchronized (positionLock) {
            sprinting = javaSprinting;
        }
        try {
            channel.write(encoder.entityAppearance(JAVA_ENTITY_ID, sprinting ? 0x08 : 0,
                    null, false, null, null, null));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not end the Java client's glide: " + exception);
        }
    }

    private void openVehicleInventory() {
        long vehicle = riding.vehicleRuntimeId();
        if (vehicle == 0 || !frontend.isOpen()) {
            return;
        }
        InteractPacket open = new InteractPacket();
        open.setAction(InteractPacket.Action.OPEN_INVENTORY);
        open.setRuntimeEntityId(vehicle);
        open.setMousePosition(Vector3f.ZERO);
        frontend.sendToProxy(open);
    }

    private void onBackendHorseEquipment(org.cloudburstmc.protocol.bedrock.packet.UpdateEquipPacket packet) {
        logOnce("horse equipment " + packet.getWindowType() + ' ' + packet.getSize(),
                "was sent mount equipment of size " + packet.getSize() + ": " + packet.getTag());
        synchronized (bedrockLock) {
            if (openWindow != null && openWindow.bedrockContainerId() == (packet.getWindowId() & 0xff)) {
                return;
            }
            horseScreen.equipment(packet);
        }
        openHorseWindow();
    }

    private boolean openHorseWindow() {
        BedrockHorseScreen.Ready ready;
        synchronized (bedrockLock) {
            ready = horseScreen.take().orElse(null);
        }
        if (ready == null) {
            return false;
        }
        closeContainerWindow(false);
        if (ready.layout() == null) {
            safeLog("EndlinkJava cannot lay out a mount inventory of " + ready.contents().size()
                    + " slots; " + describeRefusedContainer(ContainerType.HORSE, ready.contents()));
            refuseBackendContainer(ready.containerId(), ContainerType.HORSE);
            return true;
        }
        BedrockContainerWindow window = null;
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked mount = entities.byUniqueId(ready.uniqueEntityId());
            if (mount != null) {
                window = BedrockContainerWindow.openHorse(ready.containerId(),
                        javaWindowIdFor(ready.containerId()), ready.layout(), mount.entityId(), inventory);
                openWindow = window;
                pendingContainer = null;
                fillContainerLocked(window, ready.contents());
            }
        }
        if (window == null) {
            refuseBackendContainer(ready.containerId(), ContainerType.HORSE);
            return true;
        }
        showContainerWindow(window, true);
        return true;
    }

    /**
     * How fast the player counts as going, which is their own reported speed under a ceiling.
     *
     * <p>See {@link #CORRECTION_SPEED_CEILING}: the speed comes from the client, so it is capped
     * before anything is decided from it.
     */
    private double countedSpeed() {
        return Math.min(CORRECTION_SPEED_CEILING, handshake.reportedSpeed());
    }

    /**
     * The speed the tolerance is scaled by: the backend's own, when it sends one.
     *
     * <p><b>The backend's velocity is a number the client cannot inflate, and the client's is not.</b>
     * A correction carries the backend's own answer for how fast it has the player going, and using
     * that closes a loop that using the client's own reported speed leaves open - a client moving
     * faster than it should buys a tolerance in proportion, which is the thing it wanted. Measured
     * against Meteor's speed module: a claimed 0.90 blocks a tick bought a 4.7-block tolerance and
     * seventeen corrections in one five-second window were all absorbed by it, worst 3.12 blocks.
     *
     * <p>Nothing about that was a bypass - the backend went on disagreeing, which is what those
     * seventeen corrections *are*, and it keeps the player where its own simulation has them
     * whatever this side does with its answer. What it bought was the cheat looking like it worked
     * on the cheat's own screen. Scaling by the backend's number instead means the faster a client
     * claims to be going, the less tolerance it gets rather than more.
     *
     * <p>Falls back to the client's own capped speed when a correction carries no velocity, because
     * a tolerance of two blocks flat is the thing the sprint-jump work already showed to be too
     * tight. The reposition log names which of the two it used.
     */
    private double scalingSpeed(double dx, double dy, double dz) {
        double backend = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return backend > 0 ? Math.min(CORRECTION_SPEED_CEILING, backend) : countedSpeed();
    }

    /**
     * Whether the player is still in a launch the backend gave them.
     *
     * <p>Called under {@link #positionLock}. True for the settling time whatever they are standing
     * on - the tick the plate fires they are still standing on it - and after that only while they
     * are off the ground, up to a bound. See {@link #LAUNCH_SETTLE_MILLIS}.
     */
    private boolean beingLaunched() {
        if (lastLaunchAt == 0) {
            return false;
        }
        long since = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastLaunchAt);
        if (since < LAUNCH_SETTLE_MILLIS) {
            return true;
        }
        if (knockedOnly) {
            return false;
        }
        // Past the settling time it takes both of the client's own claims to keep this open, and
        // one of them is not a claim it can make for free. "I am not on the ground" is a bit, and a
        // client that simply never sets it would otherwise hold the window open for the whole
        // four seconds after every plate it stepped on. Still travelling is not: a launch that has
        // not carried the player anywhere for a tick is over, whatever they say they are standing
        // on, and a client that reports enough speed to keep this open is reporting a leap the
        // correction it is dodging was about anyway.
        return !onGround
                && handshake.reportedSpeed() > LAUNCH_MOVING_BLOCKS_PER_TICK
                && since < LAUNCH_FLIGHT_MILLIS;
    }

    /**
     * What the client is holding, with sprint taken from what it says rather than from its key.
     *
     * <p>Called under {@link #positionLock}. See {@link #javaSprinting}.
     */
    private BedrockMovementInput.Keys reportedKeys() {
        BedrockMovementInput.Keys keys = heldKeys;
        if (keys == null || keys.sprint() == javaSprinting) {
            return keys;
        }
        return new BedrockMovementInput.Keys(
                keys.forward(),
                keys.backward(),
                keys.left(),
                keys.right(),
                keys.jump(),
                keys.sneak(),
                javaSprinting);
    }

    /**
     * Counts one input tick and, every so often, says what the last few seconds looked like.
     *
     * <p>Called under {@link #positionLock}; returns the line to say, or null. The line is not said
     * here because saying it holds the lock across a log write, and the backend's own corrections
     * take the same lock.
     */
    private String noteInputTick() {
        long now = System.nanoTime();
        if (lastInputTickNanos != 0) {
            long gap = now - lastInputTickNanos;
            tickGapTotalNanos += gap;
            tickGapWorstNanos = Math.max(tickGapWorstNanos, gap);
        }
        lastInputTickNanos = now;
        inputTicksSent++;
        if (movementWindowStartedNanos == 0) {
            movementWindowStartedNanos = now;
            return null;
        }
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(now - movementWindowStartedNanos);
        if (elapsedMillis < MOVEMENT_REPORT_INTERVAL_MILLIS) {
            return null;
        }
        String line = String.format(
                "EndlinkJava movement over %.1fs: %d input ticks (%.1f/s, a real Bedrock client sends"
                        + " 20.0), tick gap mean %.1fms worst %.1fms; corrections %d seen, %d obeyed,"
                        + " %d inside tolerance (%d eased, widest applied %.1f, now %.1f at %.2f blocks a"
                        + " tick), %d mid-launch, %d too soon, %d unmatched, worst %.2f blocks;"
                        + " %d launches",
                elapsedMillis / 1000.0,
                inputTicksSent,
                inputTicksSent * 1000.0 / elapsedMillis,
                inputTicksSent > 1 ? tickGapTotalNanos / 1e6 / (inputTicksSent - 1) : 0.0,
                tickGapWorstNanos / 1e6,
                correctionsSeen,
                correctionsObeyed,
                correctionsInsideTolerance,
                correctionsEased,
                worstToleranceApplied,
                MOVEMENT_CORRECTION_TOLERANCE
                        + countedSpeed() * CORRECTION_DIVERGENCE_TICKS,
                countedSpeed(),
                correctionsMidLaunch,
                correctionsTooSoon,
                correctionsUnmatched,
                correctionWorstApart,
                launchesForwarded);
        if (!DIAGNOSTICS && correctionsObeyed == 0 && tickGapWorstNanos < SLOW_REPORT_NANOS) {
            line = null;
        }
        movementWindowStartedNanos = now;
        inputTicksSent = 0;
        tickGapTotalNanos = 0;
        tickGapWorstNanos = 0;
        correctionsSeen = 0;
        correctionsObeyed = 0;
        correctionsInsideTolerance = 0;
        correctionsMidLaunch = 0;
        correctionsTooSoon = 0;
        correctionsEased = 0;
        correctionsUnmatched = 0;
        correctionWorstApart = 0;
        worstToleranceApplied = 0;
        launchesForwarded = 0;
        return line;
    }

    /**
     * Stops a flying Java client dead the moment it stops asking to move, because the backend does.
     *
     * <p>The two editions fly at the same speed and stop nothing like each other, which was measured
     * on this wire rather than reasoned about - a real Bedrock client and this one, both at full
     * sprint-flight, both letting go:
     *
     * <pre>
     * Bedrock  0.990 -> 0.338 -> 0.115     drag 0.341 a tick, about half a block of coast
     * Java     1.007 -> 0.900 -> 0.901     drag 0.91  a tick, about ten blocks of coast
     * </pre>
     *
     * <p>Ten blocks against half a block is not a tolerance that can be widened - the correction
     * bound is two blocks and would have to be twenty - and the backend never sends the player's own
     * velocity, so there is nothing to relay either: every {@code SetEntityMotionPacket} in a whole
     * session was {@code self=false}. What is left is to make the client stop the way the backend
     * already believes it has, which is what this does: a velocity of nothing, sent as the relative
     * position and absolute delta that {@link #onBackendVelocity} already uses.
     *
     * <p>It stops about half a block sooner than a Bedrock client would rather than ten blocks
     * later, and it costs one packet per time the player lets go.
     *
     * <p>Only while flying. On the ground Java's own friction settles a sprint inside a block, which
     * is well within the correction bound, and reaching into that would be interfering with
     * movement that already works.
     */
    private void stopTheFlightGlide() {
        synchronized (positionLock) {
            if (!teleportAcknowledged) {
                return;
            }
            int teleportId = nextTeleportId();
            try {
                channel.write(encoder.positionAndLook(teleportId, 0, 0, 0, 0, 0, 0, 0, 0,
                        RELATIVE_EXCEPT_DELTA));
                traceTeleport("sent " + teleportId + " (flight glide stopped)");
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not stop the Java client's flight glide: " + exception);
                return;
            }
        }
        logOnce("stopped a flight glide",
                "stops a flying client dead when it lets go, the way the backend does");
    }

    private void sendChatToBackend(String message) {
        if (message.isBlank() || !frontend.isOpen()) {
            return;
        }
        TextPacket text = new TextPacket();
        text.setType(TextPacket.Type.CHAT);
        text.setNeedsTranslation(false);
        text.setSourceName(prefixedName());
        text.setMessage(message);
        text.setXuid("");
        text.setPlatformChatId("");
        frontend.sendToProxy(text);
    }

    private void sendCommandToBackend(String command) {
        if (command.isBlank() || !frontend.isOpen()) {
            return;
        }
        CommandRequestPacket request = new CommandRequestPacket();
        request.setCommand("/" + command);
        request.setCommandOriginData(new CommandOriginData(
                CommandOriginType.PLAYER,
                profile.profileId(),
                "",
                0L
        ));
        request.setInternal(false);
        request.setVersion(0);
        frontend.sendToProxy(request);
    }

    /**
     * Consumes one canonical Bedrock packet handed over by Endlink, and times it.
     *
     * <p>The host hands these over one at a time and counts how many it is holding for this session;
     * past 512 it stops holding them and cuts the session. So what this method costs is not a
     * performance question but a correctness one - a backend that sends three hundred packets a
     * second while this side manages two hundred disconnects the player in under ten seconds, with
     * nothing in any log to say which packet the time went into.
     *
     * <p>Hence the accounting. It is per kind rather than per packet because the failure is a
     * deficit spread over thousands of them rather than one that stalls.
     */
    void onBedrockPacket(BedrockPacket packet) {
        long startedAt = System.nanoTime();
        channel.collect();
        try {
            handleBedrockPacket(packet);
            if (!columnsDeferred) {
                while (buildNearestColumn()) {
                    continue;
                }
                settleDirtyLight();
            }
        } finally {
            releaseBlocks();
            noteBedrockPacketCost(packet, System.nanoTime() - startedAt);
        }
    }

    /** How many packets are handled between one accounting of where the time went and the next. */
    private static final int PACKETS_PER_COST_REPORT = 500;

    private static final boolean DIAGNOSTICS = Boolean.getBoolean("endlinkjava.diagnostics");

    private static final long SLOW_REPORT_NANOS = TimeUnit.MILLISECONDS.toNanos(500);

    /**
     * What the three stages of assembling one column have cost, in nanoseconds.
     *
     * <p>A column is the dearest thing this side does by a wide margin - thirty milliseconds against
     * a twentieth of one for everything else - and it is what a backend switch sends a hundred of.
     * Which of the three it goes into is not something the packet accounting can say, and it decides
     * where any work on it would go.
     */
    private long stairAndJointNanos;
    private long lightAndEncodeNanos;
    private long seamNanos;

    /** What each kind of backend packet has cost, in nanoseconds, and how many there were. */
    private final Map<String, long[]> bedrockPacketCost = new LinkedHashMap<>();
    private int bedrockPacketsCosted;
    private long bedrockPacketNanos;

    /**
     * Records what one packet cost, and says where the time went every few thousand of them.
     *
     * <p>Called from the one thread that consumes them, which is the only thread that touches any of
     * this.
     */
    private void noteBedrockPacketCost(BedrockPacket packet, long nanos) {
        long[] cost = bedrockPacketCost.computeIfAbsent(
                packet.getClass().getSimpleName(), kind -> new long[2]);
        cost[0]++;
        cost[1] += nanos;
        bedrockPacketNanos += nanos;
        if (++bedrockPacketsCosted < PACKETS_PER_COST_REPORT) {
            return;
        }
        List<Map.Entry<String, long[]>> worst = new ArrayList<>(bedrockPacketCost.entrySet());
        worst.sort((left, right) -> Long.compare(right.getValue()[1], left.getValue()[1]));
        StringBuilder line = new StringBuilder("EndlinkJava spent ")
                .append(TimeUnit.NANOSECONDS.toMillis(bedrockPacketNanos))
                .append("ms handling ").append(bedrockPacketsCosted)
                .append(" backend packets, most of it in:");
        for (int index = 0; index < Math.min(4, worst.size()); index++) {
            Map.Entry<String, long[]> entry = worst.get(index);
            line.append(' ').append(entry.getKey()).append(" x").append(entry.getValue()[0])
                    .append(" = ").append(TimeUnit.NANOSECONDS.toMillis(entry.getValue()[1]))
                    .append("ms;");
        }
        if (stairAndJointNanos + lightAndEncodeNanos + seamNanos > 0) {
            line.append(" of which columns: stairs and joints ")
                    .append(TimeUnit.NANOSECONDS.toMillis(stairAndJointNanos))
                    .append("ms, light and encode ")
                    .append(TimeUnit.NANOSECONDS.toMillis(lightAndEncodeNanos))
                    .append("ms, seams ")
                    .append(TimeUnit.NANOSECONDS.toMillis(seamNanos)).append("ms.");
        }
        if (DIAGNOSTICS || bedrockPacketNanos >= SLOW_REPORT_NANOS) {
            safeLog(line.toString());
        }
        bedrockPacketCost.clear();
        bedrockPacketsCosted = 0;
        bedrockPacketNanos = 0;
        stairAndJointNanos = 0;
        lightAndEncodeNanos = 0;
        seamNanos = 0;
    }

    private void handleBedrockPacket(BedrockPacket packet) {
        if (packet instanceof RespawnPacket respawn) {
            // Read before the handshake, which answers this one and swallows it. Both are wanted:
            // the backend needs its acknowledgment and a dead player needs their world back.
            onBackendRespawn(respawn);
        }
        if (handshake.handle(packet)) {
            return;
        }
        if (packet instanceof StartGamePacket start) {
            bedrockRuntimeEntityId = handshake.runtimeEntityId();
            bedrockUniqueEntityId = start.getUniqueEntityId();
            inputLocks = 0;
            learnBackendContent(start);
            inventory.maps().forget();
            if (hud.learnSpawn(start.getDefaultSpawn())) {
                writeCompassTarget();
            }
            boolean announceMode;
            synchronized (bedrockLock) {
                // The player's own scoreboard lines - a hub's coin count under the name tag - are
                // owned by their own unique id, which nothing else on the wire ever names.
                profileNames.put(start.getUniqueEntityId(), profile.username());
                // Start Game is where the game mode is stated, and on a hub that never changes it
                // it is the only place it is ever stated. The join and every respawn are written
                // from this, so a backend in adventure mode is no longer drawn as survival.
                //
                // What the last backend allowed goes with it, exactly as its boss bars do: this
                // packet only ever comes from a backend not spoken to before, and a flight granted
                // by the server being left is not a flight the next one agreed to. The client keeps
                // the new mode's own defaults until that backend says otherwise.
                abilities.forgetAbilities();
                // So are its effects: the next backend states the ones it gives, and the respawn
                // that follows takes the old ones off the Java client.
                effects.clear();
                // A switch sends Start Game again, and by then the client is already in a world:
                // the mode it arrives in is its own packet rather than a field of a join. Only a
                // mode that differs is worth a packet; the respawn that follows carries it anyway.
                announceMode = abilities.applyStartGame(
                        handshake.playerGameType(), handshake.levelGameType()) && joined;
            }
            if (announceMode) {
                writeGameMode();
            }
            // Start Game is the earliest statement of the time, and on a hub whose sun never
            // moves it is often the only one: the clock packets that follow report a clock that
            // claims to be running.
            onClockChange(clocks -> clocks.applyStartGame(
                    start.getDayCycleStopTime(), start.getGamerules()));
            worldEvents.weatherFromStart(start.getRainLevel(), start.getLightningLevel());
            return;
        }
        if (packet instanceof GameRulesChangedPacket rules) {
            onClockChange(clocks -> clocks.applyGameRules(rules.getGameRules()));
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket creative) {
            onCreativeContent(creative);
            return;
        }
        if (packet instanceof MovePlayerPacket move) {
            if (move.getRuntimeEntityId() == bedrockRuntimeEntityId) {
                // Which of these is which matters: a backend that keeps repositioning the player is
                // one that disagrees with where they say they are, and a NORMAL one is only acted on
                // when it disagrees by enough. Said once, because it is otherwise thousands of
                // identical lines.
                logOnce("backend reposition " + move.getMode(),
                        "was repositioned by the backend, mode=" + move.getMode());
                onBackendTeleport(move);
            } else {
                onEntityMoved(move.getRuntimeEntityId(), move.getPosition(), move.getRotation(),
                        move.isOnGround());
            }
            return;
        }
        if (packet instanceof ChangeDimensionPacket change) {
            onBackendDimensionChange(change);
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.CompletedUsingItemPacket finished) {
            onBackendFinishedUsing(finished);
            return;
        }
        if (packet instanceof CorrectPlayerMovePredictionPacket correction) {
            onBackendCorrection(correction);
            return;
        }
        if (packet instanceof SetEntityMotionPacket motion) {
            onBackendVelocity(motion);
            return;
        }
        if (packet instanceof BlockEntityDataPacket blockEntity) {
            onBackendBlockEntity(blockEntity);
            return;
        }
        if (packet instanceof BlockEventPacket blockEvent) {
            onBackendBlockEvent(blockEvent);
            return;
        }
        if (packet instanceof OpenSignPacket openSign) {
            onBackendOpenSign(openSign);
            return;
        }
        if (packet instanceof NetworkStackLatencyPacket latency) {
            onBackendLatency(latency);
            return;
        }
        if (packet instanceof UpdateBlockPacket blockUpdate) {
            onBackendBlockUpdate(blockUpdate);
            return;
        }
        if (packet instanceof UpdateSubChunkBlocksPacket blocks) {
            onBackendSubChunkBlocks(blocks);
            return;
        }
        if (packet instanceof EntityEventPacket event) {
            onBackendEntityEvent(event);
            return;
        }
        if (packet instanceof UpdateAttributesPacket attributes) {
            onBackendAttributes(attributes);
            return;
        }
        if (packet instanceof DeathInfoPacket death) {
            onBackendDeathInfo(death);
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.SetSpawnPositionPacket spawn) {
            if (hud.onSpawnPosition(spawn)) {
                writeCompassTarget();
            }
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.PlayerStartItemCooldownPacket cooldown) {
            onBackendItemCooldown(cooldown.getItemCategory(), cooldown.getCooldownDuration());
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.ClientboundMapItemDataPacket map) {
            onBackendMap(map);
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket registry) {
            learnBackendItems(registry.getItems());
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.UpdateTradePacket trade) {
            onBackendTrade(trade);
            return;
        }
        if (packet instanceof ContainerOpenPacket open) {
            onBackendContainerOpen(open);
            return;
        }
        if (packet instanceof ContainerClosePacket close) {
            onBackendContainerClose(close);
            return;
        }
        if (packet instanceof ContainerSetDataPacket data) {
            onBackendContainerData(data);
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.UpdateEquipPacket equipment) {
            onBackendHorseEquipment(equipment);
            return;
        }
        if (packet instanceof PlayerEnchantOptionsPacket options) {
            onBackendEnchantOptions(options);
            return;
        }
        if (packet instanceof InventoryContentPacket content) {
            onInventoryContent(content);
            requestMaps();
            return;
        }
        if (packet instanceof InventorySlotPacket slot) {
            onInventorySlot(slot);
            requestMaps();
            return;
        }
        if (packet instanceof PlayerHotbarPacket hotbar) {
            // The flag is the whole meaning of the packet clientbound: a backend resyncing the
            // inventory sends this beside it with the flag clear, which is a statement of what the
            // player holds rather than an instruction to hold something else. Following one of
            // those moves the Java client's hand for it, on to a slot it never chose.
            if (hotbar.isSelectHotbarSlot()) {
                onBackendHeldSlot(hotbar.getSelectedHotbarSlot());
            }
            return;
        }
        if (packet instanceof ItemStackResponsePacket response) {
            onItemStackResponse(response);
            return;
        }
        if (packet instanceof CraftingDataPacket crafting) {
            onBackendCraftingData(crafting);
            return;
        }
        if (packet instanceof InventoryTransactionPacket transaction) {
            onBackendTransaction(transaction);
            return;
        }
        if (packet instanceof ModalFormRequestPacket form) {
            onBackendForm(form);
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.LevelEventPacket event) {
            worldEvents.onLevelEvent(event);
            onBackendLevelEvent(event);
            return;
        }
        if (packet instanceof LevelSoundEventPacket sound) {
            if (!worldEvents.onSound(sound)) {
                onBackendSound(sound);
            }
            return;
        }
        if (packet instanceof LevelEventGenericPacket generic) {
            worldEvents.onGeneric(generic);
            return;
        }
        if (packet instanceof SpawnParticleEffectPacket particle) {
            worldEvents.onParticleEffect(particle);
            return;
        }
        if (packet instanceof StopSoundPacket stop) {
            worldEvents.onStopSound(stop);
            return;
        }
        if (packet instanceof ExplodePacket explosion) {
            worldEvents.onExplode(explosion);
            return;
        }
        if (packet instanceof PlaySoundPacket sound) {
            onBackendNamedSound(sound);
            return;
        }
        if (packet instanceof ClientboundCloseFormPacket) {
            // The backend withdrawing its question, which it does when it answers one by opening
            // another. The menu comes off the screen and nothing is answered.
            closeFormMenu(0);
            return;
        }
        if (packet instanceof MobEquipmentPacket equipment) {
            if (equipment.getRuntimeEntityId() == bedrockRuntimeEntityId) {
                // The backend telling this player what they are holding.
                onBackendHeldSlot(equipment.getHotbarSlot());
            } else {
                // Another entity's hand, which is what other players see it carry.
                onEntityEquipment(equipment.getRuntimeEntityId(), Map.of(
                        equipment.getContainerId() == OFFHAND_CONTAINER
                                ? Java776ClientboundEncoder.EQUIPMENT_OFF_HAND
                                : Java776ClientboundEncoder.EQUIPMENT_MAIN_HAND,
                        Optional.ofNullable(equipment.getItem())));
            }
            return;
        }
        if (packet instanceof MobArmorEquipmentPacket armour) {
            if (armour.getRuntimeEntityId() != bedrockRuntimeEntityId) {
                // The player's own armour is drawn from their own inventory, as on a Java server.
                Map<Integer, Optional<ItemData>> worn = new java.util.LinkedHashMap<>();
                worn.put(Java776ClientboundEncoder.EQUIPMENT_HEAD, Optional.ofNullable(armour.getHelmet()));
                worn.put(Java776ClientboundEncoder.EQUIPMENT_CHEST, Optional.ofNullable(armour.getChestplate()));
                worn.put(Java776ClientboundEncoder.EQUIPMENT_LEGS, Optional.ofNullable(armour.getLeggings()));
                worn.put(Java776ClientboundEncoder.EQUIPMENT_FEET, Optional.ofNullable(armour.getBoots()));
                worn.put(Java776ClientboundEncoder.EQUIPMENT_BODY, Optional.ofNullable(armour.getBody()));
                onEntityEquipment(armour.getRuntimeEntityId(), worn);
            }
            return;
        }
        if (packet instanceof AnimatePacket animate) {
            onBackendAnimate(animate);
            return;
        }
        if (packet instanceof SyncWorldClocksPacket sync) {
            onWorldClocks(sync);
            return;
        }
        if (packet instanceof SetEntityLinkPacket link) {
            if (riding.link(java.util.Collections.singletonList(link.getEntityLink()))) {
                reseatRider();
            }
            return;
        }
        if (packet instanceof AddPlayerPacket add) {
            onAddPlayer(add);
            if (riding.link(add.getEntityLinks())) {
                reseatRider();
            }
            return;
        }
        if (packet instanceof SyncEntityPropertyPacket sync) {
            // One per entity type, at join: what every later (index, value) pair is an index into.
            String type = entityProperties.define(sync.getData());
            if (type != null) {
                logOnce("entity properties " + type, "learnt the properties of " + type + ": "
                        + entityProperties.names(type));
            }
            return;
        }
        if (packet instanceof AddEntityPacket add) {
            onAddEntity(add);
            riding.leash(add.getRuntimeEntityId(), add.getMetadata());
            if (riding.link(add.getEntityLinks())) {
                reseatRider();
            }
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.AddPaintingPacket painting) {
            onAddPainting(painting);
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.UpdateClientInputLocksPacket locks) {
            onBackendInputLocks(locks.getLockComponentData());
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.NpcDialoguePacket npc) {
            onBackendNpcDialogue(npc);
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.ToastRequestPacket toast) {
            onBackendToast(toast);
            return;
        }
        if (packet instanceof AddItemEntityPacket item) {
            onAddItemEntity(item);
            return;
        }
        if (packet instanceof TakeItemEntityPacket take) {
            onBackendTakeItem(take);
            return;
        }
        if (packet instanceof MoveEntityAbsolutePacket move) {
            onEntityMoved(move.getRuntimeEntityId(), move.getPosition(), move.getRotation(),
                    move.isOnGround());
            return;
        }
        if (packet instanceof MoveEntityDeltaPacket move) {
            onEntityDelta(move);
            return;
        }
        if (packet instanceof SetEntityDataPacket entityData) {
            riding.leash(entityData.getRuntimeEntityId(), entityData.getMetadata());
            onBackendEntityData(entityData);
            return;
        }
        if (packet instanceof RemoveEntityPacket remove) {
            onRemoveEntity(remove);
            return;
        }
        if (packet instanceof NetworkChunkPublisherUpdatePacket publisher) {
            checkBackendAgreesWhereThePlayerIs(publisher);
            onBackendChunkPublisher(publisher);
            return;
        }
        if (packet instanceof SetDisplayObjectivePacket objective) {
            // Said once: which slot, which sort order and what the title really is decide how the
            // board has to be rewritten, and none of it is visible from the Java side afterwards.
            logOnce("scoreboard objective", "was shown a scoreboard: " + objective);
            onScoreboardChange(board -> board.apply(objective));
            return;
        }
        if (packet instanceof RemoveObjectivePacket objective) {
            onScoreboardChange(board -> board.apply(objective));
            return;
        }
        if (packet instanceof SetScorePacket score) {
            logOnce("scoreboard scores", "was told scoreboard lines: " + score);
            onScoreboardChange(board -> board.apply(score));
            return;
        }
        if (packet instanceof SetScoreboardIdentityPacket identity) {
            synchronized (bedrockLock) {
                scoreboard.apply(identity);
            }
            return;
        }
        if (packet instanceof PlayerListPacket list) {
            onPlayerList(list);
            return;
        }
        if (packet instanceof ChunkRadiusUpdatedPacket radius) {
            onBackendChunkRadius(radius);
            return;
        }
        if (packet instanceof LevelChunkPacket chunk) {
            onLevelChunk(chunk);
            return;
        }
        if (packet instanceof SubChunkPacket subChunk) {
            onSubChunk(subChunk);
            return;
        }
        if (packet instanceof SetTitlePacket title) {
            onBackendTitle(title);
            return;
        }
        if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket located) {
            onBackendLocatorBar(located);
            return;
        }
        if (packet instanceof BossEventPacket boss) {
            onBackendBossEvent(boss);
            return;
        }
        if (packet instanceof AvailableCommandsPacket available) {
            onBackendCommands(available);
            return;
        }
        if (packet instanceof UpdateSoftEnumPacket softEnum) {
            synchronized (bedrockLock) {
                commandTree.applySoftEnum(softEnum);
            }
            // Nothing is sent. A soft enum is an argument the client asks about rather than a set
            // of words written into the tree, so the change is seen at the next completion and the
            // tree it is part of is still the tree the client holds.
            return;
        }
        if (packet instanceof UpdatePlayerGameTypePacket gameType) {
            // This is the one a 1.26 backend really sends; the older packet below is kept because
            // it means the same thing and costs nothing to answer.
            if (gameType.getEntityId() == bedrockUniqueEntityId) {
                onBackendGameType(gameType.getGameType());
            } else {
                logOnce("backend game mode for another player",
                        "ignored a backend game mode for another player: " + gameType.getGameType()
                                + " for " + gameType.getEntityId());
            }
            return;
        }
        if (packet instanceof SetPlayerGameTypePacket gameType) {
            onBackendGameType(BedrockAbilities.gameTypeOf(gameType.getGamemode()));
            return;
        }
        if (packet instanceof UpdateAbilitiesPacket abilitiesPacket) {
            onBackendAbilities(abilitiesPacket);
            return;
        }
        if (packet instanceof UpdateAdventureSettingsPacket) {
            // Read, bounded and dropped on purpose. Its five flags - no PvM, no MvP, an immutable
            // world, name tags, auto jump - are the other edition's own settings and Java's Player
            // Abilities has a field for none of them: the game holds a mayBuild and its packet does
            // not write one, so an immutable world reaches a Java client as adventure mode and as
            // nothing else.
            logUnhandled("backend packet " + packet.getClass().getSimpleName());
            return;
        }
        if (packet instanceof CommandOutputPacket output) {
            onCommandOutput(output);
            return;
        }
        if (packet instanceof MobEffectPacket effect) {
            onMobEffect(effect);
            return;
        }
        if (packet instanceof PlayerSkinPacket skinChange) {
            onBedrockSkinChange(skinChange);
            return;
        }
        if (packet instanceof TextPacket text) {
            // A message the backend marks for translation carries a key, not a sentence. Passing it
            // through unresolved puts "%multiplayer.player.joined" in the chat where the sentence
            // belongs, because a Java client substitutes nothing of its own.
            Java776Text body = localised(text)
                    ? BedrockChatText.convert(text.getMessage(), text.getSourceName(),
                            text.getParameters() == null ? List.of() : text.getParameters())
                    : BedrockChatText.convert(text.getMessage(), text.getSourceName());
            if (abovesHotbar(text)) {
                // A tip, a popup and the jukebox line are all drawn above the hotbar on the other
                // edition, which is the action bar here - not the chat, where they used to go
                // because the chat was the only place this side could put a sentence. Laid out over
                // several rows when the client can draw them, from the message rather than from the
                // component, because splitting a string is exact where splitting a tree is not.
                deliverActionBar(localised(text)
                        ? body.singleLine()
                        : actionBar(text.getMessage(),
                                row -> BedrockChatText.convert(row, text.getSourceName())));
            } else {
                deliverSystemMessage(body);
            }
            return;
        }
        logUnhandled("backend packet " + packet.getClass().getSimpleName());
    }

    /**
     * Whether this message belongs above the hotbar rather than in the chat.
     *
     * <p>All three of these are drawn above the hotbar by the other edition's own client - a tip, a
     * popup and the line a jukebox writes - and all three were going into the chat, which was the
     * closest thing to right that cost nothing while there was no action bar to put them on.
     */
    private static boolean abovesHotbar(TextPacket text) {
        return text.getType() == TextPacket.Type.TIP
                || text.getType() == TextPacket.Type.POPUP
                || text.getType() == TextPacket.Type.JUKEBOX_POPUP;
    }

    /**
     * Forwards one backend title packet.
     *
     * <p>Bedrock carries every part of a title in one packet with a type on it; Java has a packet
     * for each part. The times are ticks on both sides, so they cross unchanged.
     *
     * <p>The JSON variants are the same three places on the screen with a rawtext document in them
     * rather than a styled string, which is the difference the chat translation already knows about
     * and which is why both go through it.
     */
    private void onBackendTitle(SetTitlePacket packet) {
        SetTitlePacket.Type type = packet.getType();
        if (type == null) {
            return;
        }
        synchronized (bedrockLock) {
            if (!joined) {
                // Nothing may be written before Join Game, and a title is a moment rather than a
                // record: one announced before the client can be told is one the player has already
                // missed, so it is dropped rather than queued and shown late.
                return;
            }
        }
        try {
            switch (type) {
                case TITLE, TITLE_JSON -> channel.write(encoder.setTitleText(titleText(packet)));
                case SUBTITLE, SUBTITLE_JSON ->
                        channel.write(encoder.setSubtitleText(titleText(packet)));
                case ACTIONBAR, ACTIONBAR_JSON ->
                        channel.write(encoder.setActionBarText(actionBar(packet.getText(), row -> BedrockChatText.convert(row, ""))));
                case TIMES -> channel.write(encoder.setTitlesAnimation(
                        packet.getFadeInTime(), packet.getStayTime(), packet.getFadeOutTime()));
                // Clear takes the title down and leaves the times alone; reset puts both back.
                case CLEAR -> channel.write(encoder.clearTitles(false));
                case RESET -> channel.write(encoder.clearTitles(true));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a title to the Java client: " + exception);
        }
    }

    private Java776Text titleText(SetTitlePacket packet) {
        return oneSurface(packet.getText(), row -> BedrockChatText.convert(row, ""));
    }

    /**
     * One Bedrock message as a Java client can draw it, where Java draws one line.
     *
     * <p>Java's action bar, title and subtitle are each drawn by a call that never splits, so a line
     * break reaches the font as a character it has no glyph for and comes out as the small box a
     * missing glyph is drawn as. Two answers, and which one is used is the client's own doing.
     *
     * <ul>
     *   <li>A client carrying the operator's pack gets the rows drawn one above another, each in a
     *       font the pack declares a line higher up, wound back to the left margin between them.</li>
     *   <li>A client without it gets the break as a space, which keeps every word the server
     *       wrote - and is what it got before the pack existed.</li>
     * </ul>
     */
    private Java776Text oneSurface(
            String message, java.util.function.Function<String, Java776Text> convert) {
        return oneSurface(message, convert, Java776TextRows.Layout.PLAIN);
    }

    private Java776Text actionBar(
            String message, java.util.function.Function<String, Java776Text> convert) {
        EndlinkJavaContent.ActionBar bar = content.actionBar(message);
        return oneSurface(bar.text(), convert, content.actionBarLayout(bar.low()));
    }

    private Java776Text oneSurface(
            String message, java.util.function.Function<String, Java776Text> convert, Java776TextRows.Layout layout) {
        Java776Text converted = convert.apply(message == null ? "" : message);
        // The built component is split, not the message it was built from. A Bedrock message often
        // arrives as rawtext - JSON with the break written inside a string as an escape - so the
        // message itself holds no break and only the component does. Splitting the message found
        // nothing, the break reached the client, and the client drew it as the box its font has for
        // a character it cannot print, which is exactly what a player reported.
        return laidOut(converted.lines(), converted, layout);
    }

    /**
     * Several rows drawn as one piece of text, or one line of it when they cannot be.
     *
     * <p>The rows are drawn by the pack's fonts, so this needs the pack to have loaded. Without it
     * there is one line to be had and it is flattened rather than sent with its breaks still in,
     * because a break the client cannot lay out is drawn as the box its font keeps for a character
     * it cannot print.
     *
     * @param rows the rows, already split
     * @param whole the same text unsplit, which is what one row means
     * @return one component, whether that is one row or all of them
     */
    private Java776Text laidOut(List<Java776Text> rows, Java776Text whole) {
        return laidOut(rows, whole, Java776TextRows.Layout.PLAIN);
    }

    private Java776Text laidOut(List<Java776Text> rows, Java776Text whole, Java776TextRows.Layout layout) {
        if (rows.size() <= 1) {
            return whole;
        }
        if (!packLoaded) {
            return whole.singleLine();
        }
        try {
            return Java776TextRows.rows(rows, content.textFont(), layout);
        } catch (JavaProtocolException exception) {
            safeLog("Could not lay a message out over several lines: " + exception);
            return whole.singleLine();
        }
    }

    /** Draws one line above the hotbar, or holds it until the client has joined. */
    private void deliverActionBar(Java776Text text) {
        synchronized (bedrockLock) {
            if (!joined) {
                // An action bar is a moment rather than a record: one shown before the client can
                // be told is one the player has already missed, and queueing it would draw a
                // countdown that has run out.
                return;
            }
        }
        try {
            channel.write(encoder.setActionBarText(text));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver an action bar to the Java client: " + exception);
        }
    }

    /** Forwards one backend boss-bar packet, as whatever it means to a client that holds bars. */
    private void onBackendLocatorBar(org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket packet) {
        List<BedrockLocatorBar.Change> changes;
        synchronized (bedrockLock) {
            BedrockDimension here = dimension;
            if (here == null) {
                return;
            }
            changes = locatorBar.apply(packet, bedrockUniqueEntityId, backendDimensionId, unique -> {
                BedrockEntityTracker.Tracked tracked = entities.byUniqueId(unique);
                return tracked == null ? null : tracked.entityUuid();
            });
            if (!joined) {
                return;
            }
        }
        writeWaypoints(changes);
    }

    private void writeWaypoints(List<BedrockLocatorBar.Change> changes) {
        try {
            for (BedrockLocatorBar.Change change : changes) {
                channel.write(encoder.waypoint(change.operation(), change.id(), change.color(),
                        change.x(), change.y(), change.z()));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not update the locator bar: " + exception);
        }
    }

    private void onBackendBossEvent(BossEventPacket packet) {
        List<BedrockBossBars.Change> changes;
        boolean ready;
        synchronized (bedrockLock) {
            changes = bossBars.apply(packet);
            ready = joined;
        }
        if (ready) {
            writeBossBars(changes);
        }
    }

    /**
     * The backend putting the player in another game mode.
     *
     * <p>Two packets, in this order and not the other one. The event alone already changes what the
     * player can do - a Java client applies the mode's own default abilities when it is told the
     * mode, so creative gets flight and instant building without being sent a single ability bit -
     * and any refinement of them has to land on top of that rather than under it.
     *
     * <p>The abilities are resent only when a backend has said what they are. Left unsent, the
     * client keeps the defaults it has just derived, which is a better answer than a stale reading
     * of the mode before this one.
     */
    private void onBackendGameType(GameType type) {
        boolean ready;
        boolean changed;
        synchronized (bedrockLock) {
            changed = abilities.applyGameType(type);
            if (changed) {
                // What the last mode allowed is not what this one allows, and a backend does not
                // necessarily say so again: leaving creative for survival, nothing further arrived
                // at all. Held on to, the old mode's instant building was then resent on top of the
                // new mode's own defaults, which is a player shown as survival whose blocks still
                // break in one hit - the mode had crossed and the abilities had not been let go of.
                //
                // So the mode decides the baseline and the backend only refines it, and a
                // refinement never outlives the mode it was granted under.
                abilities.forgetAbilities();
            }
            ready = joined;
        }
        if (!changed) {
            // A backend restating the mode the player is already in has nothing to tell the client,
            // and saying it anyway would make the client throw away its abilities and derive them
            // again for no reason.
            return;
        }
        logOnce("backend game mode " + type, "was put in game mode " + type + " by the backend");
        if (ready) {
            writeGameMode();
        }
    }

    /**
     * The backend saying what the player may do.
     *
     * <p>Only the player's own is acted on. A backend sends these for other players too, and the id
     * on them is the unique entity id rather than the runtime one - two different numbers for the
     * same player, and this packet carries the first.
     */
    private void onBackendAbilities(UpdateAbilitiesPacket packet) {
        if (packet.getUniqueEntityId() != bedrockUniqueEntityId) {
            logOnce("backend abilities for another player",
                    "ignored backend abilities for another player: " + BedrockAbilities.describe(packet));
            return;
        }
        boolean ready;
        boolean changed;
        boolean modeChanged;
        int flags;
        synchronized (bedrockLock) {
            int before = abilities.javaGameMode();
            changed = abilities.applyAbilities(packet);
            modeChanged = abilities.javaGameMode() != before;
            ready = joined;
            flags = abilities.state().flags();
        }
        // Said in full, once for each distinct set of abilities this session reaches - at most
        // sixteen lines, and never the same line twice. Once per session was not enough: the first
        // is always the join, and the interesting one is whatever a /gamemode produces after it.
        logOnce("backend abilities " + flags,
                "was sent abilities: " + BedrockAbilities.describe(packet));
        if (ready && modeChanged) {
            writeGameMode();
        } else if (ready && changed) {
            writePlayerAbilities();
        }
    }

    /** Tells the Java client which game mode it is in, and then what that mode may do. */
    private void writeGameMode() {
        BedrockAbilities.State state;
        synchronized (bedrockLock) {
            state = abilities.state();
        }
        logOnce("told game mode " + state.javaGameMode(),
                "told the Java client it is in game mode " + state.javaGameMode());
        try {
            channel.write(encoder.gameEvent(
                    Java776Packets.GAME_EVENT_CHANGE_GAME_MODE, state.javaGameMode()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the game mode to the Java client: " + exception);
            return;
        }
        writePlayerAbilities();
    }

    /** Tells the Java client what it may do, if a backend has ever said. */
    private void writePlayerAbilities() {
        BedrockAbilities.State state;
        synchronized (bedrockLock) {
            if (!abilities.abilitiesKnown()) {
                return;
            }
            state = abilities.state();
        }
        // What the client is told is what it then believes, a flight included - so this is as much
        // a statement of the flight as the client's own toggle is, and on a join it is the only one.
        javaFlying = (state.flags() & Java776Packets.ABILITY_FLYING) != 0;
        logOnce("told abilities " + state.flags(),
                "told the Java client abilities flags=" + state.flags()
                        + " fly=" + state.flyingSpeed() + " walk=" + state.walkingSpeed());
        try {
            channel.write(encoder.playerAbilities(
                    state.flags(), state.flyingSpeed(), state.walkingSpeed()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the player abilities to the Java client: " + exception);
        }
    }

    /**
     * The Java player toggling their own flight, which is two taps of the space bar.
     *
     * <p>Java says it with a whole abilities packet of which one bit is meant; Bedrock has no such
     * packet at all and asks for one ability at a time, so this becomes a request for
     * {@code FLYING}. Nothing is applied here: the backend answers with the abilities it has decided
     * on, and that answer is what the client is told. A backend that refuses is a player who drops
     * back to the ground, which is the right outcome and not a bug in this.
     */
    private void onJavaAbilities(Java776Packets.PlayerAbilities packet) {
        if (!frontend.isOpen()) {
            return;
        }
        // One flag on the next input tick, and nothing else. A real Bedrock client flying through
        // this proxy sent 452 input packets and not one RequestAbilityPacket: flight is started and
        // stopped entirely through the input, and the backend never sends an abilities packet back
        // for it either. Asking for the ability did work - the abilities came back carrying FLYING -
        // and the player still could not fly, because the ability is not what the backend simulates
        // from. It is not sent any more: a request a real client never makes is a state no backend
        // is expecting.
        javaFlying = packet.flying();
        handshake.queueInputFlag(packet.flying()
                ? PlayerAuthInputData.START_FLYING
                : PlayerAuthInputData.STOP_FLYING);
        logOnce("asked to fly " + packet.flying(),
                "asked the backend to " + (packet.flying() ? "start" : "stop") + " flying");
    }

    /**
     * The middle mouse button on a block, which asks for what that block is.
     *
     * <p>Neither edition does this in the client: both ask the server, which is why an undecoded
     * request was a button that did nothing at all, in creative as much as in survival. Bedrock
     * names the slot the answer should land in, so the one the player is holding is what is asked
     * for; the backend decides whether they may have it and answers by filling that slot.
     */
    private void onJavaPickBlock(Java776Packets.PickItemFromBlock pick) {
        if (!frontend.isOpen()) {
            return;
        }
        BlockPickRequestPacket request = new BlockPickRequestPacket();
        request.setBlockPosition(Vector3i.from(pick.x(), pick.y(), pick.z()));
        request.setAddUserData(pick.includeData());
        synchronized (bedrockLock) {
            request.setHotbarSlot(inventory.heldHotbarSlot());
        }
        frontend.sendToProxy(request);
        // The answer is the backend filling a hotbar slot, which is an inventory change this side
        // did not make and must not mistake for one of its own.
        notePredictedInventoryChange();
    }

    /** The same on an entity, whose Java id has to become the runtime id the backend knows it by. */
    private void onJavaPickEntity(Java776Packets.PickItemFromEntity pick) {
        if (!frontend.isOpen()) {
            return;
        }
        Optional<BedrockItemFrames.Hit> frame = itemFrames.hit(pick.entityId());
        if (frame.isPresent()) {
            BedrockLiveBlockEntities.Position at = frame.get().at();
            onJavaPickBlock(new Java776Packets.PickItemFromBlock(at.x(), at.y(), at.z(), pick.includeData()));
            return;
        }
        EntityPickRequestPacket request = new EntityPickRequestPacket();
        request.setWithData(pick.includeData());
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked tracked = entities.byEntityId(pick.entityId());
            if (tracked == null) {
                logOnce("pick an unknown entity", "was asked to pick an entity it never drew");
                return;
            }
            request.setRuntimeEntityId(tracked.runtimeEntityId());
            request.setHotbarSlot(inventory.heldHotbarSlot());
        }
        frontend.sendToProxy(request);
        notePredictedInventoryChange();
    }

    private void writeBossBars(List<BedrockBossBars.Change> changes) {
        for (BedrockBossBars.Change change : changes) {
            try {
                if (change instanceof BedrockBossBars.BarAdded added) {
                    channel.write(encoder.bossBarAdd(added.barId(), added.name(),
                            added.progress(), added.colour(), added.overlay(), 0));
                } else if (change instanceof BedrockBossBars.BarRemoved removed) {
                    channel.write(encoder.bossBarRemove(removed.barId()));
                } else if (change instanceof BedrockBossBars.BarProgress progress) {
                    channel.write(encoder.bossBarProgress(progress.barId(), progress.progress()));
                } else if (change instanceof BedrockBossBars.BarName name) {
                    channel.write(encoder.bossBarName(name.barId(), name.name()));
                } else if (change instanceof BedrockBossBars.BarStyle style) {
                    channel.write(encoder.bossBarStyle(
                            style.barId(), style.colour(), style.overlay()));
                }
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not deliver a boss bar to the Java client: " + exception);
                return;
            }
        }
    }

    /**
     * Forwards the backend's whole command list, as the tree a Java client completes from.
     *
     * <p>The backend sends this once, early, and replaces it whole when it changes. It arrives long
     * before the client is ready to be told, so what is held here is sent again by {@link #join()}.
     */
    private void onBackendCommands(AvailableCommandsPacket packet) {
        boolean ready;
        synchronized (bedrockLock) {
            commandTree.apply(packet);
            ready = joined;
        }
        if (ready) {
            sendCommandTree();
        }
    }

    private void sendCommandTree() {
        List<Java776ClientboundEncoder.CommandNode> nodes;
        synchronized (bedrockLock) {
            if (commandTree.isEmpty()) {
                return;
            }
            nodes = commandTree.nodes();
        }
        try {
            channel.write(encoder.commands(nodes));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the command tree to the Java client: " + exception);
        }
    }

    /**
     * Answers one completion request from the list the backend sent.
     *
     * <p>Nothing is asked of the backend: Bedrock has no completion request of its own, because its
     * client completes from the same list locally. A request that names no command, or one whose
     * parameter has no values, is still answered - with nothing - so the client stops waiting.
     */
    private void onCommandSuggestion(Java776Packets.CommandSuggestion request) {
        BedrockCommandTree.Completion completion;
        synchronized (bedrockLock) {
            completion = commandTree.complete(request.command());
        }
        try {
            channel.write(encoder.commandSuggestions(request.id(), completion.start(),
                    completion.length(), completion.suggestions()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not answer a completion for the Java client: " + exception);
        }
    }

    /** Bedrock's container id for the off hand, which is how an equipment packet names that hand. */
    private static final int OFFHAND_CONTAINER = 119;

    /**
     * What another entity holds or wears changing - a player drawing a sword, a zombie in armour.
     *
     * <p>Every other body used to be drawn empty-handed and bare, because this was dropped: other
     * players could not see each other's weapons or armour at all. Only the slots that changed are
     * sent, and they are remembered so a body drawn again - a rejoin, a respawn - is drawn dressed.
     */
    private void onEntityEquipment(long runtimeEntityId, Map<Integer, Optional<ItemData>> slots) {
        BedrockEntityTracker.Tracked tracked;
        List<Integer> changed = new ArrayList<>(slots.size());
        boolean ready;
        boolean carried;
        synchronized (bedrockLock) {
            tracked = entities.byRuntimeId(runtimeEntityId);
            if (tracked == null) {
                return;
            }
            for (Map.Entry<Integer, Optional<ItemData>> slot : slots.entrySet()) {
                if (tracked.equip(slot.getKey(), slot.getValue().orElse(null))) {
                    changed.add(slot.getKey());
                }
            }
            carried = BedrockMobBody.carries(tracked);
            ready = joined;
        }
        if (ready && !changed.isEmpty()) {
            try {
                if (carried) {
                    sendLooks(tracked);
                }
                sendEquipment(tracked, changed);
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not deliver an entity's equipment: " + exception);
            }
        }
    }

    private static List<Integer> allEquipmentSlots() {
        List<Integer> slots = new ArrayList<>(BedrockEntityTracker.EQUIPMENT_SLOTS);
        for (int slot = 0; slot < BedrockEntityTracker.EQUIPMENT_SLOTS; slot++) {
            slots.add(slot);
        }
        return slots;
    }

    /**
     * Writes these slots of an entity's equipment. At a spawn only the slots holding something are
     * worth a packet - a body is drawn empty to begin with - so an entity carrying nothing costs none.
     */
    private void sendEquipment(BedrockEntityTracker.Tracked tracked, List<Integer> slots) throws IOException {
        boolean spawn = slots.size() == BedrockEntityTracker.EQUIPMENT_SLOTS;
        List<Java776ClientboundEncoder.Equipment> equipment = new ArrayList<>(slots.size());
        synchronized (bedrockLock) {
            for (int slot : slots) {
                int shown = BedrockMobBody.shownSlot(tracked.javaIdentifier(), slot);
                if (shown < 0) {
                    continue;
                }
                ItemData item = tracked.equipment(slot);
                if (item == null && spawn) {
                    continue;
                }
                ItemStack stack = item == null ? null : inventory.translateForDisplay(item).orElse(null);
                if (item != null && stack == null) {
                    noteUntranslatedItem(item);
                }
                equipment.add(new Java776ClientboundEncoder.Equipment(shown, stack));
            }
        }
        if (!equipment.isEmpty()) {
            channel.write(encoder.setEquipment(tracked.entityId(), equipment));
        }
    }

    /**
     * Another entity swinging an arm or being struck critically.
     *
     * <p>A Java client draws another player's swing only when told - it has no other way to know -
     * so every fight looked like two players standing still while their hearts went down. The
     * player's own swing is the client's own, drawn when they click, and is not echoed back.
     */
    private void onBackendAnimate(AnimatePacket packet) {
        if (packet.getRuntimeEntityId() == bedrockRuntimeEntityId || packet.getAction() == null) {
            return;
        }
        int action = switch (packet.getAction()) {
            case SWING_ARM -> Java776ClientboundEncoder.ANIMATE_SWING_MAIN_HAND;
            case WAKE_UP -> Java776ClientboundEncoder.ANIMATE_WAKE_UP;
            case CRITICAL_HIT -> Java776ClientboundEncoder.ANIMATE_CRITICAL_HIT;
            case MAGIC_CRITICAL_HIT -> Java776ClientboundEncoder.ANIMATE_MAGIC_CRITICAL_HIT;
            default -> -1;
        };
        if (action < 0) {
            return;
        }
        BedrockEntityTracker.Tracked tracked;
        synchronized (bedrockLock) {
            tracked = joined ? entities.byRuntimeId(packet.getRuntimeEntityId()) : null;
        }
        if (tracked == null) {
            return;
        }
        try {
            channel.write(encoder.animate(tracked.entityId(), action));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver an animation: " + exception);
        }
    }

    /**
     * Another entity thrown: knocked back, launched, shot, falling.
     *
     * <p>Its positions arrive anyway, but only as often as the backend sends them, so without its
     * velocity a mob that was hit slid to where it landed rather than flying there, and an arrow
     * jumped along its arc. A Java client moves an entity by its velocity between positions, which
     * is what makes a hit look like one.
     */
    private void onEntityVelocity(SetEntityMotionPacket motion) {
        Vector3f velocity = motion.getMotion();
        BedrockEntityTracker.Tracked tracked;
        synchronized (bedrockLock) {
            tracked = joined && velocity != null ? entities.byRuntimeId(motion.getRuntimeEntityId()) : null;
        }
        if (tracked == null || tracked.isBoxOnly()) {
            return;
        }
        try {
            channel.write(encoder.entityMotion(tracked.entityId(),
                    clampVelocity(velocity.getX()), clampVelocity(velocity.getY()), clampVelocity(velocity.getZ())));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver an entity's velocity: " + exception);
        }
    }

    /**
     * An effect given to, changed on, or taken from an entity.
     *
     * <p>Only the player's own are translated. Another entity's effects show on the other edition
     * as its particles and its flags, which reach this side as entity data; a Java client draws an
     * effect on someone else only from a Java server's own entity events.
     */
    private void onMobEffect(MobEffectPacket packet) {
        if (packet.getRuntimeEntityId() != bedrockRuntimeEntityId) {
            logOnce("effect on another entity", "ignored an effect on another entity");
            return;
        }
        int bedrockId = packet.getEffectId();
        int javaId = BedrockMobEffects.javaId(bedrockId);
        if (javaId < 0) {
            logOnce("effect " + bedrockId, "has no Java effect for Bedrock effect "
                    + BedrockMobEffects.bedrockName(bedrockId) + " (" + bedrockId + ")");
            return;
        }
        logOnce("effect " + bedrockId, "was given " + BedrockMobEffects.bedrockName(bedrockId)
                + " (Bedrock " + bedrockId + ", Java " + javaId + "): " + packet.getEvent()
                + " amplifier=" + packet.getAmplifier() + " duration=" + packet.getDuration());
        BedrockMobEffects.Active write;
        boolean given;
        boolean ready;
        synchronized (bedrockLock) {
            switch (packet.getEvent()) {
                case ADD, MODIFY -> {
                    write = effects.give(bedrockId, packet.getAmplifier(), packet.getDuration(),
                            packet.isAmbient(), packet.isParticles(), System.nanoTime());
                    given = true;
                }
                case REMOVE -> {
                    // Fatal poison and poison are one effect on Java, so taking one away leaves
                    // the other showing rather than neither.
                    write = effects.take(bedrockId);
                    given = false;
                }
                default -> {
                    return;
                }
            }
            ready = joined;
        }
        if (!ready) {
            // Held; the join writes every effect held once the client can be told.
            return;
        }
        try {
            if (write != null) {
                channel.write(encoder.updateMobEffect(JAVA_ENTITY_ID, write.javaId(), write.amplifier(),
                        write.remainingTicks(System.nanoTime()),
                        write.flags(given && packet.getEvent() == MobEffectPacket.Event.ADD)));
            } else if (!given) {
                channel.write(encoder.removeMobEffect(JAVA_ENTITY_ID, javaId));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver an effect: " + exception);
        }
        if (BedrockMobEffects.changesSpeed(bedrockId) && speedChanged()) {
            writeMovementSpeed();
        }
    }

    /** Every effect held, with what is left of each: at the join, and after every respawn. */
    private void writeAllEffects() {
        List<BedrockMobEffects.Active> held;
        boolean speed;
        synchronized (bedrockLock) {
            held = effects.all();
            speed = effects.changesSpeed();
        }
        long now = System.nanoTime();
        try {
            for (BedrockMobEffects.Active effect : held) {
                channel.write(encoder.updateMobEffect(JAVA_ENTITY_ID, effect.javaId(),
                        effect.amplifier(), effect.remainingTicks(now), effect.flags(false)));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not restate the player's effects: " + exception);
        }
        if (speed) {
            writeMovementSpeed();
        }
    }

    /**
     * The player's {@code movement_speed}, with the modifiers speed and slowness put on it.
     *
     * <p>A Java client does not apply those itself - only a server does, and says so here - so a
     * player given speed walked at walking pace while the backend, which does apply it, expected
     * them further on. Written whenever either changes, including to nothing, which is what takes
     * the modifier off again.
     */
    private static final int LOCK_MOVEMENT = 1 << 2;
    private static final int LOCK_LATERAL = 1 << 4;
    private static final int LOCK_JUMP = 1 << 6;
    private static final double PLAYER_JUMP_STRENGTH = 0.42F;
    private volatile int inputLocks;

    private void onBackendInputLocks(int locks) {
        int previous = inputLocks;
        inputLocks = locks;
        if (previous != locks && joined) {
            writeMovementSpeed();
            writeJumpStrength();
        }
    }

    private void writeJumpStrength() {
        boolean held = (inputLocks & (LOCK_MOVEMENT | LOCK_JUMP)) != 0;
        try {
            channel.write(encoder.updateAttributes(JAVA_ENTITY_ID, List.of(
                    new Java776ClientboundEncoder.AttributeValue(Java776Packets.ATTRIBUTE_JUMP_STRENGTH,
                            held ? 0 : PLAYER_JUMP_STRENGTH))));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the player's jump strength: " + exception);
        }
    }

    private void onBackendToast(org.cloudburstmc.protocol.bedrock.packet.ToastRequestPacket toast) {
        String title = String.valueOf(toast.getTitle()).strip();
        String content = String.valueOf(toast.getContent()).strip();
        String words = title.isEmpty() ? content : content.isEmpty() ? title : title + "\u00a7r\n" + content;
        if (words.isEmpty() || words.length() > MAX_TOAST_CHARACTERS || !joined) {
            return;
        }
        try {
            channel.write(encoder.systemChat(BedrockChatText.convert(words, null), false));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a toast: " + exception);
        }
    }

    private static final int MAX_TOAST_CHARACTERS = 2_048;
    private static final String NPC_ACTION = "endlinkjava:npc/";

    private record NpcTalk(long runtimeEntityId, String scene, List<Integer> buttons, boolean closes) {
    }

    private NpcTalk openNpcTalk;

    private void onBackendNpcDialogue(org.cloudburstmc.protocol.bedrock.packet.NpcDialoguePacket packet) {
        boolean opens = packet.getAction() == org.cloudburstmc.protocol.bedrock.packet.NpcDialoguePacket.Action.OPEN;
        try {
            if (!opens) {
                boolean open;
                synchronized (bedrockLock) {
                    open = openNpcTalk != null;
                    openNpcTalk = null;
                }
                if (open) {
                    channel.write(encoder.clearDialog());
                }
                return;
            }
            List<BedrockForms.NpcButton> all = BedrockForms.readNpcButtons(packet.getActionJson());
            List<Integer> indexes = new ArrayList<>();
            List<Java776Dialog.Button> buttons = new ArrayList<>();
            boolean closes = false;
            for (BedrockForms.NpcButton button : all) {
                closes |= button.mode() == BedrockForms.NpcButton.ON_CLOSE;
                if (button.mode() == BedrockForms.NpcButton.PRESSED && buttons.size() < Java776Dialog.MAX_BUTTONS) {
                    buttons.add(button(button.name().isBlank() ? "Next" : button.name(), null,
                            NPC_ACTION + indexes.size()));
                    indexes.add(button.index());
                }
            }
            long runtimeId;
            synchronized (bedrockLock) {
                BedrockEntityTracker.Tracked npc = entities.byUniqueId(packet.getUniqueEntityId());
                runtimeId = npc == null ? packet.getUniqueEntityId() : npc.runtimeEntityId();
                openNpcTalk = new NpcTalk(runtimeId, packet.getSceneName(), List.copyOf(indexes), closes);
            }
            Java776Dialog.Button leave = button("Close", null, NPC_ACTION + FORM_CANCEL);
            boolean bare = buttons.isEmpty();
            channel.write(encoder.showDialog(Java776Dialog.multiAction(
                    menuText(packet.getNpcName() == null || packet.getNpcName().isBlank()
                            ? "NPC" : packet.getNpcName()),
                    packet.getDialogue() == null || packet.getDialogue().isBlank() ? null
                            : menuText(packet.getDialogue()),
                    bare ? List.of(leave) : buttons, bare ? null : leave)));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not show an NPC's words: " + exception);
        }
    }

    private void onNpcAnswer(String choice) {
        NpcTalk talk;
        synchronized (bedrockLock) {
            talk = openNpcTalk;
            openNpcTalk = null;
        }
        if (talk == null || !frontend.isOpen()) {
            return;
        }
        int button = -1;
        try {
            button = Integer.parseInt(choice);
        } catch (NumberFormatException closing) {
            button = -1;
        }
        if (button >= 0 && button < talk.buttons().size()) {
            sendNpcRequest(talk, org.cloudburstmc.protocol.bedrock.data.NpcRequestType.EXECUTE_COMMAND_ACTION,
                    talk.buttons().get(button));
        }
        if (talk.closes()) {
            sendNpcRequest(talk, org.cloudburstmc.protocol.bedrock.data.NpcRequestType.EXECUTE_CLOSING_COMMANDS, 0);
        }
    }

    private void sendNpcRequest(NpcTalk talk, org.cloudburstmc.protocol.bedrock.data.NpcRequestType type, int action) {
        org.cloudburstmc.protocol.bedrock.packet.NpcRequestPacket request =
                new org.cloudburstmc.protocol.bedrock.packet.NpcRequestPacket();
        request.setRuntimeEntityId(talk.runtimeEntityId());
        request.setRequestType(type);
        request.setCommand("");
        request.setActionType(action);
        request.setSceneName(talk.scene() == null ? "" : talk.scene());
        frontend.sendToProxy(request);
    }

    private record StatedSpeed(List<Java776ClientboundEncoder.AttributeModifier> effects, boolean sprinting, long at) {
    }

    private static final long SPEED_CROSSING_NANOS = TimeUnit.MILLISECONDS.toNanos(1500);
    private volatile StatedSpeed statedSpeed;

    private boolean speedChanged() {
        StatedSpeed stated = statedSpeed;
        synchronized (bedrockLock) {
            return !(stated == null ? List.of() : stated.effects()).equals(effects.movementModifiers(false));
        }
    }

    private void sprintCrossedSpeed(boolean sprinting) {
        StatedSpeed stated = statedSpeed;
        if (stated != null && stated.sprinting() != sprinting
                && System.nanoTime() - stated.at() < SPEED_CROSSING_NANOS) {
            writeMovementSpeed();
        }
    }

    private void writeMovementSpeed() {
        List<Java776ClientboundEncoder.AttributeModifier> modifiers;
        boolean sprinting;
        synchronized (positionLock) {
            sprinting = javaSprinting;
        }
        synchronized (bedrockLock) {
            modifiers = effects.movementModifiers(sprinting);
            statedSpeed = new StatedSpeed(effects.movementModifiers(false), sprinting, System.nanoTime());
        }
        try {
            channel.write(encoder.updateAttributes(JAVA_ENTITY_ID, List.of(
                    new Java776ClientboundEncoder.AttributeValue(
                            Java776Packets.ATTRIBUTE_MOVEMENT_SPEED,
                            (inputLocks & (LOCK_MOVEMENT | LOCK_LATERAL)) != 0 ? 0
                                    : Java776Packets.PLAYER_MOVEMENT_SPEED,
                            modifiers))));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the player's speed: " + exception);
        }
    }

    /**
     * Shows the player the reply to a command they ran.
     *
     * <p>The other edition sends that reply as a packet of its own rather than as chat, and it was
     * dropped, so a Java player got no answer from any command at all - not a result, not an error.
     * Each line is a translation key and its arguments. The editions share some keys and not most of
     * the command ones, and Java draws a key it lacks as the bare key with its arguments dropped, so
     * every line also carries a fallback that keeps them: "commands.time.query.daytime: 13000" says
     * what the player asked, where the bare key says nothing. The reply to a command that
     * succeeded on nothing is drawn red, as the other edition draws it.
     */
    private void onCommandOutput(CommandOutputPacket packet) {
        CommandOutputType type = packet.getType();
        if (type == CommandOutputType.NONE || type == CommandOutputType.SILENT) {
            return;
        }
        // The count of targets the command succeeded on; the per-line flag beside each message is
        // read as "success" by some codecs and as "internal" by others, so it is not trusted.
        boolean failed = packet.getSuccessCount() <= 0;
        for (CommandOutputMessage message : packet.getMessages()) {
            String key = message.getMessageId();
            if (key.startsWith("%")) {
                key = key.substring(1);
            }
            if (key.isBlank()) {
                continue;
            }
            String[] parameters = message.getParameters();
            List<Java776Text> arguments = new ArrayList<>(parameters.length);
            StringBuilder fallback = new StringBuilder(key.replace("%", "%%"));
            for (int index = 0; index < parameters.length; index++) {
                // An argument can be a key of its own, which the other edition's client localises.
                arguments.add(BedrockChatText.convert(parameters[index], null, List.of()));
                fallback.append(index == 0 ? ": " : ", ").append("%s");
            }
            String pattern = BedrockLang.pattern(key);
            Java776Text line = Java776Text.translatable(BedrockLang.key(key), arguments)
                    .withFallback(pattern == null ? fallback.toString() : pattern);
            deliverSystemMessage(failed ? line.withColor("red") : line);
        }
    }

    /**
     * Whether the receiving client is meant to localise this message rather than print it.
     *
     * <p>The flag is the packet's own answer, but a backend that sets the type and leaves the flag
     * alone still means it: the types below carry a key, never a sentence, so trusting the flag by
     * itself puts "%multiplayer.player.joined" in the chat.
     */
    private static boolean localised(TextPacket text) {
        return text.isNeedsTranslation()
                || text.getType() == TextPacket.Type.TRANSLATION
                || text.getType() == TextPacket.Type.POPUP
                || text.getType() == TextPacket.Type.JUKEBOX_POPUP;
    }

    /**
     * Says so, once, if the backend has the player somewhere else entirely.
     *
     * <p>The backend centres the chunks it publishes on where <em>it</em> thinks the player is,
     * so this packet is the only thing on the wire that carries the backend's own answer. Under
     * server-with-rewind that answer comes out of the backend's simulation of the input it is
     * sent, which is what makes a large disagreement the symptom of input the backend cannot act
     * on rather than of a lost packet. It is worth one line, because the alternative is finding
     * out by standing beside the player on the other edition and squinting.
     */
    private void checkBackendAgreesWhereThePlayerIs(NetworkChunkPublisherUpdatePacket publisher) {
        Vector3i centre = publisher.getPosition();
        if (centre == null || !teleportAcknowledged) {
            return;
        }
        double apart = Math.hypot(centre.getX() - x, centre.getZ() - z);
        if (apart <= BACKEND_POSITION_TOLERANCE) {
            return;
        }
        logOnce("backend disagrees", String.format(
                "and the backend disagree about where the player is: backend (%d, %d), client"
                        + " (%.1f, %.1f), %.0f blocks apart",
                centre.getX(), centre.getZ(), x, z, apart));
    }

    /**
     * Forwards one backend player-list change to the Java client.
     *
     * <p>Bedrock sends the list as changes and expects its client to hold the rest, so the roster is
     * kept here: a client that joins halfway through needs the whole list at once, and every change
     * after that is only what is genuinely new.
     */
    private void onPlayerList(PlayerListPacket packet) {
        BedrockTabList.Update update;
        synchronized (bedrockLock) {
            update = tabList.apply(packet);
            update = dressBedrockPlayers(packet, update);
            if (!joined) {
                // Nothing can be sent before Join Game; the roster is delivered whole by join().
                return;
            }
        }
        if (update.isEmpty()) {
            return;
        }
        try {
            if (!update.removed().isEmpty()) {
                channel.write(encoder.playerInfoRemove(update.removed()));
                for (UUID playerId : update.removed()) {
                    clearPlayerTeam(playerId);
                }
            }
            if (!update.added().isEmpty()) {
                channel.write(encoder.playerInfoAdd(update.added()));
            }
            if (!update.updated().isEmpty()) {
                channel.write(encoder.playerInfoUpdateDisplayNames(update.updated()));
                // The new name comes off the packet, not off the stored one: the stored raw name
                // is the gamertag, kept for making the profile name, and the entry that just
                // arrived carries the name the backend is drawing now.
                Map<UUID, String> redrawn = new java.util.HashMap<>();
                for (PlayerListPacket.Entry source : packet.getEntries()) {
                    if (source != null && source.getUuid() != null
                            && source.getAction() != PlayerListPacket.Action.REMOVE) {
                        redrawn.put(source.getUuid(), source.getName());
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not forward a tab list change: " + exception);
        }
    }

    /**
     * Gives the Bedrock players just listed their skins: at once when the signed skin is already
     * known, and otherwise when it arrives (see {@link BedrockSkins}).
     *
     * <p>Only a player with an XUID is a Bedrock player. A Java player already carries their own
     * signed skin (see {@link JavaProfileSkins}), and one with none has no skin worth signing.
     * Called under {@link #bedrockLock}.
     */
    private BedrockTabList.Update dressBedrockPlayers(PlayerListPacket packet, BedrockTabList.Update update) {
        BedrockSkins skins = BedrockSkins.get();
        if (update.added().isEmpty() || !skins.enabled()) {
            return update;
        }
        Map<UUID, PlayerListPacket.Entry> sources = new java.util.HashMap<>();
        for (PlayerListPacket.Entry entry : packet.getEntries()) {
            if (entry != null && entry.getUuid() != null && entry.getSkin() != null
                    && entry.getSkin().getSkinData() != null) {
                sources.put(entry.getUuid(), entry);
            }
        }
        List<TabListEntry> added = new ArrayList<>(update.added().size());
        for (TabListEntry listing : update.added()) {
            PlayerListPacket.Entry source = sources.get(listing.playerId());
            if (!listing.properties().isEmpty() || source == null
                    || source.getXuid() == null || source.getXuid().isBlank()) {
                added.add(listing);
                continue;
            }
            if (bedrockXuids.size() < BedrockTabList.MAX_ENTRIES) {
                bedrockXuids.put(listing.playerId(), source.getXuid());
            }
            org.cloudburstmc.protocol.bedrock.data.skin.SerializedSkin skin = source.getSkin();
            BedrockSkins.Request request = new BedrockSkins.Request(source.getXuid(),
                    skin.getSkinData().getWidth(), skin.getSkinData().getHeight(), skin.getSkinData().getImage(),
                    skin.getSkinResourcePatch(), skin.getGeometryData(), skin.getArmSize());
            List<org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty> known = skins.known(request);
            if (!known.isEmpty()) {
                TabListEntry worn = tabList.wear(listing.playerId(), known);
                added.add(worn == null ? listing : worn);
                continue;
            }
            added.add(listing);
            UUID playerId = listing.playerId();
            skins.resolve(request).thenAccept(found -> {
                if (!found.isEmpty()) {
                    wearLateSkin(playerId, found);
                }
            });
        }
        return new BedrockTabList.Update(List.copyOf(added), update.updated(), update.removed());
    }

    /** The XUID of each listed Bedrock player, which a later skin change does not carry. */
    private final Map<UUID, String> bedrockXuids = new java.util.HashMap<>();

    /**
     * A Bedrock player changing skin while playing, which the Java players see too.
     *
     * <p>The packet names the player and the new skin but not their XUID, so it is found from the
     * player list. The new skin is signed like any other and put on them when it arrives; with only
     * GeyserMC's lookup it resolves to the same last known skin and nothing changes.
     */
    private void onBedrockSkinChange(PlayerSkinPacket packet) {
        org.cloudburstmc.protocol.bedrock.data.skin.SerializedSkin skin = packet.getSkin();
        if (packet.getUuid() == null || skin == null || skin.getSkinData() == null) {
            return;
        }
        String xuid;
        synchronized (bedrockLock) {
            xuid = bedrockXuids.get(packet.getUuid());
        }
        if (xuid == null || xuid.isBlank()) {
            return;
        }
        UUID playerId = packet.getUuid();
        BedrockSkins.get().resolve(new BedrockSkins.Request(xuid,
                        skin.getSkinData().getWidth(), skin.getSkinData().getHeight(), skin.getSkinData().getImage(),
                        skin.getSkinResourcePatch(), skin.getGeometryData(), skin.getArmSize()))
                .thenAccept(found -> {
                    if (!found.isEmpty()) {
                        wearLateSkin(playerId, found);
                    }
                });
    }

    /**
     * Puts a skin that arrived after its player was drawn onto them.
     *
     * <p>A Java client reads a player's skin from their tab entry when their body is spawned and
     * never again, so both are sent again: the entry replaced, and the body taken away and drawn
     * anew. Runs on whatever thread the skin arrived on; every write goes through the one channel,
     * and all of it happens under the lock so a player who left meanwhile is not drawn back.
     */
    private void wearLateSkin(UUID playerId, List<org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty> skin) {
        synchronized (bedrockLock) {
            TabListEntry worn = tabList.wear(playerId, skin);
            if (worn == null || !joined) {
                // Not listed any more, or not joined yet: the join sends the entry as it now stands.
                return;
            }
            BedrockEntityTracker.Tracked body = null;
            for (BedrockEntityTracker.Tracked tracked : entities.all()) {
                if (playerId.equals(tracked.entityUuid())) {
                    body = tracked;
                    break;
                }
            }
            try {
                if (body != null) {
                    channel.write(encoder.removeEntities(List.of(body.entityId())));
                }
                channel.write(encoder.playerInfoRemove(List.of(playerId)));
                channel.write(encoder.playerInfoAdd(List.of(worn)));
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not deliver a Bedrock player's skin: " + exception);
                return;
            }
            if (body != null) {
                sendSpawn(body);
            }
        }
        logOnce("bedrock skin", "is drawing Bedrock players in their own skins");
    }

    /**
     * Applies one backend scoreboard packet and tells the Java client what it changed.
     *
     * <p>The board itself is kept whatever the Java client's state, because a hub sends the whole
     * thing within a tick of the player joining the backend and that is before Join Game. What was
     * learned in the meantime is delivered by {@link #join()} instead of being lost.
     */
    private void onScoreboardChange(
            java.util.function.Function<BedrockScoreboard, List<BedrockScoreboard.Change>> change) {
        List<BedrockScoreboard.Change> changes;
        synchronized (bedrockLock) {
            changes = change.apply(scoreboard);
            if (!joined) {
                return;
            }
        }
        writeScoreboard(changes);
    }

    /**
     * Writes one batch of scoreboard changes in the order they were produced.
     *
     * <p>Order is the whole of it: Java refuses a score for an objective it has not been told about,
     * and drops every score of an objective that is declared a second time. Both are why the board
     * decides the sequence and this only writes it.
     */
    private void writeScoreboard(List<BedrockScoreboard.Change> changes) {
        if (changes.isEmpty()) {
            return;
        }
        try {
            for (BedrockScoreboard.Change change : changes) {
                if (change instanceof BedrockScoreboard.ObjectiveShown shown) {
                    channel.write(encoder.setObjective(
                            shown.objectiveId(),
                            shown.alreadyDeclared()
                                    ? Java776ClientboundEncoder.OBJECTIVE_CHANGE
                                    : Java776ClientboundEncoder.OBJECTIVE_ADD,
                            shown.title()));
                } else if (change instanceof BedrockScoreboard.ObjectiveRemoved removed) {
                    channel.write(encoder.setObjective(
                            removed.objectiveId(),
                            Java776ClientboundEncoder.OBJECTIVE_REMOVE,
                            null));
                } else if (change instanceof BedrockScoreboard.ObjectiveDisplayed displayed) {
                    channel.write(encoder.setDisplayObjective(
                            displayed.slot(), displayed.objectiveId()));
                } else if (change instanceof BedrockScoreboard.LineSet line) {
                    channel.write(encoder.setScore(
                            line.owner(),
                            line.objectiveId(),
                            line.sortValue(),
                            line.display(),
                            line.drawnValue()));
                } else if (change instanceof BedrockScoreboard.LineReset reset) {
                    channel.write(encoder.resetScore(reset.owner(), reset.objectiveId()));
                }
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not forward a scoreboard change: " + exception);
        }
    }

    /**
     * The Java profile name of the player the other edition names by this unique entity id, or null.
     *
     * <p>Called from the scoreboard, which needs it for a line owned by a real player: Java matches
     * such a line against the tab list by name, so anything else would list a score against nobody.
     */
    private String profileNameOf(long uniqueEntityId) {
        synchronized (bedrockLock) {
            return profileNames.get(uniqueEntityId);
        }
    }

    /**
     * Draws another player's body.
     *
     * <p>Their uuid has to be in the tab list before the body arrives or the client refuses to draw
     * it, so a player the list never named is listed here first. Their height is the other thing:
     * Bedrock anchors a player at the eyes and Java at the feet ({@code MOVE-011}), the same offset
     * the local player already crosses.
     */
    private void onAddPlayer(AddPlayerPacket packet) {
        Vector3f position = packet.getPosition();
        if (packet.getUuid() == null || position == null) {
            return;
        }
        if (packet.getRuntimeEntityId() == bedrockRuntimeEntityId
                || profile.profileId().equals(packet.getUuid())) {
            // A Java client draws its own player from Join Game and refuses a second body for it.
            return;
        }
        Vector3f rotation = packet.getRotation();
        float yaw = rotation == null ? 0F : rotation.getY();
        float pitch = rotation == null ? 0F : rotation.getX();
        float headYaw = rotation == null ? yaw : rotation.getZ();

        BedrockEntityTracker.Tracked tracked;
        TabListEntry listing;
        synchronized (bedrockLock) {
            tracked = entities.spawn(
                    packet.getRuntimeEntityId(),
                    packet.getUniqueEntityId(),
                    packet.getUuid(),
                    position.getX(),
                    position.getY(),
                    position.getZ(),
                    yaw,
                    pitch,
                    headYaw,
                    playerEntityType,
                    "minecraft:player");
            if (tracked == null) {
                logOnce("entity cap", "is drawing as many entities as it will (" + entities.size() + ")");
                return;
            }
            // The spawn carries the entity's data with it, name tag included - and an idle
            // player's tag never changes, so no later packet ever repeats it. A tag that arrived
            // before the body is waiting in pendingNames and is folded in here too.
            BedrockEntityAppearance spawnAppearance = BedrockEntityAppearance.read(packet.getMetadata());
            String pendingName = pendingNames.remove(packet.getRuntimeEntityId());
            if (pendingName != null && !spawnAppearance.nameSet()) {
                EntityDataMap withName = new EntityDataMap();
                withName.putType(EntityDataTypes.NAME, pendingName);
                spawnAppearance = BedrockEntityAppearance.read(withName);
            }
            if (!spawnAppearance.isNothing()) {
                tracked.updateAppearance(spawnAppearance);
            }
            tracked.bed().read(packet.getMetadata());
            // A player spawns holding something, and this is the only time it is said until they
            // change it: sendSpawn draws it.
            tracked.equip(Java776ClientboundEncoder.EQUIPMENT_MAIN_HAND, packet.getHand());
            listing = tabList.ensureListed(packet.getUuid(), packet.getUsername());
            if (profileNames.size() < BedrockEntityTracker.MAX_ENTITIES) {
                // What a scoreboard line owned by this player has to be addressed to.
                profileNames.put(
                        packet.getUniqueEntityId(),
                        BedrockTabList.profileName(packet.getUuid(), packet.getUsername()));
            }
            if (!joined) {
                // Nothing can be sent before Join Game; join() draws everything tracked by then.
                return;
            }
        }
        if (listing != null) {
            sendTabListAdditions(List.of(listing));
        }
        sendSpawn(tracked);
        synchronized (bedrockLock) {
            TabListEntry entry = tabList.listed(tracked.entityUuid());
            if (entry != null && tracked.appearance().hasName()) {
                syncPlayerTeam(entry.playerId(), entry.name(), tracked.appearance().name());
            }
        }
    }

    /**
     * Draws something that is not a player: a pig, a cow, a dropped item, a floating label.
     *
     * <p>Both editions name an entity kind the same way - {@code minecraft:pig} is
     * {@code minecraft:pig} - so the Bedrock identifier the packet carries is looked up directly in
     * the generated catalog's entity registry and nothing has to be mapped by hand. The handful of
     * kinds the two editions spell differently are the exception rather than the rule, and
     * {@link BedrockEntityTypes} holds only those; an identifier neither knows is named once and
     * that line is the list of what to add next.
     *
     * <p>Two things differ from a player and both are here rather than in the tracker. Bedrock gives
     * an entity a unique id and a runtime id and no uuid at all, and Java's spawn needs one, so it
     * is made from the unique id - Java uses it as an identity and nothing on this wire has to agree
     * with it. And a player is anchored at the eyes where everything else is anchored at its feet,
     * which is why this does not take the offset off the position and {@link #onAddPlayer} does.
     */
    private void onAddEntity(AddEntityPacket packet) {
        Vector3f position = packet.getPosition();
        if (position == null) {
            return;
        }
        String backendIdentifier = packet.getIdentifier();
        // The spawn carries the entity's data with it, which is what lets a stand-in be chosen at the
        // moment the thing appears rather than a tick later when the first update arrives - a
        // hologram that spawns as a body and turns into text is a hologram that flickers on join.
        BedrockEntityAppearance appearance = BedrockEntityAppearance.read(packet.getMetadata());

        String javaIdentifier = BedrockVehicles.javaBoat(backendIdentifier, packet.getMetadata());
        if (javaIdentifier == null) {
            javaIdentifier = BedrockEntityTypes.javaIdentifier(backendIdentifier);
        }
        OptionalInt entityType = javaIdentifier == null
                ? OptionalInt.empty()
                : facts.entityTypeId(javaIdentifier);
        boolean textDisplay = false;
        String itemDisplayModel = null;
        if (entityType.isEmpty() && javaIdentifier != null) {
            OptionalInt own = ownEntities.apply(javaIdentifier);
            if (own.isPresent()) {
                entityType = OptionalInt.of(JavaWireVersion.OWN_ENTITY + own.getAsInt());
            } else if (BedrockVehicles.isBoat(javaIdentifier)) {
                javaIdentifier = BedrockVehicles.olderBoat(javaIdentifier);
                entityType = facts.entityTypeId(javaIdentifier);
            } else if (BedrockRiding.CUSHION.equals(javaIdentifier) && content.entity(javaIdentifier) == null) {
                entityType = facts.entityTypeId("minecraft:item_display");
                javaIdentifier = "minecraft:item_display";
                itemDisplayModel = BedrockMobLooks.cushionWool(packet.getMetadata());
            }
        }
        float itemDisplayScale = 1.0F;
        if (entityType.isEmpty()) {
            // Everything a server defined for itself lands here. It is drawn as a stand-in rather
            // than dropped: a plaza furnished out of a server's own entities was an empty square.
            Placeholder placeholder = placeholderFor(backendIdentifier);
            if (placeholder == null) {
                logUnhandled("Bedrock entity " + backendIdentifier);
                return;
            }
            // Named once per kind, because this is the list an operator writes mapping lines
            // against, and because what a stand-in was chosen from is invisible afterwards. The
            // data the choice was made from goes with it: the classification is only as good as
            // what the backend actually declares, and this is the one place that can be seen.
            logOnce("entity placeholder " + backendIdentifier,
                    "is drawing the backend's own entity " + backendIdentifier + " as "
                            + placeholder.javaIdentifier()
                            + (appearance.hasName()
                                    ? " named " + quotedOneLine(appearance.name()) : "")
                            + "; " + describeMetadata(packet.getMetadata()));
            javaIdentifier = placeholder.javaIdentifier();
            entityType = OptionalInt.of(placeholder.entityType());
            textDisplay = placeholder.textDisplay();
            itemDisplayModel = placeholder.itemModel();
            itemDisplayScale = placeholder.scale();
        }
        Vector2f rotation = packet.getRotation();
        float yaw = rotation == null ? 0F : rotation.getY();
        float pitch = rotation == null ? 0F : rotation.getX();
        float headYaw = packet.getHeadRotation();
        float yawOffset = BedrockVehicles.yawOffset(javaIdentifier);
        if (yawOffset != 0F) {
            yaw -= yawOffset;
            headYaw = yaw;
        } else if (itemDisplayModel != null) {
            yaw = BedrockEntityTracker.spawnFacing(yaw, headYaw, packet.getBodyRotation());
        }

        BedrockEntityTracker.Tracked tracked;
        synchronized (bedrockLock) {
            tracked = entities.spawn(
                    packet.getRuntimeEntityId(),
                    packet.getUniqueEntityId(),
                    entityUuid(packet.getUniqueEntityId()),
                    position.getX(),
                    // Java draws a text display where it stands; Bedrock draws a name tag above
                    // whatever is carrying it. The same lift every later movement of it gets.
                    // A glyph line is not a name tag: it is drawn where the backend put it.
                    position.getY() - BedrockVehicles.heightOffset(javaIdentifier)
                            + (textDisplay && content.entityText(backendIdentifier) == null
                                    ? textDisplayLift() : 0)
                            + stackedNameRaise(appearance),
                    position.getZ(),
                    yaw,
                    pitch,
                    headYaw,
                    entityType.getAsInt(),
                    javaIdentifier);
            if (tracked == null) {
                logOnce("entity cap", "is drawing as many entities as it will (" + entities.size() + ")");
                return;
            }
            tracked.updateAppearance(appearance);
            tracked.setBedrockType(backendIdentifier);
            tracked.looks().absorb(packet.getMetadata());
            if (FISHING_BOBBER.equals(javaIdentifier)) {
                Long owner = packet.getMetadata() == null
                        ? null : packet.getMetadata().get(EntityDataTypes.OWNER_EID);
                entities.hook(tracked, owner == null ? -1L : owner);
            }
            tracked.setTextDisplay(textDisplay);
            tracked.setItemDisplay(itemDisplayModel, itemDisplayScale);
            tracked.properties().putAll(
                    entityProperties.read(backendIdentifier, packet.getProperties()));
            if (!javaIdentifier.equals(BedrockEntityTypes.javaIdentifier(backendIdentifier))) {
                // Once per kind: which way the backend faced it three ways over, and what its
                // properties chose. A model facing wrongly is one of these numbers disagreeing.
                logOnce("entity pose " + backendIdentifier, "spawned " + backendIdentifier
                        + " at " + Math.round(position.getX()) + " " + Math.round(position.getY())
                        + " " + Math.round(position.getZ())
                        + " with yaw " + yaw + ", head " + headYaw + ", body "
                        + packet.getBodyRotation() + " and properties " + tracked.properties());
            }
            if (textDisplay) {
                tracked.setTextSpec(content.entityText(backendIdentifier));
            }
            if (BOX_ONLY_ENTITY.equals(javaIdentifier)) {
                // Whether the mapping hid it and gave it a box or named the interaction entity
                // outright, the box is the whole of it, and its size is the mapping's.
                float[] box = content.entityHitbox(backendIdentifier);
                tracked.setBoxOnly(
                        box == null ? DEFAULT_INTERACTION_WIDTH : Math.min(box[0], MAX_INTERACTION_SIZE),
                        box == null ? DEFAULT_INTERACTION_HEIGHT : Math.min(box[1], MAX_INTERACTION_SIZE));
            }
            if (itemDisplayModel != null) {
                // A display has no interaction shape, so the model needs a box beside it or the
                // thing it draws is one nobody can click. Text displays are left without: floating
                // words are not something a player points at, and a box in front of them would
                // take the click meant for whatever is behind.
                giveInteractionBoxLocked(tracked, backendIdentifier);
            }
            if (!javaIdentifier.equals(BedrockEntityTypes.javaIdentifier(backendIdentifier))) {
                tracked.setBackendIdentifier(backendIdentifier);
            }
            if (!joined) {
                // Nothing can be sent before Join Game; join() draws everything tracked by then.
                return;
            }
        }
        sendSpawn(tracked);
    }

    /**
     * The largest an item display's model is grown, which is what a bad mapping line cannot exceed.
     *
     * <p>The scale exists to put back a division the pack had to make to fit Java's element bounds,
     * so anything past a handful is a typo rather than a shape.
     */
    private static final float MAX_ITEM_DISPLAY_SCALE = 16.0F;

    /**
     * The item an item display carries, which is never seen.
     *
     * <p>{@code minecraft:item_model} replaces the model outright, so what the stack actually is
     * does not show - but it has to be something, because an empty stack draws nothing at all.
     */
    private int displayCarrierItemId() {
        OptionalInt carrier = facts.itemId(content.defaultItem());
        if (carrier.isPresent()) {
            return carrier.getAsInt();
        }
        return facts.itemId(EndlinkJavaContent.DEFAULT_ITEM).orElse(1);
    }

    /**
     * Give a display-drawn entity a box a player can point at.
     *
     * <p>The size is the model own footprint and height, written into the mapping by the converter
     * beside the model itself, because the box is only honest if it is the shape the player can
     * see. A mapping that says nothing gets the box of the body this used to be drawn as, which is
     * what a player was clicking before the models arrived - wrong for a crate, right for the
     * shopkeepers, and better than nothing for both.
     *
     * <p>Called with {@link #bedrockLock} held.
     */
    private void giveInteractionBoxLocked(
            BedrockEntityTracker.Tracked tracked, String backendIdentifier) {
        if (interactionEntityType.isEmpty()) {
            logOnce("no interaction entity",
                    "cannot give a model a box to click: this build has no minecraft:interaction"
                            + " in its catalog");
            return;
        }
        float[] box = content.entityHitbox(backendIdentifier);
        float width;
        float height;
        if (box == null && BedrockRiding.CUSHION.equals(backendIdentifier)) {
            width = 1F;
            height = CUSHION_HEIGHT;
        } else if (box != null) {
            width = box[0];
            height = box[1];
        } else {
            width = DEFAULT_INTERACTION_WIDTH;
            height = DEFAULT_INTERACTION_HEIGHT;
            logOnce("no hitbox " + backendIdentifier,
                    "has no entity-hitbox line for " + backendIdentifier
                            + ", so the box a player clicks is a body rather than the model");
        }
        int boxId = entities.allocateEntityId();
        if (boxId < 0) {
            return;
        }
        tracked.setInteraction(boxId, Math.min(width, MAX_INTERACTION_SIZE),
                Math.min(height, MAX_INTERACTION_SIZE));
    }

    private java.util.function.Function<String, OptionalInt> ownEntities = name -> OptionalInt.empty();
    private static final float CUSHION_HEIGHT = 0.25F;
    private static final float FIXED_BLOCK = 1.99F;

    /** The stand-in that is a box a player can tap and nothing else. */
    private static final String BOX_ONLY_ENTITY = "minecraft:interaction";

    /** The box a model gets when the mapping does not say, which is a body worth of one. */
    private static final float DEFAULT_INTERACTION_WIDTH = 0.6F;
    private static final float DEFAULT_INTERACTION_HEIGHT = 2.0F;
    /** A bound on a size that arrives from a mapping file. */
    private static final float MAX_INTERACTION_SIZE = 16F;

    /** What an entity with no Java counterpart is drawn as. */
    private record Placeholder(
            String javaIdentifier, int entityType, boolean textDisplay, String itemModel, float scale) {
        Placeholder(String javaIdentifier, int entityType, boolean textDisplay) {
            this(javaIdentifier, entityType, textDisplay, null, 1.0F);
        }
    }

    /**
     * Chooses a stand-in for one of the backend's own entities, or null for one to leave undrawn.
     *
     * <p><b>One stand-in, for everything, unless an operator says otherwise.</b> The backend spawned
     * an entity, so an entity is drawn: what it looks like, whether its name is shown and whether it
     * can be seen at all are carried across from what the backend declared, and none of them change
     * <em>what</em> is drawn.
     *
     * <p>An earlier version of this decided for itself. It read a small bounding box as "this is
     * floating text rather than a thing" and drew the words with no body under them, and it dropped
     * an invisible entity that had nothing to say. Both were inferences about meaning taken from one
     * server's habits, and neither is something the backend ever said - which is exactly the shape
     * of thing that works on the server it was written against and on no other. What is left keys
     * off nothing but the fact that an entity exists.
     *
     * <p>An operator's mapping still beats it, including the choice to draw nothing at all and the
     * choice to draw Java's text display, which is the better rendering for a line of floating text
     * and is theirs to ask for by name.
     */
    private Placeholder placeholderFor(String backendIdentifier) {
        EndlinkJavaContent.EntityAppearance configured =
                backendIdentifier == null ? null : content.entity(backendIdentifier);
        if (configured != null) {
            switch (configured.kind()) {
                case HIDDEN -> {
                    // Nothing to see - but a thing a player can still tap, when the mapping gives it
                    // a box, is drawn as that box: an invisible click target on Bedrock is one here.
                    if (content.entityHitbox(backendIdentifier) != null
                            && !interactionEntityType.isEmpty()) {
                        return new Placeholder(BOX_ONLY_ENTITY, interactionEntityType.getAsInt(),
                                false);
                    }
                    return null;
                }
                case TEXT -> {
                    if (!textDisplayEntityType.isEmpty()) {
                        return new Placeholder("minecraft:text_display",
                                textDisplayEntityType.getAsInt(), true);
                    }
                    logOnce("no text display", "was asked to draw " + backendIdentifier
                            + " as text, and this build's catalog has no text display");
                }
                case DISPLAY -> {
                    String model = content.entityModel(backendIdentifier);
                    OptionalInt display = facts.entityTypeId("minecraft:item_display");
                    if (model != null && display.isPresent()) {
                        return new Placeholder("minecraft:item_display", display.getAsInt(), false,
                                model, content.entityScale(backendIdentifier));
                    }
                    logOnce("no display model " + backendIdentifier,
                            "was asked to draw " + backendIdentifier + " as a model from the pack"
                                    + (model == null
                                            ? ", and no entity-model line names one"
                                            : ", and this build's catalog has no item display"));
                }
                case ENTITY -> {
                    OptionalInt chosen = facts.entityTypeId(configured.javaEntityId());
                    if (chosen.isPresent()) {
                        return new Placeholder(configured.javaEntityId(), chosen.getAsInt(), false);
                    }
                    logOnce("bad entity mapping " + backendIdentifier,
                            "was asked to draw " + backendIdentifier + " as "
                                    + configured.javaEntityId() + ", which is not a Java entity");
                }
                default -> {
                    // Every kind is handled above; this is here so a new one cannot be forgotten.
                }
            }
        }
        String chosen = content.defaultEntity();
        OptionalInt type = facts.entityTypeId(chosen);
        if (type.isEmpty()) {
            chosen = EndlinkJavaContent.DEFAULT_ENTITY;
            type = facts.entityTypeId(chosen);
        }
        return type.isEmpty() ? null : new Placeholder(chosen, type.getAsInt(), false);
    }

    /**
     * What one entity's data map holds, in one bounded line.
     *
     * <p>Written once per kind of entity. The whole placeholder choice is made from this map and
     * nothing else, so when a stand-in comes out wrong this is the only thing that says why: a
     * hologram that is not marked invisible is a hologram this cannot tell from an NPC, and that is
     * a fact about the backend rather than a bug to be guessed at.
     */
    private static String describeMetadata(EntityDataMap metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return "the spawn carried no entity data";
        }
        StringBuilder text = new StringBuilder("data ");
        int written = 0;
        for (EntityDataType<?> type : metadata.keySet()) {
            if (written++ >= MAX_DESCRIBED_ENTITY_FIELDS) {
                text.append(", and ").append(metadata.size() - written + 1).append(" more");
                break;
            }
            if (written > 1) {
                text.append(", ");
            }
            text.append(type);
            Object value = metadata.get(type);
            if (value instanceof Number || value instanceof Boolean) {
                text.append('=').append(value);
            } else if (value instanceof CharSequence characters) {
                text.append('=').append(quotedOneLine(characters.toString()));
            }
        }
        Map<EntityFlag, Boolean> flags = metadata.getFlags();
        if (flags != null) {
            List<String> raised = new ArrayList<>();
            for (Map.Entry<EntityFlag, Boolean> flag : flags.entrySet()) {
                if (Boolean.TRUE.equals(flag.getValue())
                        && raised.size() < MAX_DESCRIBED_ENTITY_FIELDS) {
                    raised.add(flag.getKey().name());
                }
            }
            text.append("; flags ").append(raised.isEmpty() ? "none" : String.join(",", raised));
        }
        return text.toString();
    }

    /** How many data fields and how many raised flags one description names. */
    private static final int MAX_DESCRIBED_ENTITY_FIELDS = 24;

    /** Text on one line, bounded, so a hologram's own newlines cannot break up a log line. */
    private static String quotedOneLine(String text) {
        String flattened = text.replace("\n", "\\n").replace("\r", "");
        return '"' + (flattened.length() > 120 ? flattened.substring(0, 120) + "..." : flattened)
                + '"';
    }

    /**
     * A uuid for an entity that has none.
     *
     * <p>Bedrock names an entity by two 64-bit ids and Java's spawn packet wants a uuid. Nothing
     * reads it back - it is an identity for the client's own bookkeeping - so it only has to be
     * stable for one entity and different for every other, which naming it after the unique id
     * gives for nothing.
     */
    private static UUID entityUuid(long uniqueEntityId) {
        return UUID.nameUUIDFromBytes(
                ("endlinkjava:entity:" + uniqueEntityId).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * A stack lying on the ground, which is a whole entity on both editions and its own packet here.
     *
     * <p>It is spawned like any other entity and then <em>furnished</em>: an item entity carrying no
     * item draws as nothing at all, so a player can walk over a dropped stack, pick it up, and never
     * have seen it. That is the one field {@link Java776ClientboundEncoder#entityItem} carries.
     */
    private void onAddPainting(org.cloudburstmc.protocol.bedrock.packet.AddPaintingPacket packet) {
        Vector3f position = packet.getPosition();
        if (position == null) {
            return;
        }
        Optional<BedrockPaintings.Hung> hung = BedrockPaintings.hang(position.getX(), position.getY(),
                position.getZ(), packet.getDirection(), packet.getMotive());
        if (hung.isEmpty()) {
            logOnce("painting " + packet.getMotive(), "has no Java painting for " + packet.getMotive());
            return;
        }
        BedrockEntityTracker.Tracked tracked;
        synchronized (bedrockLock) {
            tracked = entities.spawn(packet.getRuntimeEntityId(), packet.getUniqueEntityId(),
                    entityUuid(packet.getUniqueEntityId()), hung.get().x(), hung.get().y(), hung.get().z(),
                    0F, 0F, 0F, facts.entityTypeId("minecraft:painting").orElseThrow(), "minecraft:painting");
            if (tracked == null) {
                return;
            }
            tracked.setPainting(hung.get());
            if (!joined) {
                return;
            }
        }
        sendSpawn(tracked);
    }

    private void onAddItemEntity(AddItemEntityPacket packet) {
        Vector3f position = packet.getPosition();
        if (position == null) {
            return;
        }
        ItemStack stack;
        BedrockEntityTracker.Tracked tracked;
        synchronized (bedrockLock) {
            stack = inventory.translateForDisplay(packet.getItemInHand()).orElse(null);
            if (stack == null) {
                // An item this edition has no counterpart for. Drawing an empty entity would be a
                // stack the player cannot see and cannot explain; the log names it once.
                noteUntranslatedItem(packet.getItemInHand());
                return;
            }
            tracked = entities.spawn(
                    packet.getRuntimeEntityId(),
                    packet.getUniqueEntityId(),
                    entityUuid(packet.getUniqueEntityId()),
                    position.getX(),
                    position.getY(),
                    position.getZ(),
                    0F,
                    0F,
                    0F,
                    itemEntityType,
                    "minecraft:item");
            if (tracked == null) {
                logOnce("entity cap", "is drawing as many entities as it will (" + entities.size() + ")");
                return;
            }
            tracked.setDroppedStack(stack);
            if (!joined) {
                return;
            }
        }
        sendSpawn(tracked);
    }

    private static final String FISHING_BOBBER = "minecraft:fishing_bobber";
    private static final long BITE_NANOS = TimeUnit.MILLISECONDS.toNanos(1500);

    private int spawnData(BedrockEntityTracker.Tracked tracked) {
        if (tracked.painting() != null) {
            return tracked.painting().direction();
        }
        if ("minecraft:falling_block".equals(tracked.javaIdentifier())) {
            synchronized (bedrockLock) {
                return encoder.wire().blockState(carriedBlockState(
                        tracked.looks().number(EntityDataTypes.VARIANT, 0)));
            }
        }
        Long owner = tracked.hookOwner();
        if (owner == null) {
            return 0;
        }
        synchronized (bedrockLock) {
            if (owner == bedrockUniqueEntityId) {
                return JAVA_ENTITY_ID;
            }
            BedrockEntityTracker.Tracked angler = entities.byUniqueId(owner);
            return angler == null ? 0 : angler.entityId();
        }
    }

    private void onFishBite(EntityEventPacket packet) {
        int entityId;
        double atX;
        double atY;
        double atZ;
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked hook = entities.byRuntimeId(packet.getRuntimeEntityId());
            if (hook == null || hook.hookOwner() == null) {
                return;
            }
            hook.bite(System.nanoTime() + BITE_NANOS);
            entityId = hook.entityId();
            atX = hook.x();
            atY = hook.y();
            atZ = hook.z();
        }
        try {
            channel.write(encoder.fishingBite(entityId, true));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a fish bite: " + exception);
        }
        playSoundAt(new BedrockSounds.Sound("minecraft:entity.fishing_bobber.splash", BedrockSounds.NEUTRAL),
                atX, atY, atZ, 0.25F, voicePitch());
        fishParticles("bubble", atX, atY + 0.5, atZ, 0.25F, 0F, 0.25F, 0.2F, 6);
        fishParticles("fishing", atX, atY + 0.5, atZ, 0.25F, 0F, 0.25F, 0.2F, 6);
    }

    private void onFishSign(EntityEventPacket packet) {
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked hook = entities.byRuntimeId(packet.getRuntimeEntityId());
            if (hook != null && hook.hookOwner() != null) {
                hook.fishSign(packet.getType());
            }
        }
    }

    private void onFishMoved(long runtimeEntityId, EntityDataMap metadata) {
        if (metadata == null) {
            return;
        }
        Float movedX = metadata.get(EntityDataTypes.FISH_X);
        Float movedZ = metadata.get(EntityDataTypes.FISH_Z);
        Float turned = metadata.get(EntityDataTypes.FISH_ANGLE);
        if (movedX == null && movedZ == null && turned == null) {
            return;
        }
        EntityEventType sign;
        double hookX;
        double surface;
        double hookZ;
        float fishX;
        float fishZ;
        double angle;
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked hook = entities.byRuntimeId(runtimeEntityId);
            if (!joined || hook == null || hook.hookOwner() == null) {
                return;
            }
            sign = hook.takeFishSign(movedX, movedZ, turned);
            hookX = hook.x();
            surface = Math.floor(hook.y()) + 1.0;
            hookZ = hook.z();
            fishX = hook.fishX();
            fishZ = hook.fishZ();
            angle = Math.toRadians(hook.fishAngle());
        }
        if (sign == EntityEventType.FISH_HOOK_TEASE) {
            fishParticles("splash", fishX, surface, fishZ, 0.1F, 0F, 0.1F, 0F,
                    2 + ThreadLocalRandom.current().nextInt(2));
        } else if (sign == EntityEventType.FISH_HOOK_POSITION) {
            double atX = hookX + fishX;
            double atZ = hookZ + fishZ;
            float alongX = (float) Math.sin(angle);
            float alongZ = (float) Math.cos(angle);
            if (ThreadLocalRandom.current().nextFloat() < 0.15F) {
                fishParticles("bubble", atX, surface - 0.1, atZ, alongX, 0.1F, alongZ, 0F, 1);
            }
            fishParticles("fishing", atX, surface, atZ, alongZ * 0.04F, 0.01F, -alongX * 0.04F, 1F, 0);
            fishParticles("fishing", atX, surface, atZ, -alongZ * 0.04F, 0.01F, alongX * 0.04F, 1F, 0);
        }
    }

    private void fishParticles(String name, double x, double y, double z,
            float spreadX, float spreadY, float spreadZ, float speed, int count) {
        try {
            channel.write(encoder.levelParticles(Java776ClientboundEncoder.Particle.of(name),
                    x, y, z, spreadX, spreadY, spreadZ, speed, count));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not draw a fish: " + exception);
        }
    }

    private void settleFishBites() throws IOException {
        List<Integer> ended = new ArrayList<>();
        long now = System.nanoTime();
        synchronized (bedrockLock) {
            for (BedrockEntityTracker.Tracked hook : entities.hooks()) {
                if (hook.biteEnded(now)) {
                    ended.add(hook.entityId());
                }
            }
        }
        for (int entityId : ended) {
            channel.write(encoder.fishingBite(entityId, false));
        }
    }

    private void sendSpawn(BedrockEntityTracker.Tracked tracked) {
        try {
            tracked.redraw();
            channel.write(encoder.addEntity(
                    tracked.entityId(),
                    tracked.entityUuid(),
                    tracked.entityType(),
                    tracked.x(),
                    tracked.y(),
                    tracked.z(),
                    tracked.yaw(),
                    tracked.pitch(),
                    tracked.headYaw(),
                    spawnData(tracked)));
            if (tracked.painting() != null) {
                channel.write(encoder.painting(tracked.entityId(), tracked.painting().direction(),
                        tracked.painting().variant()));
                return;
            }
            if (tracked.isBoxOnly()) {
                // A box and nothing else. An interaction entity has no appearance, and the fields
                // an armour stand is furnished with are other fields on one - its width is index 8,
                // which is a stand's flags - so its size is all it is ever sent.
                channel.write(encoder.interaction(tracked.entityId(),
                        tracked.interactionWidth(), tracked.interactionHeight(), true));
                return;
            }
            if (tracked.backendIdentifier() == null
                    && facts.entityTypeId("minecraft:armor_stand").orElse(-1) == tracked.entityType()) {
                channel.write(encoder.armorStandArms(tracked.entityId()));
            }
            // A body spawns facing where its own head already points, and Java is told the two apart.
            channel.write(encoder.rotateHead(tracked.entityId(), tracked.headYaw()));
            ItemStack carried;
            synchronized (bedrockLock) {
                carried = tracked.droppedStack();
            }
            if (carried != null) {
                // Sent here rather than beside the spawn so that a rejoin, which draws everything
                // already tracked, furnishes them too.
                channel.write(encoder.entityItem(tracked.entityId(), carried));
            }
            // An item display draws nothing until it is given an item, exactly as a text display
            // draws nothing until it is given words - and unlike a name tag, no backend packet is
            // ever going to arrive carrying one. So it is written here, beside the spawn, and again
            // on a rejoin for the same reason everything else here is.
            if (tracked.itemDisplayModel() != null) {
                channel.write(entityItemDisplay(tracked, tracked.entityId(),
                        tracked.itemDisplayModel()));
            }
            // And the box beside it, for the same reason and in the same place: a rejoin draws
            // everything already tracked, and a model whose box was not drawn again is a model that
            // stopped answering the crosshair.
            sendInteractionBox(tracked);
            // The parts a rig's properties choose, and a glyph line's words, for the same reason.
            sendParts(tracked, true);
            sendGlyphText(tracked);
            // For the same reason: a name tag, a hologram's words and a mob's flags are what the
            // thing looks like, and a rejoin has to draw them again along with the body.
            sendAppearance(tracked, tracked.appearance());
            sendLooks(tracked);
            // And what it holds and wears, which the backend said once and a new body has lost.
            sendEquipment(tracked, allEquipmentSlots());
            sendMovementAttributes(tracked);
            Vector3i lyingIn = tracked.bed().lyingIn();
            if (lyingIn != null) {
                writeBed(tracked.entityId(), lyingIn);
            }
            riding.spawned(tracked);
            if (tracked.entityType() == playerEntityType) {
                channel.write(encoder.playerSkinParts(
                        tracked.entityId(), Java776ClientboundEncoder.ALL_SKIN_PARTS));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not draw an entity: " + exception);
        }
    }

    /**
     * Draws the box beside a display, which is the whole of what makes it clickable.
     *
     * <p>An {@code interaction} entity is invisible and has no appearance to send: a spawn, and the
     * three fields that are all it has. It sits where the display sits, and every movement of the
     * display moves it too.
     */
    private void sendInteractionBox(BedrockEntityTracker.Tracked tracked) throws IOException {
        int boxId = tracked.interactionEntityId();
        if (boxId < 0 || interactionEntityType.isEmpty()) {
            return;
        }
        channel.write(encoder.addEntity(
                boxId,
                UUID.nameUUIDFromBytes(("endlinkjava:interaction:" + tracked.runtimeEntityId())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                interactionEntityType.getAsInt(),
                tracked.x(),
                tracked.y(),
                tracked.z(),
                0F,
                0F,
                0F,
                0));
        channel.write(encoder.interaction(boxId,
                tracked.interactionWidth(), tracked.interactionHeight(), true));
    }

    /**
     * Tells the Java client what one entity looks like.
     *
     * <p>A text display is furnished differently from everything else and the difference is not
     * cosmetic: its words are a data field, so a text display sent without them draws <em>nothing at
     * all</em>, exactly as an item entity with no item does. Everything else gets its name tag, its
     * flags, and the silence a Bedrock backend asked for.
     */
    private void sendAppearance(BedrockEntityTracker.Tracked tracked,
            BedrockEntityAppearance appearance) {
        if (appearance == null || appearance.isNothing() || tracked.isBoxOnly()) {
            return;
        }
        try {
            sendMobBody(tracked);
            if (tracked.isTextDisplay()) {
                if (tracked.textSpec() != null) {
                    // Its words are its properties, not its name; sendGlyphText draws them.
                    return;
                }
                if (!appearance.hasName()) {
                    // Its words have not arrived yet. A display with no text draws nothing, which is
                    // what the backend is drawing too; the next entity-data packet gives it its line.
                    return;
                }
                Float scale = appearance.scale();
                channel.write(encoder.textDisplay(
                        tracked.entityId(),
                        BedrockChatText.convert(appearance.name(), null),
                        scale == null ? 1.0F : Math.min(scale, MAX_TEXT_DISPLAY_SCALE),
                        TEXT_DISPLAY_LINE_WIDTH));
                return;
            }
            // A Java name tag is one line and a backend's may be several. The rows are split off
            // the built component rather than the string it was built from, for the reason spelled
            // out on Java776Text.lines(): a break can be an escape inside a rawtext and so not be
            // in the string at all.
            Java776Text name = appearance.hasName()
                    ? BedrockChatText.convert(appearance.name(), null)
                    : null;
            List<Java776Text> rows = name == null ? List.of() : name.lines();
            // With the pack the tag draws its own rows and the whole name rides on the body, so one
            // entity carries a name of any number of rows; without it the rows above the last are
            // stood up one entity each. Passing no rows to the one takes down the other's, so a
            // player who has just finished loading the pack is not left holding both.
            boolean onTheTag = rows.size() <= 1 || packLoaded;
            Java776Text tag = name == null ? null
                    : onTheTag ? laidOut(rows, name) : rows.get(rows.size() - 1);
            boolean onTheBox = tracked.nameOnBox();
            syncNameLines(tracked, onTheTag ? List.of() : rows, appearance);
            byte[] packet = encoder.entityAppearance(
                    tracked.entityId(),
                    // The backend's own flags and no others. Nothing is raised here that the backend
                    // did not raise: an entity it never called invisible is drawn.
                    appearance.mentionsSharedFlags() ? appearance.javaSharedFlags() : null,
                    // The last line, which is the one that sits closest to the body - a Bedrock tag
                    // reads downwards from its top line and a Java one hangs just above the head.
                    onTheBox ? null : tag,
                    // Whether the packet speaks about the name at all. A backend that takes a name
                    // off an entity has to be able to take it off, and "absent" is not "blank" -
                    // which is why this is its own flag rather than a null check. Reading it as one
                    // was a real fault: this backend sends an empty name with every spawn, so every
                    // entity was answered with a name-clearing packet and nothing else, and the
                    // flags and the gravity below were never sent at all.
                    appearance.nameSet(),
                    // Whether the tag stays up is the backend's word too. The two editions differ
                    // about the default and the crossing is in the record, not here.
                    onTheBox ? Boolean.FALSE : appearance.wantsNameShown(),
                    appearance.silent(),
                    appearance.javaNoGravity());
            if (packet != null) {
                channel.write(packet);
            }
            if (tracked.entityType() == playerEntityType && appearance.mentionsPose()
                    && tracked.bed().lyingIn() == null) {
                channel.write(encoder.entityPose(tracked.entityId(), appearance.javaPose()));
            }
            int boxId = tracked.interactionEntityId();
            boolean always = Boolean.TRUE.equals(appearance.wantsNameShown());
            if (boxId >= 0 && (onTheBox ? appearance.nameSet() : name != null && onTheTag && !always)) {
                byte[] boxName = encoder.entityAppearance(boxId, null, tag, true, always, null, null);
                if (boxName != null) {
                    channel.write(boxName);
                }
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not draw what an entity looks like: " + exception);
        }
    }

    /**
     * The most rows one name tag is stood up as entities, when there is no pack to draw them.
     *
     * <p>A bound rather than a rule: the row count comes off the wire and each row costs an entity
     * on this path. The pack's path has its own bound and pays no entities for it.
     */
    private static final int MAX_NAME_LINES = 16;


    /** Java's shared-flags bit for an entity that draws no body. */
    private static final int JAVA_FLAG_INVISIBLE = 0x20;

    /**
     * Draws the lines of a name tag above the last one entity each, and takes back any no longer
     * needed.
     *
     * <p><b>This is the fallback and no longer the usual path.</b> Java's renderer never splits a
     * name tag - a break in one reaches the font as a character it has no glyph for and is drawn as
     * the box kept for exactly that - so a Java server has always stood one entity per line instead.
     * The pack draws the rows on the tag itself now, one entity instead of several, and this is what
     * a client without the pack still gets. It is also what draws the tag while the pack is still on
     * its way, which is why both paths stay live rather than one being settled on at join.
     *
     * <p>The body carries the last row itself and these carry the rest, each a name tag's height
     * above the one below, so the tag reads downwards the way the backend wrote it. They are this
     * side's own scaffolding: invisible, weightless, and standing for nothing the backend spawned.
     *
     * @param rows every row of the name, or none at all to take the scaffolding back down
     */
    private void syncNameLines(BedrockEntityTracker.Tracked tracked, List<Java776Text> rows,
            BedrockEntityAppearance appearance) throws IOException {
        int wanted = Math.min(Math.max(0, rows.size() - 1), MAX_NAME_LINES);
        int[] existing = tracked.nameLines();
        if (existing.length != wanted) {
            if (existing.length > 0) {
                List<Integer> gone = new ArrayList<>(existing.length);
                for (int id : existing) {
                    gone.add(id);
                }
                tracked.setNameLines(BedrockEntityTracker.NO_NAME_LINES);
                channel.write(encoder.removeEntities(gone));
            }
            int[] allocated = new int[wanted];
            boolean room = true;
            synchronized (bedrockLock) {
                for (int index = 0; index < wanted; index++) {
                    allocated[index] = entities.allocateEntityId();
                    room = room && allocated[index] >= 0;
                }
            }
            if (!room) {
                logOnce("name line cap", "has drawn as many entities as it will and cannot stand"
                        + " another line of a name tag");
                return;
            }
            tracked.setNameLines(allocated);
            for (int index = 0; index < wanted; index++) {
                channel.write(encoder.addEntity(
                        allocated[index],
                        UUID.nameUUIDFromBytes(("endlinkjava:name-line:" + tracked.entityId() + ":"
                                + index).getBytes(StandardCharsets.UTF_8)),
                        tracked.entityType(),
                        tracked.x(),
                        nameLineY(tracked, wanted + 1, index),
                        tracked.z(),
                        0F,
                        0F,
                        0F,
                        0));
            }
        }
        int[] drawn = tracked.nameLines();
        for (int index = 0; index < drawn.length && index < rows.size(); index++) {
            byte[] furnished = encoder.entityAppearance(
                    drawn[index],
                    // Invisible, because a line of a name tag is words rather than a thing. That is
                    // this side's own scaffolding and not a claim about the backend's entity, which
                    // is drawn exactly as the backend declared it.
                    JAVA_FLAG_INVISIBLE,
                    rows.get(index),
                    true,
                    Boolean.TRUE,
                    appearance.silent(),
                    Boolean.TRUE);
            if (furnished != null) {
                channel.write(furnished);
            }
        }
        sendNameLinePositions(tracked);
    }

    /** Where one line of a name tag stands: a line's height above the one below it. */
    private static double nameLineY(BedrockEntityTracker.Tracked tracked, int lineCount, int index) {
        double foot = tracked.nameOnBox() ? tracked.y() + tracked.interactionHeight() : tracked.y();
        return foot + (lineCount - 1 - index) * NAME_TAG_LINE_HEIGHT;
    }

    /**
     * How tall one line of a Java name tag is in the world, in blocks.
     *
     * <p>{@code EntityRenderer.NAMETAG_SCALE} is {@code 0.025} and the font's line height is nine
     * pixels, so one line occupies {@code 0.225} of a block. Read off the game rather than eyeballed,
     * which is what makes a three-line tag look like one block of text rather than three tags that
     * happen to be near each other. {@code -Dendlinkjava.nameLineHeight=} retunes it.
     */
    private static final double NAME_TAG_LINE_HEIGHT =
            positiveProperty("endlinkjava.nameLineHeight", 0.225);

    /** Puts every line of a name tag back over the body once the body has moved. */
    private void sendNameLinePositions(BedrockEntityTracker.Tracked tracked) throws IOException {
        int[] lines = tracked.nameLines();
        for (int index = 0; index < lines.length; index++) {
            channel.write(encoder.entityPositionSync(
                    lines[index],
                    tracked.x(),
                    nameLineY(tracked, lines.length + 1, index),
                    tracked.z(),
                    0F,
                    0F,
                    false));
        }
    }


    /**
     * Where a hologram's text wraps, in pixels.
     *
     * <p>Bedrock's floating text does not wrap at all - a server writes its own line breaks - so
     * this is set wide enough that a line a server meant as one line stays one line.
     */
    private static final int TEXT_DISPLAY_LINE_WIDTH = 1_000;

    /** A ceiling on a backend's scale, so a bad value cannot fill a player's screen. */
    private static final float MAX_TEXT_DISPLAY_SCALE = 16.0F;

    /**
     * What the backend now says one of its entities looks like.
     *
     * <p>Deltas, all of them: a packet that carries a name and nothing else must not be read as one
     * that turned every flag off. What is accumulated on the tracked entity is what is sent.
     */
    private void onBackendEntityData(SetEntityDataPacket packet) {
        onFishMoved(packet.getRuntimeEntityId(), packet.getMetadata());
        if (packet.getRuntimeEntityId() == bedrockRuntimeEntityId) {
            onOwnBed(bed.read(packet.getMetadata()));
        } else {
            onOtherBed(packet);
        }
        BedrockEntityAppearance update = BedrockEntityAppearance.read(packet.getMetadata());
        EntityProperties changed = packet.getProperties();
        boolean hasProperties = changed != null
                && (!changed.getIntProperties().isEmpty() || !changed.getFloatProperties().isEmpty());
        boolean looks;
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked seen = entities.byRuntimeId(packet.getRuntimeEntityId());
            looks = seen != null && seen.looks().absorb(packet.getMetadata());
        }
        if (update.isNothing() && !hasProperties && !looks) {
            return;
        }
        BedrockEntityTracker.Tracked tracked;
        BedrockEntityAppearance appearance;
        TabListEntry renamedProfile;
        synchronized (bedrockLock) {
            if (packet.getRuntimeEntityId() == bedrockRuntimeEntityId) {
                // The player's own. Their name tag is their tab list entry and their flags are their
                // own client's business; nothing here belongs to them but the end of a glide, which
                // a Java client only learns from its server.
                if (update.gliding() != null && glide.backendSays(update.gliding(), System.nanoTime())) {
                    endGlide();
                }
                return;
            }
            tracked = entities.byRuntimeId(packet.getRuntimeEntityId());
            if (tracked == null) {
                // The body has not arrived yet; hold the name so the spawn can fold it in.
                if (update.nameSet()) {
                    pendingNames.put(packet.getRuntimeEntityId(), update.name());
                }
                return;
            }
            appearance = tracked.updateAppearance(update);
            renamedProfile = update.nameSet() && tabList.isListed(tracked.entityUuid())
                    ? tabList.listed(tracked.entityUuid())
                    : null;
            if (hasProperties) {
                tracked.properties().putAll(
                        entityProperties.read(tracked.bedrockType(), changed));
            }
            if (!joined) {
                return;
            }
        }
        if (renamedProfile != null) {
            // A Java client draws a player's head tag from their scoreboard team, not from the
            // entity's own name, so a backend name tag - a plugin setting a custom tag - is
            // answered with the team. The tab list is left on the plain gamertag, which is what
            // the other edition's own pause menu shows too.
            syncPlayerTeam(renamedProfile.playerId(), renamedProfile.name(), update.name());
        }
        if (hasProperties) {
            sendParts(tracked, false);
            sendDisplayTransforms(tracked);
            sendGlyphText(tracked);
        }
        if (looks || hasProperties) {
            try {
                sendLooks(tracked);
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not deliver an entity's colours: " + exception);
            }
        }
        if (!update.isNothing()) {
            sendAppearance(tracked, appearance);
        }
    }

    private void onOtherBed(SetEntityDataPacket packet) {
        int entityId;
        Vector3i in;
        BedrockEntityTracker.Tracked tracked;
        synchronized (bedrockLock) {
            tracked = entities.byRuntimeId(packet.getRuntimeEntityId());
            if (tracked == null || tracked.entityType() != playerEntityType
                    || tracked.bed().read(packet.getMetadata()) == BedState.Change.NONE || !joined) {
                return;
            }
            entityId = tracked.entityId();
            in = tracked.bed().lyingIn();
        }
        writeBed(entityId, in);
        if (in == null) {
            try {
                channel.write(encoder.entityPositionSync(entityId, tracked.x(), tracked.y(), tracked.z(),
                        tracked.yaw(), tracked.pitch(), tracked.headYaw(), tracked.onGround()));
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not stand a player beside their bed: " + exception);
            }
        }
    }

    /** How many parts one rig may stand beside its body. */
    private static final int MAX_PARTS = 32;

    /**
     * Stands the parts a rig's properties choose beside its body, and takes away the ones they no
     * longer choose.
     *
     * <p>A kitbash rig is one geometry holding every tool, hat or animal a server has, and each
     * variant shows by one property value. The converter split it into a body and a model per
     * value; this draws the ones whose values the entity actually carries, on the body's own spot
     * and facing, so the rig reassembles. On a rejoin everything is drawn again.
     */
    private void sendParts(BedrockEntityTracker.Tracked tracked, boolean respawn) {
        List<EndlinkJavaContent.EntityPart> declared = content.entityParts(tracked.backendIdentifier());
        if (declared.isEmpty() || tracked.itemDisplayModel() == null
                || itemDisplayEntityType.isEmpty()) {
            return;
        }
        int[] ids;
        String[] models;
        boolean[] fresh;
        List<Integer> gone = new ArrayList<>();
        synchronized (bedrockLock) {
            List<String> wanted = new ArrayList<>();
            for (EndlinkJavaContent.EntityPart part : declared) {
                Number value = part.always() ? null : tracked.properties().get(part.property());
                boolean chosen = part.always() || (value != null && value.intValue() == part.value());
                if (chosen && wanted.size() < MAX_PARTS
                        && !wanted.contains(part.model())) {
                    wanted.add(part.model());
                }
            }
            int[] oldIds = tracked.partIds();
            String[] oldModels = tracked.partModels();
            ids = new int[wanted.size()];
            models = wanted.toArray(new String[0]);
            fresh = new boolean[wanted.size()];
            for (int index = 0; index < models.length; index++) {
                int kept = -1;
                for (int old = 0; old < oldModels.length; old++) {
                    if (oldModels[old].equals(models[index])) {
                        kept = oldIds[old];
                    }
                }
                if (kept < 0) {
                    kept = entities.allocateEntityId();
                    fresh[index] = true;
                }
                ids[index] = kept;
            }
            for (int old = 0; old < oldModels.length; old++) {
                if (!wanted.contains(oldModels[old])) {
                    gone.add(oldIds[old]);
                }
            }
            tracked.setParts(ids, models);
            if (!joined) {
                return;
            }
        }
        try {
            if (!gone.isEmpty() && !respawn) {
                channel.write(encoder.removeEntities(gone));
            }
            for (int index = 0; index < ids.length; index++) {
                if (ids[index] >= 0 && (respawn || fresh[index])) {
                    channel.write(encoder.addEntity(
                            ids[index],
                            UUID.nameUUIDFromBytes(("endlinkjava:part:" + tracked.runtimeEntityId() + ":"
                                    + models[index]).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                            itemDisplayEntityType.getAsInt(),
                            tracked.x(),
                            tracked.y(),
                            tracked.z(),
                            tracked.yaw(),
                            tracked.pitch(),
                            tracked.headYaw(),
                            0));
                    channel.write(entityItemDisplay(tracked, ids[index], models[index]));
                }
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not draw an entity's parts: " + exception);
        }
    }

    /**
     * One display of a backend's rig - its body or one of its parts - placed as the rig's own
     * animation places it, or plainly when the mapping says nothing about that.
     */
    private byte[] entityItemDisplay(BedrockEntityTracker.Tracked tracked, int entityId, String model)
            throws IOException {
        float factor = Math.min(tracked.itemDisplayScale(), MAX_ITEM_DISPLAY_SCALE);
        String identifier = tracked.backendIdentifier();
        EndlinkJavaContent.Rig rig = content.rigOf(identifier);
        EndlinkJavaContent.EntityTransform transform = content.entityTransform(identifier);
        if (BedrockRiding.CUSHION.equals(identifier) && content.entity(identifier) == null) {
            return encoder.itemDisplay(entityId, displayCarrierItemId(), model,
                    new float[] {0F, CUSHION_HEIGHT / 2, 0F}, new float[] {0F, 0F, 0F, 1F},
                    new float[] {FIXED_BLOCK, FIXED_BLOCK * CUSHION_HEIGHT, FIXED_BLOCK}, 0);
        }
        if (rig == null && transform == null) {
            return encoder.itemDisplay(entityId, displayCarrierItemId(), model, factor);
        }
        float[][] placed = placement(tracked, model, rigSeconds());
        if (placed == null) {
            return encoder.itemDisplay(entityId, displayCarrierItemId(), model, factor);
        }
        return encoder.itemDisplay(entityId, displayCarrierItemId(), model,
                placed[0], placed[1], placed[2], RIG_BEAT_TICKS);
    }

    private static final long RIG_BEAT_NANOS = TimeUnit.MILLISECONDS.toNanos(200);
    private static final int RIG_BEAT_TICKS = 4;
    private static final double RIG_REACH = 24;
    private static final int MAX_RIG_MOVES = 96;
    private static final float RIG_STILL = 0.002F;
    private final long rigClockStart = System.nanoTime();
    private long nextRigBeat = rigClockStart;
    private final Map<String, Boolean> movingModels = new java.util.HashMap<>();
    private final Map<Integer, float[][]> rigPoses = new java.util.HashMap<>();

    private double rigSeconds() {
        return (System.nanoTime() - rigClockStart) / 1e9;
    }

    private void animateRigs() throws IOException {
        long now = System.nanoTime();
        if (now - nextRigBeat < 0) {
            return;
        }
        nextRigBeat = now + RIG_BEAT_NANOS;
        double atX;
        double atY;
        double atZ;
        synchronized (positionLock) {
            atX = x;
            atY = y;
            atZ = z;
        }
        List<BedrockEntityTracker.Tracked> near = new ArrayList<>();
        List<BedrockLocatorBar.Change> followed = List.of();
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
            if (dimension != null) {
                followed = locatorBar.follow(bedrockUniqueEntityId, backendDimensionId, unique -> {
                    BedrockEntityTracker.Tracked body = entities.byUniqueId(unique);
                    return body == null ? null
                            : new BedrockLocatorBar.Body(body.entityUuid(), body.x(), body.y(), body.z());
                });
            }
            for (BedrockEntityTracker.Tracked tracked : entities.all()) {
                if (tracked.itemDisplayModel() != null && Math.abs(tracked.x() - atX) <= RIG_REACH
                        && Math.abs(tracked.y() - atY) <= RIG_REACH && Math.abs(tracked.z() - atZ) <= RIG_REACH) {
                    near.add(tracked);
                }
            }
        }
        writeWaypoints(followed);
        near.sort(java.util.Comparator.comparingDouble(tracked -> Math.abs(tracked.x() - atX)
                + Math.abs(tracked.y() - atY) + Math.abs(tracked.z() - atZ)));
        double seconds = rigSeconds() + RIG_BEAT_TICKS / 20.0;
        Map<Integer, float[][]> drawn = new java.util.HashMap<>();
        int moves = 0;
        for (BedrockEntityTracker.Tracked tracked : near) {
            moves += animate(tracked, tracked.entityId(), tracked.itemDisplayModel(), seconds, drawn);
            int[] parts = tracked.partIds();
            String[] models = tracked.partModels();
            for (int index = 0; index < parts.length && index < models.length; index++) {
                if (parts[index] >= 0) {
                    moves += animate(tracked, parts[index], models[index], seconds, drawn);
                }
            }
            if (moves >= MAX_RIG_MOVES) {
                break;
            }
        }
        rigPoses.clear();
        rigPoses.putAll(drawn);
    }

    private int animate(BedrockEntityTracker.Tracked tracked, int entityId, String model, double seconds,
            Map<Integer, float[][]> drawn) throws IOException {
        if (!movingModels.computeIfAbsent(tracked.backendIdentifier() + ' ' + model,
                key -> moves(tracked, model))) {
            return 0;
        }
        float[][] placed = placement(tracked, model, seconds);
        if (placed == null) {
            return 0;
        }
        float[][] before = rigPoses.get(entityId);
        if (before != null && still(before, placed)) {
            drawn.put(entityId, before);
            return 0;
        }
        drawn.put(entityId, placed);
        channel.write(encoder.moveDisplay(entityId, placed[0], placed[1], placed[2], RIG_BEAT_TICKS));
        return 1;
    }

    private static boolean still(float[][] before, float[][] after) {
        for (int part = 0; part < before.length; part++) {
            for (int axis = 0; axis < before[part].length; axis++) {
                if (Math.abs(before[part][axis] - after[part][axis]) > RIG_STILL) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean moves(BedrockEntityTracker.Tracked tracked, String model) {
        String identifier = tracked.backendIdentifier();
        EndlinkJavaContent.Rig rig = content.rigOf(identifier);
        if (rig != null) {
            String limb = limbOf(tracked, model);
            return limb != null && BedrockMolang.moves(rig, limb);
        }
        EndlinkJavaContent.EntityTransform transform = content.entityTransform(identifier);
        return transform != null && BedrockMolang.moves(transform);
    }

    private String limbOf(BedrockEntityTracker.Tracked tracked, String model) {
        String identifier = tracked.backendIdentifier();
        if (model.equals(tracked.itemDisplayModel())) {
            return content.bodyBone(identifier);
        }
        for (EndlinkJavaContent.EntityPart part : content.entityParts(identifier)) {
            if (part.model().equals(model)) {
                return part.bone();
            }
        }
        return null;
    }

    private float[][] placement(BedrockEntityTracker.Tracked tracked, String model, double seconds) {
        float factor = Math.min(tracked.itemDisplayScale(), MAX_ITEM_DISPLAY_SCALE);
        String identifier = tracked.backendIdentifier();
        EndlinkJavaContent.Rig rig = content.rigOf(identifier);
        EndlinkJavaContent.EntityTransform transform = content.entityTransform(identifier);
        Map<String, Number> values;
        synchronized (bedrockLock) {
            values = new java.util.HashMap<>(tracked.properties());
        }
        if (rig == null) {
            return transform == null ? null
                    : BedrockMolang.transform(transform, values, tracked.yaw(), factor, seconds);
        }
        String limb = limbOf(tracked, model);
        return limb == null ? null
                : BedrockMolang.rigTransform(rig, limb, values, tracked.yaw(), factor, seconds);
    }

    /** Places the body and every part again, after a property their placement reads has changed. */
    private void sendDisplayTransforms(BedrockEntityTracker.Tracked tracked) {
        if (tracked.itemDisplayModel() == null
                || (content.entityTransform(tracked.backendIdentifier()) == null
                        && content.rigOf(tracked.backendIdentifier()) == null)) {
            return;
        }
        try {
            channel.write(entityItemDisplay(tracked, tracked.entityId(), tracked.itemDisplayModel()));
            int[] parts = tracked.partIds();
            String[] models = tracked.partModels();
            for (int index = 0; index < parts.length && index < models.length; index++) {
                if (parts[index] >= 0) {
                    channel.write(entityItemDisplay(tracked, parts[index], models[index]));
                }
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not place an entity's model: " + exception);
        }
    }

    /** Every part follows the body, or a walking villager leaves its tools behind. */
    private void sendPartPositions(BedrockEntityTracker.Tracked tracked) throws IOException {
        for (int part : tracked.partIds()) {
            if (part >= 0) {
                channel.write(encoder.entityPositionSync(part, tracked.x(), tracked.y(), tracked.z(),
                        tracked.yaw(), tracked.pitch(), false));
            }
        }
    }

    /**
     * Draws a glyph line's words, read out of its properties, as fixed text.
     *
     * <p>Fixed rather than turned to the reader: this is a sign the backend placed and turned, and
     * the Bedrock client draws it that way too - and the way a Java server's own holograms draw
     * their signage.
     */
    private void sendGlyphText(BedrockEntityTracker.Tracked tracked) {
        EndlinkJavaContent.TextSpec spec = tracked.textSpec();
        if (spec == null) {
            return;
        }
        Map<String, Number> values;
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
            values = new java.util.HashMap<>(tracked.properties());
        }
        try {
            channel.write(encoder.fixedTextDisplay(
                    tracked.entityId(),
                    BedrockGlyphText.render(spec, values),
                    Math.min(BedrockGlyphText.scale(spec, values), MAX_TEXT_DISPLAY_SCALE),
                    TEXT_DISPLAY_LINE_WIDTH,
                    BedrockGlyphText.flipped(spec, values) ? 180F : 0F,
                    // A backend's positive tilt brings the top toward the reader, so a caption hung
                    // over the players' heads faces down at them - seen side by side on both
                    // clients - and a positive turn about Java's x does the same for a display.
                    BedrockGlyphText.pitch(spec, values)));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not draw a line of glyph text: " + exception);
        }
    }

    /** Everything already tracked when the client finally joined, drawn at once. */
    private void sendTrackedEntities(List<BedrockEntityTracker.Tracked> tracked) {
        for (BedrockEntityTracker.Tracked entity : tracked) {
            sendSpawn(entity);
        }
    }

    /** One entity moved, with every field of its new position given. */
    private void onEntityMoved(long runtimeEntityId, Vector3f position, Vector3f rotation,
            boolean onGround) {
        if (position == null) {
            return;
        }
        onEntityMoved(
                runtimeEntityId,
                (double) position.getX(),
                position.getY() - anchorOffset(runtimeEntityId),
                (double) position.getZ(),
                rotation == null ? null : rotation.getY(),
                rotation == null ? null : rotation.getX(),
                rotation == null ? null : rotation.getZ(),
                onGround);
    }

    /**
     * One entity moved, in the delta form that names only what changed.
     *
     * <p>An axis the other edition leaves out has not changed and its client is expected to remember
     * the rest; Java's position sync is absolute, so the tracker remembers it instead and every
     * packet sent carries all three.
     */
    /**
     * How far above its feet the other edition holds this entity, in blocks.
     *
     * <p>A player is anchored at the eyes and everything else at its feet ({@code MOVE-011}), so
     * taking the same offset off every entity would bury every pig in the ground up to its neck.
     * An entity this side never drew is answered as a player, which costs nothing: the movement is
     * dropped for want of a body either way.
     */
    private double anchorOffset(long runtimeEntityId) {
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked tracked = entities.byRuntimeId(runtimeEntityId);
            if (tracked == null || tracked.entityType() == playerEntityType) {
                return BEDROCK_EYE_HEIGHT;
            }
            return tracked.isTextDisplay() && tracked.textSpec() == null
                    ? -textDisplayLift()
                    : BedrockVehicles.heightOffset(tracked.javaIdentifier());
        }
    }

    /**
     * How far above the backend's own position a hologram's words are drawn, in blocks.
     *
     * <p>The two editions anchor floating text differently and neither is wrong. Bedrock's is a name
     * tag, drawn above the head of an entity that has one; Java's text display draws at the entity's
     * own position. Sending the backend's position through unchanged therefore puts every line of a
     * plaza's signage lower than the server put it, by whatever that entity's height is - which is
     * not on the wire and is not the same for every kind.
     *
     * <p>So it is one number, and one an operator can move. The default is what a name tag sits at
     * above a marker entity with no body worth speaking of, which is what a hologram is; a backend
     * that hangs its text off something taller wants a larger one.
     * {@code -Dendlinkjava.textDisplayLift=} sets it without a rebuild.
     */
    private double stackedNameRaise(BedrockEntityAppearance appearance) {
        if (!packLoaded || !appearance.hasName()) {
            return 0;
        }
        Float height = appearance.height();
        if (height == null || height > MAX_STACKED_NAME_BODY_HEIGHT) {
            return 0;
        }
        int rows = 1;
        String name = appearance.name();
        for (int index = 0; index < name.length(); index++) {
            if (name.charAt(index) == '\n') {
                rows++;
            }
        }
        return Math.min(rows, Java776TextRows.MAX_ROWS) <= 1
                ? 0
                : (Math.min(rows, Java776TextRows.MAX_ROWS) - 1)
                        * Java776TextRows.LINE_HEIGHT * NAME_TAG_BLOCKS_PER_PIXEL;
    }

    private static final float MAX_STACKED_NAME_BODY_HEIGHT = 0.25F;

    private static final double NAME_TAG_BLOCKS_PER_PIXEL = 0.0125;

    private static double textDisplayLift() {
        String configured = System.getProperty("endlinkjava.textDisplayLift");
        if (configured == null) {
            return DEFAULT_TEXT_DISPLAY_LIFT;
        }
        try {
            double value = Double.parseDouble(configured.trim());
            return Double.isFinite(value) && Math.abs(value) <= 16 ? value
                    : DEFAULT_TEXT_DISPLAY_LIFT;
        } catch (NumberFormatException exception) {
            return DEFAULT_TEXT_DISPLAY_LIFT;
        }
    }

    private static final double DEFAULT_TEXT_DISPLAY_LIFT = 0.6;

    private void onEntityDelta(MoveEntityDeltaPacket packet) {
        Set<MoveEntityDeltaPacket.Flag> flags = packet.getFlags();
        onEntityMoved(
                packet.getRuntimeEntityId(),
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_X) ? (double) packet.getX() : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_Y)
                        ? packet.getY() - anchorOffset(packet.getRuntimeEntityId()) : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_Z) ? (double) packet.getZ() : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_YAW) ? packet.getYaw() : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_PITCH) ? packet.getPitch() : null,
                flags.contains(MoveEntityDeltaPacket.Flag.HAS_HEAD_YAW) ? packet.getHeadYaw() : null,
                packet.isOnGround());
    }

    private void onEntityMoved(
            long runtimeEntityId,
            Double x,
            Double feetY,
            Double z,
            Float yaw,
            Float pitch,
            Float headYaw,
            boolean onGround
    ) {
        if (riding.backendMoved(runtimeEntityId, x, feetY, z)) {
            return;
        }
        BedrockEntityTracker.Tracked tracked;
        boolean moved;
        boolean turned;
        synchronized (bedrockLock) {
            tracked = entities.byRuntimeId(runtimeEntityId);
            if (tracked == null) {
                return;
            }
            float yawOffset = BedrockVehicles.yawOffset(tracked.javaIdentifier());
            if (yawOffset != 0F && yaw != null) {
                yaw = yaw - yawOffset;
                headYaw = yaw;
            }
            yaw = BedrockEntityTracker.bodyTurn(tracked, yaw, headYaw);
            moved = entities.move(tracked, x, feetY, z, yaw, pitch, headYaw, onGround);
            turned = entities.turnHead(tracked, headYaw);
            if (!joined) {
                return;
            }
        }
        try {
            if (moved && tracked.bed().lyingIn() == null) {
                channel.write(encoder.entityPositionSync(
                        tracked.entityId(),
                        tracked.x(),
                        tracked.y(),
                        tracked.z(),
                        tracked.yaw(),
                        tracked.pitch(),
                        tracked.headYaw(),
                        tracked.onGround()));
            }
            if (turned) {
                channel.write(encoder.rotateHead(tracked.entityId(), tracked.headYaw()));
            }
            if (moved) {
                sendNameLinePositions(tracked);
                sendInteractionBoxPosition(tracked);
                sendPartPositions(tracked);
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not move an entity: " + exception);
        }
    }

    /** The box follows the model, or a shopkeeper that walks away leaves its click behind. */
    private void sendInteractionBoxPosition(BedrockEntityTracker.Tracked tracked)
            throws IOException {
        int boxId = tracked.interactionEntityId();
        if (boxId < 0) {
            return;
        }
        channel.write(encoder.entityPositionSync(boxId, tracked.x(), tracked.y(), tracked.z(),
                0F, 0F, tracked.onGround()));
    }

    /** One entity leaving. The removal names the unique id, where movement names the runtime one. */
    private void sendMobBody(BedrockEntityTracker.Tracked tracked) throws IOException {
        List<byte[]> packets;
        synchronized (bedrockLock) {
            packets = BedrockMobBody.appearance(encoder, tracked, facts.itemId("minecraft:saddle"));
        }
        for (byte[] packet : packets) {
            channel.write(packet);
        }
    }

    private void sendLooks(BedrockEntityTracker.Tracked tracked) throws IOException {
        byte[] packet;
        byte[] flower;
        ItemStack bottle;
        synchronized (bedrockLock) {
            packet = BedrockMobBody.looks(encoder, tracked, facts.catalog(), this::carriedBlockState,
                    this::javaEntityId);
            flower = BedrockMobBody.flower(encoder, tracked, facts.itemId("minecraft:poppy"));
            bottle = thrownBottle(tracked);
        }
        if (packet != null) {
            channel.write(packet);
        }
        if (flower != null) {
            channel.write(flower);
        }
        if (bottle != null) {
            channel.write(encoder.entityItem(tracked.entityId(), bottle));
        }
    }

    private int javaEntityId(long uniqueEntityId) {
        if (uniqueEntityId == bedrockUniqueEntityId) {
            return JAVA_ENTITY_ID;
        }
        BedrockEntityTracker.Tracked tracked = entities.byUniqueId(uniqueEntityId);
        return tracked == null ? 0 : tracked.entityId();
    }

    private ItemStack thrownBottle(BedrockEntityTracker.Tracked tracked) {
        String type = tracked.javaIdentifier();
        if (tracked.backendIdentifier() != null || !"minecraft:splash_potion".equals(type)
                && !"minecraft:lingering_potion".equals(type)) {
            return null;
        }
        OptionalInt item = facts.itemId(type);
        Java776ClientboundEncoder.ItemExtra potion = BedrockPotions.extra(
                type, tracked.looks().number(EntityDataTypes.AUX_VALUE_DATA, 0));
        return item.isEmpty() || potion == null ? null
                : new ItemStack(item.getAsInt(), 1, null, List.of(), null, List.of(), 0, potion);
    }

    private int carriedBlockState(int runtimeId) {
        int state = blockMapping.javaState(runtimeId, handshake.blockNetworkIdsHashed());
        if (state == BedrockBlockMapping.UNMAPPED) {
            state = javaStateForCustomBlock(runtimeId);
        }
        return state == BedrockBlockMapping.UNMAPPED ? 0 : state;
    }

    private void sendMovementAttributes(BedrockEntityTracker.Tracked tracked) throws IOException {
        byte[] packet;
        synchronized (bedrockLock) {
            packet = BedrockMobBody.movement(encoder, tracked);
        }
        if (packet != null) {
            channel.write(packet);
        }
    }

    private void onVehicleAttributes(UpdateAttributesPacket packet) {
        BedrockEntityTracker.Tracked tracked;
        synchronized (bedrockLock) {
            tracked = entities.byRuntimeId(packet.getRuntimeEntityId());
            if (tracked == null || !BedrockMobBody.remember(tracked, packet.getAttributes())
                    || !joined) {
                return;
            }
        }
        try {
            sendMovementAttributes(tracked);
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a mount's speed: " + exception);
        }
    }

    private void onRemoveEntity(RemoveEntityPacket packet) {
        if (riding.removed(packet.getUniqueEntityId())) {
            reseatRider();
        }
        List<Integer> drawn;
        List<BedrockBossBars.Change> bars;
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked tracked = entities.remove(packet.getUniqueEntityId());
            bars = bossBars.remove(packet.getUniqueEntityId());
            profileNames.remove(packet.getUniqueEntityId());
            if (!joined) {
                return;
            }
            drawn = tracked == null ? List.of() : drawnEntityIds(tracked);
        }
        try {
            if (!drawn.isEmpty()) {
                channel.write(encoder.removeEntities(drawn));
            }
            writeBossBars(bars);
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not remove an entity: " + exception);
        }
    }

    /**
     * Every Java entity that draws one of the backend's: its body, and a line of its name tag each.
     *
     * <p>One backend entity is usually one Java entity and sometimes several, because a Java name
     * tag is one line and a backend's may be three. Anything that removes or moves the body has to
     * do the same to the rest of it.
     */
    private static List<Integer> drawnEntityIds(BedrockEntityTracker.Tracked tracked) {
        int[] lines = tracked.nameLines();
        int box = tracked.interactionEntityId();
        int[] parts = tracked.partIds();
        if (lines.length == 0 && box < 0 && parts.length == 0) {
            return List.of(tracked.entityId());
        }
        List<Integer> ids = new ArrayList<>(lines.length + parts.length + 2);
        ids.add(tracked.entityId());
        for (int line : lines) {
            ids.add(line);
        }
        for (int part : parts) {
            if (part >= 0) {
                ids.add(part);
            }
        }
        if (box >= 0) {
            // The box goes with the body. One left behind is an invisible thing standing in the
            // world that answers the crosshair and names an entity the backend has forgotten.
            ids.add(box);
        }
        return List.copyOf(ids);
    }

    private void sendTabListAdditions(List<TabListEntry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        try {
            channel.write(encoder.playerInfoAdd(entries));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the tab list: " + exception);
        }
    }

    /**
     * Puts a listed player in their own scoreboard team, with their backend name tag as the
     * team's prefix and suffix, so the Java client draws that tag above the player's head.
     *
     * <p>A Java client draws a player's head tag as team prefix + profile name + suffix: neither
     * the tab list display name nor the entity's custom name is drawn for a player. The backend's
     * tag is split on its own line breaks - the first line becomes the prefix with the player's
     * own gamertag taken out of it, so the profile name the client appends is not drawn twice -
     * and any remaining lines become the suffix, which is what the tab list keeps in full.
     */
    private void syncPlayerTeam(UUID playerId, String profileName, String nametag) {
        String gamertag = BedrockTabList.withoutSectionCodes(tabList.rawName(playerId)).strip();
        if (gamertag.equals(BedrockTabList.withoutSectionCodes(nametag).strip())) {
            // The tag is the plain gamertag: the head already draws that, so no team is needed.
            clearPlayerTeam(playerId);
            return;
        }
        String team = "ve_" + playerId.toString().substring(0, 8);
        String[] lines = nametag.split("\n", -1);
        String prefixRaw = lines[0];
        if (!gamertag.isEmpty()) {
            int at = prefixRaw.indexOf(gamertag);
            if (at >= 0) {
                prefixRaw = prefixRaw.substring(0, at) + prefixRaw.substring(at + gamertag.length());
            }
        }
        // A space before the suffix: the client puts the profile name between prefix and suffix
        // with nothing around it, so the tag's own break has to come with its space.
        String suffixRaw = lines.length > 1
                ? " " + String.join(" ", java.util.Arrays.asList(lines).subList(1, lines.length))
                : "";
        Java776Text prefix = BedrockChatText.convert(prefixRaw, null);
        Java776Text suffix = BedrockChatText.convert(suffixRaw, null);
        try {
            int nameAt = gamertag.isEmpty() ? -1 : lines[0].indexOf(gamertag);
            int colour = BedrockHud.teamColour(nameAt < 0 ? lines[0] : lines[0].substring(0, nameAt))
                    .orElse(-1);
            PlayerTeam existing;
            synchronized (bedrockLock) {
                existing = playerTeams.get(playerId);
                if (existing == null) {
                    playerTeams.put(playerId, new PlayerTeam(team, profileName));
                }
            }
            if (existing == null) {
                channel.write(encoder.createTeam(team, prefix, suffix, List.of(profileName), colour));
            } else {
                channel.write(encoder.updateTeam(team, prefix, suffix, colour));
                channel.write(encoder.teamAddPlayers(team, List.of(profileName)));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a player's name tag team: " + exception);
        }
    }

    /** Takes a player who has left out of their name tag team, and drops the team. */
    private void clearPlayerTeam(UUID playerId) {
        PlayerTeam existing;
        synchronized (bedrockLock) {
            existing = playerTeams.remove(playerId);
        }
        if (existing == null) {
            return;
        }
        try {
            channel.write(encoder.teamRemovePlayers(existing.team(), List.of(existing.profileName())));
            channel.write(encoder.removeTeam(existing.team()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not remove a player's name tag team: " + exception);
        }
    }

    /**
     * The backend moving the player to another world.
     *
     * <p>This is how a hub network sends a player to a game. Endlink hands the player from one
     * backend to the next inside one connection, and what a Bedrock client is told about it is a
     * dimension change: the world it is standing in is over, here is where the next one starts. A
     * Bedrock client tears its level down and rebuilds it, and so does a Java one - the packet is
     * called {@code respawn} there and carries the same block of fields Join Game does.
     *
     * <p>Two things about the sequence are Endlink's rather than the game's, and both matter here.
     *
     * <p><b>The player is bounced through a world they never see.</b> A client that is told to
     * change to the dimension it is already in does nothing, so a hub-to-game switch inside one
     * dimension is sent as two changes: one to a dimension picked for being the wrong one, then one
     * to the real target. Both arrive here and both are obeyed, which is what a real Bedrock client
     * does with them.
     *
     * <p><b>Each one has to be acknowledged or the switch waits out its own timeout.</b> Endlink
     * advances the handover when the client says the dimension change landed, and falls back to a
     * timer after eight seconds when it does not - so a switch that is never acknowledged still
     * works and takes sixteen seconds instead of one, with the player sitting in an empty world for
     * both of them. Measured: {@code Backend switch reset ack fallback for tntrun:
     * phase=AWAITING_SECOND_ACK}, twice, before any of this existed.
     */
    private void onBackendDimensionChange(ChangeDimensionPacket change) {
        BedrockDimension target = BedrockDimension.of(change.getDimension());
        Vector3f feet = change.getPosition();
        Vector3f position = feet == null ? null
                : Vector3f.from(feet.getX(), feet.getY() + BEDROCK_EYE_HEIGHT + 0.001F, feet.getZ());
        arrivingInBackendWorld = change.getDimension() == handshake.dimension();
        backendDimensionId = change.getDimension();
        closeBackendInventoryIfOpen();
        try {
            enterWorld(target, position);
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not move the Java client to another world: " + exception);
        }
        // Last, so nothing of the old world is still on its way out when Endlink acts on this and
        // begins the next phase - or, on the second one, replays the new backend's whole join burst.
        PlayerActionPacket landed = new PlayerActionPacket();
        landed.setRuntimeEntityId(bedrockRuntimeEntityId);
        landed.setAction(PlayerActionType.DIMENSION_CHANGE_SUCCESS);
        landed.setBlockPosition(Vector3i.ZERO);
        landed.setResultPosition(Vector3i.ZERO);
        landed.setFace(0);
        frontend.sendToProxy(landed);
    }

    /**
     * Puts the Java client in a world, whichever world it was in before.
     *
     * <p>Everything held about the old world goes at once, because the client is about to drop all
     * of it: the columns already sent and the seams still waiting to be settled against them, the
     * columns asked for and not yet delivered, the bodies being drawn, and the board the old server
     * put on the screen. What is <em>not</em> dropped is the tab list - Java keeps it across a
     * respawn and Endlink sends its own removals for the players being left behind - and the
     * player's own inventory, which is resent because a Java client builds a new player here and
     * that player's window starts empty.
     */
    private void enterWorld(BedrockDimension target, Vector3f position) throws IOException {
        int dimensionTypeId = facts.catalog()
                .entryIndex(DIMENSION_TYPE_REGISTRY, target.javaDimensionType())
                .orElseThrow(() -> new JavaProtocolException(
                        "generated catalog has no " + target.javaDimensionType()));
        List<BedrockScoreboard.Change> board;
        List<BedrockBossBars.Change> bars;
        List<BedrockLocatorBar.Change> waypoints;
        boolean inventoryKnown;
        int heldHotbarSlot;
        int javaGameMode;
        synchronized (bedrockLock) {
            dimension = target;
            javaGameMode = abilities.javaGameMode();
            // The next backend may not encode its blocks the way the last one did, and the reader
            // is built around that answer, so it is built again rather than reused.
            chunkReader = null;
            entities.clear();
            riding.clear();
            profileNames.clear();
            board = scoreboard.clear();
            bars = bossBars.clear();
            waypoints = locatorBar.clear();
            // The old server's commands go with its world. The next one sends its own list, and
            // until it does the client is better off completing nothing than completing a command
            // that no longer exists.
            commandTree.clear();
            inventoryKnown = inventory.isKnown();
            heldHotbarSlot = inventory.heldHotbarSlot();
        }
        synchronized (pendingColumns) {
            pendingColumns.clear();
            deferredColumns.clear();
            columnRetries.clear();
            columnsAreRequested = false;
        }
        synchronized (queuedColumns) {
            queuedColumns.clear();
            heldForColumn.clear();
        }
        liveBlockEntities.clear();
        pistons.clear();
        itemFrames.clear();
        emptyFrameBreak = null;
        timedBreak = null;
        synchronized (sentColumns) {
            sentColumns.clear();
            hotColumns.clear();
            lightDirty.clear();
        }
        synchronized (bedrockColumns) {
            bedrockColumns.clear();
        }
        synchronized (blockUpdatesSent) {
            blockUpdatesSent.clear();
            liquids.clear();
        }
        // The old world's blocks were drawn by entities of this side's own, and the respawn below
        // does not take an entity away - it takes the world away and leaves them standing in the
        // next one. The tracker was cleared above; this is the rest of it.
        synchronized (blockDisplays) {
            blockDisplays.clear();
        }
        customBlockDisplays.clear();

        double feetY = position == null ? y : BedrockFeet.fromEyes(position.getY());
        double newX = position == null ? x : position.getX();
        double newZ = position == null ? z : position.getZ();

        gearSent = null;
        bed.forget();
        channel.write(encoder.respawn(
                new SpawnInfo(
                        dimensionTypeId,
                        target.javaDimensionType(),
                        0L,
                        javaGameMode,
                        Java776Packets.GAME_MODE_ABSENT,
                        false,
                        false,
                        0,
                        target.seaLevel()),
                Java776ClientboundEncoder.KEEP_ALL_DATA));

        synchronized (positionLock) {
            x = newX;
            y = feetY;
            z = newZ;
            // The client is on a loading screen and has no world to be in yet, so nothing it says
            // about where it is may be believed until it has answered this.
            teleportAcknowledged = false;
            terrainReady = false;
            int teleportId = nextTeleportId();
            pendingTeleportId = teleportId;
            writeChunkCentre(chunkOf(x), chunkOf(z));
            channel.write(encoder.positionAndLook(teleportId, x, y, z, 0, 0, 0, yaw, pitch, 0));
            traceTeleport("sent " + teleportId + " (entering " + target.javaDimensionType() + ")");
            handshake.resettle(x, y + BEDROCK_EYE_HEIGHT, z);
        }

        // The old server's board belongs to the old server. Sent after the respawn because Java
        // keeps its scoreboard across one, so an objective not taken away here stays on the screen
        // over the new world.
        writeScoreboard(board);
        // A bar belongs to the backend that drew it, and Java keeps one across a respawn just as it
        // keeps the board: one not taken down here stays on the screen over the new world for ever,
        // because the new backend has never heard of it.
        writeBossBars(bars);
        writeWaypoints(waypoints);
        // A Java client builds a new player at a respawn and gives it none of the old one's
        // effects, while a Bedrock backend that changed the player's dimension does not send them
        // again - so without this, night vision went dark at every portal.
        writeAllEffects();
        writeMovementSpeed();
        writeJumpStrength();
        // The respawn above carried the mode, and a Java client derives that mode's abilities from
        // one exactly as it does from a join, so only what the backend added to them is resent.
        writePlayerAbilities();
        writeCompassTarget();
        // Java rebuilds the player behind a respawn and the bar goes with it, so the level is
        // restated here rather than waited for: the next backend states its attributes when it
        // feels like it, and until then a player who had thirty levels has none.
        writeExperience();
        // The same rebuild resets the player's attributes to the game's own defaults, so a maximum
        // health the backend had raised has to be said again or the hearts silently fall back to
        // ten over the new world.
        writeMaximumHealth();
        if (inventoryKnown) {
            sendWholeInventory();
            channel.write(encoder.setHeldSlot(heldHotbarSlot));
        }
        safeLog("moved the Java client into " + target.javaDimensionType()
                + " at (" + String.format("%.1f, %.1f, %.1f", x, y, z) + ")");
    }

    /**
     * The backend putting the player somewhere outright.
     *
     * <p>A {@code TELEPORT} or a respawn is always obeyed - the backend meant it, and the distance
     * is beside the point. A {@code NORMAL} one is the backend restating where it has the player, so
     * it is obeyed only when it disagrees by enough to matter; a hub restating the player's own
     * position twenty times a second would otherwise be twenty teleports a second.
     */
    private void onBackendTeleport(MovePlayerPacket move) {
        Vector3f position = move.getPosition();
        if (position == null
                || move.getMode() == MovePlayerPacket.Mode.NORMAL && riding.mounted()) {
            return;
        }
        if (riding.mounted()) {
            seatedTeleport = move;
            seatedTeleportAt = System.nanoTime();
        }
        Vector3f rotation = move.getRotation();
        applyBackendPosition(
                position.getX(),
                BedrockFeet.fromEyes(position.getY()),   // Bedrock's eye anchor, Java's feet (MOVE-011).
                position.getZ(),
                rotation == null ? null : rotation.getY(),
                rotation == null ? null : rotation.getX(),
                Vector3f.ZERO,
                move.getMode() != MovePlayerPacket.Mode.NORMAL,
                null,
                false,
                "teleport " + move.getMode());
    }

    /**
     * The backend correcting its own simulation of the player, which is how the two editions are
     * kept in the same place.
     *
     * <p>The backend declares no {@code authoritativeMovementMode}, so it simulates the player from
     * the input it is sent and tells the client whenever that simulation and the client's own
     * prediction have come apart. A Bedrock client reconciles against every one of those silently.
     * A Java client cannot: nothing in its protocol says "you are half a block further back than you
     * thought", only "you are here", which stops its prediction dead. So this obeys the correction
     * when it is worth the interruption and lets it stand when it is not - see
     * {@link #MOVEMENT_CORRECTION_TOLERANCE}.
     *
     * <p>Ignoring these altogether is what let a player run around the hub and find their Bedrock
     * body somewhere else entirely: the two editions walk at different speeds, the backend corrected
     * its own player and nothing corrected the Java one, so every step the disagreement grew.
     */
    private void onBackendCorrection(CorrectPlayerMovePredictionPacket correction) {
        if (correction.getPredictionType() == PredictionType.VEHICLE) {
            riding.correct(correction);
            return;
        }
        if (riding.mounted()) {
            return;
        }
        Vector3f position = correction.getPosition();
        if (position == null || bed.lyingIn() != null) {
            return;
        }
        if (justGotUp()) {
            gotUpAt = 0;
            applyBackendPosition(position.getX(), BedrockFeet.fromEyes(position.getY()), position.getZ(),
                    null, null, null, true, null, correction.isOnGround(), "got out of bed");
            return;
        }
        applyBackendPosition(
                position.getX(),
                BedrockFeet.fromEyes(position.getY()),
                position.getZ(),
                null,
                null,
                correction.getDelta(),
                false,
                correction.getTick(),
                correction.isOnGround(),
                "movement correction");
    }

    /**
     * The backend giving the player a velocity - knockback, or one of the hub's launch plates.
     *
     * <p>This is an event rather than a disagreement, so there is no tolerance to clear: the player
     * stood on the plate and the plate launched them. The Bedrock body was launched and the Java one
     * was not, which is the second way the two ended up in different places, and it is also why the
     * correction that followed looked like a fight - the backend had the player flying and the Java
     * client had them standing on the plate.
     *
     * <p>It reaches the Java client as a reposition with every position bit relative and the delta
     * absolute, which moves the player nowhere and sets their velocity outright.
     */
    private void onBackendVelocity(SetEntityMotionPacket motion) {
        if (motion.getRuntimeEntityId() != bedrockRuntimeEntityId) {
            onEntityVelocity(motion);
            return;
        }
        Vector3f velocity = motion.getMotion();
        if (velocity == null) {
            return;
        }
        double dx = clampVelocity(velocity.getX());
        double dy = clampVelocity(velocity.getY());
        double dz = clampVelocity(velocity.getZ());
        if (dx == 0 && dy == 0 && dz == 0) {
            return;
        }
        synchronized (positionLock) {
            if (!teleportAcknowledged) {
                return;
            }
            launchesForwarded++;
            lastLaunchAt = System.nanoTime();
            knockedOnly = !EasedCorrection.launches(dx, dy, dz);
            int teleportId = nextTeleportId();
            try {
                // Every position bit relative and the deltas absolute: the player does not move, and
                // their velocity becomes this. No teleport is pending afterwards, because nothing
                // the client has already sent about where it is has been made stale.
                channel.write(encoder.positionAndLook(teleportId, 0, 0, 0, dx, dy, dz, 0, 0,
                        RELATIVE_EXCEPT_DELTA));
                traceTeleport("sent " + teleportId + " (velocity)");
                launchMatch.thrown(dx, dy, dz, teleportId, handshake.inputTick());
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not forward a backend velocity: " + exception);
                return;
            }
        }
        logOnce("backend velocity", String.format(
                "forwarded the backend's own velocity to the Java client: (%.3f, %.3f, %.3f)",
                dx, dy, dz));
    }

    /**
     * Puts the Java client where the backend says the player is, when that is worth doing.
     *
     * @param yawDegrees   the backend's rotation, or null to leave the client's own alone
     * @param delta        the velocity to give the player, or null for none
     * @param unconditional true for a reposition the backend meant outright, which is obeyed however
     *                      small it is; false for one that is only obeyed past the tolerance
     * @param atTick        the tick the backend is answering about, or null for a reposition that is
     *                      about now rather than about a moment that has passed
     */
    private static float angleApart(float a, float b) {
        float difference = Math.abs(a - b) % 360f;
        return difference > 180f ? 360f - difference : difference;
    }

    private void applyBackendPosition(
            double newX,
            double newY,
            double newZ,
            Float yawDegrees,
            Float pitchDegrees,
            Vector3f delta,
            boolean unconditional,
            Long atTick,
            boolean grounded,
            String why
    ) {
        double dx = delta == null ? 0 : clampVelocity(delta.getX());
        double dy = delta == null ? 0 : clampVelocity(delta.getY());
        double dz = delta == null ? 0 : clampVelocity(delta.getZ());
        double apart;
        double tolerance = MOVEMENT_CORRECTION_TOLERANCE;
        String detail;
        synchronized (positionLock) {
            if (!teleportAcknowledged && !(unconditional && spawnTeleportSent)) {
                return;
            }
            // The backend answers about a tick that is already seconds old, so the disagreement is
            // what it says about *that* tick against what was reported for it - not against wherever
            // the player has walked to since. Measuring it against now measures the disagreement plus
            // every honest step taken in the meantime, which is a disagreement even when there is
            // none: it fires on a player who is simply walking, throws away the walking, and fires
            // again. What the player did since that tick is replayed on top of the answer instead,
            // which is what a Bedrock client does with the same packet.
            Vector3f reported = atTick == null ? null : handshake.reportedPositionAt(atTick);
            double replayX = 0;
            double replayY = 0;
            double replayZ = 0;
            if (reported != null) {
                double reportedFeetY = BedrockFeet.fromEyes(reported.getY());
                apart = Math.sqrt(square(newX - reported.getX())
                        + square(newY - reportedFeetY)
                        + square(newZ - reported.getZ()));
                replayX = x - reported.getX();
                replayY = y - reportedFeetY;
                replayZ = z - reported.getZ();
            } else if (atTick != null) {
                // A correction naming a tick that is no longer remembered cannot be measured, and
                // measuring it against *now* is the fight this file already describes: it is the
                // disagreement plus everything the player has honestly done since. It is worst
                // exactly where it was seen - straight after the hub teleported the player back to
                // spawn, where a stale correction about the old place reads as 41 blocks of
                // disagreement and yanks them back out of the spawn they were just put in. So it is
                // refused rather than guessed at. The history is ten seconds deep and a correction
                // has been measured arriving three seconds late, so this is rare by construction.
                correctionsUnmatched++;
                return;
            } else {
                // A reposition about now rather than about a past tick - a MovePlayerPacket. Now is
                // the right thing to measure that against.
                apart = Math.sqrt(square(newX - x) + square(newY - y) + square(newZ - z));
            }
            boolean turns = unconditional
                    && ((yawDegrees != null && angleApart(yawDegrees, yaw) > 0.5f)
                    || (pitchDegrees != null && Math.abs(pitchDegrees - pitch) > 0.5f));
            if (apart < REPOSITION_DEADBAND && !turns && !ignoredWhileSeated) {
                return;
            }
            if (!unconditional) {
                correctionsSeen++;
                matchLaunch(launchMatch.backendSays(dx, dy, dz, handshake.inputTick()));
                boolean stoppedX = false;
                boolean stoppedZ = false;
                boolean above = false;
                if (reported != null) {
                    Vector3f went = handshake.reportedDeltaAt(atTick);
                    if (went != null && !knockedOnly && beingLaunched()) {
                        stoppedX = EasedCorrection.stopped(newX - reported.getX(), dx, went.getX());
                        stoppedZ = EasedCorrection.stopped(newZ - reported.getZ(), dz, went.getZ());
                    }
                    above = grounded && stoodSince(atTick, reported)
                            && newY - BedrockFeet.fromEyes(reported.getY()) > EasedCorrection.CLIMBED;
                }
                boolean stopped = stoppedX || stoppedZ;
                if (atTick != null && !stopped
                        && (easing.active() || easing.resting(atTick) && !above)) {
                    correctionsTooSoon++;
                    return;
                }
                boolean left = false;
                correctionWorstApart = Math.max(correctionWorstApart, apart);
                tolerance = MOVEMENT_CORRECTION_TOLERANCE
                        + scalingSpeed(dx, dy, dz) * CORRECTION_DIVERGENCE_TICKS;
                worstToleranceApplied = Math.max(worstToleranceApplied, tolerance);
                if (!stopped && (apart <= tolerance || reported != null && EasedCorrection.bearable(
                        newX - reported.getX(), newY - BedrockFeet.fromEyes(reported.getY()),
                        newZ - reported.getZ(), tolerance))) {
                    correctionsInsideTolerance++;
                    if (reported != null && EASE_CORRECTIONS && !beingLaunched()
                            && pendingTeleportId == NO_TELEPORT) {
                        boolean inStep = handshake.inStep(atTick, dy);
                        EasedCorrection.Step aside = easing.agreed(newX - reported.getX(),
                                newZ - reported.getZ(), atTick, inStep);
                        double rise = grounded && stoodSince(atTick, reported)
                                ? newY - BedrockFeet.fromEyes(reported.getY()) : 0;
                        boolean stays = easing.levelAgain(rise, atTick);
                        left = stays && rise > 0;
                        double depth = !grounded && swimming() ? easing.agreedDepth(
                                newY - BedrockFeet.fromEyes(reported.getY()), atTick) : 0;
                        if (!left && (stays ? easing.begin(aside.x(), rise, aside.z())
                                : easing.glide(aside.x(), depth, aside.z()))) {
                            correctionsEased++;
                            if (inStep && !grounded && mayRegainSpeed()) {
                                Vector3f went = handshake.reportedDeltaAt(atTick);
                                if (went != null) {
                                    easing.pushing(EasedCorrection.lostInTheAir(dx, dz,
                                            went.getX(), went.getZ(), handshake.ticksSince(atTick)));
                                }
                            }
                        }
                    }
                    if (!left) {
                        return;
                    }
                }
                if (!stopped && beingLaunched()) {
                    // The plate threw them and the backend applied it first. See LAUNCH_SETTLE_MILLIS.
                    correctionsMidLaunch++;
                    return;
                }
                long since = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastCorrectionAt);
                if (lastCorrectionAt != 0 && since < MIN_CORRECTION_INTERVAL_MILLIS) {
                    correctionsTooSoon++;
                    return;
                }
                correctionsObeyed++;
                if (stoppedX) {
                    replayX = 0;
                }
                if (stoppedZ) {
                    replayZ = 0;
                }
            }
            lastCorrectionAt = System.nanoTime();
            detail = String.format(
                    "put the Java client where the backend has them (%s): (%.2f, %.2f, %.2f) rather"
                            + " than (%.2f, %.2f, %.2f), %.1f blocks apart at tick %s (tolerance"
                            + " %.1f at %.2f blocks a tick, %s), replaying (%.2f, %.2f, %.2f) of"
                            + " movement since",
                    why, newX + replayX, newY + replayY, newZ + replayZ, x, y, z, apart,
                    atTick == null ? "now" : atTick, tolerance, scalingSpeed(dx, dy, dz),
                    Math.sqrt(dx * dx + dy * dy + dz * dz) > 0 ? "the backend's" : "the client's",
                    replayX, replayY, replayZ);
            brokenGround.clear();
            easing.cancel();
            launchMatch.forget();
            x = newX + replayX;
            y = newY + replayY;
            z = newZ + replayZ;
            if (yawDegrees != null) {
                yaw = yawDegrees;
            }
            if (pitchDegrees != null) {
                pitch = pitchDegrees;
            }
            int teleportId = nextTeleportId();
            try {
                channel.write(encoder.positionAndLook(
                        teleportId, x, y, z, dx, dy, dz, yaw, pitch, 0));
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not put the Java client where the backend has them: " + exception);
                return;
            }
            pendingTeleportId = teleportId;
            teleportSentAt = System.nanoTime();
            traceTeleport("sent " + teleportId + " (" + why + ")");
            // The next input tick is measured from here, not from where the client used to be, and
            // it tells the backend the teleport landed rather than that the player leapt.
            //
            // And that is the *next* tick, not an extra one sent now. The count of these packets is
            // the clock the backend runs the player's physics on, so an input tick sent outside the
            // client's own tick runs that clock fast - and it does so precisely when corrections are
            // firing, which is exactly when the two simulations most need to agree about how much
            // time has passed. A launch plate that produced four corrections in a second was a
            // second in which the backend was handed twenty-four ticks. A real Bedrock client
            // answers a correction on its next ordinary tick and sends nothing in between, which is
            // what the latched HANDLE_TELEPORT now does: it rides the next tick_end, at most fifty
            // milliseconds away.
            handshake.resettle(x, y + BEDROCK_EYE_HEIGHT, z);
        }
        // The backend sends the new place's columns within a tick or two of a teleport like this
        // one, so the centre has to be there before they are. A 2,900-block teleport into TNT Run's
        // arena arrived with all its terrain and the client threw every column of it away.
        keepChunkCentre();
        logRepositionOccasionally(detail);
    }

    /**
     * Says a reposition happened, at most once every few seconds.
     *
     * <p>Once a session is too little - a correction that keeps firing is exactly the thing worth
     * seeing, and the first one says nothing about that - and every one is thousands of lines.
     */
    private void logRepositionOccasionally(String detail) {
        long now = System.nanoTime();
        synchronized (positionLock) {
            if (lastRepositionLoggedAt != 0
                    && TimeUnit.NANOSECONDS.toMillis(now - lastRepositionLoggedAt)
                            < REPOSITION_LOG_INTERVAL_MILLIS) {
                return;
            }
            lastRepositionLoggedAt = now;
        }
        safeLog("EndlinkJava " + detail);
    }

    /** Traces the first few teleport ids, sent and confirmed. Called under {@link #positionLock}. */
    private void traceTeleport(String detail) {
        if (teleportTraces >= MAX_TELEPORT_TRACES) {
            return;
        }
        teleportTraces++;
        safeLog("EndlinkJava teleport " + detail);
    }

    /** Teleport ids run upwards from one and wrap, because zero means none is outstanding. */
    private int nextTeleportId() {
        lastTeleportId = lastTeleportId == Integer.MAX_VALUE ? 1 : lastTeleportId + 1;
        return lastTeleportId;
    }

    private static double clampVelocity(double value) {
        if (!Double.isFinite(value)) {
            return 0;
        }
        return Math.max(-MAX_VELOCITY_BLOCKS_PER_TICK, Math.min(MAX_VELOCITY_BLOCKS_PER_TICK, value));
    }

    private static double square(double value) {
        return value * value;
    }

    /**
     * A diagnostic knob read from a system property, so a live server can be retuned without a
     * rebuild. A value that is missing, unreadable or not positive leaves the default in place.
     */
    private static double positiveProperty(String name, double fallback) {
        String configured = System.getProperty(name);
        if (configured == null) {
            return fallback;
        }
        try {
            double value = Double.parseDouble(configured.trim());
            return value > 0 && Double.isFinite(value) ? value : fallback;
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    /**
     * A whole Bedrock container at once.
     *
     * <p>Three kinds arrive here. The containers that make up the player's own inventory - the
     * carried slots, the armour and the off hand - are written into the player window. The contents
     * of a container the backend has just opened are what say how big it is, so they are what
     * actually opens the Java window. The contents of one already open are written into it. Anything
     * else is a window this does not model, and writing one into the player's inventory would put
     * its contents in their pack.
     */
    private void onInventoryContent(InventoryContentPacket packet) {
        List<ItemData> contents = packet.getContents();
        if (contents == null || contents.isEmpty()) {
            return;
        }
        if (!containerIsThePlayers(packet.getContainerId())) {
            onBackendContainerContent(packet.getContainerId(), contents);
            return;
        }
        synchronized (bedrockLock) {
            for (int index = 0; index < contents.size(); index++) {
                OptionalInt javaSlot = BedrockInventory.javaSlot(packet.getContainerId(), index);
                if (javaSlot.isEmpty()) {
                    continue;
                }
                ItemData item = contents.get(index);
                noteUntranslatedItem(item);
                inventory.set(javaSlot.getAsInt(), item);
            }
            takePredictedInventoryChange();
        }
        // Sent whether or not anything changed on this side. Suppressing it when the backend says
        // what it said before is only sound if the client believes what this side believes, and a
        // Java client predicts its own inventory continuously - so the two can differ at any moment,
        // with nothing in this packet to say so. The hub restoring a fired arrow a second later is
        // exactly that case: identical to what it sent before, and the one thing the client needs.
        sendOpenWindows();
    }

    /**
     * The backend opening a chest, a barrel or anything else in front of the player.
     *
     * <p>Nothing is shown yet. {@code ContainerOpenPacket} says what sort of container it is and
     * never how many slots it has - a chest and a double chest are both {@code CONTAINER} - and Java
     * has a different menu per size, whose size the client draws exactly. So the window is opened by
     * the contents that follow, which is the only statement of the size on the wire and arrives in
     * the very next packet.
     */
    private void writeCompassTarget() {
        Vector3i spawn = hud.worldSpawn();
        synchronized (bedrockLock) {
            if (!joined || spawn == null) {
                return;
            }
        }
        try {
            channel.write(encoder.setDefaultSpawnPosition(BedrockHud.COMPASS_DIMENSION,
                    spawn.getX(), spawn.getY(), spawn.getZ(), 0, 0));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the compass target: " + exception);
        }
    }

    private void onBackendItemCooldown(String category, int ticks) {
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
        }
        Optional<String> group = BedrockHud.cooldownGroup(category);
        if (group.isEmpty()) {
            logOnce("cooldown " + category, "was sent an item cooldown it does not draw: " + category);
            return;
        }
        try {
            channel.write(encoder.cooldown(group.get(), ticks));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver an item cooldown: " + exception);
        }
    }

    private void onBackendContainerOpen(ContainerOpenPacket packet) {
        int containerId = packet.getId();
        if (containerId < ContainerId.FIRST || containerId > ContainerId.LAST) {
            // The player's own window, which is always open, or an id that names no container.
            return;
        }
        // One line per kind per session. A container of a kind this side has no case for is drawn
        // by nothing and refused by nothing - it waits for contents that a crafting table, an anvil
        // and an enchanting table all never send - so without this the only symptom is a block a
        // player clicks and nothing happens.
        logOnce("container kind " + packet.getType(),
                "was shown a backend container of kind " + packet.getType());
        if (packet.getType() == ContainerType.INVENTORY) {
            boolean closedMeanwhile;
            synchronized (bedrockLock) {
                closedMeanwhile = !backendInventoryOpen;
                backendInventoryWindowId = closedMeanwhile ? ContainerId.INVENTORY : containerId;
            }
            if (closedMeanwhile) {
                closeBackendInventory(containerId);
            }
            return;
        }
        synchronized (bedrockLock) {
            if (openWindow != null && openWindow.bedrockContainerId() == containerId
                    && openWindow.combiner() != null
                    && openWindow.combiner().craft() == BedrockContainerWindow.Craft.TRADE) {
                return;
            }
            if (openWindow != null && openWindow.bedrockContainerId() == containerId
                    && openWindow.mount() != null) {
                return;
            }
        }
        // Whatever was open has been replaced. The backend opened this one itself, so it is not
        // told about the old one: it is the one that closed it.
        closeContainerWindow(false);
        if (packet.getType() == ContainerType.WORKBENCH) {
            openWorkbenchWindow(containerId);
            return;
        }
        if (packet.getType() == ContainerType.STONECUTTER) {
            openStonecutterWindow(containerId);
            return;
        }
        if (packet.getType() == ContainerType.HORSE) {
            return;
        }
        synchronized (bedrockLock) {
            if (packet.getType() == ContainerType.BEACON) {
                beaconAt = packet.getBlockPosition();
            }
            pendingContainer = new PendingContainer(containerId, packet.getType(),
                    chestlikeAt(packet.getBlockPosition()),
                    containerEntityNameLocked(packet.getUniqueEntityId()),
                    containerBlockName(packet.getBlockPosition()), System.nanoTime());
        }
        int fixedSize = stationSize(packet.getType());
        if (fixedSize > 0) {
            java.util.concurrent.CompletableFuture.delayedExecutor(
                    STATION_OPEN_GRACE_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS).execute(
                    () -> openStationWithoutContents(containerId, fixedSize));
        }
    }

    private static final long STATION_OPEN_GRACE_MILLIS = 200;

    private String containerEntityNameLocked(long uniqueEntityId) {
        BedrockEntityTracker.Tracked holder = entities.byUniqueId(uniqueEntityId);
        return holder == null ? null : holder.appearance().name();
    }

    private String containerBlockName(Vector3i at) {
        return at == null ? "" : liveBlockEntities.tag(at.getX(), at.getY(), at.getZ())
                .map(tag -> tag.getString("CustomName", "")).orElse("");
    }

    private void openStationWithoutContents(int containerId, int size) {
        synchronized (bedrockLock) {
            PendingContainer pending = pendingContainer;
            if (pending == null || pending.bedrockContainerId() != containerId) {
                return;
            }
        }
        onBackendContainerContent(containerId,
                new ArrayList<>(Collections.nCopies(size, ItemData.AIR)));
    }

    private static int stationSize(ContainerType type) {
        if (type == null) {
            return 0;
        }
        return switch (type) {
            case ANVIL, GRINDSTONE, CARTOGRAPHY -> 3;
            case LOOM -> 4;
            case ENCHANTMENT -> 2;
            default -> 0;
        };
    }

    /**
     * A crafting table, which is the one container opened without waiting for its contents.
     *
     * <p>Its grid is not a container the backend ever sends the contents of - it lives in the UI
     * container beside the player's own 2x2 - so there is no packet after the open to wait for, and
     * waiting for one is a crafting table that never appears. See
     * {@link BedrockContainerWindow#openWorkbench}.
     */
    private void openWorkbenchWindow(int containerId) {
        BedrockContainerWindow window;
        synchronized (bedrockLock) {
            Optional<BedrockContainerWindow> opened = BedrockContainerWindow.openWorkbench(
                    containerId, javaWindowIdFor(containerId), facts, inventory);
            if (opened.isEmpty()) {
                window = null;
            } else {
                window = opened.get();
                openWindow = window;
                pendingContainer = null;
            }
        }
        if (window == null) {
            logUnhandled("a crafting table the generated facts name no menu for");
            refuseBackendContainer(containerId, ContainerType.WORKBENCH);
            return;
        }
        showContainerWindow(window, true);
    }

    private void requestMaps() {
        synchronized (bedrockLock) {
            if (!joined || !frontend.isOpen()) {
                return;
            }
        }
        for (BedrockPacket request : inventory.maps().requests()) {
            frontend.sendToProxy(request);
        }
    }

    private void onBackendMap(org.cloudburstmc.protocol.bedrock.packet.ClientboundMapItemDataPacket packet) {
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
        }
        int mapId = inventory.maps().javaId(packet.getUniqueMapId());
        Byte scale = packet.getScale();
        try {
            channel.write(encoder.mapItemData(mapId, scale == null ? 0 : scale, packet.isLocked(),
                    BedrockMaps.icons(packet), inventory.maps().patch(packet)));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a map: " + exception);
        }
    }

    private void openStonecutterWindow(int containerId) {
        BedrockContainerWindow window;
        synchronized (bedrockLock) {
            window = BedrockContainerWindow.openStonecutter(
                    containerId, javaWindowIdFor(containerId), facts, inventory).orElse(null);
            if (window != null) {
                openWindow = window;
                pendingContainer = null;
            }
        }
        if (window == null) {
            refuseBackendContainer(containerId, ContainerType.STONECUTTER);
            return;
        }
        showContainerWindow(window, true);
    }

    private void onBackendTrade(org.cloudburstmc.protocol.bedrock.packet.UpdateTradePacket packet) {
        int containerId = packet.getContainerId();
        String name = packet.getDisplayName();
        boolean wandering = name != null && name.contains("wandering_trader");
        BedrockTrading.Offers offers = trading.read(packet.getOffers(), packet.getTradeTier(), wandering);
        logOnce("trade offers", "was sent trade data with keys "
                + (packet.getOffers() == null ? "none" : packet.getOffers().keySet().toString())
                + ", of which " + offers.offers().size() + " offers are drawn");
        BedrockContainerWindow window = null;
        synchronized (bedrockLock) {
            BedrockContainerWindow open = openWindow;
            if (open != null && open.bedrockContainerId() == containerId && open.combiner() != null
                    && open.combiner().craft() == BedrockContainerWindow.Craft.TRADE) {
                window = open;
            }
        }
        boolean opened = window == null;
        if (opened) {
            closeContainerWindow(false);
            synchronized (bedrockLock) {
                window = BedrockContainerWindow.openMerchant(containerId, javaWindowIdFor(containerId),
                        packet.getContainerType(), packet.isNewTradingUi(), BedrockTrading.title(name),
                        facts, inventory).orElse(null);
                if (window != null) {
                    openWindow = window;
                    pendingContainer = null;
                }
            }
        }
        if (window == null) {
            refuseBackendContainer(containerId, packet.getContainerType());
            return;
        }
        synchronized (bedrockLock) {
            window.offers(offers);
        }
        showContainerWindow(window, opened);
        sendMerchantOffers(window);
    }

    private void sendMerchantOffers(BedrockContainerWindow window) {
        List<Java776ClientboundEncoder.MerchantEntry> entries = new ArrayList<>();
        BedrockTrading.Offers offers;
        synchronized (bedrockLock) {
            if (!joined || openWindow != window) {
                return;
            }
            offers = window.offers();
            for (BedrockTrading.Offer offer : offers.offers()) {
                ItemStack costA = inventory.translateForDisplay(offer.buyA()).orElse(null);
                ItemStack result = inventory.translateForDisplay(offer.sell()).orElse(null);
                if (costA == null || result == null) {
                    continue;
                }
                entries.add(new Java776ClientboundEncoder.MerchantEntry(costA,
                        inventory.translateForDisplay(offer.buyB()).orElse(null), result,
                        offer.uses(), offer.maxUses(), offer.experience()));
            }
        }
        try {
            channel.write(encoder.merchantOffers(window.javaWindowId(), entries, offers.level(),
                    offers.experience(), !offers.wandering(), !offers.wandering()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the trades: " + exception);
        }
    }

    private void onJavaSelectTrade(int index) {
        synchronized (bedrockLock) {
            BedrockContainerWindow open = openWindow;
            if (open == null || open.combiner() == null
                    || open.combiner().craft() != BedrockContainerWindow.Craft.TRADE
                    || index >= open.offers().offers().size()) {
                return;
            }
            open.select(index);
            pendingTradeSelection = index;
            itemRequestsMovedSomething = true;
        }
        driveItemRequests();
    }

    private void planTradeSelectionLocked(int index) {
        BedrockContainerWindow open = openWindow;
        if (open == null || index >= open.offers().offers().size()) {
            return;
        }
        ItemData[] slots = new ItemData[open.slotCount()];
        for (int slot = 0; slot < slots.length; slot++) {
            slots[slot] = open.rawItem(slot);
        }
        slots[BedrockTrading.RESULT] = null;
        List<List<WindowClickPlan.Move>> batches = new ArrayList<>();
        for (WindowClickPlan.Move move
                : BedrockTrading.selectionMoves(slots, open.offers().offers().get(index))) {
            batches.add(List.of(move));
        }
        currentWindow = open;
        currentMoves = batches;
        currentMove = 0;
    }

    private void sendStationRecipes() {
        BedrockStationRecipes read;
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
            read = stationRecipes;
            if (!stationRecipesSent && read.cuts().isEmpty() && read.smithing().isEmpty()) {
                return;
            }
            stationRecipesSent = true;
        }
        try {
            Map<String, int[]> sets = new LinkedHashMap<>(read.propertySets(inventory::translate));
            sets.putAll(CookingInputs.sets(facts::itemId));
            channel.write(encoder.updateRecipes(sets, read.entries(inventory::translate)));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the stonecutter and smithing recipes: " + exception);
        }
    }

    /**
     * The contents of a container that is not part of the player's own inventory.
     *
     * <p>This is where a chest is actually opened: the size decides the Java menu, and the menu is
     * what {@code open_screen} names.
     */
    private void onBackendContainerContent(int containerId, List<ItemData> contents) {
        BedrockContainerWindow window;
        boolean unmodelled = false;
        boolean newlyOpened = false;
        ContainerType pendingType = null;
        synchronized (bedrockLock) {
            PendingContainer pending = pendingContainer;
            BedrockContainerWindow open = openWindow;
            if (open != null && open.bedrockContainerId() == containerId) {
                fillContainerLocked(open, contents);
                window = open;
            } else if (pending != null && pending.bedrockContainerId() == containerId) {
                pendingContainer = null;
                pendingType = pending.type();
                BedrockScreen screen = pending.type() == ContainerType.CONTAINER
                        ? content.screen(pending.title(), contents.size()) : null;
                Optional<BedrockContainerWindow> opened = screen != null
                        ? BedrockContainerWindow.openScreen(containerId, javaWindowIdFor(containerId),
                                pending.type(), screen, !servedPackMissing, facts, inventory)
                        : BedrockContainerWindow.open(
                                containerId, javaWindowIdFor(containerId), pending.type(),
                                contents.size(), pending.block(), pending.blockName(), facts, inventory);
                if (opened.isEmpty()) {
                    unmodelled = true;
                    window = null;
                } else {
                    window = opened.get();
                    openWindow = window;
                    newlyOpened = true;
                    fillContainerLocked(window, contents);
                }
            } else {
                window = null;
            }
        }
        if (unmodelled) {
            // A brewing stand, a smithing table, a merchant: a window whose slots each mean
            // something, laid out differently on the two editions and with no slot mapping worked
            // out yet. Drawing it as a chest would let the player put an item into a slot that means
            // something else, so it is refused outright - and the backend is told, or it would go on
            // believing the player has it open.
            logOnce("backend container kind " + pendingType, describeRefusedContainer(
                    pendingType, contents));
            refuseBackendContainer(containerId, pendingType);
            return;
        }
        if (window == null) {
            synchronized (bedrockLock) {
                horseScreen.contents(containerId, contents);
            }
            if (!openHorseWindow()) {
                logUnhandled("backend container " + containerId);
            }
            return;
        }
        // Only a window that was not there already is opened. Sending Open Screen again for one on
        // the screen tears the client menu down and builds a new one, losing whatever the player is
        // holding on the cursor.
        showContainerWindow(window, newlyOpened);
    }

    /**
     * Writes a whole container's contents, which is what a backend sends when it opens one.
     *
     * <p>The list is in the container's own order, which is not the order the Java menu draws its
     * slots in: an anvil sends its two inputs and its result where Java wants input, additional,
     * result, and a loom sends banner, dye and pattern where Java wants the same three followed by
     * a slot the backend never states. So each entry is placed by the layout rather than by its
     * index. See {@link BedrockContainerWindow.Address}.
     */
    /**
     * What a refused container held, said once per kind.
     *
     * <p>The two things a refused kind needs before it can be drawn are how many slots the backend
     * states and which of them is which, and this line carries both: a run of identifiers in the
     * container's own order, which is the order an {@code InventoryContentPacket} carries. Put a
     * different item in each slot with the backend's own command and this line reads the layout
     * straight off - which is the whole of what is still missing for a brewing stand and a smithing
     * table, and is otherwise a session with a real client and a packet capture.
     *
     * <p>Bounded and named rather than dumped: the identifier and the count are what decide a
     * layout, and the rest of an item is somebody's lore.
     */
    private static String describeRefusedContainer(ContainerType type, List<ItemData> contents) {
        StringBuilder line = new StringBuilder("was shown a backend container it will not draw: ")
                .append(type).append(" of ").append(contents.size()).append(", holding");
        for (int index = 0; index < contents.size() && index < MAX_DESCRIBED_CONTAINER_SLOTS; index++) {
            ItemData item = contents.get(index);
            line.append(' ').append(index).append('=');
            if (item == null || item.isNull() || item.getCount() <= 0) {
                line.append("empty");
                continue;
            }
            line.append(item.getDefinition() == null ? "?" : item.getDefinition().getIdentifier())
                    .append('x').append(item.getCount());
        }
        return line.toString();
    }

    /** How many of a refused container's slots are named, which is more than any of them has. */
    private static final int MAX_DESCRIBED_CONTAINER_SLOTS = 16;

    private void fillContainerLocked(BedrockContainerWindow window, List<ItemData> contents) {
        for (int slot = 0; slot < window.size(); slot++) {
            window.set(slot, null);
        }
        for (int index = 0; index < contents.size(); index++) {
            OptionalInt windowSlot = window.windowSlotOfContentIndex(index);
            if (windowSlot.isEmpty()) {
                continue;
            }
            ItemData item = contents.get(index);
            noteUntranslatedItem(item);
            window.set(windowSlot.getAsInt(), item);
        }
    }

    /**
     * The Java container id for a Bedrock one.
     *
     * <p>Java refuses container zero for anything but the player's own window, and Bedrock's ids run
     * from one, so the backend's own id is used unchanged wherever it can be - which makes every log
     * line about a window name the same number on both sides.
     */
    private static int javaWindowIdFor(int bedrockContainerId) {
        return bedrockContainerId > 0 && bedrockContainerId <= 100 ? bedrockContainerId : 100;
    }

    /** Puts the window on the client's screen and fills it. */
    private void showContainerWindow(BedrockContainerWindow window, boolean open) {
        List<ItemStack> contents;
        ItemStack carried;
        synchronized (bedrockLock) {
            if (!joined || openWindow != window) {
                return;
            }
            refreshCraftingResultLocked();
            contents = window.contents();
            carried = inventory.cursorStack();
        }
        try {
            if (open && window.mount() != null) {
                channel.write(encoder.mountScreenOpen(
                        window.javaWindowId(), window.mount().columns(), window.mount().entityId()));
            } else if (open) {
                channel.write(encoder.openScreen(
                        window.javaWindowId(), window.menuId(), window.title()));
            }
            channel.write(encoder.containerSetContent(
                    window.javaWindowId(), inventoryStateId(), contents, carried));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not open a container window: " + exception);
        }
        if (open) {
            sendOpeningWindowData(window);
        }
    }

    /**
     * One of the open window's own numbers: a furnace's fire, an anvil's cost, a beacon's level.
     *
     * <p>A Java client draws every one of these from the menu's own little array of shorts and draws
     * <em>nothing</em> where it has not been told - so a furnace that really was smelting showed a
     * cold fire and a motionless arrow, and a beacon with a payment in it kept its buttons grey.
     * Both editions number these their own way, which is the same shape of problem as the slots and
     * is answered by the same kind of table: {@link BedrockContainerWindow.WindowData}.
     *
     * <p>A property this side has no Java home for is named once and dropped, rather than written
     * into whatever Java property happens to share its number - which would be a fire gauge fed by a
     * fuel counter.
     */
    private void onBackendContainerData(ContainerSetDataPacket packet) {
        int windowId;
        int javaProperty;
        synchronized (bedrockLock) {
            BedrockContainerWindow open = openWindow;
            if (open == null || open.bedrockContainerId() != (packet.getWindowId() & 0xff)) {
                return;
            }
            OptionalInt java = open.data().javaProperty(packet.getProperty());
            if (java.isEmpty()) {
                // The list of what to map next, and the only thing that says a backend really sends
                // it. Named per kind and per property rather than per packet: a furnace sends these
                // every tick it burns.
                logOnce("container data " + open.type() + " " + packet.getProperty(),
                        "was sent a " + open.type() + " window number it does not draw: property "
                                + packet.getProperty() + " = " + packet.getValue());
                return;
            }
            windowId = open.javaWindowId();
            javaProperty = java.getAsInt();
        }
        sendWindowData(windowId, javaProperty, packet.getValue());
    }

    /** One window number, which is one small packet and never worth batching. */
    private void sendWindowData(int windowId, int property, int value) {
        try {
            channel.write(encoder.containerSetData(windowId, property, value));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a container property: " + exception);
        }
    }

    /**
     * The numbers a window needs that the backend never sends.
     *
     * <p>One so far, and it is the one that decides whether a furnace's arrow moves at all: Java
     * divides how far a smelt has got by how long it takes, and Bedrock never states the second
     * because its own client knows it. See {@link BedrockContainerWindow.WindowData}.
     */
    private void sendOpeningWindowData(BedrockContainerWindow window) {
        int[] pairs = window.data().onOpen();
        for (int index = 0; index + 1 < pairs.length; index += 2) {
            sendWindowData(window.javaWindowId(), pairs[index], pairs[index + 1]);
        }
        if (window.type() == ContainerType.BEACON) {
            sendBeaconData(window.javaWindowId());
        }
    }

    private void sendBeaconData(int windowId) {
        Vector3i at;
        synchronized (bedrockLock) {
            at = beaconAt;
        }
        if (at == null) {
            return;
        }
        java.util.Set<Integer> bases = BedrockMenuCraft.beaconBases(blockMapping);
        int levels = BedrockMenuCraft.beaconLevels((x, y, z) -> bases.contains(javaStateAt(x, y, z)),
                at.getX(), at.getY(), at.getZ());
        int[] data = BedrockMenuCraft.beaconData(levels,
                liveBlockEntities.tag(at.getX(), at.getY(), at.getZ()).orElse(null));
        for (int property = 0; property < data.length; property++) {
            sendWindowData(windowId, property, data[property]);
        }
    }

    private void onJavaSetBeacon(Java776Packets.SetBeacon beacon) {
        BedrockPacket request;
        synchronized (bedrockLock) {
            BedrockContainerWindow open = openWindow;
            if (open == null || open.type() != ContainerType.BEACON) {
                return;
            }
            ItemData payment = open.rawItem(0);
            if (!isHeld(payment)) {
                return;
            }
            ItemStackRequestSlotData from = addressLocked(open, 0, payment);
            if (from == null) {
                return;
            }
            int requestId = nextItemRequestId;
            nextItemRequestId -= 2;
            outstandingRequestId = requestId;
            outstandingUndo = new ItemRequestUndo(open, List.of(new PositionBefore(0, payment)));
            itemRequestSentAt = System.nanoTime();
            itemRequestsMovedSomething = true;
            open.set(0, payment.getCount() <= 1 ? null
                    : payment.toBuilder().count(payment.getCount() - 1).build());
            request = BedrockItemActions.request(requestId,
                    new org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.BeaconPaymentAction(
                            BedrockMenuCraft.bedrockEffect(beacon.primary()),
                            BedrockMenuCraft.bedrockEffect(beacon.secondary())),
                    new org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.DestroyAction(1, from));
        }
        notePredictedInventoryChange();
        frontend.sendToProxy(request);
    }

    /** Tells the backend a container it opened is closed, which is what a client that will not draw it owes. */
    private void refuseBackendContainer(int bedrockContainerId, ContainerType type) {
        if (!frontend.isOpen()) {
            return;
        }
        ContainerClosePacket closed = new ContainerClosePacket();
        closed.setId((byte) bedrockContainerId);
        closed.setServerInitiated(false);
        closed.setType(type == null ? ContainerType.NONE : type);
        frontend.sendToProxy(closed);
    }

    /**
     * The backend closing a container.
     *
     * <p>A backend closes a window for its own reasons - the player walked away from the chest, or
     * the block was broken - and a Java client that is not told goes on drawing it over a window
     * nothing will answer for.
     */
    private void onBackendContainerClose(ContainerClosePacket packet) {
        int containerId = packet.getId();
        synchronized (bedrockLock) {
            if (containerId != ContainerId.INVENTORY && containerId == backendInventoryWindowId) {
                backendInventoryWindowId = ContainerId.INVENTORY;
                backendInventoryOpen = false;
                return;
            }
            PendingContainer pending = pendingContainer;
            if (pending != null && pending.bedrockContainerId() == containerId) {
                // Closed before its contents ever arrived, so nothing was ever drawn.
                pendingContainer = null;
                return;
            }
            BedrockContainerWindow open = openWindow;
            if (open == null || open.bedrockContainerId() != containerId) {
                return;
            }
        }
        closeContainerWindow(false);
    }

    /**
     * Takes the open container window off the client's screen.
     *
     * @param tellTheBackend whether the backend should be told, which is true only when this side is
     *                       the one closing it
     */
    private void closeContainerWindow(boolean tellTheBackend) {
        BedrockContainerWindow closing;
        synchronized (bedrockLock) {
            closing = openWindow;
            openWindow = null;
            pendingContainer = null;
            if (closing != null) {
                // Every plan still to run was worked out inside a window that is no longer there.
                abandonItemRequestsLocked();
                inventory.holdOnCursor(null);
                typedItemName = "";
                enchantOptions = List.of();
                pendingTradeSelection = -1;
            }
        }
        if (closing == null) {
            return;
        }
        if (tellTheBackend) {
            refuseBackendContainer(closing.bedrockContainerId(), closing.type());
        }
        try {
            channel.write(encoder.containerClose(closing.javaWindowId()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not close a container window: " + exception);
        }
        sendWholeInventory();
    }

    /** One changed slot, which is one packet rather than a rebuild of the whole window. */
    private void onInventorySlot(InventorySlotPacket packet) {
        if (!containerIsThePlayers(packet.getContainerId())) {
            onBackendContainerSlot(packet);
            return;
        }
        OptionalInt javaSlot = BedrockInventory.javaSlot(packet.getContainerId(), packet.getSlot());
        if (javaSlot.isEmpty()) {
            return;
        }
        ItemStack item;
        int slot = javaSlot.getAsInt();
        synchronized (bedrockLock) {
            noteUntranslatedItem(packet.getItem());
            inventory.set(slot, packet.getItem());
            boolean predicted = takePredictedInventoryChange();
            if (!joined) {
                return;
            }
            // A square of the grid changing changes the result slot too, and one slot cannot carry
            // two.
            if (predicted || openWindow != null || refreshCraftingResultLocked()) {
                // One slot cannot repair a guess the client made about a different one, and there is
                // nothing here that says which slot that was. The whole window says all of them -
                // and while a container is open the same slot has a different number in it.
                sendOpenWindowsLocked();
                return;
            }
            item = inventory.contents().get(slot);
        }
        // As above: sent whether or not it differs from what this side already held.
        try {
            channel.write(encoder.containerSetSlot(PLAYER_WINDOW, inventoryStateId(), slot, item));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver an inventory slot: " + exception);
        }
    }

    /** One changed slot of the container the backend has open in front of the player. */
    private void onBackendContainerSlot(InventorySlotPacket packet) {
        ItemStack item;
        int windowId;
        int slot = packet.getSlot();
        synchronized (bedrockLock) {
            BedrockContainerWindow open = openWindow;
            if (open == null || open.bedrockContainerId() != packet.getContainerId()) {
                logUnhandled("backend container " + packet.getContainerId());
                return;
            }
            // The slot is the container's own index, which is the Java menu's only for a chest.
            OptionalInt drawnAt = open.windowSlotOfContentIndex(slot);
            if (drawnAt.isEmpty()) {
                return;
            }
            slot = drawnAt.getAsInt();
            noteUntranslatedItem(packet.getItem());
            open.set(slot, packet.getItem());
            takePredictedInventoryChange();
            if (!joined) {
                return;
            }
            windowId = open.javaWindowId();
            item = open.contents().get(slot);
        }
        try {
            channel.write(encoder.containerSetSlot(windowId, inventoryStateId(), slot, item));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a container slot: " + exception);
        }
    }

    /**
     * Notes that the Java client has just changed its own inventory without being told to.
     *
     * <p>Dropping, using and clicking are all predicted locally by a Java client, so after any of
     * them the client's view and this side's can differ without either having changed since they
     * last agreed. The backend's next word about the inventory settles it, whatever that word is.
     */
    private void notePredictedInventoryChange() {
        synchronized (bedrockLock) {
            clientPredictedInventoryAt = System.nanoTime();
        }
    }

    /** Whether a prediction is outstanding, clearing it. Called with {@link #bedrockLock} held. */
    private boolean takePredictedInventoryChange() {
        boolean predicted = clientPredictedInventoryAt != 0;
        clientPredictedInventoryAt = 0;
        return predicted;
    }

    /**
     * Corrects a prediction the backend never answered.
     *
     * <p>Every backend seen so far answers, so this is the safety net rather than the mechanism: a
     * client left holding an uncorrected guess believes items it still owns are gone, and no later
     * packet would put that right on its own.
     */
    private void settlePredictedInventory() {
        boolean stalled = false;
        synchronized (bedrockLock) {
            if (outstandingRequestId != NO_ITEM_REQUEST
                    && TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - itemRequestSentAt)
                            >= ITEM_REQUEST_DEADLINE_MILLIS) {
                // A backend that never answered. Everything after this move was planned inside a
                // window it was going to produce, so the whole plan goes and the client is corrected.
                logOnce("item request unanswered",
                        "had an inventory move the backend never answered");
                outstandingRequestId = NO_ITEM_REQUEST;
                undoLocked();
                abandonItemRequestsLocked();
                stalled = true;
            }
            if (!stalled) {
                if (clientPredictedInventoryAt == 0
                        || TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - clientPredictedInventoryAt)
                                < PREDICTED_INVENTORY_DEADLINE_MILLIS) {
                    return;
                }
                clientPredictedInventoryAt = 0;
            }
            sendOpenWindowsLocked();
        }
    }

    /**
     * The backend changing a slot by transaction rather than by container packet.
     *
     * <p>This is a third way a backend can change the player's inventory, and the one that had been
     * missed. The hub hands out its kit this way and puts a spent arrow back this way:
     *
     * <pre>
     * InventoryTransaction(clientbound) type=NORMAL actions=2
     *   source=CONTAINER container=0 slot=8 from=empty to=minecraft:arrow x1 netId=1156
     *   source=CREATIVE  container=-1 slot=1 from=minecraft:arrow x1 to=empty
     * </pre>
     *
     * <p>A Java player who fired the hub's bow therefore never got their arrow back and could not
     * fire again, because a Java client will not draw a bow it believes it has no arrow for - while
     * the Bedrock client beside them was handed one straight away.
     *
     * <p>Only the actions naming one of the player's own containers are read. The other side of the
     * pair - {@code CREATIVE} here, {@code WORLD_INTERACTION} for a drop - is where the item came
     * from or went to, which is not a slot of any window this draws.
     */
    private void onBackendTransaction(InventoryTransactionPacket transaction) {
        boolean touched = false;
        synchronized (bedrockLock) {
            for (InventoryActionData action : transaction.getActions()) {
                InventorySource source = action.getSource();
                if (source == null || source.getType() != InventorySource.Type.CONTAINER) {
                    continue;
                }
                OptionalInt javaSlot =
                        BedrockInventory.javaSlot(source.getContainerId(), action.getSlot());
                if (javaSlot.isEmpty()) {
                    continue;
                }
                noteUntranslatedItem(action.getToItem());
                inventory.set(javaSlot.getAsInt(), action.getToItem());
                touched = true;
            }
            if (touched) {
                takePredictedInventoryChange();
            }
        }
        if (touched) {
            // Sent whether or not it differs from what this side held, for the same reason every
            // other inventory answer is: it is the client's belief that has moved, not ours.
            sendOpenWindows();
        }
    }

    private static boolean containerIsThePlayers(int containerId) {
        return containerId == ContainerId.INVENTORY
                || containerId == ContainerId.ARMOR
                || containerId == ContainerId.OFFHAND;
    }

    /** Sends the whole player window, which is what a Java client wants after a bulk change. */
    private void sendWholeInventory() {
        List<ItemStack> contents;
        ItemStack carried;
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
            refreshCraftingResultLocked();
            contents = inventory.contents();
            carried = inventory.cursorStack();
        }
        writeWindow(PLAYER_WINDOW, contents, carried);
        notePlaceholderItems();
    }

    /**
     * Sends every window the client has open, which is the player's own and at most one other.
     *
     * <p>Both, always, because they overlap: a container window draws the player's pack and hotbar
     * under its own slots, so a change to one of those slots is a change to both windows, and the
     * player's own window has to be right for the moment the container closes.
     */
    private void sendOpenWindows() {
        List<ItemStack> contents;
        ItemStack carried;
        BedrockContainerWindow open;
        List<ItemStack> containerContents = null;
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
            // The result slot is not a slot anything is put into: it is worked out from the grid,
            // and this is the moment before every window is sent.
            refreshCraftingResultLocked();
            contents = inventory.contents();
            carried = inventory.cursorStack();
            open = openWindow;
            if (open != null) {
                containerContents = open.contents();
            }
        }
        writeWindow(PLAYER_WINDOW, contents, carried);
        if (open != null) {
            writeWindow(open.javaWindowId(), containerContents, carried);
        }
    }

    /** The same, for callers already holding {@link #bedrockLock}. */
    private void sendOpenWindowsLocked() {
        if (!joined) {
            return;
        }
        refreshCraftingResultLocked();
        ItemStack carried = inventory.cursorStack();
        writeWindow(PLAYER_WINDOW, inventory.contents(), carried);
        BedrockContainerWindow open = openWindow;
        if (open != null) {
            writeWindow(open.javaWindowId(), open.contents(), carried);
        }
    }

    /**
     * One window and what is on the cursor.
     *
     * <p>The cursor rides on every one of these because Java carries it in the same packet, and it
     * is not decoration: a click that takes a stack puts it on the cursor, and a window sent with an
     * empty cursor beside it is the player watching what they just picked up disappear.
     */
    private void writeWindow(int windowId, List<ItemStack> contents, ItemStack carried) {
        try {
            channel.write(encoder.containerSetContent(
                    windowId, inventoryStateId(), contents, carried));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a window: " + exception);
        }
    }

    /**
     * The backend saying which hotbar slot the player holds.
     *
     * <p>It arrives as a {@code PlayerHotbarPacket} and again inside every {@code MobEquipmentPacket}
     * for this player, so the two are folded into one place and only a real change is sent on.
     */
    private void onBackendHeldSlot(int slot) {
        boolean changed;
        synchronized (bedrockLock) {
            changed = inventory.holdHotbarSlot(slot) && joined;
        }
        if (!changed) {
            return;
        }
        try {
            channel.write(encoder.setHeldSlot(slot));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the held hotbar slot: " + exception);
        }
    }

    /** The Java client choosing a hotbar slot, which the backend has to be told about. */
    private void onJavaHeldSlot(int slot) {
        ItemData held;
        synchronized (bedrockLock) {
            if (!inventory.holdHotbarSlot(slot)) {
                return;
            }
            held = inventory.rawHotbarItem(slot);
        }
        sendHeldSlot(slot, held);
    }

    private void cancelHeldItem() {
        int slot;
        ItemData held;
        synchronized (bedrockLock) {
            slot = inventory.heldHotbarSlot();
            held = inventory.rawHotbarItem(slot);
        }
        sendHeldSlot(slot, held);
    }

    private void sendHeldSlot(int slot, ItemData held) {
        if (!frontend.isOpen()) {
            return;
        }
        // A real client sends both: the hotbar packet says which slot, and the equipment packet says
        // what is now in the player's hand, which is what every other player sees them holding.
        PlayerHotbarPacket hotbar = new PlayerHotbarPacket();
        hotbar.setSelectedHotbarSlot(slot);
        hotbar.setContainerId(ContainerId.INVENTORY);
        hotbar.setSelectHotbarSlot(true);
        frontend.sendToProxy(hotbar);

        MobEquipmentPacket equipment = new MobEquipmentPacket();
        equipment.setRuntimeEntityId(bedrockRuntimeEntityId);
        // The backend's own item, not a translation of it: a hub opens its menu from what the
        // player is holding, and it has to recognise what it sent.
        equipment.setItem(BedrockItemActions.named(held));
        equipment.setInventorySlot(slot);
        equipment.setHotbarSlot(slot);
        equipment.setContainerId(ContainerId.INVENTORY);
        frontend.sendToProxy(equipment);
    }

    /**
     * The arm swing.
     *
     * <p>Java sends one per click; a real Bedrock client sends a burst - the capture shows nine of
     * them for a single tick of held left mouse - so one for one is if anything conservative.
     */
    private void onJavaSwing(Swing swing) {
        if (!frontend.isOpen() || swing.hand() != Java776Packets.MAIN_HAND) {
            return;
        }
        frontend.sendToProxy(BedrockItemActions.swing(bedrockRuntimeEntityId));
    }

    /**
     * Using the held item on nothing, which is what starts a bow drawing.
     *
     * <p>Two things go out together, because a real client sends both: the transaction that is the
     * use, and {@code START_USING_ITEM} on the same tick's input. The second is queued rather than
     * sent, because the tick that carries it is the next one the movement relay produces.
     */
    private void onJavaUseItem(UseItem use) {
        if (!frontend.isOpen() || use.hand() != Java776Packets.MAIN_HAND) {
            acknowledge(use.sequence());
            return;
        }
        int slot;
        ItemData held;
        synchronized (bedrockLock) {
            slot = inventory.heldHotbarSlot();
            held = inventory.rawHotbarItem(slot);
        }
        if (useOnLiquid(use, slot, held)) {
            return;
        }
        frontend.sendToProxy(BedrockItemActions.useOnAir(slot, held, eyePosition()));
        openHeldBook(held);
        handshake.queueInputFlag(PlayerAuthInputData.START_USING_ITEM);
        // Using something can consume it, and the client has already decided that it did.
        notePredictedInventoryChange();
    }

    private boolean useOnLiquid(UseItem use, int slot, ItemData held) {
        LiquidClick.Kind kind = LiquidClick.kind(held == null || held.getDefinition() == null
                ? null : held.getDefinition().getIdentifier());
        LiquidClick.Hit hit = null;
        Vector3f eyes = eyePosition();
        if (kind != LiquidClick.Kind.NONE) {
            hit = LiquidClick.find(eyes, use.yaw(), use.pitch(), (blockX, blockY, blockZ) -> {
                int seen = javaStateAt(blockX, blockY, blockZ);
                if (seen == BedrockBlockMapping.UNMAPPED) {
                    return LiquidClick.Cell.EMPTY;
                }
                int state = withLiquid(blockX, blockY, blockZ, seen);
                if (state == airStateId) {
                    return LiquidClick.Cell.EMPTY;
                }
                if (state == waterStateId || state == waterStateId + WATER_LEVELS || facts.blockStates().isWaterlogged(state)) {
                    return LiquidClick.Cell.SOURCE;
                }
                return state > waterStateId && state < waterStateId + WATER_LEVELS
                        ? LiquidClick.Cell.FLOWING : LiquidClick.Cell.SOLID;
            }, kind);
        }
        if (hit == null) {
            acknowledge(use.sequence());
            return false;
        }
        Vector3i at = hit.block();
        acknowledgeAfterTheBlockChanges(use.sequence(), at.getX(), at.getY(), at.getZ(),
                at.getX(), at.getY() + 1, at.getZ());
        int requestId;
        synchronized (bedrockLock) {
            legacyRequestId = BedrockItemActions.nextLegacyRequestId(legacyRequestId);
            requestId = legacyRequestId;
        }
        frontend.sendToProxy(BedrockItemActions.useOnBlock(requestId, slot, held, eyes, at,
                bedrockIdAt(at.getX(), at.getY(), at.getZ()), LiquidClick.TOP, hit.inBlock()));
        notePredictedInventoryChange();
        return true;
    }

    private final Map<Integer, org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData>
            creativeByJavaItem = new java.util.HashMap<>();

    private void onCreativeContent(org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket packet) {
        synchronized (bedrockLock) {
            creativeByJavaItem.clear();
            for (org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData entry
                    : packet.getContents()) {
                Optional<ItemStack> translated = inventory.translate(entry.getItem());
                if (translated.isPresent()) {
                    creativeByJavaItem.putIfAbsent(translated.get().itemId(), entry);
                }
            }
        }
    }

    private void onJavaCreativeSlot(Java776Packets.SetCreativeSlot creative) {
        if (!frontend.isOpen() || creative.itemId() < 0 || creative.count() <= 0) {
            return;
        }
        org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData entry;
        Optional<BedrockInventory.BedrockSlot> address;
        int requestId;
        synchronized (bedrockLock) {
            entry = creativeByJavaItem.get(creative.itemId());
            address = inventory.slotAddress(creative.slot());
            ItemData current = inventory.rawItem(creative.slot());
            if (entry == null || address.isEmpty() || (current != null && !current.isNull())) {
                logOnce("creative slot refused",
                        "could not give a creative item: known=" + (entry != null)
                                + " slot=" + creative.slot() + " free=" + (current == null || current.isNull()));
                return;
            }
            legacyRequestId = BedrockItemActions.nextLegacyRequestId(legacyRequestId);
            requestId = legacyRequestId;
        }
        int count = Math.min(creative.count(), 64);
        logOnce("creative pick " + creative.itemId(), "asks for creative item net id " + entry.getNetId() + " "
                + (entry.getItem().getDefinition() == null ? "?" : entry.getItem().getDefinition().getIdentifier())
                + " for java item " + creative.itemId() + " in slot " + creative.slot());
        ItemData result = entry.getItem().toBuilder().count(count).netId(0).build();
        frontend.sendToProxy(BedrockItemActions.request(requestId,
                new org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action
                        .CraftCreativeAction(entry.getNetId(), count),
                BedrockItemActions.craftResults(result, count),
                BedrockItemActions.transfer(count, BedrockItemActions.createdOutput(requestId),
                        BedrockItemActions.slot(address.get().container(), address.get().slot(), 0))));
    }

    private void showLecternBook(int x, int y, int z, int hotbarSlot) {
        Optional<NbtMap> tag = liveBlockEntities.tag(x, y, z);
        if (tag.isEmpty() || !"Lectern".equals(tag.get().getString("id", ""))
                || !(tag.get().get("book") instanceof NbtMap book)) {
            return;
        }
        NbtMap bookTag = book.get("tag") instanceof NbtMap inner ? inner : NbtMap.EMPTY;
        OptionalInt bookItem = facts.itemId(BedrockBooks.WRITTEN);
        if (bookItem.isEmpty()) {
            return;
        }
        int javaSlot = 36 + hotbarSlot;
        ItemStack shown;
        ItemStack real;
        synchronized (bedrockLock) {
            real = inventory.contents().get(javaSlot);
        }
        try {
            shown = new ItemStack(bookItem.getAsInt(), 1, null, List.of(), null, List.of(), 0,
                    BedrockBooks.lecternExtra(bookTag));
            channel.write(encoder.containerSetSlot(PLAYER_WINDOW, inventoryStateId(), javaSlot, shown));
            channel.write(encoder.openBook(Java776Packets.MAIN_HAND));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not open a lectern book: " + exception);
            return;
        }
        java.util.concurrent.CompletableFuture.delayedExecutor(
                LECTERN_RESTORE_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
                    try {
                        ItemStack current;
                        synchronized (bedrockLock) {
                            current = inventory.contents().get(javaSlot);
                        }
                        channel.write(encoder.containerSetSlot(
                                PLAYER_WINDOW, inventoryStateId(), javaSlot, current));
                    } catch (IOException | RuntimeException exception) {
                        safeLog("Could not restore a slot after a lectern book: " + exception);
                    }
                });
    }

    private static final long LECTERN_RESTORE_MILLIS = 600;

    private void openHeldBook(ItemData held) {
        if (held == null || held.getDefinition() == null
                || !BedrockBooks.WRITTEN.equals(held.getDefinition().getIdentifier())) {
            return;
        }
        try {
            channel.write(encoder.openBook(Java776Packets.MAIN_HAND));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not open a book: " + exception);
        }
    }

    private void onJavaEditBook(Java776Packets.EditBook book) {
        if (!frontend.isOpen() || book.slot() > 8) {
            return;
        }
        ItemData held;
        synchronized (bedrockLock) {
            held = inventory.rawHotbarItem(book.slot());
        }
        if (held == null || held.getDefinition() == null
                || !BedrockBooks.WRITABLE.equals(held.getDefinition().getIdentifier())) {
            return;
        }
        for (BedrockPacket edit : BedrockBooks.edits(book.slot(), BedrockBooks.pages(held), book.pages(),
                book.title(), profile.username())) {
            frontend.sendToProxy(edit);
        }
    }

    /** Using the held item on a block: a right click on a door, a button, a chest. */
    private void onJavaUseItemOn(UseItemOn use) {
        // Held rather than sent: a placed block is a prediction too, and releasing it before the
        // backend has said what the block became puts the old one back for a frame.
        //
        // Two positions, because a placed block is not the block that was clicked: it lands against
        // the face of it. Waiting on the clicked one alone meant every placement waited out the
        // whole deadline and was then answered with a state the client had never been sent - which
        // is a block that appears and vanishes, sometimes.
        acknowledgeAfterTheBlockChanges(
                use.sequence(),
                use.blockX(), use.blockY(), use.blockZ(),
                use.blockX() + FACE_X[use.face()],
                use.blockY() + FACE_Y[use.face()],
                use.blockZ() + FACE_Z[use.face()]);
        worldEvents.used(
                Vector3i.from(use.blockX(), use.blockY(), use.blockZ()),
                Vector3i.from(use.blockX() + FACE_X[use.face()], use.blockY() + FACE_Y[use.face()],
                        use.blockZ() + FACE_Z[use.face()]));
        if (!frontend.isOpen() || use.hand() != Java776Packets.MAIN_HAND) {
            return;
        }
        int slot;
        ItemData held;
        synchronized (bedrockLock) {
            slot = inventory.heldHotbarSlot();
            held = inventory.rawHotbarItem(slot);
        }
        showLecternBook(use.blockX(), use.blockY(), use.blockZ(), slot);
        // A real client names the block its ray hit and the backend's own id for it, and the
        // backend decides from there whether the new block goes into that block or onto the face -
        // into it for air, water, a plant or a snow layer. Naming the block is what makes it act:
        // a use that names a block it does not agree is there is discarded whole.
        //
        // When this side cannot name it - a column that arrived before the ones kept around the
        // player, at the far end of the view - the old shape is sent instead: the position one step
        // off the face, which the backend reads as a block going into empty space and accepts. That
        // is every placement that worked before this, so nothing that worked stops working, and it
        // is wrong only where the block being aimed at is one a placement would have replaced.
        int clickedId = bedrockIdAt(use.blockX(), use.blockY(), use.blockZ());
        // The fallback below is a placement's fallback and only a placement's. Re-aiming one step
        // off the face is a block going into the empty space beside the one that was clicked, which
        // is what a placement means anyway - but a use that places nothing is the player *opening*
        // the block they are looking at, and moving that click one step off the face aims it at the
        // air above a furnace. The backend then discards the whole transaction and the window never
        // opens, with nothing said anywhere.
        //
        // That is what a live test found: a row of blocks where everything at x<=63 opened and
        // nothing at x>=64 did, which is a chunk boundary - the column holding the second half was
        // not in the kept set, so every id in it came back unknown and every activation in it was
        // re-aimed into the air. A furnace, a blast furnace, a smoker and an enchanting table all
        // failed together for that one reason and none of them for a reason of their own.
        //
        // Whether the item can place anything is the backend's own field rather than a judgement
        // here; see BedrockItemActions.placesABlock.
        boolean placing = BedrockItemActions.placesABlock(held);
        if (clickedId == 0 && !placing) {
            // Named once rather than silent. A use that names a block the backend does not agree is
            // there is discarded whole, so if this line appears and the window still does not open,
            // the block id is the thing to chase and not the container code.
            logOnce("use on an unnamed block",
                    "used a block this side could not name, which happens where the column holding"
                            + " it is not one the client has been sent");
        }
        Vector3i where = clickedId != 0 || !placing
                ? Vector3i.from(use.blockX(), use.blockY(), use.blockZ())
                : Vector3i.from(
                        use.blockX() + FACE_X[use.face()],
                        use.blockY() + FACE_Y[use.face()],
                        use.blockZ() + FACE_Z[use.face()]);
        int requestId;
        synchronized (bedrockLock) {
            legacyRequestId = BedrockItemActions.nextLegacyRequestId(legacyRequestId);
            requestId = legacyRequestId;
        }
        frontend.sendToProxy(BedrockItemActions.useOnBlock(
                requestId,
                slot,
                held,
                eyePosition(),
                where,
                clickedId,
                use.face(),
                Vector3f.from(use.cursorX(), use.cursorY(), use.cursorZ())));
    }

    /**
     * Hitting or right-clicking another entity, which nothing here did until now.
     *
     * <p>A Java client names what it hit by the id this side handed out when it drew the thing, and
     * the backend only knows its own - so the whole of this is a lookup and one packet. An id that
     * names nothing drawn is dropped rather than guessed at: the entity was never spawned here, and
     * a hit sent for a runtime id this side invented would land on whatever the backend happens to
     * have there.
     *
     * <p>The swing is not sent from here. A Java client sends {@code swing} beside its attack and
     * that already becomes the {@code AnimatePacket} the capture shows first; sending another would
     * be an arm swung twice.
     */
    private void onJavaAttackEntity(int entityId, boolean attacking, Vector3f clickPosition) {
        if (!frontend.isOpen()) {
            return;
        }
        Optional<BedrockItemFrames.Hit> frame = itemFrames.hit(entityId);
        if (frame.isPresent()) {
            onJavaItemFrame(frame.get(), attacking);
            return;
        }
        long target;
        int slot;
        ItemData held;
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked tracked = entities.byEntityId(entityId);
            if (tracked == null) {
                logOnce("interact with an unknown entity",
                        "was asked to touch an entity it never drew");
                return;
            }
            target = tracked.runtimeEntityId();
            slot = inventory.heldHotbarSlot();
            held = inventory.rawHotbarItem(slot);
            if (clickPosition != null) {
                clickPosition = Vector3f.from(
                        tracked.x() + clickPosition.getX(),
                        tracked.y() + clickPosition.getY(),
                        tracked.z() + clickPosition.getZ());
            }
        }
        frontend.sendToProxy(BedrockItemActions.useOnEntity(
                target, attacking, slot, held, eyePosition(), clickPosition));
        if (attacking) {
            // The swing's own noise. A Java client never plays this itself - its server does, on
            // every hit - and Bedrock's backend has no reason to send anything, because a Bedrock
            // client makes it locally. So it belongs to neither side of the wire and has to be made
            // here or a player swings in silence.
            playSound(ATTACK_SOUND, eyePosition(), 1F, 1F);
        }
        if (attacking) {
            // A hit can break what is held and can be answered by the backend handing something
            // back, and the client has already drawn the swing.
            notePredictedInventoryChange();
        }
    }

    /**
     * Everything else a player does with their hands.
     *
     * <p>Three quite different things arrive as this one packet, and each becomes a different shape
     * on the other side: breaking a block rides the input tick, letting go of a drawn item is a
     * transaction of its own, and dropping is a legacy transaction with two actions in it.
     */
    private void onJavaPlayerAction(Java776Packets.PlayerAction action) {
        if (action.action() == Java776Packets.PlayerActionType.START_DESTROY_BLOCK
                || action.action() == Java776Packets.PlayerActionType.STOP_DESTROY_BLOCK) {
            rememberBrokenGround(action.blockX(), action.blockY(), action.blockZ());
            acknowledgeAfterTheBlockChanges(
                    action.sequence(),
                    action.blockX(), action.blockY(), action.blockZ(),
                    action.blockX(), action.blockY(), action.blockZ());
        } else {
            acknowledge(action.sequence());
        }
        if (!frontend.isOpen()) {
            return;
        }
        Vector3i block = Vector3i.from(action.blockX(), action.blockY(), action.blockZ());
        switch (action.action()) {
            case START_DESTROY_BLOCK -> {
                if (block.equals(timedBreak)) {
                    return;
                }
                startTimedBreak(block, action.face());
                worldEvents.startBreaking(block);
                handshake.queueBlockAction(PlayerActionType.START_BREAK, block, action.face());
            }
            case ABORT_DESTROY_BLOCK -> {
                timedBreak = null;
                worldEvents.stopBreaking(block, false);
                handshake.queueBlockAction(PlayerActionType.ABORT_BREAK, block, action.face());
            }
            case STOP_DESTROY_BLOCK -> {
                if (block.equals(timedBreak)) {
                    if (System.nanoTime() - timedBreakAt < 0) {
                        restoreUnfinishedBreak(block);
                        return;
                    }
                    timedBreak = null;
                }
                worldEvents.stopBreaking(block, true);
                handshake.queueBlockAction(PlayerActionType.STOP_BREAK, block, action.face());
            }
            case RELEASE_USE_ITEM -> releaseHeldItem();
            case CANCEL_USE_ITEM -> cancelHeldItem();
            case DROP_ITEM -> dropHeldItem(1);
            case DROP_ALL_ITEMS -> dropHeldItem(Integer.MAX_VALUE);
            case SWAP_ITEM_WITH_OFFHAND -> swapHands();
            case STAB -> stabWithHeldItem();
            default -> logUnhandled("player action " + action.action());
        }
    }

    /**
     * Letting go of a drawn item, which is what fires the bow.
     *
     * <p>This is the far end of {@link #onJavaUseItem}: Java draws on {@code use_item} and looses on
     * {@code RELEASE_USE_ITEM}, and a bow that drew and never loosed was a use with no release behind
     * it.
     */
    private void releaseHeldItem() {
        int slot;
        ItemData held;
        synchronized (bedrockLock) {
            slot = inventory.heldHotbarSlot();
            held = inventory.rawHotbarItem(slot);
        }
        frontend.sendToProxy(BedrockItemActions.release(slot, held, eyePosition()));
        // Loosing a bow spends an arrow as far as the client is concerned, whatever the hub decides.
        notePredictedInventoryChange();
    }

    /**
     * Dropping from the held slot.
     *
     * <p>Nothing is applied to this side's view: the backend answers a drop with the slot it left,
     * and until it does the item is still the player's as far as both sides are concerned. A hub that
     * refuses the drop simply never answers, and nothing here has to be undone.
     */
    private void dropHeldItem(int count) {
        int javaSlot;
        ItemData held;
        synchronized (bedrockLock) {
            javaSlot = BedrockInventory.JAVA_HOTBAR_START + inventory.heldHotbarSlot();
            held = inventory.rawItem(javaSlot);
        }
        if (held == null || held.isNull() || held.getCount() <= 0) {
            return;
        }
        if (BedrockItemLock.of(held) != BedrockItemLock.NONE) {
            sendOpenWindows();
            return;
        }
        OptionalInt bedrockSlot = BedrockInventory.carriedSlot(javaSlot);
        if (bedrockSlot.isEmpty()) {
            return;
        }
        frontend.sendToProxy(BedrockItemActions.drop(bedrockSlot.getAsInt(), held, count));
        // The client emptied the slot itself the moment the key went down.
        notePredictedInventoryChange();
    }

    private void stabWithHeldItem() {
        int slot;
        ItemData held;
        synchronized (bedrockLock) {
            slot = inventory.heldHotbarSlot();
            held = inventory.rawHotbarItem(slot);
        }
        if (!isHeld(held)) {
            return;
        }
        frontend.sendToProxy(BedrockItemActions.stab(slot, held, eyePosition()));
        notePredictedInventoryChange();
    }

    private void swapHands() {
        synchronized (bedrockLock) {
            if (openWindow != null || pendingHandSwaps >= MAX_QUEUED_CLICKS) {
                return;
            }
            pendingHandSwaps++;
            if (!backendInventoryOpen) {
                closeInventoryWhenSettled = true;
            }
        }
        driveItemRequests();
    }

    private void planHandSwapLocked() {
        currentMoves = List.of();
        currentMove = 0;
        int hand = BedrockInventory.JAVA_HOTBAR_START + inventory.heldHotbarSlot();
        ItemData held = inventory.rawItem(hand);
        ItemData other = inventory.rawItem(BedrockInventory.JAVA_OFFHAND);
        WindowClickPlan.Move move;
        if (isHeld(held)) {
            move = new WindowClickPlan.Move(
                    hand, BedrockInventory.JAVA_OFFHAND, held.getCount(), isHeld(other));
        } else if (isHeld(other)) {
            move = new WindowClickPlan.Move(
                    BedrockInventory.JAVA_OFFHAND, hand, other.getCount(), false);
        } else {
            return;
        }
        if (lockForbidsLocked(inventory, move)) {
            itemRequestsMovedSomething = true;
            return;
        }
        currentWindow = inventory;
        openBackendInventoryLocked();
        currentMoves = List.of(List.of(move));
    }

    private boolean lockForbidsLocked(JavaWindow window, WindowClickPlan.Move move) {
        return lockForbids(window, itemAtLocked(window, move.from()), move.to())
                || (move.swap() && lockForbids(window, itemAtLocked(window, move.to()), move.from()));
    }

    private static boolean lockForbids(JavaWindow window, ItemData item, int destination) {
        return switch (BedrockItemLock.of(item)) {
            case NONE -> false;
            case IN_SLOT -> true;
            case IN_INVENTORY -> destination == WindowClickPlan.DROPPED
                    || (window instanceof BedrockContainerWindow container
                            && destination >= 0 && destination < container.size())
                    || (window.javaWindowId() == PLAYER_WINDOW
                            && destination >= BedrockInventory.JAVA_CRAFTING_START
                            && destination < BedrockInventory.JAVA_CRAFTING_START
                                    + BedrockInventory.JAVA_CRAFTING_SLOTS);
        };
    }

    /**
     * A click on a slot of an open window.
     *
     * <p>Java says <em>what was clicked</em> and Bedrock says <em>what moves</em>, and the client
     * has already worked out the second: {@code container_click} carries every slot the click
     * changed and what the cursor ends up holding, because the client ran the menu's own rules
     * before sending it. So the click is not interpreted here - it is compared against the window
     * this side keeps, and the difference is the list of moves. See {@link WindowClickPlan}.
     *
     * <p>Clicks are queued rather than translated as they arrive. One move is in flight at a time,
     * and the backend's answer to it carries the stack network ids the <em>next</em> move has to
     * name: Bedrock renumbers a stack every time its count changes, so a second move planned from
     * ids read before the first would be refused on exactly the field the very first click was
     * refused on. A click that arrives while a plan is running is queued whole, because its own
     * changed slots describe a window that plan has not finished producing yet.
     */
    private void onJavaContainerClick(ContainerClick click) {
        if (!frontend.isOpen()) {
            return;
        }
        boolean unknownWindow = false;
        synchronized (bedrockLock) {
            closeInventoryWhenSettled = false;
            if (windowById(click.containerId()) == null) {
                unknownWindow = true;
            } else if (queuedClicks.size() >= MAX_QUEUED_CLICKS) {
                // A client clicking faster than the backend answers. Dropping the click and sending
                // the window back is the honest answer; growing the queue is not.
                logOnce("click queue full", "clicked faster than the backend answered");
                abandonItemRequestsLocked();
            } else {
                queuedClicks.add(click);
            }
        }
        if (unknownWindow) {
            logUnhandled("click on backend window " + click.containerId());
            sendOpenWindows();
            return;
        }
        // The client has drawn the result of its own click already, so from here until the plan is
        // finished this side owes it either the same answer or a correction.
        notePredictedInventoryChange();
        driveItemRequests();
    }

    /**
     * The name typed into an anvil.
     *
     * <p>Held rather than sent. Bedrock has no packet for renaming: the name travels beside the
     * request that takes the result, in a list of its own that the craft action points into - so
     * there is nothing to do here but remember it until the player clicks the result.
     *
     * <p>This is the whole of why an anvil looked as though it worked and did not. A Java client
     * draws the renamed result itself the moment the text changes, without waiting for any server,
     * and the name was going nowhere - so the item that came back was the one the backend still had.
     */
    private void onJavaRenameItem(Java776Packets.RenameItem rename) {
        synchronized (bedrockLock) {
            typedItemName = rename.name() == null ? "" : rename.name();
        }
    }

    /**
     * A button inside a window rather than a slot of it.
     *
     * <p>Nothing here yet acts on one, and the line is the list of what to build next: an enchanting
     * table's three offers, a loom's patterns, a stonecutter's list and a beacon's effects are all
     * buttons, and none of them is a click on a slot. What this does do is stop the click being
     * silently swallowed by the decoder's default case, which is where it went until now.
     */
    private void onJavaContainerButtonClick(Java776Packets.ContainerButtonClick button) {
        boolean enchanting = false;
        synchronized (bedrockLock) {
            BedrockContainerWindow open = openWindow;
            if (open != null && open.javaWindowId() == button.containerId()
                    && open.type() == ContainerType.STONECUTTER) {
                BedrockStationCraft.plan(open, stationRecipes, inventory::translate, false);
                open.select(button.buttonId());
            } else if (open != null && open.javaWindowId() == button.containerId()
                    && open.type() == ContainerType.LOOM) {
                BedrockStationCraft.plan(open, stationRecipes, inventory::translate, false);
                open.select(button.buttonId());
                return;
            } else if (open == null || open.javaWindowId() != button.containerId()
                    || open.type() != ContainerType.ENCHANTMENT) {
                // A loom's patterns, a stonecutter's list and a beacon's effects are buttons too and
                // none of them is built. Named rather than swallowed.
                logOnce("container button " + (open == null ? "none" : open.type()),
                        "pressed a button inside a window nothing acts on yet: "
                                + (open == null ? "no window" : open.type().toString())
                                + " button " + button.buttonId());
                return;
            } else {
                enchanting = true;
                pendingEnchantOffer = button.buttonId();
                clicksBeforeEnchant = queuedClicks.size();
            }
        }
        if (!enchanting) {
            sendOpenWindows();
            return;
        }
        notePredictedInventoryChange();
        driveItemRequests();
    }

    /**
     * The three offers an enchanting table is showing, which the backend states and nothing read.
     *
     * <p>Java carries them as the menu's own numbers rather than as slots: three level costs, a
     * seed, three enchantment ids and three levels. The costs are what a player actually chooses on
     * - the button is enabled by the cost and the player's own level - so the three that matter
     * cross exactly.
     *
     * <p>The clue - the enchantment named in the tooltip, and its level - crosses too, through the
     * measured table in {@link BedrockEnchantments}. Bedrock states each offer as three lists of
     * enchantments split by when each acts, and Java wants one; the first there is, is it. An offer
     * naming an id the table has never been shown is sent as {@link #NO_ENCHANTMENT_CLUE} and named
     * in the log, because a wrong clue is worse than none: it is a tooltip a player reads and then
     * spends thirty levels on, and nothing about it looks wrong.
     *
     * <p>The ten numbers are three costs, the seed, three clue ids and three clue levels, in that
     * order - read off the game's own {@code EnchantmentMenu}, which registers its data slots in
     * exactly that sequence.
     */
    private void onBackendEnchantOptions(PlayerEnchantOptionsPacket packet) {
        int windowId;
        int[] data;
        synchronized (bedrockLock) {
            BedrockContainerWindow open = openWindow;
            if (open == null || open.type() != ContainerType.ENCHANTMENT) {
                return;
            }
            enchantOptions = List.copyOf(packet.getOptions());
            windowId = open.javaWindowId();
            data = new int[JAVA_ENCHANT_PROPERTIES];
            java.util.Arrays.fill(data, 0);
            for (int offer = 0; offer < JAVA_ENCHANT_OFFERS; offer++) {
                data[JAVA_ENCHANT_CLUE + offer] = NO_ENCHANTMENT_CLUE;
            }
            for (int offer = 0; offer < JAVA_ENCHANT_OFFERS
                    && offer < enchantOptions.size(); offer++) {
                EnchantOptionData option = enchantOptions.get(offer);
                data[offer] = option.getCost();
                ItemEnchantment clue = BedrockEnchantments.clue(
                        option, name -> facts.enchantmentId(name).orElse(-1));
                if (clue != null) {
                    data[JAVA_ENCHANT_CLUE + offer] = clue.enchantmentId();
                    data[JAVA_ENCHANT_CLUE_LEVEL + offer] = clue.level();
                } else {
                    noteUnplaceableClue(option);
                }
            }
        }
        for (int property = 0; property < data.length; property++) {
            sendWindowData(windowId, property, data[property]);
        }
    }

    /**
     * The request that takes one of the three offers.
     *
     * <p>Every field is the shape a real 1.26.71 client sent in survival. The lapis is consumed too,
     * one piece per offer counted from the top, and after the item has been put back; a creative
     * player's client leaves that last action out. <b>The enchanted item goes back into the table's
     * own item slot</b> rather than to the cursor. The answer carries a count and a stack network id
     * and never the item, so what the table holds afterwards is what was worked out here.
     *
     * <pre>
     * CRAFT_RECIPE recipeNetworkId=4849 crafts=1
     * CRAFT_RESULTS_DEPRECATED timesCrafted=1 results=[the enchanted item]
     * CONSUME count=1 from=ENCHANTING_INPUT[14] netId=63
     * PLACE   count=1 from=CREATED_OUTPUT[50] netId=-127 to=ENCHANTING_INPUT[14] netId=-127
     * CONSUME count=3 from=ENCHANTING_MATERIAL[15] netId=62
     * </pre>
     *
     * <p>The recipe network id is the offer's own {@code enchantNetId}, which is why the offers have
     * to be remembered rather than only drawn.
     */
    private BedrockPacket enchantRequestLocked(BedrockContainerWindow window, int offer) {
        if (offer < 0 || offer >= enchantOptions.size()) {
            return null;
        }
        ItemData item = window.rawItem(JAVA_ENCHANT_ITEM_SLOT);
        if (item == null || item.isNull() || item.getCount() <= 0) {
            return null;
        }
        ItemData lapis = window.rawItem(JAVA_ENCHANT_LAPIS_SLOT);
        int price = abilities.gameType() == GameType.CREATIVE ? 0 : offer + 1;
        if (price > 0 && (lapis == null || lapis.isNull() || lapis.getCount() < price)) {
            return null;
        }
        EnchantOptionData option = enchantOptions.get(offer);
        ItemData enchanted = BedrockEnchantments.enchanted(item, option,
                trading.definition("minecraft:enchanted_book").orElse(null));
        ItemStackRequestSlotData itemSlot = addressLocked(window, JAVA_ENCHANT_ITEM_SLOT, item);
        ItemStackRequestSlotData lapisSlot = addressLocked(window, JAVA_ENCHANT_LAPIS_SLOT, lapis);
        if (enchanted == null || itemSlot == null || lapisSlot == null) {
            return null;
        }
        int requestId = nextItemRequestId;
        nextItemRequestId -= 2;
        outstandingRequestId = requestId;
        outstandingUndo = new ItemRequestUndo(window,
                List.of(new PositionBefore(JAVA_ENCHANT_ITEM_SLOT, item),
                        new PositionBefore(JAVA_ENCHANT_LAPIS_SLOT, lapis)));
        setAtLocked(window, JAVA_ENCHANT_ITEM_SLOT, enchanted);
        if (price > 0) {
            int remaining = lapis.getCount() - price;
            setAtLocked(window, JAVA_ENCHANT_LAPIS_SLOT,
                    remaining <= 0 ? null : lapis.toBuilder().count(remaining).build());
        }
        itemRequestSentAt = System.nanoTime();
        itemRequestsMovedSomething = true;
        return BedrockItemActions.enchant(
                requestId, option.getEnchantNetId(), enchanted, itemSlot, lapisSlot, price);
    }

    /** Java's enchanting menu carries ten numbers: three costs, a seed, three clues, three levels. */
    private static final int JAVA_ENCHANT_PROPERTIES = 10;
    /** How many offers an enchanting table shows, on both editions. */
    private static final int JAVA_ENCHANT_OFFERS = 3;
    /** Where the three clue enchantment ids begin in that run of ten. */
    private static final int JAVA_ENCHANT_CLUE = 4;
    /** And where the three levels those clues are offered at begin. */
    private static final int JAVA_ENCHANT_CLUE_LEVEL = 7;
    /** What Java draws for a clue it has not been given, which is nothing at all. */
    private static final int NO_ENCHANTMENT_CLUE = -1;
    /** The item being enchanted, which Java draws first and Bedrock calls ENCHANTING_INPUT. */
    private static final int JAVA_ENCHANT_ITEM_SLOT = 0;
    private static final int JAVA_ENCHANT_LAPIS_SLOT = 1;
    private static final int NO_ENCHANT_OFFER = -1;
    private int pendingEnchantOffer = NO_ENCHANT_OFFER;
    private int clicksBeforeEnchant;

    /**
     * Name an offer whose enchantment this side cannot place, once for each id.
     *
     * <p>This is how the table in {@link BedrockEnchantments} was grown and how it would be grown
     * again. An offer with no clue is a tooltip missing from a screen that is otherwise right, so
     * the log line is the whole of what happens.
     */
    private void noteUnplaceableClue(EnchantOptionData option) {
        for (List<EnchantData> list :
                List.of(option.getEnchants0(), option.getEnchants1(), option.getEnchants2())) {
            if (list == null) {
                continue;
            }
            for (EnchantData entry : list) {
                if (entry == null || entry.getLevel() <= 0) {
                    continue;
                }
                if (unplaceableClues.size() < MAX_REPORTED_ATTRIBUTES
                        && unplaceableClues.add(entry.getType())) {
                    safeLog("EndlinkJava has no name for the enchantment an offer clued at: id "
                            + entry.getType() + " level " + entry.getLevel()
                            + " (" + option.getEnchantName() + ")");
                }
                return;
            }
        }
    }

    /** The clue ids named in the log so far, so each is named once rather than per table. */
    private final java.util.Set<Integer> unplaceableClues = new java.util.LinkedHashSet<>();

    /** The window a Java container id names, or null when the client named one this side has not opened. */
    private JavaWindow windowById(int javaWindowId) {
        if (javaWindowId == PLAYER_WINDOW) {
            return inventory;
        }
        BedrockContainerWindow open = openWindow;
        return open != null && open.javaWindowId() == javaWindowId ? open : null;
    }

    /**
     * Sends the next move of the current plan, if nothing is already in flight.
     *
     * <p>When the plan runs out and the queue is empty, the windows are sent once - which is the
     * moment this side and the client agree again, whether the backend accepted every move or
     * refused one and everything was put back.
     */
    private void driveItemRequests() {
        BedrockPacket request;
        boolean settled = false;
        boolean closeInventory = false;
        synchronized (bedrockLock) {
            if (outstandingRequestId != NO_ITEM_REQUEST) {
                return;
            }
            request = nextItemRequestLocked();
            if (request == null) {
                settled = itemRequestsMovedSomething;
                itemRequestsMovedSomething = false;
                closeInventory = closeInventoryWhenSettled;
                closeInventoryWhenSettled = false;
            }
        }
        if (request != null) {
            InteractPacket open = takeOwedInventoryOpen();
            if (open != null) {
                // Before the first click of the session, which is where a real client sends it.
                frontend.sendToProxy(open);
            }
            frontend.sendToProxy(request);
            return;
        }
        if (closeInventory) {
            closeBackendInventoryIfOpen();
        }
        if (settled) {
            sendOpenWindows();
        }
    }

    /**
     * The next move to send, planning the next queued click when the current plan is spent.
     *
     * <p>Called with {@link #bedrockLock} held: planning reads the window and applying the move
     * changes it, and a second click that read the window between them would plan from a state that
     * never existed.
     */
    private BedrockPacket nextItemRequestLocked() {
        while (true) {
            while (currentMove < currentMoves.size()) {
                List<WindowClickPlan.Move> batch = currentMoves.get(currentMove++);
                BedrockPacket request = sendMovesLocked(currentWindow, batch);
                if (request != null) {
                    return request;
                }
                // A move naming a slot Bedrock has no address for - the crafting grid and its result
                // are the only ones - so the rest of this click is abandoned rather than half done.
                logUnhandled("a click on a slot with no Bedrock address");
                currentMoves = List.of();
                currentMove = 0;
                itemRequestsMovedSomething = true;
            }
            if (pendingTradeSelection >= 0) {
                int selection = pendingTradeSelection;
                pendingTradeSelection = -1;
                planTradeSelectionLocked(selection);
                continue;
            }
            if (pendingHandSwaps > 0) {
                pendingHandSwaps--;
                planHandSwapLocked();
                continue;
            }
            if (pendingEnchantOffer >= 0 && clicksBeforeEnchant-- <= 0) {
                int offer = pendingEnchantOffer;
                pendingEnchantOffer = NO_ENCHANT_OFFER;
                BedrockPacket request = openWindow != null && openWindow.type() == ContainerType.ENCHANTMENT
                        ? enchantRequestLocked(openWindow, offer) : null;
                if (request != null) {
                    return request;
                }
                itemRequestsMovedSomething = true;
                continue;
            }
            ContainerClick click = queuedClicks.poll();
            if (click == null) {
                // Spent. Cleared rather than left at its end, because what is left otherwise is a
                // plan that is over and still looks like one in progress - which is what refused
                // every recipe book click after the first one that worked.
                currentMoves = List.of();
                currentMove = 0;
                return null;
            }
            planClickLocked(click);
        }
    }

    /** Works out what one queued click moves and makes it the current plan. */
    private void planClickLocked(ContainerClick click) {
        currentMoves = List.of();
        currentMove = 0;
        JavaWindow window = windowById(click.containerId());
        if (window == null) {
            return;
        }
        currentWindow = window;
        BedrockContainerWindow.Combiner combiner = window instanceof BedrockContainerWindow container
                ? container.combiner()
                : null;
        if (combiner != null && click.slot() == combiner.resultSlot()) {
            // An anvil's result is not a stack in a slot: nothing was ever put there, and taking it
            // is the backend making it. Read before the comparison below, which would see an item
            // arriving from nowhere and refuse the whole click.
            planCombinerCraftLocked(window, click);
            return;
        }
        JavaWindow.CraftingGrid grid = window.craftingGrid().orElse(null);
        // The one slot of this window whose contents the client invents. See the loop below.
        int resultSlot = combiner != null
                ? combiner.resultSlot()
                : (grid != null ? JavaWindow.JAVA_RESULT_SLOT : NOWHERE);
        if (grid != null && click.slot() == JavaWindow.JAVA_RESULT_SLOT) {
            // Not a stack moving out of a slot: nothing was ever in that slot, and taking what it
            // offers is the recipe being made. Read before the comparison below, which would see a
            // grid emptying into nowhere and refuse the whole click.
            planCraftLocked(window, grid, click);
            return;
        }
        Map<Integer, WindowClickPlan.Stack> before = new LinkedHashMap<>();
        Map<Integer, WindowClickPlan.Stack> after = new LinkedHashMap<>();
        for (Java776Packets.ChangedSlot changed : click.changedSlots()) {
            int slot = changed.slot();
            if (slot < 0 || slot >= window.slotCount()) {
                logUnhandled("a click naming slot " + slot + " of a window with "
                        + window.slotCount());
                itemRequestsMovedSomething = true;
                return;
            }
            if (slot == resultSlot) {
                /*
                 * A result slot is not a slot, and what the client says about it is a prediction of
                 * something the backend has not made yet.
                 *
                 * A Java client works out an anvil's or a grid's result itself and reports it in the
                 * same click that filled the input - so a diamond dropped into an anvil arrives here
                 * as two changes, one of them an item appearing in a slot nothing left. That is
                 * exactly the shape the plan refuses, and it refused the whole click: the diamond
                 * went back and the player could not repair anything. Found live, with the plan's
                 * own words for it - "a slot gained an item that left no other slot".
                 *
                 * Dropped from the comparison rather than modelled. Nothing on this side is ever
                 * true about that slot: the backend does not fill it, and taking what it offers is
                 * a craft rather than a move, which is what the two branches above are for.
                 *
                 * The claim is kept, though. It is the only statement anything makes about that
                 * slot, and what a window sends back to the client would otherwise overwrite the
                 * result the client had just worked out for itself - see
                 * BedrockContainerWindow.contents.
                 */
                if (window instanceof BedrockContainerWindow container
                        && (container.combiner() == null
                                || !container.combiner().craft().computedHere())) {
                    WindowClickPlan.Stack claimed = stackOf(changed.stack());
                    container.predictResult(claimed.equals(WindowClickPlan.Stack.EMPTY)
                            ? null
                            : new ItemStack(claimed.itemId(), claimed.count()));
                }
                continue;
            }
            if (click.kind() == Java776Packets.ContainerClickKind.QUICK_MOVE
                    && window instanceof BedrockContainerWindow container && container.rearranged()
                    && slot < container.size() && !isHeld(container.rawItem(slot))
                    && !stackOf(changed.stack()).isEmpty()) {
                itemRequestsMovedSomething = true;
                slot = container.firstFreeSlot(after.keySet()).orElse(slot);
            }
            if (BedrockItemLock.of(itemAtLocked(window, slot)) == BedrockItemLock.IN_SLOT) {
                itemRequestsMovedSomething = true;
                return;
            }
            before.put(slot, stackOfLocked(window, slot));
            after.put(slot, stackOf(changed.stack()));
        }
        before.put(WindowClickPlan.CURSOR, stackOfLocked(window, WindowClickPlan.CURSOR));
        after.put(WindowClickPlan.CURSOR, stackOf(click.carried()));
        boolean dropsAllowed = click.kind() == Java776Packets.ContainerClickKind.THROW
                || (click.kind() == Java776Packets.ContainerClickKind.PICKUP
                        && click.slot() == OUTSIDE_THE_WINDOW);
        WindowClickPlan.Plan plan = WindowClickPlan.plan(before, after, dropsAllowed);
        if (plan.refused()) {
            logOnce("refused click " + plan.refusal(),
                    "made a click this side refused: " + plan.refusal());
            itemRequestsMovedSomething = true;
            return;
        }
        List<List<WindowClickPlan.Move>> batches = new ArrayList<>(plan.moves().size());
        for (WindowClickPlan.Move move : plan.moves()) {
            if (lockForbidsLocked(window, move)) {
                itemRequestsMovedSomething = true;
                return;
            }
            batches.add(List.of(move));
        }
        if (window.javaWindowId() == PLAYER_WINDOW && !plan.moves().isEmpty()) {
            // A real client opens its own inventory with an InteractPacket long before it clicks
            // anything in it, and a backend validates a request against a container it believes is
            // open. A chest needs none of this: the backend opened it itself.
            openBackendInventoryLocked();
        }
        currentMoves = batches;
    }

    /**
     * A click on the result of an anvil, which is one craft and never more than one.
     *
     * <p>How many come out is <b>not</b> decided here, and used to be. It was read off what the
     * client said it would be holding on the cursor after the click, which is the whole result for
     * an ordinary click and <em>nothing at all</em> for a shift-click: a quick move never touches
     * the cursor, so the claim was empty and the count fell to one. A stack of thirty-seven
     * shift-clicked out of an anvil was sent as one in and one out, and the backend refused every
     * one of them - {@code ITEM_REQUEST_ACTION_HANDLER_COMMIT_FAILED}, then
     * {@code INVALID_CRAFT_RESULT} as the client retried.
     *
     * <p>It is decided in {@link #sendCombinerCraftLocked} instead, from the input the craft spends,
     * which is a fact rather than a claim and is the same for both kinds of click.
     */
    private void planCombinerCraftLocked(JavaWindow window, ContainerClick click) {
        int destination = click.kind() == Java776Packets.ContainerClickKind.QUICK_MOVE
                ? WindowClickPlan.ANYWHERE
                : WindowClickPlan.CURSOR;
        /*
         * How much of each input the craft spends is the client's to say, and only the client's.
         *
         * A repair eats as many of the material as the damage needs - three diamonds out of four to
         * mend a pickaxe that is 1004 worn, one plank to mend a wooden one that is 11 worn - and
         * working that out here would need every item's maximum durability, which this side does not
         * have and cannot derive. The Java client runs the anvil's own menu locally, so it has
         * already done the arithmetic, and it reports the result in the changed slots of this very
         * click.
         *
         * Spending one of each is what this did before, and it is why a wooden pickaxe and a plank
         * repaired while a diamond pickaxe and four diamonds came back
         * ITEM_REQUEST_ACTION_HANDLER_COMMIT_FAILED: one diamond is not what that craft costs.
         */
        combinerSpend.clear();
        for (Java776Packets.ChangedSlot changed : click.changedSlots()) {
            combinerSpend.put(changed.slot(), stackOf(changed.stack()).count());
        }
        // The take empties the result slot, and the client says so in this same click. Without
        // this the window sent back afterwards goes on drawing the thing that was just taken.
        BedrockContainerWindow.Combiner taken = window instanceof BedrockContainerWindow container
                ? container.combiner()
                : null;
        if (taken != null && combinerSpend.containsKey(taken.resultSlot())) {
            ((BedrockContainerWindow) window).predictResult(null);
        }
        currentMoves = List.of(List.of(
                new WindowClickPlan.Move(WindowClickPlan.CRAFTED, destination, 1, false)));
    }

    /**
     * What the client says each slot of a combiner will hold once its result has been taken.
     *
     * <p>Filled by the click that takes the result and read by the request that answers it. Empty
     * for anything the client said nothing about, which falls back to spending one.
     */
    private final Map<Integer, Integer> combinerSpend = new LinkedHashMap<>();

    /**
     * The request an anvil's result is taken with.
     *
     * <p>Every field is the shape a real 1.26.44 client sent on this wire, which is three actions
     * and no fourth - there is no {@code CRAFT_RESULTS_DEPRECATED} echo here, though every other
     * craft carries one. The typed name rides in the request rather than in the action.
     */
    private BedrockPacket sendCombinerCraftLocked(
            BedrockContainerWindow window, WindowClickPlan.Move move) {
        BedrockContainerWindow.Combiner combiner = window.combiner();
        if (combiner == null) {
            return null;
        }
        List<ItemStackRequestAction> actions = new ArrayList<>();
        List<PositionBefore> undo = new ArrayList<>();
        actions.add(BedrockItemActions.craftRecipeOptional(0, 0));
        List<Integer> occupied = new ArrayList<>();
        for (int inputSlot : combiner.inputSlots()) {
            ItemData held = window.rawItem(inputSlot);
            if (held != null && !held.isNull() && held.getCount() > 0) {
                occupied.add(inputSlot);
            }
        }
        if (occupied.isEmpty()) {
            // A result taken out of an empty anvil, which the client drew and the backend will not
            // honour. Nothing is sent and the window is put back.
            return null;
        }
        /*
         * A rename spends the whole stack and a repair spends one of each - and how many that is
         * is a fact about the craft rather than anything the client says.
         *
         * An anvil holding one item and a typed name renames every one of them in a single craft on
         * both editions: sixty-two sheets of paper go in and sixty-two come out. Anything with a
         * second input is a different craft - two items in and one out - which is also what every
         * other combiner window does.
         *
         * Both wrong answers here have been seen live and neither looks wrong in the code:
         *
         *  - consuming one against a take of sixty-two is refused outright, which is a stack that
         *    will not rename at all;
         *  - making both ends one renames one sheet out of sixty-two and silently eats the other
         *    sixty-one, which is worse because it looks like it worked.
         *
         * The count used to be read off what the client said it would be holding after the click.
         * That is the whole result for an ordinary click and *nothing at all* for a shift-click,
         * because a quick move never touches the cursor - so a stack of thirty-seven shift-clicked
         * out of an anvil went out as one in and one out and the backend refused every one of them.
         * The input is the answer to both kinds of click.
         */
        boolean renameOnly = combiner.named() && occupied.size() == 1;
        int count = renameOnly ? Math.max(1, window.rawItem(occupied.get(0)).getCount()) : 1;
        int consumed = count;
        int materialHeld = 0;
        int materialSpent = 0;
        ItemData first = null;
        for (int inputSlot : occupied) {
            ItemData held = window.rawItem(inputSlot);
            ItemStackRequestSlotData from = addressLocked(window, inputSlot, held);
            if (from == null) {
                return null;
            }
            if (first == null) {
                first = held;
            }
            Integer leaves = combinerSpend.get(inputSlot);
            int spend = leaves == null
                    ? (renameOnly ? Math.min(consumed, held.getCount()) : 1)
                    : Math.max(1, Math.min(held.getCount(), held.getCount() - leaves));
            if (inputSlot != occupied.get(0)) {
                // The second occupied input is the material a repair or a combine spends. How much
                // of it went is the only measure of how far the repair got - see `landed` below.
                materialHeld = held.getCount();
                materialSpent = spend;
            }
            actions.add(BedrockItemActions.consume(spend, from));
            undo.add(new PositionBefore(inputSlot, held));
            int remaining = held.getCount() - spend;
            setAtLocked(window, inputSlot,
                    remaining <= 0 ? null : held.toBuilder().count(remaining).build());
        }
        int destination = move.to() == WindowClickPlan.ANYWHERE
                ? whereACraftFitsLocked(window, first)
                : move.to();
        if (destination == NOWHERE) {
            return null;
        }
        int requestId = nextItemRequestId;
        ItemData landing = itemAtLocked(window, destination);
        ItemStackRequestSlotData to = addressLocked(window, destination, landing);
        if (to == null) {
            return null;
        }
        actions.add(BedrockItemActions.transfer(
                count, BedrockItemActions.createdOutput(requestId), to));
        undo.add(new PositionBefore(destination, landing));
        // What lands is the input under the name that was typed, written out in full here rather
        // than waited for. The backend answers an accepted rename with `result=OK` and *no changed
        // slot*, and says nothing about the inventory afterwards - the corrected stack arrives only
        // with the next container it opens. A live test found exactly that: the renamed item came
        // out under its old name and stayed wrong until the anvil was opened again.
        /*
         * What lands, and the one thing about it this side can state.
         *
         * A rename is exact: the item that went in, under the name that was typed. A repair is not -
         * how much of the damage a unit of material mends is a quarter of that item's maximum
         * durability, and this side has no maximum for anything. So the item would land still
         * carrying the wear it went in with, and look unrepaired until the backend next stated it,
         * which is what a player reported: "it looks the same until I reopen the anvil".
         *
         * There is one case that *is* exact, and it comes out of the game's own loop rather than a
         * guess. `AnvilMenu.createResult` repairs a step at a time and stops when either the damage
         * reaches zero or the material runs out:
         *
         *     step = min(damage, maxDamage / 4)
         *     while (step > 0 && units < material.getCount()) { damage -= step; units++; ... }
         *
         * So <b>if the craft spent fewer units than were there, the loop ended on the damage rather
         * than on the material, and the item came out with none left</b>. Read out of the pinned
         * client's bytecode. When every unit was spent the answer is unknown and the wear is left
         * alone, which the first correction after that will put right.
         */
        ItemData landed = combiner.named()
                ? BedrockItemText.renamed(first, typedItemName)
                : first;
        if (materialHeld > 0 && materialSpent > 0 && materialSpent < materialHeld) {
            landed = BedrockItemWear.worn(landed, 0);
        }
        setAtLocked(window, destination, landed.toBuilder().count(count).build());
        nextItemRequestId -= 2;
        outstandingRequestId = requestId;
        outstandingUndo = new ItemRequestUndo(window, List.copyOf(undo));
        itemRequestSentAt = System.nanoTime();
        itemRequestsMovedSomething = true;
        String[] filterStrings = combiner.named()
                ? new String[] {typedItemName == null ? "" : typedItemName}
                : new String[0];
        return BedrockItemActions.request(
                requestId, filterStrings, actions.toArray(new ItemStackRequestAction[0]));
    }

    private BedrockPacket sendStationCraftLocked(
            BedrockContainerWindow window, WindowClickPlan.Move move) {
        BedrockStationCraft.Plan plan = BedrockStationCraft.plan(window, stationRecipes,
                inventory::translate, move.to() == WindowClickPlan.ANYWHERE).orElse(null);
        if (plan == null) {
            return null;
        }
        int destination = move.to() == WindowClickPlan.ANYWHERE
                ? whereACraftFitsLocked(window, plan.result())
                : move.to();
        if (destination == NOWHERE) {
            return null;
        }
        ItemData landing = itemAtLocked(window, destination);
        ItemStackRequestSlotData to = addressLocked(window, destination, landing);
        if (to == null) {
            return null;
        }
        plan = BedrockStationCraft.fitting(plan,
                landing == null || landing.isNull() ? 0 : landing.getCount());
        int requestId = nextItemRequestId;
        List<ItemStackRequestAction> actions = new ArrayList<>();
        List<PositionBefore> undo = new ArrayList<>();
        if (window.combiner().craft() == BedrockContainerWindow.Craft.GRINDSTONE) {
            actions.add(BedrockItemActions.craftGrindstone(plan.recipeNetId(), plan.times()));
        } else {
            actions.add(BedrockItemActions.craftRecipe(plan.recipeNetId(), plan.times()));
            if (window.combiner().craft() != BedrockContainerWindow.Craft.STONECUTTER) {
                actions.add(BedrockItemActions.craftResults(plan.result(), plan.times()));
            }
        }
        Map<Integer, ItemData> spent = new LinkedHashMap<>();
        for (Map.Entry<Integer, Integer> spend : plan.spends().entrySet()) {
            ItemData held = window.rawItem(spend.getKey());
            ItemStackRequestSlotData from = addressLocked(window, spend.getKey(), held);
            if (from == null) {
                return null;
            }
            actions.add(BedrockItemActions.consume(spend.getValue(), from));
            undo.add(new PositionBefore(spend.getKey(), held));
            spent.put(spend.getKey(), held);
        }
        Map<Integer, Integer> planned = plan.spends();
        int count = plan.result().getCount() * plan.times();
        actions.add(BedrockItemActions.transfer(count, BedrockItemActions.createdOutput(requestId), to));
        undo.add(new PositionBefore(destination, landing));
        for (Map.Entry<Integer, ItemData> before : spent.entrySet()) {
            ItemData held = before.getValue();
            int remaining = held.getCount() - planned.get(before.getKey());
            setAtLocked(window, before.getKey(),
                    remaining <= 0 ? null : held.toBuilder().count(remaining).build());
        }
        int already = landing == null || landing.isNull() ? 0 : landing.getCount();
        setAtLocked(window, destination, plan.result().toBuilder().count(already + count).build());
        nextItemRequestId -= 2;
        outstandingRequestId = requestId;
        outstandingUndo = new ItemRequestUndo(window, List.copyOf(undo));
        itemRequestSentAt = System.nanoTime();
        itemRequestsMovedSomething = true;
        return BedrockItemActions.request(requestId, actions.toArray(new ItemStackRequestAction[0]));
    }

    private BedrockPacket sendMenuCraftLocked(
            BedrockContainerWindow window, WindowClickPlan.Move move) {
        BedrockStationCraft.Plan plan = BedrockStationCraft.plan(window, stationRecipes,
                inventory::translate, false).orElse(null);
        if (plan == null) {
            return null;
        }
        int destination = move.to() == WindowClickPlan.ANYWHERE
                ? whereACraftFitsLocked(window, plan.result())
                : move.to();
        if (destination == NOWHERE) {
            return null;
        }
        ItemData landing = itemAtLocked(window, destination);
        ItemStackRequestSlotData to = addressLocked(window, destination, landing);
        if (to == null) {
            return null;
        }
        int requestId = nextItemRequestId;
        List<ItemStackRequestAction> actions = new ArrayList<>();
        actions.add(BedrockMenuCraft.action(window, multiRecipes));
        List<PositionBefore> undo = new ArrayList<>();
        for (Map.Entry<Integer, Integer> spend : plan.spends().entrySet()) {
            ItemData held = window.rawItem(spend.getKey());
            ItemStackRequestSlotData from = addressLocked(window, spend.getKey(), held);
            if (from == null) {
                return null;
            }
            actions.add(BedrockItemActions.consume(spend.getValue(), from));
            undo.add(new PositionBefore(spend.getKey(), held));
        }
        int count = plan.result().getCount();
        actions.add(BedrockItemActions.transfer(count, BedrockItemActions.createdOutput(requestId), to));
        undo.add(new PositionBefore(destination, landing));
        for (PositionBefore before : undo.subList(0, undo.size() - 1)) {
            ItemData held = before.item();
            int remaining = held.getCount() - plan.spends().get(before.position());
            setAtLocked(window, before.position(),
                    remaining <= 0 ? null : held.toBuilder().count(remaining).build());
        }
        int already = isHeld(landing) ? landing.getCount() : 0;
        setAtLocked(window, destination, plan.result().toBuilder().count(already + count).build());
        nextItemRequestId -= 2;
        outstandingRequestId = requestId;
        outstandingUndo = new ItemRequestUndo(window, List.copyOf(undo));
        itemRequestSentAt = System.nanoTime();
        itemRequestsMovedSomething = true;
        TextProcessingEventOrigin origin = BedrockMenuCraft.textOrigin(window.combiner().craft());
        ItemStackRequestPacket request =
                BedrockItemActions.request(requestId, actions.toArray(new ItemStackRequestAction[0]));
        if (origin != null) {
            request.getRequests().set(0, new ItemStackRequest(requestId,
                    actions.toArray(new ItemStackRequestAction[0]), new String[0], origin));
        }
        return request;
    }

    /** One position of a window as a Java client would draw it, the cursor included. */
    private WindowClickPlan.Stack stackOfLocked(JavaWindow window, int position) {
        ItemData item = itemAtLocked(window, position);
        // What the client was actually sent for this position, placeholder and all: a click is
        // matched against what it can see, not against what the backend really holds.
        return inventory.translateForDisplay(item)
                .map(stack -> WindowClickPlan.Stack.of(stack.itemId(), stack.count()))
                .orElse(WindowClickPlan.Stack.EMPTY);
    }

    /** One position as the client claims it will be after its own click. */
    private static WindowClickPlan.Stack stackOf(Java776Packets.HashedStack claimed) {
        return claimed == null || !claimed.present()
                ? WindowClickPlan.Stack.EMPTY
                : WindowClickPlan.Stack.of(claimed.itemId(), claimed.count());
    }

    /** What the backend last said is at one position of a window, or on the cursor. */
    private ItemData itemAtLocked(JavaWindow window, int position) {
        return position == WindowClickPlan.CURSOR ? inventory.cursor() : window.rawItem(position);
    }

    /** Puts an item at one position of a window, or on the cursor. */
    private void setAtLocked(JavaWindow window, int position, ItemData item) {
        if (position == WindowClickPlan.CURSOR) {
            inventory.holdOnCursor(item);
        } else {
            window.set(position, item);
        }
    }

    /** How Bedrock addresses one position of a window, or null for one it has no name for. */
    private ItemStackRequestSlotData addressLocked(JavaWindow window, int position, ItemData item) {
        int netId = item == null ? 0 : item.getNetId();
        if (position == WindowClickPlan.CURSOR) {
            return BedrockItemActions.cursor(netId);
        }
        Optional<BedrockInventory.BedrockSlot> address = window.slotAddress(position);
        return address.map(slot -> BedrockItemActions.slot(slot.container(), slot.slot(), netId))
                .orElse(null);
    }

    /**
     * Builds one move's request and applies it to this side's view, remembering what to put back.
     *
     * <p>The move is applied as it is sent because the client applied it before sending: until the
     * backend answers, both sides believe it happened, and the answer either confirms that or is a
     * refusal that has to put both of them back.
     *
     * @return the request, or null for a move naming a slot Bedrock has no address for
     */
    private BedrockPacket sendMovesLocked(JavaWindow window, List<WindowClickPlan.Move> batch) {
        if (batch.size() == 1 && batch.get(0).from() == WindowClickPlan.CRAFTED) {
            if (window instanceof BedrockContainerWindow container && container.combiner() != null) {
                return switch (container.combiner().craft()) {
                    case ANVIL -> sendCombinerCraftLocked(container, batch.get(0));
                    case LOOM, CARTOGRAPHY -> sendMenuCraftLocked(container, batch.get(0));
                    default -> sendStationCraftLocked(container, batch.get(0));
                };
            }
            return sendCraftLocked(window, batch.get(0));
        }
        List<ItemStackRequestAction> actions = new ArrayList<>(batch.size());
        List<PositionBefore> undo = new ArrayList<>(batch.size() * 2);
        for (WindowClickPlan.Move move : batch) {
            if (!appendMoveLocked(window, move, actions, undo)) {
                return null;
            }
        }
        if (actions.isEmpty()) {
            return null;
        }
        int requestId = nextItemRequestId;
        nextItemRequestId -= 2;
        outstandingRequestId = requestId;
        outstandingUndo = new ItemRequestUndo(window, List.copyOf(undo));
        itemRequestSentAt = System.nanoTime();
        itemRequestsMovedSomething = true;
        return BedrockItemActions.request(
                requestId, actions.toArray(new ItemStackRequestAction[0]));
    }

    /**
     * Adds one move to a request being built, and applies it to this side's view.
     *
     * @return false for a move naming a slot Bedrock has no address for, which abandons the batch
     */
    private boolean appendMoveLocked(
            JavaWindow window,
            WindowClickPlan.Move move,
            List<ItemStackRequestAction> actions,
            List<PositionBefore> undo
    ) {
        ItemData source = itemAtLocked(window, move.from());
        if (source == null || source.isNull() || source.getCount() <= 0) {
            return false;
        }
        ItemStackRequestSlotData from = addressLocked(window, move.from(), source);
        if (from == null) {
            return false;
        }
        int count = Math.max(1, Math.min(move.count(), source.getCount()));
        ItemStackRequestAction action;
        if (move.to() == WindowClickPlan.DROPPED) {
            action = BedrockItemActions.drop(count, from);
            undo.add(new PositionBefore(move.from(), source));
            int remaining = source.getCount() - count;
            setAtLocked(window, move.from(),
                    remaining <= 0 ? null : source.toBuilder().count(remaining).build());
        } else {
            ItemData target = itemAtLocked(window, move.to());
            ItemStackRequestSlotData to = addressLocked(window, move.to(), target);
            if (to == null) {
                return false;
            }
            undo.add(new PositionBefore(move.from(), source));
            undo.add(new PositionBefore(move.to(), target));
            if (move.swap()) {
                action = BedrockItemActions.swap(from, to);
                setAtLocked(window, move.from(), target);
                setAtLocked(window, move.to(), source);
            } else {
                action = BedrockItemActions.transfer(count, from, to);
                int remaining = source.getCount() - count;
                setAtLocked(window, move.from(),
                        remaining <= 0 ? null : source.toBuilder().count(remaining).build());
                boolean landingEmpty = target == null || target.isNull() || target.getCount() <= 0;
                ItemData landing = landingEmpty ? source : target;
                int landed = (landingEmpty ? 0 : target.getCount()) + count;
                setAtLocked(window, move.to(), landing.toBuilder().count(landed).build());
            }
        }
        actions.add(action);
        return true;
    }

    /**
     * The backend's answer to one move.
     *
     * <p>An accepted move is answered with the slots it changed and the stack network id each of
     * them now carries, and <b>those ids are the point</b>: Bedrock gives a stack a new one whenever
     * its count changes, so the next move of the same plan has to name what this answer said. A
     * refused one puts back exactly what the move touched and abandons the rest of the plan, because
     * every move after it was worked out from a window that never came to be.
     */
    private void onItemStackResponse(ItemStackResponsePacket packet) {
        boolean refused = false;
        boolean answered = false;
        synchronized (bedrockLock) {
            for (ItemStackResponse response : packet.getEntries()) {
                if (outstandingRequestId == NO_ITEM_REQUEST
                        || response.getRequestId() != outstandingRequestId) {
                    continue;
                }
                outstandingRequestId = NO_ITEM_REQUEST;
                answered = true;
                if (response.getResult() == ItemStackResponseStatus.OK) {
                    applyResponseLocked(response);
                    outstandingUndo = null;
                    continue;
                }
                logOnce("item request refused " + response.getResult(),
                        "had an inventory move refused by the backend: " + response.getResult());
                undoLocked();
                abandonItemRequestsLocked();
                refused = true;
            }
        }
        if (answered) {
            driveItemRequests();
        }
        if (refused) {
            sendOpenWindows();
        }
    }

    /** Writes the counts and the new stack network ids an accepted move produced. */
    private void applyResponseLocked(ItemStackResponse response) {
        List<ItemStackResponseContainer> containers = response.getContainers();
        if (containers == null) {
            return;
        }
        for (ItemStackResponseContainer container : containers) {
            ContainerSlotType kind = container.getContainerName() == null
                    ? null
                    : container.getContainerName().getContainer();
            List<ItemStackResponseSlot> items = container.getItems();
            if (kind == null || items == null) {
                continue;
            }
            for (ItemStackResponseSlot item : items) {
                applyResponseSlotLocked(kind, item.getSlot(), item.getCount(),
                        item.getStackNetworkId(), item.getDurabilityCorrection());
            }
        }
    }

    /**
     * One slot of one kind of container, wherever in this side's windows it lives.
     *
     * <p>The wear is the field this whole path exists for as much as the count is. A backend states
     * how worn a tool is <b>nowhere else</b>: the item it hands over carries no {@code Damage} tag
     * and a zero beside its count, at join, in a container, and after every single break. What it
     * sends instead is a {@code durabilityCorrection} in the answer to the request that wore the
     * tool - which is why a block broken on this wire is answered by a stack response naming the
     * held slot and carrying no item at all, and why that answer used to be read for its count and
     * thrown away.
     */
    private void applyResponseSlotLocked(
            ContainerSlotType kind, int index, int count, int netId, int wear) {
        if (wear != BedrockInventory.NO_WEAR_STATED && reportedWear < MAX_REPORTED_WEAR) {
            reportedWear++;
            safeLog("EndlinkJava was told how worn a stack is: " + kind + "[" + index + "] wear "
                    + wear + " count " + count);
        }
        if (kind == ContainerSlotType.CURSOR) {
            inventory.applyCursorResponse(count, netId, wear);
            return;
        }
        BedrockContainerWindow open = openWindow;
        if (open != null) {
            // A chest's slots are addressed by the index they are drawn at; a crafting table's grid
            // is a run of the UI container beginning at 32, and the two have to be told apart here
            // or a craft's answer would be written nine slots away from the squares it emptied.
            OptionalInt windowSlot = open.windowSlotOfBedrockSlot(kind, index);
            if (windowSlot.isPresent()) {
                open.applyResponse(windowSlot.getAsInt(), count, netId, wear);
                return;
            }
        }
        OptionalInt javaSlot = switch (kind) {
            case HOTBAR, INVENTORY, HOTBAR_AND_INVENTORY ->
                    BedrockInventory.javaSlot(ContainerId.INVENTORY, index);
            case ARMOR -> BedrockInventory.javaSlot(ContainerId.ARMOR, index);
            case OFFHAND -> BedrockInventory.javaSlot(ContainerId.OFFHAND, index);
            // The player's own 2x2 grid. Nothing else says what is in it: a backend sends no
            // inventory content for the UI container as it changes, only the answer to the request
            // that changed it, so this is the whole of how the grid is kept.
            case CRAFTING_INPUT -> BedrockInventory.javaSlot(ContainerId.UI, index);
            default -> OptionalInt.empty();
        };
        if (javaSlot.isPresent()) {
            inventory.applyResponse(javaSlot.getAsInt(), count, netId, wear);
        }
    }

    /**
     * How many wear corrections have been named in the log, so the first few can be read and the
     * rest are silent. A player mining says one per block.
     */
    private int reportedWear;

    /** Enough to read the shape of the numbers off a log, and few enough to be free. */
    private static final int MAX_REPORTED_WEAR = 12;

    /**
     * The backend's recipe list, which is the only thing that can fill a result slot.
     *
     * <p>It arrives once at join and again after a switch, and a backend that has fewer or more
     * recipes than the last one is answered by its own.
     */
    private void onBackendCraftingData(CraftingDataPacket packet) {
        BedrockRecipes read = BedrockRecipes.read(packet, facts::itemTagMembers);
        // The same list, read a second time for something else entirely: sixteen of its recipes
        // pair a coloured wool with a banner of one aux value, which is the only statement anywhere
        // of which Bedrock banner is which colour. See BedrockBannerColours.
        BedrockBannerColours colours = BedrockBannerColours.read(packet);
        boolean changed;
        synchronized (bedrockLock) {
            recipes = read;
            stationRecipes = BedrockStationRecipes.read(packet, facts::itemTagMembers);
            inventory.banners(colours);
            multiRecipes.clear();
            packet.getMultiData().forEach(multi -> multiRecipes.put(multi.getUuid(), multi.getNetId()));
            packet.getMultiData().forEach(multi -> logOnce("multi recipe " + multi.getUuid(),
                    "was sent a multi recipe " + multi.getUuid() + " as " + multi.getNetId()));
            changed = refreshCraftingResultLocked();
        }
        // Said every time, not only when something looks wrong. A list that arrives empty and a list
        // that is read and thrown away are the same empty result slot to a player, and this number
        // is the only thing that tells the two apart.
        safeLog("EndlinkJava " + read.summary());
        safeLog("EndlinkJava " + colours.summary());
        safeLog("EndlinkJava read " + stationRecipes.cuts().size() + " stonecutter and "
                + stationRecipes.smithing().size() + " smithing recipes, of "
                + packet.getSmithingTransformData().size() + " transforms and "
                + packet.getSmithingTrimData().size() + " trims sent");
        if (changed) {
            sendOpenWindows();
        }
        sendRecipeBook();
        sendStationRecipes();
    }

    /**
     * Works out what every open grid makes and writes it into that window's result slot.
     *
     * <p>Called with {@link #bedrockLock} held, immediately before any window is sent - which is
     * every point at which the grid can have changed, because a backend says nothing about the UI
     * container as it changes and the only word about it is the answer to the request that changed
     * it.
     *
     * @return whether a result slot now holds something different
     */
    private boolean refreshCraftingResultLocked() {
        boolean changed = refreshCraftingResultLocked(inventory);
        BedrockContainerWindow open = openWindow;
        if (open != null) {
            changed |= refreshCraftingResultLocked(open);
        }
        return changed;
    }

    private boolean refreshCraftingResultLocked(JavaWindow window) {
        if (window instanceof BedrockContainerWindow container && container.combiner() != null
                && container.combiner().craft().computedHere()) {
            ItemData made = BedrockStationCraft
                    .plan(container, stationRecipes, inventory::translate, false)
                    .map(BedrockStationCraft.Plan::result)
                    .orElse(null);
            return container.set(container.combiner().resultSlot(), made).isPresent();
        }
        JavaWindow.CraftingGrid grid = window.craftingGrid().orElse(null);
        if (grid == null) {
            return false;
        }
        ItemData result = craftedLocked(window, grid)
                .map(BedrockRecipes.Recipe::result)
                .map(JavaPlaySession::offered)
                .orElse(null);
        return window.set(JavaWindow.JAVA_RESULT_SLOT, result).isPresent();
    }

    /** What one window's grid makes, matched against the backend's own list. */
    private Optional<BedrockRecipes.Recipe> craftedLocked(
            JavaWindow window, JavaWindow.CraftingGrid grid) {
        ItemData[] squares = new ItemData[grid.slots()];
        int[] javaItemIds = new int[squares.length];
        for (int square = 0; square < squares.length; square++) {
            squares[square] = window.rawItem(JavaWindow.JAVA_GRID_START + square);
            // An ingredient named by a tag is a list of Java item ids, so a square that satisfies
            // one has to be named on that side too. See BedrockRecipes.
            javaItemIds[square] = inventory.translate(squares[square])
                    .map(ItemStack::itemId)
                    .orElse(BedrockRecipes.NO_JAVA_ITEM);
        }
        return recipes.match(squares, javaItemIds, grid.width(), grid.height());
    }

    /**
     * The result as it is offered rather than as it is held: the recipe's own item with no stack
     * network id on it.
     *
     * <p>An id would be a lie. Bedrock issues one when it issues a stack, and this stack does not
     * exist yet - the request that takes it names the request's own id in its place.
     */
    private static ItemData offered(ItemData result) {
        return result == null ? null : result.toBuilder().usingNetId(false).netId(0).build();
    }

    /**
     * A click on a result slot, which is a recipe being made rather than a stack being moved.
     *
     * <p>One move per craft, each carried out on its own and each matched again as it goes: a
     * shift-click asks for as many as the grid allows, and every one of them empties the squares the
     * next one has to be made from.
     */
    private void planCraftLocked(
            JavaWindow window, JavaWindow.CraftingGrid grid, ContainerClick click) {
        if (craftedLocked(window, grid).isEmpty()) {
            // The client took something the backend's own list does not agree the grid makes. It
            // has already drawn that, so the window has to be sent back to undraw it.
            logOnce("craft of nothing",
                    "took a crafting result this side could not name a recipe for");
            itemRequestsMovedSomething = true;
            return;
        }
        int destination = click.kind() == Java776Packets.ContainerClickKind.QUICK_MOVE
                ? WindowClickPlan.ANYWHERE
                : WindowClickPlan.CURSOR;
        int crafts = craftsAskedForLocked(window, grid, click);
        List<List<WindowClickPlan.Move>> moves = new ArrayList<>(crafts);
        for (int craft = 0; craft < crafts; craft++) {
            // One craft per request: each spends the squares the next is made from, so the backend
            // has to answer one before the next can name what is left.
            moves.add(List.of(
                    new WindowClickPlan.Move(WindowClickPlan.CRAFTED, destination, 1, false)));
        }
        currentMoves = List.copyOf(moves);
        if (window.javaWindowId() == PLAYER_WINDOW && !moves.isEmpty()) {
            // As for any other click in the player's own window: a backend validates a request
            // against a container it believes is open, and Java has no packet that opens one.
            openBackendInventoryLocked();
        }
    }

    /**
     * How many times the click asks for the recipe to be made.
     *
     * <p>A plain pick-up is read from the client's own answer: it takes one craft onto the cursor
     * and says so by the square it leaves one lighter. Bounded by what this side believes is in the
     * grid, because the claim is the client's and a stale or mischievous one must not ask for more
     * crafts than there are ingredients for.
     *
     * <p><b>A shift-click is not read from the client, because the client does not know.</b> Java
     * repeats the move while the result slot still holds the same thing, and on a client that slot
     * empties after the first - only a server refills it. So the client predicts one craft however
     * many the grid could make, and a side that believed it made the player click again for every
     * one of them. The answer is the grid's: as many as its barest square allows.
     */
    private int craftsAskedForLocked(
            JavaWindow window, JavaWindow.CraftingGrid grid, ContainerClick click) {
        int claimed = 0;
        for (Java776Packets.ChangedSlot changed : click.changedSlots()) {
            if (!grid.holds(changed.slot())) {
                continue;
            }
            claimed = Math.max(claimed, stackOfLocked(window, changed.slot()).count()
                    - stackOf(changed.stack()).count());
        }
        int possible = Integer.MAX_VALUE;
        for (int square = 0; square < grid.slots(); square++) {
            ItemData held = window.rawItem(JavaWindow.JAVA_GRID_START + square);
            if (held != null && !held.isNull() && held.getCount() > 0) {
                possible = Math.min(possible, held.getCount());
            }
        }
        if (possible == Integer.MAX_VALUE) {
            return 0;
        }
        return click.kind() == Java776Packets.ContainerClickKind.QUICK_MOVE
                ? possible
                : Math.max(1, Math.min(claimed, possible));
    }

    /**
     * One craft, built the way a real Bedrock client builds one.
     *
     * <p>Read off a real client making a wooden pickaxe at a table on this wire. Five kinds of
     * action, in this order, and the order is the packet's own:
     *
     * <pre>
     * CRAFT_RECIPE recipeNetworkId=1593 crafts=1
     * CRAFT_RESULTS_DEPRECATED timesCrafted=1 results=[minecraft:wooden_pickaxe x1]
     * CONSUME count=1 from=CRAFTING_INPUT[32] netId=470     (one per occupied square)
     * ...
     * PLACE count=1 from=CREATED_OUTPUT[50] netId=-217 to=HOTBAR_AND_INVENTORY[1] netId=0
     * </pre>
     *
     * <p>Two things in that are not guessable and both were read: the result stands in
     * {@code CREATED_OUTPUT[50]} carrying <em>the request's own id</em> as its stack network id, and
     * every occupied square is named individually with the id this side holds for it. The last
     * action is a {@code TAKE} instead when the destination is the cursor, which is the same rule
     * every other move here follows and is what the capture shows for a result taken by hand.
     *
     * @return the request, or null for a craft that can no longer be made
     */
    private BedrockPacket sendCraftLocked(JavaWindow window, WindowClickPlan.Move move) {
        JavaWindow.CraftingGrid grid = window.craftingGrid().orElse(null);
        if (grid == null) {
            return null;
        }
        // Matched again rather than remembered: the craft before this one spent a square, and a grid
        // that no longer makes what it made is a request the backend would refuse.
        BedrockRecipes.Recipe recipe = craftedLocked(window, grid).orElse(null);
        if (recipe == null) {
            return null;
        }
        ItemData result = offered(recipe.result());
        int destination = move.to() == WindowClickPlan.ANYWHERE
                ? whereACraftFitsLocked(window, result)
                : move.to();
        if (destination == NOWHERE) {
            return null;
        }
        ItemData landing = itemAtLocked(window, destination);
        ItemStackRequestSlotData to = addressLocked(window, destination, landing);
        if (to == null) {
            return null;
        }
        int requestId = nextItemRequestId;
        List<ItemStackRequestAction> actions = new ArrayList<>();
        List<PositionBefore> undo = new ArrayList<>();
        actions.add(BedrockItemActions.craftRecipe(recipe.netId(), 1));
        actions.add(BedrockItemActions.craftResults(result, 1));
        for (int square = 0; square < grid.slots(); square++) {
            int windowSlot = JavaWindow.JAVA_GRID_START + square;
            ItemData held = window.rawItem(windowSlot);
            if (held == null || held.isNull() || held.getCount() <= 0) {
                continue;
            }
            ItemStackRequestSlotData from = addressLocked(window, windowSlot, held);
            if (from == null) {
                return null;
            }
            actions.add(BedrockItemActions.consume(1, from));
            undo.add(new PositionBefore(windowSlot, held));
            int remaining = held.getCount() - 1;
            setAtLocked(window, windowSlot,
                    remaining <= 0 ? null : held.toBuilder().count(remaining).build());
        }
        actions.add(BedrockItemActions.transfer(
                result.getCount(), BedrockItemActions.createdOutput(requestId), to));
        undo.add(new PositionBefore(destination, landing));
        boolean landingEmpty = landing == null || landing.isNull() || landing.getCount() <= 0;
        setAtLocked(window, destination, landingEmpty
                ? result
                : landing.toBuilder().count(landing.getCount() + result.getCount()).build());
        nextItemRequestId -= 2;
        outstandingRequestId = requestId;
        outstandingUndo = new ItemRequestUndo(window, List.copyOf(undo));
        itemRequestSentAt = System.nanoTime();
        itemRequestsMovedSomething = true;
        return BedrockItemActions.request(
                requestId, actions.toArray(new ItemStackRequestAction[0]));
    }

    /** What {@link #whereACraftFitsLocked} answers when the player has nowhere to put a craft. */
    private static final int NOWHERE = Integer.MIN_VALUE;

    /**
     * The tallest stack a craft is merged into.
     *
     * <p>Sixty-four is every stackable item's own limit in both editions, and the items whose limit
     * is lower are exactly the ones {@link #stacksWith} refuses to merge for want of proof.
     */
    private static final int MAX_MERGED_STACK = 64;

    /**
     * The player's own slots in the order Java fills them from a result slot: the hotbar backwards
     * from its last slot, and then the pack backwards from its bottom row.
     */
    private static final int[] PLAYER_SLOTS_FILLED_LAST_FIRST = playerSlotsFilledLastFirst();

    /**
     * Where a shift-crafted result goes.
     *
     * <p>Java fills its own slots from the end backwards when a result is shift-clicked - the hotbar
     * from its last slot, then the pack from its bottom row - so that is the order tried here, and
     * it is the order the client has already drawn.
     *
     * <p>A stack is only merged into when something proves the item stacks at all: either the slot
     * already holds more than one of it, or the recipe makes more than one at a time. Nothing on
     * either wire says how tall a stack of a given item may be, and a second axe put onto the first
     * is a request the backend refuses - so where there is no proof, an empty slot is used instead.
     * The window is sent again when the click settles, so the client agrees either way.
     */
    private int whereACraftFitsLocked(JavaWindow window, ItemData result) {
        int empty = NOWHERE;
        for (int javaSlot : PLAYER_SLOTS_FILLED_LAST_FIRST) {
            OptionalInt windowSlot = window.windowSlotOfPlayerSlot(javaSlot);
            if (windowSlot.isEmpty()) {
                continue;
            }
            ItemData held = window.rawItem(windowSlot.getAsInt());
            if (held == null || held.isNull() || held.getCount() <= 0) {
                if (empty == NOWHERE) {
                    empty = windowSlot.getAsInt();
                }
                continue;
            }
            if (stacksWith(held, result)) {
                return windowSlot.getAsInt();
            }
        }
        return empty;
    }

    /** Whether a craft's result can be added to what a slot already holds. */
    private static boolean stacksWith(ItemData held, ItemData result) {
        if (held.getDefinition() == null || result.getDefinition() == null
                || held.getDefinition().getRuntimeId() != result.getDefinition().getRuntimeId()
                || held.getDamage() != result.getDamage()) {
            return false;
        }
        boolean stackable = held.getCount() > 1 || result.getCount() > 1;
        return stackable && held.getCount() + result.getCount() <= MAX_MERGED_STACK;
    }

    private static int[] playerSlotsFilledLastFirst() {
        int[] order = new int[BedrockContainerWindow.PLAYER_SLOTS];
        int at = 0;
        for (int slot = BedrockInventory.JAVA_HOTBAR_START + BedrockInventory.JAVA_HOTBAR_SLOTS - 1;
                slot >= BedrockInventory.JAVA_HOTBAR_START; slot--) {
            order[at++] = slot;
        }
        for (int slot = BedrockInventory.JAVA_HOTBAR_START - 1;
                slot >= BedrockInventory.JAVA_PACK_START; slot--) {
            order[at++] = slot;
        }
        return order;
    }

    /**
     * Sends the recipe book, which is the whole of what a Java client knows about crafting.
     *
     * <p>A Java client's book lists what the server gave it and nothing else. It works out no recipe
     * of its own, so a translation that never sends this is a book the player opens to find empty -
     * however well the grid itself works, and however many recipes this side is matching against.
     *
     * <p>Sent in batches because there are around two thousand of them, and with {@code replace} on
     * the first so a backend switch replaces the last backend's book rather than adding to it.
     */
    private void sendRecipeBook() {
        List<BedrockRecipes.Recipe> listed;
        synchronized (bedrockLock) {
            if (!joined) {
                return;
            }
            listed = recipes.recipes();
        }
        if (listed.isEmpty()) {
            return;
        }
        // On a thread of its own, and this is not tidiness. Building two thousand book entries is
        // the better part of a second of work, and the one moment it is asked for is a backend
        // switch - which is also when a whole world is arriving. Done on the thread that consumes
        // the backend's packets, it stops consuming them for that second, the host's queue for this
        // session fills behind it, and the player is disconnected for falling behind.
        int generation = recipeBookGeneration.incrementAndGet();
        Thread builder = new Thread(
                () -> buildRecipeBook(listed, generation), "endlinkjava-recipe-book");
        builder.setDaemon(true);
        builder.start();
    }

    /**
     * How many books have been asked for, so a build overtaken by a newer one throws itself away.
     *
     * <p>A second switch while the first book is still being built would otherwise finish after it
     * and leave the player holding the recipes of a backend they have left.
     */
    private final java.util.concurrent.atomic.AtomicInteger recipeBookGeneration =
            new java.util.concurrent.atomic.AtomicInteger();

    /** How long the book waits for the world to arrive before it is built and sent. */
    private static final long RECIPE_BOOK_DELAY_MILLIS = 4_000;

    private void buildRecipeBook(List<BedrockRecipes.Recipe> listed, int generation) {
        // Waited out on purpose. The backend sends its recipe list in the middle of handing over a
        // whole world, and the player cannot open the book until that world is drawn - so there is
        // nothing to be gained by competing with it and a session to be lost by it.
        try {
            Thread.sleep(RECIPE_BOOK_DELAY_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
        }
        if (recipeBookGeneration.get() != generation || !frontend.isOpen()) {
            return;
        }
        long startedAt = System.nanoTime();
        int stationItemId = facts.itemId("minecraft:crafting_table").orElse(NO_ITEM);
        List<Java776ClientboundEncoder.RecipeBookEntry> drawable = new ArrayList<>();
        Set<String> unnamed = new TreeSet<>();
        int unnameable = 0;
        for (int index = 0; index < listed.size(); index++) {
            Java776ClientboundEncoder.RecipeBookEntry entry =
                    bookEntry(index, listed.get(index), stationItemId, unnamed);
            if (entry == null) {
                unnameable++;
            } else {
                drawable.add(entry);
            }
        }
        List<Java776ClientboundEncoder.RecipeBookEntry> kept = withoutNarrowerRepeats(drawable);
        int sent = 0;
        try {
            if (recipeBookGeneration.get() != generation) {
                return;
            }
            channel.write(encoder.recipeBookSettings());
            List<Java776ClientboundEncoder.RecipeBookEntry> batch = new ArrayList<>();
            for (int index = 0; index < kept.size(); index++) {
                batch.add(kept.get(index));
                if (batch.size() >= Java776ClientboundEncoder.MAX_RECIPE_BOOK_ENTRIES
                        || index == kept.size() - 1) {
                    if (recipeBookGeneration.get() != generation) {
                        return;
                    }
                    channel.write(encoder.recipeBookAdd(batch, sent == 0));
                    sent += batch.size();
                    batch.clear();
                }
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the recipe book: " + exception);
            return;
        }
        safeLog("EndlinkJava listed " + sent + " recipes in the Java recipe book in "
                + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt) + "ms ("
                + unnameable + " left out for naming an item Java has none of, "
                + (drawable.size() - kept.size())
                + " for asking for less than another entry already asks for)");
        if (!unnamed.isEmpty()) {
            // Named, not counted. Every one of these is an item the two editions call different
            // things, and the only way to put its recipes back in the book is to know which.
            safeLog("EndlinkJava has no Java item for these backend items, so their recipes are not"
                    + " in the book: " + String.join(", ", unnamed));
        }
    }

    /**
     * Drops an entry that asks for less than another entry making the same thing already asks for.
     *
     * <p>Bedrock's list carries a general recipe and then narrower copies of it. The crafting table
     * is the one a player noticed: {@code WorkBench_recipeId} takes any plank and
     * {@code WorkBench_recipeId_from_oak} takes an oak one, so they are not the same recipe and an
     * exact comparison kept both - and the book showed two crafting tables.
     *
     * <p>The rule is coverage rather than equality. Where one entry accepts everything another
     * accepts, square for square, the narrower one can make nothing the wider one cannot, and it is
     * the same entry to a player. Two that accept exactly the same things cover each other, and the
     * first is the one kept.
     */
    private static List<Java776ClientboundEncoder.RecipeBookEntry> withoutNarrowerRepeats(
            List<Java776ClientboundEncoder.RecipeBookEntry> entries) {
        // Read out once. A slot hands back a copy of its items, and a pairwise sweep that asked for
        // them again on every comparison is most of what this used to cost.
        int[][][] wanted = new int[entries.size()][][];
        Map<String, List<Integer>> byResult = new LinkedHashMap<>();
        for (int index = 0; index < entries.size(); index++) {
            Java776ClientboundEncoder.RecipeBookEntry entry = entries.get(index);
            wanted[index] = new int[entry.ingredients().size()][];
            for (int square = 0; square < wanted[index].length; square++) {
                wanted[index][square] = entry.ingredients().get(square).itemIds();
            }
            byResult.computeIfAbsent(makes(entry), key -> new ArrayList<>()).add(index);
        }
        List<Java776ClientboundEncoder.RecipeBookEntry> kept = new ArrayList<>(entries.size());
        for (int index = 0; index < entries.size(); index++) {
            Java776ClientboundEncoder.RecipeBookEntry entry = entries.get(index);
            boolean redundant = false;
            for (int other : byResult.get(makes(entry))) {
                if (other == index
                        || !sameShape(entries.get(other), entry)
                        || !covers(wanted[other], wanted[index])) {
                    continue;
                }
                // Where the two cover each other they are the same entry, and the first one wins.
                if (other < index || !covers(wanted[index], wanted[other])) {
                    redundant = true;
                    break;
                }
            }
            if (!redundant) {
                kept.add(entry);
            }
        }
        return kept;
    }

    /** What an entry makes, which is the only thing two entries must share to be compared. */
    private static String makes(Java776ClientboundEncoder.RecipeBookEntry entry) {
        return Arrays.toString(entry.result().itemIds());
    }

    /** Whether two entries are laid out the same way, which they must be to be compared at all. */
    private static boolean sameShape(
            Java776ClientboundEncoder.RecipeBookEntry left,
            Java776ClientboundEncoder.RecipeBookEntry right) {
        return left.shaped() == right.shaped()
                && left.width() == right.width()
                && left.height() == right.height()
                && left.ingredients().size() == right.ingredients().size();
    }

    /**
     * Whether everything the second entry accepts, the first accepts too.
     *
     * <p>Compared square for square rather than as a set, which is the conservative way round: a
     * shapeless recipe whose ingredients the backend happened to list in another order is left
     * alone rather than wrongly merged away.
     */
    private static boolean covers(int[][] wider, int[][] narrower) {
        for (int square = 0; square < wider.length; square++) {
            int[] accepted = wider[square];
            int[] wanted = narrower[square];
            if (wanted.length == 0 || accepted.length == 0) {
                if (wanted.length != accepted.length) {
                    return false;
                }
                continue;
            }
            for (int itemId : wanted) {
                boolean found = false;
                for (int candidate : accepted) {
                    if (candidate == itemId) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    return false;
                }
            }
        }
        return true;
    }

    /** What {@link Java776Facts#itemId} answers with when Java has no item of that name. */
    private static final int NO_ITEM = -1;

    /**
     * One recipe as the book lists it, or null for one Java could not draw.
     *
     * <p>A recipe whose result Java has no item for is left out rather than listed as an empty
     * square: the book is a list of things you can make, and an entry that makes nothing is worse
     * than one fewer entry.
     */
    private Java776ClientboundEncoder.RecipeBookEntry bookEntry(
            int displayId, BedrockRecipes.Recipe recipe, int stationItemId, Set<String> unnamed) {
        int resultItemId = inventory.translate(recipe.result())
                .map(ItemStack::itemId)
                .orElse(NO_ITEM);
        if (resultItemId == NO_ITEM) {
            return null;
        }
        List<Java776ClientboundEncoder.RecipeSlot> squares =
                new ArrayList<>(recipe.ingredients().size());
        for (BedrockRecipes.Ingredient ingredient : recipe.ingredients()) {
            int[] itemIds = drawnAs(ingredient);
            if (itemIds.length == 0 && !ingredient.wantsNothing()) {
                if (unnamed != null && ingredient.item() != null) {
                    // The damage as it really is, wildcard and all. Written as "any" rather than
                    // dropped, because whether a recipe wants one variant or the whole family is
                    // most of what deciding the next entry needs.
                    unnamed.add(ingredient.item().getIdentifier()
                            + (ingredient.damage() == BedrockItemNames.ANY_DAMAGE
                                    ? " damage=any"
                                    : ingredient.damage() == 0
                                            ? ""
                                            : " damage=" + ingredient.damage()));
                }
                // An ingredient that wants something Java has no item for. Listing it would send a
                // shorter requirement list than the recipe really has, and a requirement list the
                // player's pack trivially satisfies is an entry the client draws as craftable - so
                // the book filled up with things that could not be made.
                return null;
            }
            squares.add(new Java776ClientboundEncoder.RecipeSlot(itemIds));
        }
        return new Java776ClientboundEncoder.RecipeBookEntry(
                displayId,
                recipe.shaped(),
                recipe.width(),
                recipe.height(),
                squares,
                Java776ClientboundEncoder.RecipeSlot.of(resultItemId),
                stationItemId == NO_ITEM
                        ? Java776ClientboundEncoder.RecipeSlot.empty()
                        : Java776ClientboundEncoder.RecipeSlot.of(stationItemId),
                tabOf(resultItemId),
                groupOf(resultItemId));
    }

    /**
     * Which entries are drawn as one, decided by what they make.
     *
     * <p>Java draws every kind of plank, every boat and every door as a single icon that cycles, and
     * keeps that grouping in each recipe's own definition. Bedrock's list has none, and without it
     * the book is ninety pages of near-identical entries - and its craftable filter can never show a
     * recipe you cannot make, because that only happens to a recipe drawn beside one you can.
     */
    private int groupOf(int resultItemId) {
        try {
            return facts.recipeBookGroup(resultItemId).orElse(Java776ClientboundEncoder.NO_GROUP);
        } catch (JavaProtocolException exception) {
            logOnce("recipe groups unreadable",
                    "could not read the recipe book groups: " + exception.getMessage());
            return Java776ClientboundEncoder.NO_GROUP;
        }
    }

    /**
     * Which tab of the book an entry appears under, decided by what it makes.
     *
     * <p>Java keeps the tab in each recipe's own definition and Bedrock's list carries nothing of
     * the kind, so the join is by result: the tab Java's own recipe for the same item is filed
     * under. Anything with no answer falls to the miscellaneous tab, which is where an uncategorised
     * recipe goes on both editions - and is where every entry used to go, which left the book with
     * one drawer and three empty ones.
     */
    private int tabOf(int resultItemId) {
        try {
            return facts.recipeBookTab(resultItemId)
                    .orElse(Java776ClientboundEncoder.RECIPE_BOOK_CRAFTING_MISC);
        } catch (JavaProtocolException exception) {
            logOnce("recipe tabs unreadable",
                    "could not read the recipe book tabs: " + exception.getMessage());
            return Java776ClientboundEncoder.RECIPE_BOOK_CRAFTING_MISC;
        }
    }

    /**
     * What the book draws in one square: every Java item that satisfies the ingredient.
     *
     * <p>An ingredient named by a tag is already a list of them. One named by an item is the single
     * item it names, translated the same way an inventory slot is - and where Java has no item of
     * that name the square is drawn blank rather than drawn as something else.
     */
    private int[] drawnAs(BedrockRecipes.Ingredient ingredient) {
        if (ingredient.javaItemIds() != null) {
            return ingredient.javaItemIds();
        }
        if (ingredient.item() == null) {
            return new int[0];
        }
        // Every item the ingredient will take, not just the first. A recipe that accepts any log
        // names the log once with the wildcard damage, and an entry offering only the oak one would
        // tell a player carrying spruce that they cannot make what they can.
        List<String> names = BedrockItemNames.javaIdentifiers(
                ingredient.item().getIdentifier(), ingredient.damage());
        int[] itemIds = new int[names.size()];
        int found = 0;
        for (String name : names) {
            OptionalInt itemId = facts.itemId(name);
            if (itemId.isPresent()) {
                itemIds[found++] = itemId.getAsInt();
            }
        }
        // All or nothing. Half a family is a requirement list that is quietly wrong rather than one
        // that is honestly absent, and the caller leaves the recipe out for an empty one.
        return found == names.size() && found > 0 ? itemIds : new int[0];
    }

    /**
     * A click on an entry of the recipe book, which asks for the grid to be laid out.
     *
     * <p>Java's client fills in nothing of its own here: it names the entry and waits. So this is
     * the one place where the moves are worked out on this side rather than read off what the
     * client already did - what goes back to the pack, what comes out of it, and into which square.
     *
     * <p>Everything is planned against a copy of the window before a single move is sent, because
     * every move changes what the next one can draw on: two squares wanting a plank may be looking
     * at the same stack of two.
     */
    private void onJavaPlaceRecipe(Java776Packets.PlaceRecipe place) {
        if (!frontend.isOpen()) {
            return;
        }
        boolean plan = false;
        String outcome;
        Java776ClientboundEncoder.RecipeBookEntry ghost = null;
        synchronized (bedrockLock) {
            JavaWindow window = windowById(place.containerId());
            JavaWindow.CraftingGrid grid = window == null
                    ? null
                    : window.craftingGrid().orElse(null);
            BedrockRecipes.Recipe recipe = place.recipeDisplayId() < recipes.recipes().size()
                    ? recipes.recipes().get(place.recipeDisplayId())
                    : null;
            if (window == null) {
                outcome = "no window " + place.containerId() + " is open";
            } else if (grid == null) {
                outcome = "window " + place.containerId() + " draws no crafting grid";
            } else if (recipe == null) {
                outcome = "no recipe is listed under that entry";
            } else if (!recipe.fitsIn(grid.width(), grid.height())) {
                outcome = recipe.id() + " does not fit a " + grid.width() + "x" + grid.height()
                        + " grid";
            } else {
                // A book click supersedes whatever the last one was still doing, which is what a
                // Java server does with it. Refusing it instead left a player who clicked twice
                // quickly with a crafting table that had stopped answering.
                if (!itemRequestsIdleLocked()) {
                    abandonItemRequestsLocked();
                }
                currentWindow = window;
                currentMove = 0;
                LaidOut laidOut = layOutLocked(window, grid, recipe, place.useMaxItems());
                currentMoves = laidOut.moves();
                plan = !currentMoves.isEmpty();
                outcome = laidOut.placed()
                        ? "laid " + recipe.id() + " out in " + currentMoves.size() + " moves"
                        : "could not find what " + recipe.id() + " is made of, so it is drawn as a"
                                + " ghost over a grid emptied in " + currentMoves.size() + " moves";
                if (plan && window.javaWindowId() == PLAYER_WINDOW) {
                    openBackendInventoryLocked();
                }
                if (!laidOut.placed()) {
                    ghost = bookEntry(place.recipeDisplayId(), recipe,
                            facts.itemId("minecraft:crafting_table").orElse(NO_ITEM), null);
                }
            }
        }
        // Every click, not once per session: a book click is a rare and deliberate act, and which
        // of the ways it can come to nothing it took is the whole diagnosis.
        safeLog("EndlinkJava was asked to lay out recipe book entry " + place.recipeDisplayId()
                + (place.useMaxItems() ? " (as many as fit): " : ": ") + outcome);
        // The client has drawn nothing yet, but it is about to be sent a window either way: the one
        // the recipe produced, or the one it already had when nothing could be laid out.
        notePredictedInventoryChange();
        if (ghost != null) {
            // What a Java player expects of a recipe they have not got the makings of: the squares
            // drawn faintly, with the ones they are missing marked. The client draws none of that
            // on its own - like the rest of the book, the ghost is the server's to send.
            try {
                channel.write(encoder.placeGhostRecipe(place.containerId(), ghost));
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not draw a ghost recipe: " + exception);
            }
        }
        if (plan) {
            driveItemRequests();
        } else {
            sendOpenWindows();
        }
    }

    /**
     * The moves that leave the grid holding the recipe, or nothing when it cannot be laid out.
     *
     * <p>Two halves. Anything already in the grid goes back to the pack first, because a square that
     * holds the wrong item is a square nothing can be put into. Then one ingredient at a time is
     * drawn out of the player's own slots into the square that wants it.
     *
     * <p>{@code useMaxItems} is the shift-click, which lays out as many as the player is carrying.
     * It is grown a round at a time rather than worked out in one go: a square may draw on a stack
     * another square is already drawing on, and a round that cannot be completed is not taken.
     */
    /**
     * What a book click comes to: the moves to make, and whether the recipe itself was laid out.
     *
     * <p>The two are not the same. A click on a recipe the player has not got the makings of still
     * takes what is in the grid back to the pack - which is what a Java server does, and what makes
     * the grid stop holding the last recipe when the next one cannot be made.
     */
    private record LaidOut(List<List<WindowClickPlan.Move>> moves, boolean placed) {
    }

    private LaidOut layOutLocked(
            JavaWindow window,
            JavaWindow.CraftingGrid grid,
            BedrockRecipes.Recipe recipe,
            boolean useMaxItems
    ) {
        Map<Integer, ItemData> simulated = new LinkedHashMap<>();
        for (int slot = 0; slot < window.slotCount(); slot++) {
            simulated.put(slot, window.rawItem(slot));
        }
        List<List<WindowClickPlan.Move>> moves = new ArrayList<>();
        // Clear the grid. A square holding the right item is emptied too: what a round draws is
        // decided below, and a square that kept something would be counted twice.
        for (int square = 0; square < grid.slots(); square++) {
            int gridSlot = JavaWindow.JAVA_GRID_START + square;
            ItemData held = simulated.get(gridSlot);
            if (held == null || held.isNull() || held.getCount() <= 0) {
                continue;
            }
            int destination = whereItFitsLocked(window, simulated, held);
            if (destination == NOWHERE) {
                // Nowhere to put what is already there, so nothing can be laid out.
                return new LaidOut(List.of(), false);
            }
            // One at a time: two squares emptying into the same slot need the id the backend gives
            // the first before the second can name it.
            moves.add(List.of(
                    new WindowClickPlan.Move(gridSlot, destination, held.getCount(), false)));
            ItemData landing = simulated.get(destination);
            boolean empty = landing == null || landing.isNull() || landing.getCount() <= 0;
            simulated.put(destination, empty
                    ? held
                    : landing.toBuilder().count(landing.getCount() + held.getCount()).build());
            simulated.put(gridSlot, null);
        }
        int rounds = 0;
        while (rounds < MAX_LAID_OUT_ROUNDS) {
            List<WindowClickPlan.Move> round = oneRoundLocked(window, grid, recipe, simulated);
            if (round.isEmpty()) {
                break;
            }
            // The whole round in one request. Every square of it draws on a different stack or a
            // different part of one, and none of them needs an answer the others produce, so there
            // is nothing here that has to wait for the backend between them.
            moves.add(round);
            rounds++;
            if (!useMaxItems) {
                break;
            }
        }
        // The clearing stands whether or not anything could be laid out on top of it.
        return new LaidOut(List.copyOf(moves), rounds > 0);
    }

    /**
     * One of everything the recipe asks for, drawn out of the player's own slots.
     *
     * <p>Empty when any square cannot be satisfied, and the caller takes none of it: half a recipe
     * laid out is a grid that makes nothing and a pack the player has to put back together.
     */
    private List<WindowClickPlan.Move> oneRoundLocked(
            JavaWindow window,
            JavaWindow.CraftingGrid grid,
            BedrockRecipes.Recipe recipe,
            Map<Integer, ItemData> simulated
    ) {
        Map<Integer, ItemData> attempt = new LinkedHashMap<>(simulated);
        List<WindowClickPlan.Move> round = new ArrayList<>();
        for (int square = 0; square < recipe.ingredients().size(); square++) {
            if (recipe.ingredients().get(square).wantsNothing()) {
                continue;
            }
            int gridSlot = JavaWindow.JAVA_GRID_START + squareOf(grid, recipe, square);
            int source = whereAnIngredientIsLocked(window, attempt, recipe, square);
            if (source == NOWHERE) {
                return List.of();
            }
            ItemData held = attempt.get(source);
            int remaining = held.getCount() - 1;
            attempt.put(source, remaining <= 0 ? null : held.toBuilder().count(remaining).build());
            ItemData landing = attempt.get(gridSlot);
            boolean empty = landing == null || landing.isNull() || landing.getCount() <= 0;
            attempt.put(gridSlot, empty
                    ? held.toBuilder().count(1).build()
                    : landing.toBuilder().count(landing.getCount() + 1).build());
            round.add(new WindowClickPlan.Move(source, gridSlot, 1, false));
        }
        if (round.isEmpty()) {
            return List.of();
        }
        simulated.clear();
        simulated.putAll(attempt);
        return round;
    }

    /**
     * Which square of the grid one square of the recipe's shape lands in.
     *
     * <p>A shape smaller than the grid is laid in its top left corner, which is where Java lays it.
     * A shapeless recipe has no shape, so its ingredients fill the grid in order.
     */
    private static int squareOf(
            JavaWindow.CraftingGrid grid, BedrockRecipes.Recipe recipe, int square) {
        if (!recipe.shaped()) {
            return square;
        }
        int withinX = square % recipe.width();
        int withinY = square / recipe.width();
        return withinY * grid.width() + withinX;
    }

    /** How many times over a shift-clicked recipe book entry is laid out at the very most. */
    private static final int MAX_LAID_OUT_ROUNDS = 64;

    /**
     * A player slot holding something that satisfies one square of the recipe, or
     * {@link #NOWHERE}.
     *
     * <p>Searched from the end backwards, which is the order Java draws on the pack in, and a slot
     * already spent by an earlier square of the same round is passed over because the simulated
     * window has already had it taken out.
     */
    private int whereAnIngredientIsLocked(
            JavaWindow window,
            Map<Integer, ItemData> simulated,
            BedrockRecipes.Recipe recipe,
            int square
    ) {
        for (int javaSlot : PLAYER_SLOTS_FILLED_LAST_FIRST) {
            OptionalInt windowSlot = window.windowSlotOfPlayerSlot(javaSlot);
            if (windowSlot.isEmpty()) {
                continue;
            }
            ItemData held = simulated.get(windowSlot.getAsInt());
            if (held == null || held.isNull() || held.getCount() <= 0) {
                continue;
            }
            int javaItemId = inventory.translate(held)
                    .map(ItemStack::itemId)
                    .orElse(BedrockRecipes.NO_JAVA_ITEM);
            if (recipe.satisfies(square, held, javaItemId)) {
                return windowSlot.getAsInt();
            }
        }
        return NOWHERE;
    }

    /**
     * A player slot one stack can be put back into, read out of a simulated window.
     *
     * <p>The same rule as {@link #whereACraftFitsLocked}: an empty slot unless something proves the
     * item stacks.
     */
    private int whereItFitsLocked(
            JavaWindow window, Map<Integer, ItemData> simulated, ItemData item) {
        int empty = NOWHERE;
        for (int javaSlot : PLAYER_SLOTS_FILLED_LAST_FIRST) {
            OptionalInt windowSlot = window.windowSlotOfPlayerSlot(javaSlot);
            if (windowSlot.isEmpty()) {
                continue;
            }
            ItemData held = simulated.get(windowSlot.getAsInt());
            if (held == null || held.isNull() || held.getCount() <= 0) {
                if (empty == NOWHERE) {
                    empty = windowSlot.getAsInt();
                }
                continue;
            }
            if (stacksWith(held, item)) {
                return windowSlot.getAsInt();
            }
        }
        return empty;
    }

    /** Puts back what the refused move moved, in the order that undoes it. */
    private void undoLocked() {
        ItemRequestUndo undo = outstandingUndo;
        outstandingUndo = null;
        if (undo == null) {
            return;
        }
        List<PositionBefore> positions = undo.positions();
        for (int index = positions.size() - 1; index >= 0; index--) {
            setAtLocked(undo.window(), positions.get(index).position(), positions.get(index).item());
        }
    }

    /**
     * Whether nothing is in flight and nothing is still to be done.
     *
     * <p>All three have to be quiet. A plan that has run to its end is not the same as no plan: the
     * moves it made stay in the list until the next one replaces them, so asking whether the list is
     * empty answers whether one was ever made rather than whether one is running.
     */
    private boolean itemRequestsIdleLocked() {
        return outstandingRequestId == NO_ITEM_REQUEST
                && currentMove >= currentMoves.size()
                && pendingEnchantOffer < 0
                && queuedClicks.isEmpty();
    }

    /** Throws away every move still to be made, which a refusal and a stall both call for. */
    private void abandonItemRequestsLocked() {
        currentMoves = List.of();
        currentMove = 0;
        queuedClicks.clear();
        pendingHandSwaps = 0;
        pendingEnchantOffer = NO_ENCHANT_OFFER;
        itemRequestsMovedSomething = true;
    }

    /**
     * One block the backend changed, which is what makes a broken block stay broken.
     *
     * <p>A Java client predicts its own block breaking: it puts air there itself and holds that
     * prediction until the server answers the sequence it sent with it. **The answer is not the
     * end of it.** {@code BlockStatePredictionHandler.endPredictionsUpTo} then <em>reverts</em>
     * every predicted position to whatever state the server has actually sent for it - so a
     * sequence acknowledged with no block update behind it puts the block straight back, which is a
     * block that breaks on the server, drops its item, and reappears in front of the player who
     * broke it.
     *
     * <p>Bedrock keeps liquids in a second layer, and a change to that layer alone cannot be drawn
     * without the first: Java has one state per position and its water lives inside it. A change to
     * layer one therefore redraws the block in layer zero with or without its water.
     */
    private void onBackendBlockUpdate(UpdateBlockPacket packet) {
        Vector3i at = packet.getBlockPosition();
        BlockDefinition definition = packet.getDefinition();
        if (at == null || definition == null) {
            return;
        }
        if (packet.getDataLayer() == LIQUID_LAYER) {
            writeLiquidUpdate(at.getX(), at.getY(), at.getZ(), definition.getRuntimeId());
            return;
        }
        if (packet.getDataLayer() != BLOCK_LAYER) {
            logUnhandled("a backend block update on layer " + packet.getDataLayer());
            return;
        }
        writeBlockUpdate(at.getX(), at.getY(), at.getZ(), definition.getRuntimeId());
        noteBrokenGround(at, definition);
    }

    private void noteBrokenGround(Vector3i at, BlockDefinition definition) {
        putBack(brokenGround.backendSays(at.getX(), at.getY(), at.getZ(), definition.getRuntimeId(),
                System.nanoTime()));
    }

    /** A run of blocks in one section, which is how a backend sends an explosion or a piston. */
    private void onBackendLatency(NetworkStackLatencyPacket latency) {
        if (!latency.isFromServer()) {
            return;
        }
        long now = System.nanoTime();
        if (columnsDeferred && heldLatency.size() < 64) {
            heldLatency.addLast(new HeldLatency(latency.getTimestamp(), now + LATENCY_HOLD_NANOS));
            answerHeldLatency(now);
            return;
        }
        buildColumnsAroundThePlayer();
        handshake.answerLatency(latency.getTimestamp());
    }

    private void onBackendSubChunkBlocks(UpdateSubChunkBlocksPacket packet) {
        for (BlockChangeEntry entry : packet.getStandardBlocks()) {
            Vector3i at = entry.getPosition();
            if (at == null || entry.getDefinition() == null) {
                continue;
            }
            writeBlockUpdate(at.getX(), at.getY(), at.getZ(), entry.getDefinition().getRuntimeId());
            noteBrokenGround(at, entry.getDefinition());
        }
        for (BlockChangeEntry entry : packet.getExtraBlocks()) {
            Vector3i at = entry.getPosition();
            if (at != null && entry.getDefinition() != null) {
                writeLiquidUpdate(at.getX(), at.getY(), at.getZ(), entry.getDefinition().getRuntimeId());
            }
        }
    }

    private void writeLiquidUpdate(int x, int y, int z, int runtimeId) {
        if (holdUntilColumnIsBuilt(x, z, () -> writeLiquidUpdate(x, y, z, runtimeId))) {
            return;
        }
        buildColumnNow(chunkOf(x), chunkOf(z));
        int liquid = blockMapping.javaState(runtimeId, handshake.blockNetworkIdsHashed());
        int block = bedrockIdAt(x, y, z);
        if (liquid == BedrockBlockMapping.UNMAPPED || block == 0) {
            return;
        }
        synchronized (blockUpdatesSent) {
            Map<Long, Integer> column = liquids.computeIfAbsent(columnKey(chunkOf(x), chunkOf(z)),
                    ignored -> new java.util.HashMap<>());
            if (column.size() >= MAX_REMEMBERED_UPDATES_PER_COLUMN) {
                column.clear();
            }
            column.put(blockKey(x, y, z), liquid);
        }
        writeBlockUpdate(x, y, z, block, true);
    }

    private final Map<Long, Map<Long, Integer>> liquids = new java.util.HashMap<>();

    private int withLiquid(int x, int y, int z, int state) {
        Integer liquid;
        synchronized (blockUpdatesSent) {
            Map<Long, Integer> column = liquids.get(columnKey(chunkOf(x), chunkOf(z)));
            liquid = column == null ? null : column.get(blockKey(x, y, z));
        }
        if (liquid == null) {
            BedrockDimension bedrockDimension = dimension;
            int local = bedrockDimension == null ? -1 : y - bedrockDimension.minimumY();
            if (local < 0 || local >> 4 >= bedrockDimension.sections()) {
                return state;
            }
            synchronized (sentColumns) {
                SentColumn sent = sentColumns.get(columnKey(chunkOf(x), chunkOf(z)));
                int held = sent == null ? airStateId : sent.get(local >> 4,
                        ColumnNeighbourhood.index(x & 15, local, z & 15), airStateId);
                boolean flooded = held == waterStateId && state != airStateId;
                if (!flooded && !facts.blockStates().isWaterlogged(held)) {
                    return facts.blockStates().dry(state);
                }
            }
            liquid = waterStateId;
        }
        if (liquid == airStateId) {
            return facts.blockStates().dry(state);
        }
        return state == airStateId ? liquid : facts.blockStates().waterlogged(state);
    }

    /**
     * Tells the Java client one block changed, translating the backend's own id for it.
     *
     * <p>An id with no Java counterpart is <em>not</em> sent as air. A block that cannot be drawn is
     * already drawn as air by the chunk that carried it, and sending air again would additionally
     * undo the client's own prediction with a lie - the hub's addon blocks would start deleting
     * themselves wherever a neighbour changed.
     */
    private void writeBlockUpdate(int x, int y, int z, int runtimeId) {
        writeBlockUpdate(x, y, z, runtimeId, false);
    }

    private void writeBlockUpdate(int x, int y, int z, int runtimeId, boolean redraw) {
        if (holdUntilColumnIsBuilt(x, z, () -> writeBlockUpdate(x, y, z, runtimeId))) {
            return;
        }
        buildColumnNow(chunkOf(x), chunkOf(z));
        if (!redraw && restatesKnownBlock(x, y, z, runtimeId)) {
            return;
        }
        int state = blockMapping.javaState(runtimeId, handshake.blockNetworkIdsHashed());
        if (state == BedrockBlockMapping.UNMAPPED) {
            state = educationState(runtimeId);
        }
        if (state == BedrockBlockMapping.UNMAPPED && customBlocks.byRuntimeId(runtimeId) != null) {
            state = javaStateForCustomBlock(runtimeId);
        }
        if (state != BedrockBlockMapping.UNMAPPED) {
            state = liveBlockEntities.adjust(x, y, z, state);
        }
        // A backend restating a block it already sent is not a change, and the Java client already
        // holds it. PowerNukkitX's SkyGen does this for the blocks around its generators every few
        // ticks: 36,308 of 36,731 block updates in half a minute named a state the client already
        // had, and at a thousand a second they filled the socket queue behind the terrain and closed
        // the session. The one restatement that matters is the answer to a block the client is
        // predicting - a refused break is exactly the backend repeating what was there - and that
        // position is the held acknowledgement's, so it is always sent.
        // Remembered whatever it translates to, and remembered even when it is the client's own
        // prediction being confirmed: what a use names has to be what is really there.
        rememberBlock(x, y, z, runtimeId);
        redrawBlockDisplay(x, y, z, runtimeId);
        if (itemFrames.block(x, y, z, runtimeId, handshake.blockNetworkIdsHashed())) {
            state = airStateId;
        }
        if (pistons.holding(x, y, z)) {
            return;
        }
        if (state != BedrockBlockMapping.UNMAPPED) {
            state = shapedBlock(x, y, z, withLiquid(x, y, z, state));
        }
        if (state != BedrockBlockMapping.UNMAPPED && !awaitingAckAt(x, y, z)
                && !noteBlockUpdate(x, y, z, state)) {
            return;
        }
        if (state == BedrockBlockMapping.UNMAPPED) {
            logOnce("unmapped block update",
                    "has no Java block for a changed block, backend id " + runtimeId);
            return;
        }
        noteBlockUpdate(x, y, z, state);
        worldEvents.blockChanged(x, y, z);
        try {
            int[] door = doorAt(x, y, z, state);
            if (door == null) {
                channel.block(x, y, z, state);
            } else {
                int lowerY = door[2];
                noteBlockUpdate(x, lowerY, z, door[0]);
                noteBlockUpdate(x, lowerY + 1, z, door[1]);
                channel.block(x, lowerY, z, door[0]);
                channel.block(x, lowerY + 1, z, door[1]);
            }
            sendBlockEntityData(x, y, z);
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a block update: " + exception);
        }
        settleShapesAround(x, y, z);
        // Now that the client knows what is really there, the prediction it is holding can go.
        releaseHeldAck(x, y, z);
    }

    private int shapedBlock(int x, int y, int z, int state) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null) {
            return state;
        }
        int localY = y - bedrockDimension.minimumY();
        synchronized (sentColumns) {
            if (!blockShapes.reshapes(state)) {
                storeSent(x, localY, z, state);
                return state;
            }
            int settled = blockShapes.place(sentNeighbourhoods(localY), x, localY, z, state);
            storeSent(x, localY, z, settled);
            return settled;
        }
    }

    private void settleShapesAround(int x, int y, int z) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null) {
            return;
        }
        int baseY = bedrockDimension.minimumY();
        synchronized (sentColumns) {
            int localY = y - baseY;
            blockShapes.settleAround(sentNeighbourhoods(localY), x, localY, z, (atX, atY, atZ, stateId) -> {
                storeSent(atX, atY, atZ, stateId);
                try {
                    if (noteBlockUpdate(atX, baseY + atY, atZ, stateId)) {
                        channel.block(atX, baseY + atY, atZ, stateId);
                    }
                } catch (IOException | RuntimeException exception) {
                    safeLog("Could not reshape a neighbouring block: " + exception);
                }
            });
        }
    }

    private BlockShapes.Columns sentNeighbourhoods(int localY) {
        Map<Long, ColumnNeighbourhood> seen = new java.util.HashMap<>();
        int section = localY >> 4;
        return (chunkX, chunkZ) -> seen.computeIfAbsent(columnKey(chunkX, chunkZ), ignored -> {
            int[][] sections = sectionsAround(chunkX, chunkZ, section);
            return sections == null ? null : new ColumnNeighbourhood(sections,
                    sectionsAround(chunkX, chunkZ - 1, section),
                    sectionsAround(chunkX, chunkZ + 1, section),
                    sectionsAround(chunkX - 1, chunkZ, section),
                    sectionsAround(chunkX + 1, chunkZ, section));
        });
    }

    private int[][] sectionsAround(int chunkX, int chunkZ, int section) {
        SentColumn sent = sentColumns.get(columnKey(chunkX, chunkZ));
        if (sent == null) {
            return null;
        }
        int[][] sections = sent.around(section);
        if (sent.hot != null) {
            hotColumns.remove(sent);
            hotColumns.add(sent);
            while (hotColumns.size() > MAX_HOT_COLUMNS) {
                java.util.Iterator<SentColumn> eldest = hotColumns.iterator();
                eldest.next().hot = null;
                eldest.remove();
            }
        }
        return sections;
    }

    private void storeSent(int x, int localY, int z, int state) {
        SentColumn sent = sentColumns.get(columnKey(chunkOf(x), chunkOf(z)));
        if (sent != null && localY >= 0) {
            sent.store(localY >> 4, ColumnNeighbourhood.index(x & 15, localY, z & 15), state, airStateId);
        }
    }

    private int[] doorAt(int x, int y, int z, int state) throws JavaProtocolException {
        Java776Light doors = Java776Light.load();
        if (doors.doorBase(state) < 0) {
            return null;
        }
        boolean upper = doors.doorIsUpper(state);
        int partner = blockMapping.javaState(
                bedrockIdAt(x, upper ? y - 1 : y + 1, z), handshake.blockNetworkIdsHashed());
        if (doors.doorBase(partner) != doors.doorBase(state) || doors.doorIsUpper(partner) == upper) {
            return null;
        }
        int[] halves = upper ? doors.doorHalves(partner, state) : doors.doorHalves(state, partner);
        return new int[] {halves[0], halves[1], upper ? y - 1 : y};
    }

    private void onBackendBlockEntity(BlockEntityDataPacket packet) {
        Vector3i at = packet.getBlockPosition();
        NbtMap data = packet.getData();
        if (at == null || data == null) {
            return;
        }
        if (holdUntilColumnIsBuilt(at.getX(), at.getZ(), () -> onBackendBlockEntity(packet))) {
            return;
        }
        NbtMap tag = data.toBuilder()
                .putInt("x", at.getX())
                .putInt("y", at.getY())
                .putInt("z", at.getZ())
                .build();
        rememberChestlike(tag);
        boolean redraw = liveBlockEntities.remember(at.getX(), at.getY(), at.getZ(), tag);
        String id = tag.getString("id", "");
        if (id.equals("PistonArm") || BedrockItemFrames.isFrameTag(tag)) {
            logOnce("first block entity " + id, "first received " + tag);
        }
        itemFrames.blockEntity(tag);
        pistons.change(at.getX(), at.getY(), at.getZ(), tag,
                        javaStateAt(at.getX(), at.getY(), at.getZ()), System.nanoTime())
                .ifPresent(motion -> sendBlockEvent(at, motion.action(), motion.direction()));
        int runtimeId = bedrockIdAt(at.getX(), at.getY(), at.getZ());
        if (runtimeId != 0 && javaStateAt(at.getX(), at.getY(), at.getZ()) != airStateId) {
            writeBlockUpdate(at.getX(), at.getY(), at.getZ(), runtimeId, redraw);
        }
        sendBlockEntityData(at.getX(), at.getY(), at.getZ());
        liveBlockEntities.bell(at.getX(), at.getY(), at.getZ(), tag)
                .ifPresent(action -> sendBlockEvent(at, action.action(), action.parameter()));
    }

    private void sendBlockEntityData(int x, int y, int z) {
        Optional<NbtMap> tag = liveBlockEntities.tag(x, y, z);
        if (tag.isEmpty()) {
            return;
        }
        try {
            Optional<BlockEntity> entity = blockEntities.translate(tag.get());
            if (entity.isPresent() && BedrockBlockEntities.hasData(entity.get())) {
                channel.write(encoder.blockEntityData(x, y, z, entity.get().typeId(), entity.get().nbt()));
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver block entity data: " + exception);
        }
    }

    private void settlePistons() {
        for (BedrockLiveBlockEntities.Position at : pistons.due(System.nanoTime())) {
            int state = javaStateAt(at.x(), at.y(), at.z());
            if (itemFrames.shape(bedrockIdAt(at.x(), at.y(), at.z()),
                    handshake.blockNetworkIdsHashed()) != null) {
                state = airStateId;
            }
            if (state == BedrockBlockMapping.UNMAPPED) {
                continue;
            }
            state = liveBlockEntities.adjust(at.x(), at.y(), at.z(), state);
            noteBlockUpdate(at.x(), at.y(), at.z(), state);
            try {
                channel.block(at.x(), at.y(), at.z(), state);
                sendBlockEntityData(at.x(), at.y(), at.z());
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not settle a piston: " + exception);
            }
        }
    }

    private ItemStack framedItem(NbtMap stored) {
        ItemStack stack;
        List<? extends BedrockPacket> requests;
        synchronized (bedrockLock) {
            ItemData item = trading.stored(stored);
            stack = item == null ? null : inventory.translateForDisplay(item).orElse(null);
            requests = inventory.maps().requests();
        }
        requests.forEach(frontend::sendToProxy);
        return stack;
    }

    private void onJavaItemFrame(BedrockItemFrames.Hit frame, boolean attacking) {
        Vector3i at = Vector3i.from(frame.at().x(), frame.at().y(), frame.at().z());
        if (attacking) {
            handshake.queueBlockAction(PlayerActionType.START_BREAK, at, frame.facing());
            if (frame.filled()) {
                handshake.queueBlockAction(PlayerActionType.ABORT_BREAK, at, frame.facing());
            } else {
                emptyFrameBreak = at;
                emptyFrameFace = frame.facing();
                emptyFrameBreakAt = System.nanoTime() + EMPTY_FRAME_BREAK_NANOS;
            }
            return;
        }
        int slot;
        ItemData held;
        int requestId;
        synchronized (bedrockLock) {
            slot = inventory.heldHotbarSlot();
            held = inventory.rawHotbarItem(slot);
            legacyRequestId = BedrockItemActions.nextLegacyRequestId(legacyRequestId);
            requestId = legacyRequestId;
        }
        double[] click = BedrockItemFrames.faceCentre(frame.facing());
        frontend.sendToProxy(BedrockItemActions.useOnBlock(requestId, slot, held, eyePosition(), at,
                frame.runtimeId(), frame.facing(),
                Vector3f.from(click[0], click[1], click[2])));
        notePredictedInventoryChange();
    }

    private void settleEmptyFrameBreak() {
        Vector3i at = emptyFrameBreak;
        if (at != null && System.nanoTime() - emptyFrameBreakAt >= 0) {
            emptyFrameBreak = null;
            handshake.queueBlockAction(PlayerActionType.STOP_BREAK, at, emptyFrameFace);
        }
    }

    private static final long TIMED_BREAK_SLACK_NANOS = 150_000_000L;

    private void startTimedBreak(Vector3i block, int face) {
        timedBreak = null;
        if (abilities.gameType() == org.cloudburstmc.protocol.bedrock.data.GameType.CREATIVE) {
            return;
        }
        BedrockCustomBlocks.CustomBlock custom =
                customBlocks.byRuntimeId(bedrockIdAt(block.getX(), block.getY(), block.getZ()));
        double seconds = custom == null ? 0 : content.blockSeconds(custom.identifier());
        if (seconds > 0) {
            timedBreak = block;
            timedBreakFace = face;
            timedBreakAt = System.nanoTime() + (long) (seconds * 1_000_000_000L) + TIMED_BREAK_SLACK_NANOS;
        }
    }

    private void restoreUnfinishedBreak(Vector3i at) {
        int runtimeId = bedrockIdAt(at.getX(), at.getY(), at.getZ());
        int state = blockMapping.javaState(runtimeId, handshake.blockNetworkIdsHashed());
        if (state == BedrockBlockMapping.UNMAPPED) {
            state = javaStateForCustomBlock(runtimeId);
        }
        try {
            channel.block(at.getX(), at.getY(), at.getZ(), state);
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not put a block back while it is still being broken: " + exception);
        }
        releaseHeldAck(at.getX(), at.getY(), at.getZ());
        putBack(brokenGround.backendSays(at.getX(), at.getY(), at.getZ(), runtimeId, System.nanoTime()));
    }

    private final BrokenGround brokenGround = new BrokenGround();

    private void rememberBrokenGround(int blockX, int blockY, int blockZ) {
        int backendId = bedrockIdAt(blockX, blockY, blockZ);
        boolean alreadyOpen = blockMapping.javaState(backendId, handshake.blockNetworkIdsHashed()) == airStateId;
        BrokenGround.Spot feet;
        synchronized (positionLock) {
            if (!teleportAcknowledged || pendingTeleportId != NO_TELEPORT) {
                return;
            }
            feet = new BrokenGround.Spot(x, y, z);
        }
        brokenGround.predicted(blockX, blockY, blockZ, backendId, alreadyOpen, feet, System.nanoTime());
    }

    private void putBack(BrokenGround.Spot spot) {
        if (spot == null || riding.mounted()) {
            return;
        }
        applyBackendPosition(spot.x(), spot.y(), spot.z(), null, null, Vector3f.ZERO, true, null, false,
                "the block they broke is still there");
    }

    private void settleTimedBreak() {
        Vector3i at = timedBreak;
        if (at != null && System.nanoTime() - timedBreakAt >= 0) {
            timedBreak = null;
            worldEvents.stopBreaking(at, true);
            handshake.queueBlockAction(PlayerActionType.STOP_BREAK, at, timedBreakFace);
        }
    }

    private static final long EMPTY_FRAME_BREAK_NANOS = 600_000_000L;

    private int javaStateAt(int x, int y, int z) {
        int runtimeId = bedrockIdAt(x, y, z);
        return runtimeId == 0 ? BedrockBlockMapping.UNMAPPED
                : blockMapping.javaState(runtimeId, handshake.blockNetworkIdsHashed());
    }

    private void onBackendBlockEvent(BlockEventPacket packet) {
        Vector3i at = packet.getBlockPosition();
        if (at == null) {
            return;
        }
        if (holdUntilColumnIsBuilt(at.getX(), at.getZ(), () -> onBackendBlockEvent(packet))) {
            return;
        }
        int state = javaStateAt(at.getX(), at.getY(), at.getZ());
        if (liveBlockEntities.isNoteBlock(state)) {
            if (BedrockLiveBlockEntities.javaInstrument(packet.getEventType()).isPresent()) {
                try {
                    channel.block(at.getX(), at.getY(), at.getZ(),
                            liveBlockEntities.noteState(state, packet.getEventType(), packet.getEventData()));
                    sendBlockEvent(at, 0, 0);
                    noteActionsSeen = true;
                    playSound(BedrockSounds.note(BedrockLiveBlockEntities
                                    .noteSound(packet.getEventType()).orElseThrow()),
                            Vector3f.from(at.getX() + 0.5F, at.getY() + 0.5F, at.getZ() + 0.5F),
                            3F, BedrockLiveBlockEntities.notePitch(packet.getEventData()));
                } catch (IOException | RuntimeException exception) {
                    safeLog("Could not deliver a note: " + exception);
                }
            }
            return;
        }
        if (packet.getEventType() == BEDROCK_LID_EVENT
                && liveBlockEntities.hasLid(at.getX(), at.getY(), at.getZ())) {
            sendBlockEvent(at, 1, packet.getEventData() > 0 ? 1 : 0);
        }
    }

    private void sendBlockEvent(Vector3i at, int action, int parameter) {
        try {
            channel.write(encoder.blockEvent(at.getX(), at.getY(), at.getZ(), action, parameter));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a block action: " + exception);
        }
    }

    private boolean isNoteBlockSound(Vector3f at) {
        return noteActionsSeen && at != null && liveBlockEntities.isNoteBlock(javaStateAt(
                (int) Math.floor(at.getX()), (int) Math.floor(at.getY()), (int) Math.floor(at.getZ())));
    }

    private void onBackendOpenSign(OpenSignPacket packet) {
        Vector3i at = packet.getPosition();
        if (at == null) {
            return;
        }
        signToOpen = new SignToOpen(at, packet.isFrontSide(), System.nanoTime());
    }

    record SignToOpen(Vector3i at, boolean front, long asked) {
        private static final long SETTLE_NANOS = 100_000_000L;
        private static final long LIMIT_NANOS = 1_000_000_000L;

        boolean due(boolean blockIsThere, long now) {
            long waited = now - asked;
            return waited >= LIMIT_NANOS || blockIsThere && waited >= SETTLE_NANOS;
        }
    }

    private void openWaitingSign() {
        SignToOpen sign = signToOpen;
        if (sign == null) {
            return;
        }
        Vector3i at = sign.at();
        int state = javaStateAt(at.getX(), at.getY(), at.getZ());
        if (!sign.due(state != airStateId && state != BedrockBlockMapping.UNMAPPED, System.nanoTime())) {
            return;
        }
        signToOpen = null;
        try {
            signShown = liveBlockEntities.shownSignLines(at.getX(), at.getY(), at.getZ());
            channel.write(encoder.openSignEditor(at.getX(), at.getY(), at.getZ(), sign.front()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not open the sign editor: " + exception);
        }
    }

    private void onJavaSignUpdate(Java776Packets.SignUpdate sign) {
        if (!frontend.isOpen()) {
            return;
        }
        BlockEntityDataPacket packet = new BlockEntityDataPacket();
        packet.setBlockPosition(Vector3i.from(sign.x(), sign.y(), sign.z()));
        packet.setData(liveBlockEntities.editedSign(
                sign.x(), sign.y(), sign.z(), sign.front(), sign.lines(), signShown));
        frontend.sendToProxy(packet);
    }

    /**
     * The player's own attributes, which is where Bedrock keeps the hearts.
     *
     * <p>There is no {@code SetHealthPacket} on this wire - the whole of a player's condition
     * arrives as named entries of {@code UpdateAttributesPacket}, and a translation that reads none
     * of them shows twenty full hearts to a player being eaten by a spider.
     *
     * <p>Only the three Java draws are read. Health decides the hearts and, at zero, the death;
     * hunger and saturation are the bar beside it, and both are sent in the same packet as the
     * health because Java carries all three in one.
     */
    private void onBackendAttributes(UpdateAttributesPacket packet) {
        if (packet.getRuntimeEntityId() != bedrockRuntimeEntityId) {
            onVehicleAttributes(packet);
            return;
        }
        boolean changed = false;
        boolean maximumChanged = false;
        boolean experienceChanged = false;
        boolean died = false;
        synchronized (bedrockLock) {
            for (AttributeData attribute : packet.getAttributes()) {
                String name = attribute.getName();
                if (name == null) {
                    continue;
                }
                if (reportedAttributes.size() < MAX_REPORTED_ATTRIBUTES
                        && reportedAttributes.add(name)) {
                    // Named once each, whether it is read or not. Half of what Java draws lives in
                    // these - the armour bar, the air bubbles, a raised maximum health - and this
                    // is the only thing that says which of them a backend really sends, and with
                    // what in it. It is also what settles which of the three numbers is which when
                    // a value looks wrong.
                    safeLog("EndlinkJava player attribute " + name + " = " + attribute.getValue()
                            + " (min " + attribute.getMinimum()
                            + ", max " + attribute.getMaximum() + ")");
                }
                if (dead && HEALTH_ATTRIBUTE.equals(name)) {
                    // Only while dead, where it is rare and worth reading: a backend hands the
                    // hearts back on the tick it kills the player, and that one value is the whole
                    // of what this side calls a death.
                    safeLog("EndlinkJava health while dead: value=" + attribute.getValue()
                            + " min=" + attribute.getMinimum() + " max=" + attribute.getMaximum());
                }
                switch (name) {
                    case HEALTH_ATTRIBUTE -> {
                        float was = health;
                        health = attribute.getValue();
                        changed |= was != health;
                        died = health <= 0 && was > 0;
                        if (died) {
                            // Dying clears every effect, on both editions, and a backend need not
                            // say so one effect at a time.
                            effects.clear();
                        }
                        // The maximum rides along in the same entry. A backend that raises it says
                        // so here and nowhere else, and Java needs it before the health it bounds.
                        float wasMaximum = maximumHealth;
                        float stated = attribute.getMaximum();
                        if (stated > 0 && Float.isFinite(stated)) {
                            maximumHealth = stated;
                        }
                        maximumChanged |= wasMaximum != maximumHealth;
                    }
                    case HUNGER_ATTRIBUTE -> {
                        int was = food;
                        food = clampFood(attribute.getValue());
                        changed |= was != food;
                    }
                    case SATURATION_ATTRIBUTE -> {
                        float was = saturation;
                        saturation = Math.max(0F, attribute.getValue());
                        changed |= was != saturation;
                    }
                    case LEVEL_ATTRIBUTE -> {
                        int was = experienceLevel;
                        experienceLevel = Math.max(0, Math.round(attribute.getValue()));
                        experienceChanged |= was != experienceLevel;
                    }
                    case EXPERIENCE_ATTRIBUTE -> {
                        float was = experienceProgress;
                        experienceProgress = Math.max(0F, Math.min(1F, attribute.getValue()));
                        experienceChanged |= was != experienceProgress;
                    }
                    default -> {
                    }
                }
            }
            conditionKnown |= changed;
            if (died) {
                // The message is in a packet of its own that arrives a moment later. Waiting for it
                // is what puts "was slain by Spider" on the screen instead of a bare "You died";
                // the deadline below is what stops a backend that never sends one from leaving a
                // dead player standing.
                diedAt = System.nanoTime();
            }
        }
        if (maximumChanged) {
            // Before the health, because Java bounds the one by the other: a client told it has
            // nine hearts of forty draws nine of ten for a tick if the order is the other way.
            writeMaximumHealth();
        }
        if (changed) {
            writeHealth();
        }
        if (experienceChanged) {
            writeExperience();
        }
    }

    private void writeCondition() {
        boolean maximumKnown;
        boolean healthKnown;
        boolean experienceKnown;
        synchronized (bedrockLock) {
            maximumKnown = maximumHealth != FULL_HEALTH;
            healthKnown = conditionKnown;
            experienceKnown = experienceLevel != 0 || experienceProgress != 0;
        }
        if (maximumKnown) {
            writeMaximumHealth();
        }
        if (healthKnown) {
            writeHealth();
        }
        if (experienceKnown) {
            writeExperience();
        }
        if (inputLocks != 0) {
            writeMovementSpeed();
            writeJumpStrength();
        }
    }

    /**
     * Tell the client how many hearts there are to fill.
     *
     * <p>Sent only when it changes, which on most backends is once at the join and never again;
     * this exists for the ones where it is the point of the game.
     */
    private void writeMaximumHealth() {
        float maximum;
        synchronized (bedrockLock) {
            maximum = maximumHealth;
        }
        try {
            channel.write(encoder.updateAttributes(JAVA_ENTITY_ID, List.of(
                    new Java776ClientboundEncoder.AttributeValue(
                            Java776Packets.ATTRIBUTE_MAX_HEALTH, maximum))));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the player's maximum health: " + exception);
        }
    }

    /** The player attributes named in the log so far, so each is named once and not per tick. */
    private final java.util.Set<String> reportedAttributes = new java.util.LinkedHashSet<>();

    /** How many distinct attribute names are remembered for the log. */
    private static final int MAX_REPORTED_ATTRIBUTES = 64;

    /** Bedrock's name for the experience level, the number drawn over the bar. */
    private static final String LEVEL_ATTRIBUTE = "minecraft:player.level";
    /** Bedrock's name for how far across the bar the player is, which it sends as a fraction. */
    private static final String EXPERIENCE_ATTRIBUTE = "minecraft:player.experience";

    /** Bedrock's name for the hearts. */
    private static final String HEALTH_ATTRIBUTE = "minecraft:health";
    /** Bedrock's name for the hunger bar. */
    private static final String HUNGER_ATTRIBUTE = "minecraft:player.hunger";
    /** Bedrock's name for the saturation behind it. */
    private static final String SATURATION_ATTRIBUTE = "minecraft:player.saturation";
    /** How long a death waits for the message that names it before going out without one. */
    private static final long DEATH_MESSAGE_DEADLINE_MILLIS = 500L;

    private static int clampFood(float value) {
        return Math.max(0, Math.min(20, Math.round(value)));
    }

    /**
     * Sends the experience bar and the level as they now stand.
     *
     * <p>The total is the one number neither edition sends. Bedrock's {@code player.experience} is
     * the fraction of the current level and nothing more, so nothing on this wire says how much has
     * been earned altogether - and Java's packet carries it. What goes out is the total a vanilla
     * server would have for a player standing at this level and this fraction, worked out from the
     * game's own step, which is the same number and not a guess at one.
     */
    private void writeExperience() {
        int level;
        float progress;
        synchronized (bedrockLock) {
            level = experienceLevel;
            progress = experienceProgress;
        }
        try {
            channel.write(encoder.setExperience(progress, level, totalExperience(level, progress)));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the player's experience: " + exception);
        }
    }

    /**
     * Every point a player at this level and this far across the bar would have earned.
     *
     * <p>Summed one level at a time from {@link #experienceForLevel(int)} rather than from a closed
     * form: the closed form is three quadratics with a break at 15 and another at 30, and the sum is
     * the definition rather than a rearrangement of it.
     */
    private static int totalExperience(int level, float progress) {
        int bounded = Math.max(0, Math.min(MAX_EXPERIENCE_LEVEL, level));
        long total = 0;
        for (int step = 0; step < bounded; step++) {
            total += experienceForLevel(step);
        }
        total += Math.round(progress * experienceForLevel(bounded));
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    /**
     * How many points it takes to get from one level to the next, which is the game's own step.
     *
     * <p>Read out of {@code Player.getXpNeededForNextLevel} in the pinned 26.2 client jar, which is
     * not obfuscated: three cases with the breaks at 15 and 30. Not written from memory - this is
     * a number a player counts.
     */
    private static int experienceForLevel(int level) {
        if (level >= 30) {
            return 112 + (level - 30) * 9;
        }
        if (level >= 15) {
            return 37 + (level - 15) * 5;
        }
        return 7 + level * 2;
    }

    /**
     * As high a level as this side will count a total for.
     *
     * <p>Bedrock has no cap of its own, and the sum above is a loop: a backend that sets a player's
     * level to a million would cost a million steps at every attribute packet. Past this the level
     * itself is still sent exactly - it is only the total that stops growing, and nothing vanilla
     * draws the total.
     */
    private static final int MAX_EXPERIENCE_LEVEL = 24_791;

    /** Sends the hearts and the hunger bar as they now stand. */
    private void writeHealth() {
        float currentHealth;
        int currentFood;
        float currentSaturation;
        synchronized (bedrockLock) {
            // A backend hands the hearts straight back on the tick it kills the player - its own
            // client is on a death screen and never draws them - and a Java client draws them
            // behind its screen, so a death drawn over ten full hearts is what that looks like
            // here. While this side has the player dead, the player is dead.
            currentHealth = dead ? 0F : health;
            currentFood = food;
            currentSaturation = saturation;
        }
        try {
            channel.write(encoder.setHealth(currentHealth, currentFood, currentSaturation));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the player's health: " + exception);
        }
    }

    /**
     * The backend saying what killed the player, which is the message on the death screen.
     *
     * <p>It arrives after the health that caused it, so this is also the moment the screen is
     * opened: a screen opened on the health alone would carry no message, and the message cannot be
     * added to a screen already on the player's monitor.
     */
    private void onBackendDeathInfo(DeathInfoPacket packet) {
        List<String> lines = packet.getMessageList() == null ? List.of() : packet.getMessageList();
        String cause = packet.getCauseAttackName();
        // Printed once because the shape of this packet is read rather than captured: BDS is
        // understood to put the translation key in the cause and its substitutions in the list,
        // and one line of a real death says whether that is so.
        logOnce("death info", "was told a death: cause=" + cause + " parameters=" + lines);
        openDeathScreen(deathMessage(cause, lines));
    }

    /**
     * The death message as a Java component.
     *
     * <p>Both editions name a death the same way - {@code death.attack.mob} and the rest are keys
     * Mojang writes once and ships to both - so the honest translation is the key itself with its
     * substitutions, rather than a sentence assembled here in one language.
     */
    private Java776Text deathMessage(String cause, List<String> parameters) {
        if (cause == null || cause.isBlank()) {
            return parameters.isEmpty() ? null : Java776Text.literal(String.join(" ", parameters));
        }
        List<Java776Text> arguments = new ArrayList<>(parameters.size());
        for (String parameter : parameters) {
            arguments.add(deathParameter(parameter));
        }
        return Java776Text.translatable(cause, arguments);
    }

    /**
     * One substitution in a death message, which is not always a name.
     *
     * <p>What killed the player arrives as Bedrock's own translation key with a {@code %} in front
     * of it - {@code %entity.zombie.name} - and a Java client neither strips the {@code %} nor knows
     * the key, so the screen read "was slain by %entity.zombie.name". Java spells the same mob
     * {@code entity.minecraft.zombie}, which is the same fact written the other edition's way.
     *
     * <p>Anything else keeps its text, less the {@code %}: a player's name is already a name, and a
     * key this does not recognise is better shown than mangled.
     */
    private static Java776Text deathParameter(String parameter) {
        if (parameter == null || parameter.isEmpty() || parameter.charAt(0) != BEDROCK_KEY_MARK) {
            return Java776Text.literal(parameter == null ? "" : parameter);
        }
        String key = parameter.substring(1);
        if (key.startsWith(BEDROCK_ENTITY_PREFIX) && key.endsWith(BEDROCK_ENTITY_SUFFIX)) {
            String name = key.substring(
                    BEDROCK_ENTITY_PREFIX.length(), key.length() - BEDROCK_ENTITY_SUFFIX.length());
            if (!name.isEmpty() && name.indexOf('.') < 0) {
                return Java776Text.translatable("entity.minecraft." + name, List.of());
            }
        }
        return Java776Text.literal(key);
    }

    /** What Bedrock puts in front of a translation key it expects its own client to resolve. */
    private static final char BEDROCK_KEY_MARK = '%';
    private static final String BEDROCK_ENTITY_PREFIX = "entity.";
    private static final String BEDROCK_ENTITY_SUFFIX = ".name";

    /**
     * Puts the death screen in front of the player and stops pretending they are alive.
     *
     * <p>Both halves are needed and neither is enough: zero health draws an empty heart bar on a
     * player who goes on walking, and the combat packet alone draws a screen over a full one.
     */
    private void openDeathScreen(Java776Text message) {
        synchronized (bedrockLock) {
            if (dead) {
                return;
            }
            dead = true;
            diedAt = 0;
            health = 0;
        }
        writeHealth();
        Java776Text drawn = message == null
                ? Java776Text.translatable("death.attack.generic",
                        List.of(Java776Text.literal(prefixedName())))
                : message;
        try {
            channel.write(encoder.playerCombatKill(JAVA_ENTITY_ID, drawn));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the death screen: " + exception);
        }
    }

    /**
     * Opens the death screen for a backend that never says what killed the player.
     *
     * <p>Called on the same pass as the other deadlines. A death with no message is a worse screen
     * than one with; a death with no screen at all is a player who cannot move and does not know
     * why, which is what this is here to make impossible.
     */
    private void settleDeath() {
        synchronized (bedrockLock) {
            if (dead || diedAt == 0
                    || TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - diedAt)
                            < DEATH_MESSAGE_DEADLINE_MILLIS) {
                return;
            }
        }
        openDeathScreen(null);
    }

    /**
     * The player pressing respawn, which is the only thing that brings either edition back.
     *
     * <p>A Bedrock backend answers a death by <b>waiting</b>: it will not put the player anywhere
     * until the client asks. Nothing here asked, so a Java player who died stayed dead - alive on
     * their own screen, frozen, with the backend holding them at the moment they were killed. This
     * is the request that ends that, and pressing the button is the whole of what belongs here.
     *
     * <p><strong>The handshake that follows is not this method's</strong>, and its shape is not the
     * one the packet names suggest: the request is a {@code RespawnPacket CLIENT_READY} at the
     * origin, and {@code PlayerAction RESPAWN} is the <em>last</em> word rather than the first. It
     * was read off a real Bedrock client dying on this backend after two attempts at reasoning it
     * out got it wrong in both directions. {@link BedrockClientHandshake#requestRespawn} carries it.
     *
     * <p>Worth carrying forward: <strong>this is a handshake between two things this side is
     * pretending to be, and neither of them is a Java client.</strong> A Java client's respawn is one
     * packet, so there is nothing in what it sends that says what order the other edition wants; the
     * only thing that could say was a capture, and one death took it.
     */
    private void onJavaClientCommand(Java776Packets.ClientCommand command) {
        if (command.action() != Java776Packets.ClientCommand.PERFORM_RESPAWN) {
            return;
        }
        synchronized (bedrockLock) {
            safeLog("EndlinkJava saw the respawn button: dead=" + dead + " health=" + health
                    + " sinceDeath="
                    + (diedAt == 0 ? "n/a" : TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - diedAt)
                            + "ms"));
            if (!dead) {
                return;
            }
        }
        if (!frontend.isOpen()) {
            return;
        }
        handshake.requestRespawn();
    }

    /**
     * The backend putting a dead player back into the world.
     *
     * <p>Only a death is answered here. The same packet arrives at every join and at every backend
     * switch, where the handshake's own answer is the whole of what is wanted and a Java respawn
     * would tear down a world the client is still building.
     */
    private void onBackendRespawn(RespawnPacket packet) {
        safeLog("EndlinkJava saw a backend respawn packet: state=" + packet.getState()
                + " position=" + packet.getPosition() + " dead=" + dead);
        if (packet.getState() != RespawnPacket.State.SERVER_READY) {
            // SERVER_SEARCHING is the backend saying it has not chosen yet, and it means it: the one
            // seen on a real death carried (0, 32767, 0). Nothing here may be built on it, and its
            // answer belongs to BedrockClientHandshake rather than here - see onJavaClientCommand.
            return;
        }
        BedrockDimension target;
        synchronized (bedrockLock) {
            if (!dead) {
                return;
            }
            dead = false;
            health = FULL_HEALTH;
            food = FULL_FOOD;
            saturation = FULL_FOOD;
            target = dimension;
        }
        if (target == null) {
            return;
        }
        try {
            // The same path a backend switch takes: the client tears its level down and builds the
            // one it is respawning into, which is right whether that is a bed a step away or a world
            // spawn a thousand blocks off.
            enterWorld(target, packet.getPosition());
            writeHealth();
            // And ask for the world back. A Java respawn makes the client throw its whole level
            // away, and the backend will not send it again: it believes this client already has
            // those columns, and by its own account it is right - it sent them before the player
            // died, a few dozen blocks from where they are standing now. Nobody volunteers them, so
            // they are asked for, and the one the player is standing in is what ends the loading
            // screen. Without this the respawn button leads to "Loading terrain..." for ever.
            requestColumnsAround(target);
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not respawn the Java client: " + exception);
        }
    }

    /** Full hearts and a full hunger bar, which is what a player comes back with. */
    private static final float FULL_HEALTH = 20F;
    private static final int FULL_FOOD = 20;
    /** Bedrock's first block layer, the one Java keeps a whole block state in. */
    private static final int BLOCK_LAYER = 0;
    /** Bedrock's second layer, which holds the water a Java block state carries inside itself. */
    private static final int LIQUID_LAYER = 1;

    /**
     * Something was hurt or died, which is where nearly every sound in survival comes from.
     *
     * <p>**Bedrock's client makes a mob's sounds itself** - its ambience, its footsteps, its cry
     * when it is hit - so its server sends none of them and there is nothing on this wire to
     * translate into a Java {@code sound}. A Java client makes those sounds itself too, but only
     * when it is told the thing was damaged or died. So the sounds are not carried across; the
     * <em>events</em> are, and each client plays its own.
     *
     * <p>That is why a survival player heard nothing at all: the sound table was not short of
     * entries, the packets it reads were never being sent.
     */
    private int javaStateForWorldEvent(int runtimeId) {
        int state = blockMapping.javaState(runtimeId, handshake.blockNetworkIdsHashed());
        return state == BedrockBlockMapping.UNMAPPED ? educationState(runtimeId) : state;
    }

    private Vector3f javaPositionOfUnique(long uniqueId) {
        synchronized (bedrockLock) {
            if (uniqueId == bedrockUniqueEntityId) {
                return Vector3f.from(x, y, z);
            }
            BedrockEntityTracker.Tracked tracked = entities.byUniqueId(uniqueId);
            return tracked == null ? null : Vector3f.from(tracked.x(), tracked.y(), tracked.z());
        }
    }

    private void forwardEntityStatus(EntityEventPacket packet) {
        OptionalInt status = BedrockWorldEvents.entityStatus(packet.getType());
        if (status.isEmpty()) {
            return;
        }
        int entityId;
        synchronized (bedrockLock) {
            if (packet.getRuntimeEntityId() == bedrockRuntimeEntityId) {
                entityId = JAVA_ENTITY_ID;
            } else {
                BedrockEntityTracker.Tracked tracked = entities.byRuntimeId(packet.getRuntimeEntityId());
                if (tracked == null) {
                    return;
                }
                entityId = tracked.entityId();
            }
        }
        try {
            channel.write(encoder.entityEvent(entityId, status.getAsInt()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver an entity event: " + exception);
        }
    }

    private void onBackendEntityEvent(EntityEventPacket packet) {
        EntityEventType type = packet.getType();
        // Named once each, because which of these a backend really sends is the whole question when
        // a mob is hit and makes no noise.
        logOnce("entity event " + type, "saw the backend's entity event " + type);
        if (type == EntityEventType.FISH_HOOK_TIME) {
            onFishBite(packet);
            return;
        }
        if (type == EntityEventType.FISH_HOOK_POSITION || type == EntityEventType.FISH_HOOK_TEASE) {
            onFishSign(packet);
            return;
        }
        if (type != EntityEventType.HURT && type != EntityEventType.DEATH) {
            forwardEntityStatus(packet);
            return;
        }
        int entityId;
        // Null for the player themself, whose own client makes their grunt out of the damage event
        // and would play it twice if this side sent one as well.
        String voiceOf = null;
        double voiceX = 0;
        double voiceY = 0;
        double voiceZ = 0;
        synchronized (bedrockLock) {
            if (packet.getRuntimeEntityId() == bedrockRuntimeEntityId) {
                entityId = JAVA_ENTITY_ID;
            } else {
                BedrockEntityTracker.Tracked tracked =
                        entities.byRuntimeId(packet.getRuntimeEntityId());
                if (tracked == null) {
                    // Something the client was never shown was hurt. Named because a mob that makes
                    // no noise when it is hit looks the same whether the event never arrived, named
                    // an entity this side never drew, or was sent and ignored.
                    logOnce("hurt for an undrawn entity",
                            "was told an entity it never drew was hurt");
                    return;
                }
                entityId = tracked.entityId();
                voiceOf = tracked.javaIdentifier();
                voiceX = tracked.x();
                voiceY = tracked.y();
                voiceZ = tracked.z();
            }
        }
        try {
            if (type == EntityEventType.DEATH) {
                channel.write(encoder.entityEvent(
                        entityId, Java776ClientboundEncoder.ENTITY_EVENT_DEATH));
            } else {
                // The damage type decides the sound the client picks for the player themself.
                // Bedrock's event does not say what did the damage, so the generic one is named: it
                // is the honest answer and it is the one every entity has a hurt sound for.
                channel.write(encoder.damageEvent(entityId, genericDamageTypeId));
                channel.write(encoder.hurtAnimation(entityId, 0F));
            }
            if (voiceOf != null) {
                playEntityVoice(voiceOf, type == EntityEventType.DEATH, voiceX, voiceY, voiceZ);
            }
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver an entity event: " + exception);
        }
    }

    /**
     * The cry a mob makes when it is hurt or killed, which nothing else on this wire will make.
     *
     * <p>Neither edition sends it. Bedrock's client invents a mob's sounds from the entity events its
     * server sends, and a Java client's handler for those same events plays the sound through a path
     * that is silent for every entity but the client's own player - so a mob hit through this proxy
     * is hit in silence unless the sound is made here. See {@link JavaEntitySounds}.
     *
     * <p>The volume and pitch are Java's own for a living thing: full volume, and a pitch that
     * wanders a little either way so that two hits in a row are not the same noise twice.
     */
    private void playEntityVoice(String javaIdentifier, boolean died, double x, double y, double z) {
        Optional<JavaEntitySounds.Voice> voice = JavaEntitySounds.of(javaIdentifier);
        if (voice.isEmpty()) {
            // Named once, which is the list of what a mob that stays quiet would need.
            logOnce("voice " + javaIdentifier, "has no Java voice for " + javaIdentifier);
            return;
        }
        String sound = died ? voice.get().death() : voice.get().hurt();
        if (sound == null) {
            return;
        }
        playSoundAt(new BedrockSounds.Sound(sound, voice.get().source()), x, y, z, 1F, voicePitch());
    }

    /** {@code LivingEntity.getVoicePitch} for a grown thing: one, wandering a little either way. */
    private static float voicePitch() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return (random.nextFloat() - random.nextFloat()) * 0.2F + 1F;
    }

    /**
     * A stack on the ground was picked up, which is the whole of a pickup on this side.
     *
     * <p>A Java client answers {@code take_item_entity} by flying the stack into whoever took it and
     * <em>playing the pickup sound itself</em> - the pop for an item, the chime for an experience
     * orb - so this one packet is both the animation and the noise, and no sound is sent beside it.
     * Nothing was sent at all before: a stack a Bedrock backend handed the player simply vanished,
     * in silence, when the removal that follows this arrived.
     *
     * <p>A pickup by somebody this side never drew is dropped rather than translated, for the same
     * reason a hit on an unknown entity is: the alternative is drawing the stack flying to whoever
     * this side happens to have under that id.
     */
    private void onBackendTakeItem(TakeItemEntityPacket packet) {
        int itemEntityId;
        int takerEntityId;
        int amount;
        synchronized (bedrockLock) {
            BedrockEntityTracker.Tracked item =
                    entities.byRuntimeId(packet.getItemRuntimeEntityId());
            if (item == null) {
                logOnce("pickup of an undrawn stack",
                        "was told a stack it never drew was picked up");
                return;
            }
            itemEntityId = item.entityId();
            // What the client shrinks the stack by. The removal that follows settles it either way,
            // so a stack whose count was never known still disappears.
            amount = Math.max(1, item.itemCount());
            if (packet.getRuntimeEntityId() == bedrockRuntimeEntityId) {
                takerEntityId = JAVA_ENTITY_ID;
            } else {
                BedrockEntityTracker.Tracked taker =
                        entities.byRuntimeId(packet.getRuntimeEntityId());
                if (taker == null) {
                    logOnce("pickup by an undrawn entity",
                            "was told a stack was picked up by an entity it never drew");
                    return;
                }
                takerEntityId = taker.entityId();
            }
        }
        try {
            channel.write(encoder.takeItemEntity(itemEntityId, takerEntityId, amount));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a pickup: " + exception);
        }
    }

    /**
     * A sound the backend played somewhere in the world.
     *
     * <p>Bedrock sends most sounds as a number out of an enum of six hundred and Java names every one
     * of them with a registry identifier; there is no rule between the two, so what crosses is what
     * {@link BedrockSounds} names. Anything else is silence and one line in the log, which is better
     * than a guess: a name a Java client has no file for is silence anyway, and a wrong name is worse
     * than silence.
     *
     * <p>Volume and pitch are not on the wire. Bedrock decides both on the client from the sound
     * itself, so what goes out is the ordinary one of each, which is what the sound was authored at.
     */
    private void onBackendSound(LevelSoundEventPacket packet) {
        String event = packet.getSound() == null ? null : packet.getSound().name();
        if ("NOTE".equals(event) && isNoteBlockSound(packet.getPosition())) {
            return;
        }
        Optional<BedrockSounds.Sound> sound = BedrockSounds.forEvent(event);
        if (sound.isEmpty()) {
            // Named rather than counted: this is the list of what would be worth adding next. The
            // identifier comes with it because a Bedrock sound that names an entity is a mob's own
            // voice rather than a sound of the world, and the two want different answers.
            String of = packet.getIdentifier() == null || packet.getIdentifier().isEmpty()
                    ? "" : " of " + packet.getIdentifier();
            logOnce("sound " + event, "has no Java sound for " + event + of);
            return;
        }
        Vector3f at = packet.getPosition();
        playSound(sound.get(), at == null ? Vector3f.ZERO : at, 1F, 1F);
    }

    /**
     * A level event, which is the other way Bedrock asks for a noise.
     *
     * <p>Bedrock has two unrelated packets for this and only one of them was read.
     * {@code LevelEventPacket} carries a mixed enum of particles, world effects and sounds - and the
     * anvil is in it. Taking a repair out of an anvil is {@code SOUND_ANVIL_USED} and nothing else
     * on the wire mentions it, so an anvil worked in complete silence until this was handled.
     *
     * <p>Most of the enum is not a sound at all, so most of these are dropped without a word. The
     * ones that <em>are</em> sounds and have no Java name here are named once each in the log, which
     * is the same growth path every other sound table has.
     */
    private void onBackendLevelEvent(
            org.cloudburstmc.protocol.bedrock.packet.LevelEventPacket packet) {
        String event = packet.getType() == null ? null : packet.getType().toString();
        Optional<BedrockSounds.Sound> sound = BedrockSounds.forLevelEvent(event);
        if (sound.isEmpty()) {
            if (event != null && event.startsWith("SOUND_")) {
                logOnce("level event " + event, "has no Java sound for level event " + event);
            }
            return;
        }
        Vector3f at = packet.getPosition();
        playSound(sound.get(), at == null ? Vector3f.ZERO : at, 1F, 1F);
    }

    /**
     * A sound the backend named outright, which is how a resource pack's own arrive.
     *
     * <p>A pack's sound belongs to a Bedrock pack that no Java client has, so most of these can never
     * cross. The ones that can are Bedrock's own dotted names.
     */
    private void onBackendNamedSound(PlaySoundPacket packet) {
        if (packet.getSound() != null && packet.getSound().startsWith("note.")
                && isNoteBlockSound(packet.getPosition())) {
            return;
        }
        Optional<BedrockSounds.Sound> sound = BedrockSounds.forName(packet.getSound());
        if (sound.isEmpty()) {
            logOnce("named sound " + packet.getSound(),
                    "has no Java sound for " + packet.getSound());
            return;
        }
        Vector3f at = packet.getPosition();
        logOnce("named sound played " + packet.getSound(),
                "plays named sound " + packet.getSound() + " as " + sound.get().id());
        playSound(sound.get(), at == null ? Vector3f.ZERO : at,
                packet.getVolume(), packet.getPitch());
    }

    private void playSound(BedrockSounds.Sound sound, Vector3f at, float volume, float pitch) {
        // Bedrock anchors a player at their eyes and Java at their feet, but a sound is at a place
        // in the world rather than on a body: it needs no such correction.
        playSoundAt(sound, at.getX(), at.getY(), at.getZ(), volume, pitch);
    }

    private void playSoundAt(BedrockSounds.Sound sound, double x, double y, double z,
            float volume, float pitch) {
        try {
            channel.write(encoder.sound(
                    sound.id(),
                    sound.source(),
                    x,
                    y,
                    z,
                    volume <= 0 ? 1F : volume,
                    pitch <= 0 ? 1F : pitch,
                    soundSeed()));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a sound: " + exception);
        }
    }

    /**
     * Picks between the variants a sound has.
     *
     * <p>Java chooses the variant from this rather than at random, so a constant would play the same
     * footstep every step. It need only vary.
     */
    private long soundSeed() {
        return System.nanoTime();
    }

    /**
     * A form, shown as a dialog.
     *
     * <p>A Bedrock server asks a player questions with a form and Java asks them with a dialog, and
     * the two are the same shape: a title, a line of text, and a list of choices. See
     * {@link BedrockForms} for the reading and {@link Java776Dialog} for the writing.
     */
    private void onBackendForm(ModalFormRequestPacket form) {
        Optional<BedrockForms.CustomForm> custom = BedrockForms.readCustomForm(form.getFormData());
        if (custom.isPresent()) {
            showCustomForm(form.getFormId(), custom.get());
            return;
        }
        Optional<BedrockForms.Menu> menu = BedrockForms.readMenu(form.getFormData());
        if (menu.isEmpty()) {
            // A dialogue of text fields and sliders rather than a list of choices. Answering it as
            // dismissed is the honest reply: the player was never asked.
            logUnhandled("backend form this cannot draw");
            answerForm(form.getFormId(), null);
            return;
        }
        BedrockForms.Menu drawn = menu.get();
        List<String> labels = drawn.buttons();
        int shown = Math.min(labels.size(), Java776Dialog.MAX_BUTTONS);
        List<Java776Dialog.Button> buttons = new ArrayList<>(shown);
        for (int index = 0; index < shown; index++) {
            buttons.add(button(labels.get(index),
                    index < drawn.images().size() ? drawn.images().get(index) : null,
                    FORM_ACTION + form.getFormId() + "/" + index));
        }
        synchronized (bedrockLock) {
            openFormId = form.getFormId();
            openFormIsModal = BedrockForms.isModal(form.getFormData());
            openCustomForm = null;
        }
        try {
            channel.write(encoder.showDialog(Java776Dialog.multiAction(
                    menuText(
                            drawn.title().isBlank() ? "Menu" : drawn.title()),
                    drawn.content().isBlank()
                            ? null
                            : menuText(drawn.content()),
                    buttons,
                    // Not decoration: a dialog's exit button is also what an Escape does, so this is
                    // what stops a player walking away from a question the backend is still waiting
                    // on the answer to.
                    button("Close", null, FORM_ACTION + form.getFormId() + "/" + FORM_CANCEL))));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not show a backend form: " + exception);
            answerForm(form.getFormId(), null);
        }
    }

    /**
     * One button, out of a Bedrock label that is often two lines.
     *
     * <p>A Bedrock button draws as many lines as it is given - "TNT Run" and under it a smaller
     * "Tap to Join!" - and a Java one draws a single line. The first line is the choice, so it is the
     * label; the rest is what the button says about itself, so it becomes the tooltip. Passing the
     * whole thing through instead leaves the newline in the middle of the label, which a Java client
     * draws as an unknown-character box.
     */
    private void showCustomForm(int formId, BedrockForms.CustomForm form) {
        StringBuilder notes = new StringBuilder();
        List<Java776Dialog.Input> inputs = new ArrayList<>();
        for (int index = 0; index < form.elements().size(); index++) {
            BedrockForms.Element element = form.elements().get(index);
            String key = BedrockForms.CustomForm.key(index);
            Java776Text label = menuText(element.label().replace('\n', ' '));
            switch (element.kind()) {
                case NOTE, FIXED -> {
                    if (!element.label().isBlank()) {
                        notes.append(notes.isEmpty() ? "" : "\n").append(element.label()).append("\u00a7r");
                    }
                }
                case TEXT -> inputs.add(new Java776Dialog.Input.Text(key,
                        element.hint().isBlank() ? label : menuText(
                                element.label().replace('\n', ' ') + " \u00a7r\u00a77("
                                        + element.hint().replace('\n', ' ') + "\u00a7r\u00a77)"),
                        (String) element.initial(), BedrockForms.MAX_TEXT_CHARACTERS));
                case TOGGLE -> inputs.add(new Java776Dialog.Input.Toggle(key, label, (Boolean) element.initial()));
                case CHOICE -> inputs.add(new Java776Dialog.Input.Choice(key, label,
                        element.options().stream()
                                .map(option -> menuText(option.replace('\n', ' '))).toList(),
                        (Integer) element.initial()));
                case RANGE -> inputs.add(new Java776Dialog.Input.Range(key, label, element.start(),
                        element.end(), element.step(), (Float) element.initial()));
            }
        }
        synchronized (bedrockLock) {
            openFormId = formId;
            openFormIsModal = false;
            openCustomForm = form;
        }
        try {
            channel.write(encoder.showDialog(Java776Dialog.multiAction(
                    menuText(form.title().isBlank() ? "Menu" : form.title()),
                    notes.isEmpty() ? null : menuText(notes.toString()),
                    inputs,
                    List.of(new Java776Dialog.Button(
                            menuText(form.submit().replace('\n', ' ')),
                            FORM_ACTION + formId + "/0")),
                    new Java776Dialog.Button(menuText("Close"),
                            FORM_ACTION + formId + "/" + FORM_CANCEL))));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not show a backend form: " + exception);
            answerForm(formId, null);
        }
    }

    private Java776Text menuText(String text) {
        return BedrockChatText.convert(content.menuLook().recoloured(text, packLoaded), null);
    }

    private Java776Dialog.Button button(String label, String image, String actionId) {
        Java776Font font = null;
        try {
            font = Java776Font.load();
        } catch (JavaProtocolException exception) {
            safeLog("Could not measure a menu button: " + exception);
        }
        return content.menuLook().button(label, image, actionId, packLoaded, font);
    }

    /**
     * The player answering a dialog.
     *
     * <p>The id names the form and the choice, so nothing has to be remembered about the dialog that
     * was shown - only which form is still outstanding, so a stale answer to an older one is not
     * passed on as an answer to this one.
     */
    private void onCustomClickAction(CustomClickAction click) {
        if (click.id().startsWith(NPC_ACTION)) {
            onNpcAnswer(click.id().substring(NPC_ACTION.length()));
            return;
        }
        if (!click.id().startsWith(FORM_ACTION)) {
            logUnhandled("dialog action " + click.id());
            return;
        }
        String rest = click.id().substring(FORM_ACTION.length());
        int slash = rest.indexOf('/');
        if (slash <= 0) {
            logUnhandled("dialog action " + click.id());
            return;
        }
        int formId;
        try {
            formId = Integer.parseInt(rest.substring(0, slash));
        } catch (NumberFormatException malformed) {
            logUnhandled("dialog action " + click.id());
            return;
        }
        String choice = rest.substring(slash + 1);
        boolean modal;
        BedrockForms.CustomForm custom;
        synchronized (bedrockLock) {
            if (openFormId != formId) {
                // An answer to a form the backend has already withdrawn, or a second answer to one
                // already given. Either way the backend is not waiting for it.
                return;
            }
            openFormId = 0;
            modal = openFormIsModal;
            custom = openCustomForm;
            openCustomForm = null;
        }
        if (FORM_CANCEL.equals(choice)) {
            answerForm(formId, null);
            return;
        }
        if (custom != null) {
            answerForm(formId, custom.answer(click.answers()));
            return;
        }
        int button;
        try {
            button = Integer.parseInt(choice);
        } catch (NumberFormatException malformed) {
            answerForm(formId, null);
            return;
        }
        // A list form answers with the index it was given; a modal answers which of its two it was.
        answerForm(formId, modal ? String.valueOf(button == 0) : String.valueOf(button));
    }

    /** Answers a form. {@code choice} is null for a form the player dismissed. */
    private void answerForm(int formId, String choice) {
        if (!frontend.isOpen()) {
            return;
        }
        ModalFormResponsePacket response = new ModalFormResponsePacket();
        response.setFormId(formId);
        response.setFormData(choice);
        response.setCancelReason(choice == null
                ? Optional.of(ModalFormCancelReason.USER_CLOSED)
                : Optional.empty());
        frontend.sendToProxy(response);
    }

    /** Takes the dialog off the screen, which the backend does when it withdraws its question. */
    private void closeFormMenu(int formId) {
        synchronized (bedrockLock) {
            if (openFormId != 0 && formId != 0 && openFormId != formId) {
                return;
            }
            openFormId = 0;
        }
        try {
            channel.write(encoder.clearDialog());
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not close a form: " + exception);
        }
    }

    /**
     * Tells the backend the player's inventory is open, if it has not been told already.
     *
     * <p>This is what a refused click turned out to be. The request itself was right - {@code TAKE
     * count=1 from=HOTBAR[2] netId=1061 to=CURSOR[0]}, the same shape a real client sends - and the
     * backend answered {@code FAILED_TO_VALIDATE_SRC_SLOT} anyway, because it validates a request
     * against a container it believes the player has open and nothing had ever opened one. A real
     * client's capture shows the {@code InteractPacket} going out the moment the inventory is opened
     * and long before any click.
     */
    private void openBackendInventoryLocked() {
        if (backendInventoryOpen) {
            return;
        }
        // Put aside rather than sent: everything on this path runs under bedrockLock, and handing
        // a packet to the host while holding it invites a deadlock.
        backendInventoryOpen = true;
        openInventoryOwed = true;
    }

    /** The packet {@link #openBackendInventoryLocked()} put aside, or null when none is owed. */
    private InteractPacket takeOwedInventoryOpen() {
        synchronized (bedrockLock) {
            if (!openInventoryOwed) {
                return null;
            }
            openInventoryOwed = false;
        }
        InteractPacket open = new InteractPacket();
        open.setAction(InteractPacket.Action.OPEN_INVENTORY);
        open.setRuntimeEntityId(bedrockRuntimeEntityId);
        open.setMousePosition(Vector3f.ZERO);
        return open;
    }

    /**
     * Closing a window.
     *
     * <p>Java sends this for the player's own inventory too, which is the one signal this side gets
     * about that window at all - there is no packet for opening it - so it is what closes the one
     * the first click opened on the backend. Real containers are not modelled here at all yet, so a
     * close of anything else is named and dropped.
     */
    private void onJavaContainerClose(ContainerClose close) {
        if (close.containerId() != PLAYER_WINDOW) {
            BedrockContainerWindow open;
            synchronized (bedrockLock) {
                open = openWindow;
            }
            if (open == null || open.javaWindowId() != close.containerId()) {
                logUnhandled("close of backend window " + close.containerId());
                return;
            }
            returnBeforeClosing(open);
            closeContainerWindow(true);
            return;
        }
        if (backendInventoryOpen && returnBeforeClosing(inventory)) {
            sendWholeInventory();
        }
        synchronized (bedrockLock) {
            inventory.holdOnCursor(null);
        }
        closeBackendInventoryIfOpen();
    }

    private void closeBackendInventoryIfOpen() {
        boolean wasOpen;
        int windowId;
        synchronized (bedrockLock) {
            wasOpen = backendInventoryOpen;
            windowId = backendInventoryWindowId;
            backendInventoryOpen = false;
            backendInventoryWindowId = ContainerId.INVENTORY;
        }
        if (wasOpen) {
            closeBackendInventory(windowId);
        }
    }

    private void closeBackendInventory(int windowId) {
        if (!frontend.isOpen()) {
            return;
        }
        ContainerClosePacket closed = new ContainerClosePacket();
        closed.setId((byte) windowId);
        closed.setServerInitiated(false);
        closed.setType(ContainerType.INVENTORY);
        frontend.sendToProxy(closed);
    }

    private boolean returnBeforeClosing(JavaWindow window) {
        BedrockPacket request;
        synchronized (bedrockLock) {
            List<WindowClickPlan.Move> moves = returningMovesLocked(window);
            request = moves.isEmpty() || !frontend.isOpen() ? null : sendMovesLocked(window, moves);
        }
        if (request == null) {
            return false;
        }
        frontend.sendToProxy(request);
        return true;
    }

    private List<WindowClickPlan.Move> returningMovesLocked(JavaWindow window) {
        List<Integer> left = new ArrayList<>();
        List<Integer> free = new ArrayList<>();
        if (isHeld(itemAtLocked(window, WindowClickPlan.CURSOR))) {
            left.add(WindowClickPlan.CURSOR);
        }
        for (int slot = 0; slot < window.slotCount(); slot++) {
            ContainerSlotType type = window.slotAddress(slot)
                    .map(BedrockInventory.BedrockSlot::container)
                    .orElse(null);
            if (type == ContainerSlotType.HOTBAR || type == ContainerSlotType.INVENTORY) {
                if (!isHeld(window.rawItem(slot))) {
                    free.add(slot);
                }
            } else if (type != null && RETURNED_ON_CLOSE.contains(type) && isHeld(window.rawItem(slot))) {
                left.add(slot);
            }
        }
        List<WindowClickPlan.Move> moves = new ArrayList<>(left.size());
        int next = 0;
        for (int from : left) {
            int to = next < free.size() ? free.get(next++) : WindowClickPlan.DROPPED;
            moves.add(new WindowClickPlan.Move(from, to, itemAtLocked(window, from).getCount(), false));
        }
        return moves;
    }

    private static boolean isHeld(ItemData item) {
        return item != null && !item.isNull() && item.getCount() > 0;
    }

    private static final Set<ContainerSlotType> RETURNED_ON_CLOSE = Set.of(
            ContainerSlotType.CRAFTING_INPUT, ContainerSlotType.STONECUTTER_INPUT,
            ContainerSlotType.BEACON_PAYMENT,
            ContainerSlotType.ANVIL_INPUT, ContainerSlotType.ANVIL_MATERIAL,
            ContainerSlotType.GRINDSTONE_INPUT, ContainerSlotType.GRINDSTONE_ADDITIONAL,
            ContainerSlotType.CARTOGRAPHY_INPUT, ContainerSlotType.CARTOGRAPHY_ADDITIONAL,
            ContainerSlotType.LOOM_INPUT, ContainerSlotType.LOOM_DYE, ContainerSlotType.LOOM_MATERIAL,
            ContainerSlotType.ENCHANTING_INPUT, ContainerSlotType.ENCHANTING_MATERIAL,
            ContainerSlotType.SMITHING_TABLE_INPUT, ContainerSlotType.SMITHING_TABLE_MATERIAL,
            ContainerSlotType.SMITHING_TABLE_TEMPLATE, ContainerSlotType.TRADE_INGREDIENT_1,
            ContainerSlotType.TRADE_INGREDIENT_2, ContainerSlotType.TRADE2_INGREDIENT_1,
            ContainerSlotType.TRADE2_INGREDIENT_2);

    /**
     * Answers the sequence a client attached to an interaction.
     *
     * <p>A Java client predicts every block interaction locally and holds that prediction until the
     * server answers the sequence it sent with it. One that is never answered stops predicting after
     * its very first click, which looks exactly like the click having been ignored - so every
     * sequence is answered, whatever became of the action itself.
     */
    /**
     * Holds one acknowledgement until the backend has said what the block became.
     *
     * <p>The order is the whole point. A Java client predicts a block it breaks or places and holds
     * that prediction until the sequence is answered - and the answer does not confirm the
     * prediction, it <em>replaces</em> it with whatever state the server has actually sent for that
     * position. Acknowledging first and sending the block update a tick later therefore puts the old
     * block back for that tick, which is a broken block flashing back into existence in front of the
     * player who broke it.
     *
     * <p>A Java server has no such problem because it applies the change and answers in the same
     * tick. This backend answers a tick later, so the answer waits for it - and waits at most
     * {@link #BLOCK_ACK_DEADLINE_MILLIS}, because plenty of interactions change no block at all and
     * a client that is never answered stops predicting anything.
     */
    private void acknowledgeAfterTheBlockChanges(
            int sequence, int x, int y, int z, int alsoX, int alsoY, int alsoZ) {
        int previous;
        synchronized (positionLock) {
            previous = heldAckSequence;
            heldAckSequence = sequence;
            heldAckBlock = blockKey(x, y, z);
            heldAckAlsoBlock = blockKey(alsoX, alsoY, alsoZ);
            heldAckAt = System.nanoTime();
        }
        if (previous != NO_SEQUENCE) {
            // One at a time: a later sequence releases every earlier one anyway, so the one being
            // replaced is answered now rather than dropped.
            acknowledge(previous);
        }
    }

    private void rememberBedrockColumn(int chunkX, int chunkZ, int[][] bedrockSections) {
        long own = columnKey(chunkX, chunkZ);
        drawColumnBlockDisplays(own, chunkX, chunkZ, bedrockSections);
        PackedColumn packed = PackedColumn.of(bedrockSections);
        synchronized (bedrockColumns) {
            bedrockColumns.put(own, packed);
        }
    }

    private void drawBlockDisplaysMissedBeforeJoin() {
        List<Map.Entry<Long, PackedColumn>> kept;
        synchronized (bedrockColumns) {
            kept = new ArrayList<>(bedrockColumns.entrySet());
        }
        for (Map.Entry<Long, PackedColumn> column : kept) {
            boolean drawn;
            synchronized (blockDisplays) {
                drawn = blockDisplays.containsKey(column.getKey());
            }
            if (!drawn) {
                long key = column.getKey();
                drawColumnBlockDisplays(key, (int) (key >> 32), (int) key, column.getValue().unpack());
            }
        }
    }

    /**
     * Draws every one of the backend's own blocks in one column as a display.
     *
     * <p>A display sits at the middle of the block, because an item display draws its model centred
     * on the entity and a block model fills the cube it is written in. The turn rides on the
     * display; the invisible block that was sent with the column is what a player walks into.
     *
     * <p>A column that is drawn twice takes the first drawing away first, which happens whenever a
     * backend resends one - a chunk the player has walked back into, or a world that changed under
     * them.
     */
    private void drawColumnBlockDisplays(long key, int chunkX, int chunkZ, int[][] sections) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null || !joined || content.blockModelCount() == 0
                || itemDisplayEntityType.isEmpty()) {
            return;
        }
        forgetColumnBlockDisplays(key);
        java.util.HashMap<Long, DrawnBlock> drawn = new java.util.HashMap<>();
        int carrier = displayCarrierItemId();
        for (int index = 0; index < sections.length; index++) {
            int[] blocks = sections[index];
            if (blocks == null) {
                continue;
            }
            for (int offset = 0; offset < blocks.length; offset++) {
                BlockDisplay display = blockDisplayFor(blocks[offset]);
                if (display == null) {
                    continue;
                }
                if (drawn.size() >= MAX_BLOCK_DISPLAYS_PER_COLUMN) {
                    logOnce("block display cap",
                            "is drawing as many of the backend's blocks in one column as it will ("
                                    + MAX_BLOCK_DISPLAYS_PER_COLUMN + "); the rest of that column"
                                    + " keeps its shape but not its model");
                    break;
                }
                double blockX = (chunkX << 4) + (offset & 15) + 0.5;
                double blockZ = (chunkZ << 4) + ((offset >> 4) & 15) + 0.5;
                double blockY = bedrockDimension.minimumY() + (index << 4) + ((offset >> 8) & 15)
                        + 0.5;
                int x = (int) Math.floor(blockX);
                int y = (int) Math.floor(blockY);
                int z = (int) Math.floor(blockZ);
                Integer entityId = spawnBlockDisplay(carrier, display, x, y, z);
                if (entityId == null) {
                    break;
                }
                drawn.put(blockDisplayKey(x, y, z), new DrawnBlock(entityId, display));
                logOnce("first block display " + display.model(),
                        "first drew block model " + display.model() + " at "
                                + x + " " + y + " " + z);
            }
        }
        if (!drawn.isEmpty()) {
            synchronized (blockDisplays) {
                blockDisplays.put(key, drawn);
            }
        }
    }

    private static long blockDisplayKey(int x, int y, int z) {
        return ((long) y << 8) | ((z & 15) << 4) | (x & 15);
    }

    private Integer spawnBlockDisplay(int carrier, BlockDisplay display, int x, int y, int z) {
        int entityId;
        synchronized (bedrockLock) {
            entityId = entities.allocateEntityId();
        }
        if (entityId < 0) {
            return null;
        }
        try {
            channel.write(encoder.addEntity(entityId,
                    UUID.nameUUIDFromBytes(("endlinkjava:block:" + entityId)
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                    itemDisplayEntityType.getAsInt(),
                    x + 0.5, y + 0.5, z + 0.5, 0F, 0F, 0F, 0));
            channel.write(encoder.itemDisplay(entityId, carrier, display.model(), 1.0F,
                    blockDisplayTurn(display.yaw())));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not draw one of the backend's blocks: " + exception);
            return null;
        }
        return entityId;
    }

    private void redrawBlockDisplay(int x, int y, int z, int runtimeId) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null || !joined || content.blockModelCount() == 0
                || itemDisplayEntityType.isEmpty()) {
            return;
        }
        long column = columnKey(chunkOf(x), chunkOf(z));
        long at = blockDisplayKey(x, y, z);
        DrawnBlock previous;
        synchronized (blockDisplays) {
            java.util.HashMap<Long, DrawnBlock> drawn = blockDisplays.get(column);
            previous = drawn == null ? null : drawn.remove(at);
        }
        BlockDisplay display = blockDisplayFor(runtimeId);
        if (display != null) {
            Integer entityId = spawnBlockDisplay(displayCarrierItemId(), display, x, y, z);
            if (entityId != null) {
                synchronized (blockDisplays) {
                    blockDisplays.computeIfAbsent(column, ignored -> new java.util.HashMap<>())
                            .put(at, new DrawnBlock(entityId, display));
                }
            }
        }
        if (previous != null) {
            removeBlockDisplays(List.of(previous.entityId()));
        }
    }

    /**
     * The turn a block's display is given, from the turn its mapping names.
     *
     * <p>The mapping's turn is a blockstate's: {@code y} in a variant, clockwise seen from above,
     * which is the convention the converter settled against vanilla's own furnace and ladder. A
     * display's rotation is a quaternion about +y, which turns the other way. And the game's
     * {@code ItemDisplayRenderer.submitInner} turns every item display half way round about y
     * before it draws the item - read off the pinned 26.2 client, not assumed - so a display given
     * nothing is drawn facing backwards.
     *
     * <p>Both are answered here: the half turn cancels the renderer's and the sign flips the sense.
     * The first live join of the display design is what showed it - an east- or west-facing block
     * came out right because the two errors cancelled, and every block facing north or south,
     * which includes every block that is not turned at all, faced away.
     */
    static int blockDisplayTurn(int mappingYaw) {
        return Math.floorMod(180 - mappingYaw, 360);
    }

    /** Takes one column's displays away, which is owed whenever the column itself goes. */
    private void forgetColumnBlockDisplays(long key) {
        java.util.HashMap<Long, DrawnBlock> drawn;
        synchronized (blockDisplays) {
            drawn = blockDisplays.remove(key);
        }
        if (drawn != null && !drawn.isEmpty()) {
            removeBlockDisplays(drawn.values().stream().map(DrawnBlock::entityId).toList());
        }
    }

    private void removeBlockDisplays(List<Integer> ids) {
        List<Integer> gone = new ArrayList<>(ids.size());
        for (int id : ids) {
            gone.add(id);
        }
        try {
            channel.write(encoder.removeEntities(gone));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not take away a column's blocks: " + exception);
        }
    }

    /**
     * How many of the backend's blocks one column may draw.
     *
     * <p>A furnished hub runs to a couple of hundred over the whole world, so this is a bound on a
     * backend that fills a column with them rather than a limit anything real meets.
     */
    private static final int MAX_BLOCK_DISPLAYS_PER_COLUMN = 8192;

    /**
     * The backend's own id for the block at a position, or zero when nothing here knows it.
     *
     * <p>Zero is "no block", which is what a use of something on nothing carries, and a use that
     * names it for a block that is really there is refused by the backend - so a caller has to have
     * something else to do when this returns zero.
     */
    private int bedrockIdAt(int blockX, int blockY, int blockZ) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null) {
            return 0;
        }
        int local = blockY - bedrockDimension.minimumY();
        int section = local >> 4;
        if (local < 0 || section >= bedrockDimension.sections()) {
            return 0;
        }
        synchronized (bedrockColumns) {
            PackedColumn column = bedrockColumns.get(columnKey(chunkOf(blockX), chunkOf(blockZ)));
            return column == null ? 0
                    : column.get(section, ColumnNeighbourhood.index(blockX & 15, local, blockZ & 15));
        }
    }

    /**
     * Records the Java state about to be sent for one block, and says whether it is news.
     *
     * @return false when the client was already sent exactly this state for this block by a block
     *         update since its column last arrived, which is a restatement and not a change
     */
    private boolean noteBlockUpdate(int x, int y, int z, int state) {
        long column = columnKey(chunkOf(x), chunkOf(z));
        long block = blockKey(x, y, z);
        synchronized (blockUpdatesSent) {
            Map<Long, Integer> sent = blockUpdatesSent.computeIfAbsent(column, ignored -> new java.util.HashMap<>());
            Integer previous = sent.put(block, state);
            if (sent.size() > MAX_REMEMBERED_UPDATES_PER_COLUMN) {
                // A column rewritten block by block is sent in full soon enough; forgetting costs
                // at most one repeat per block, never a missed change.
                sent.clear();
                sent.put(block, state);
            }
            return previous == null || previous != state;
        }
    }

    /** More than a whole section's worth; a bound on memory, not a rule about updates. */
    private static final int MAX_REMEMBERED_UPDATES_PER_COLUMN = 8_192;

    /** Whether the client is holding a prediction for this position until the backend answers it. */
    private boolean awaitingAckAt(int x, int y, int z) {
        synchronized (positionLock) {
            long position = blockKey(x, y, z);
            return heldAckSequence != NO_SEQUENCE
                    && (heldAckBlock == position || heldAckAlsoBlock == position);
        }
    }

    /**
     * Records a block the backend has changed, so what is remembered stays what is there.
     *
     * <p>Without it a player who places a block and then builds on top of it names the block that
     * was there before, which the backend refuses.
     */
    private void rememberBlock(int blockX, int blockY, int blockZ, int runtimeId) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null) {
            return;
        }
        int local = blockY - bedrockDimension.minimumY();
        int section = local >> 4;
        if (local < 0 || section >= bedrockDimension.sections()) {
            return;
        }
        synchronized (bedrockColumns) {
            PackedColumn column = bedrockColumns.get(columnKey(chunkOf(blockX), chunkOf(blockZ)));
            if (column != null) {
                column.set(section, ColumnNeighbourhood.index(blockX & 15, local, blockZ & 15), runtimeId);
            }
        }
    }

    private boolean restatesKnownBlock(int blockX, int blockY, int blockZ, int runtimeId) {
        BedrockDimension bedrockDimension = dimension;
        if (bedrockDimension == null) {
            return false;
        }
        int local = blockY - bedrockDimension.minimumY();
        int section = local >> 4;
        if (local < 0 || section >= bedrockDimension.sections() || awaitingAckAt(blockX, blockY, blockZ)) {
            return false;
        }
        long columnKey = columnKey(chunkOf(blockX), chunkOf(blockZ));
        int offset = ColumnNeighbourhood.index(blockX & 15, local, blockZ & 15);
        synchronized (bedrockColumns) {
            PackedColumn column = bedrockColumns.get(columnKey);
            if (column == null || !column.holds(section) || column.get(section, offset) != runtimeId) {
                return false;
            }
        }
        if (pistons.holding(blockX, blockY, blockZ)
                || blockMapping.javaState(runtimeId, handshake.blockNetworkIdsHashed()) == BedrockBlockMapping.UNMAPPED
                        && educationState(runtimeId) == BedrockBlockMapping.UNMAPPED) {
            return true;
        }
        int held;
        synchronized (sentColumns) {
            SentColumn sent = sentColumns.get(columnKey);
            if (sent == null) {
                return false;
            }
            held = sent.get(section, offset, airStateId);
        }
        if (noteBlockUpdate(blockX, blockY, blockZ, held)) {
            try {
                channel.block(blockX, blockY, blockZ, held);
                sendBlockEntityData(blockX, blockY, blockZ);
            } catch (IOException | RuntimeException exception) {
                safeLog("Could not deliver a block update: " + exception);
            }
        }
        return true;
    }

    /** Sends a held acknowledgement, if the position it was waiting on is the one that changed. */
    private void releaseHeldAck(int x, int y, int z) {
        int sequence;
        synchronized (positionLock) {
            long changed = blockKey(x, y, z);
            if (heldAckSequence == NO_SEQUENCE
                    || (heldAckBlock != changed && heldAckAlsoBlock != changed)) {
                return;
            }
            sequence = heldAckSequence;
            heldAckSequence = NO_SEQUENCE;
        }
        acknowledge(sequence);
    }

    /**
     * Answers an interaction the backend never changed a block for.
     *
     * <p>Opening a chest, hitting a button that does nothing, breaking a block the server refuses:
     * all of them are a held acknowledgement with nothing coming to release it, and a client whose
     * prediction is never answered stops predicting the next one.
     */
    private void settleHeldAck() {
        int sequence;
        synchronized (positionLock) {
            if (heldAckSequence == NO_SEQUENCE
                    || TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - heldAckAt)
                            < BLOCK_ACK_DEADLINE_MILLIS) {
                return;
            }
            sequence = heldAckSequence;
            heldAckSequence = NO_SEQUENCE;
        }
        acknowledge(sequence);
    }

    /** One block position as a single value, for comparing the one being waited on. */
    private static long blockKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    private void acknowledge(int sequence) {
        try {
            channel.write(encoder.blockChangedAck(sequence));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not acknowledge a block interaction: " + exception);
        }
    }

    /**
     * Where the player's eyes are, which is what a Bedrock client reports as its own position.
     *
     * <p>Java's Y is the feet; Bedrock's player anchor sits at eye height, and every position field
     * of an item transaction carries the Bedrock anchor.
     */
    private Vector3f eyePosition() {
        synchronized (positionLock) {
            return Vector3f.from((float) x, (float) (y + BEDROCK_EYE_HEIGHT), (float) z);
        }
    }

    /**
     * What time it is, which a Java client is otherwise never told and so works out for itself.
     *
     * <p>A client that is never sent this runs its own clock forward from zero, so a player who
     * joined an always-day server watched night fall on it anyway. Both editions have just been
     * rebuilt around named clocks, so the translation is nearly a rename - see
     * {@link BedrockWorldClocks}.
     */
    private void onWorldClocks(SyncWorldClocksPacket packet) {
        if (packet.getData() == null) {
            return;
        }
        onClockChange(state -> state.apply(packet.getData()));
    }

    /** Applies one statement about the time and tells the Java client if it changed anything. */
    private void onClockChange(
            java.util.function.Function<BedrockWorldClocks, List<WorldClock>> change) {
        List<WorldClock> updated;
        long gameTime;
        synchronized (bedrockLock) {
            updated = change.apply(clocks);
            gameTime = clocks.gameTime();
            if (updated.isEmpty() || !joined) {
                return;
            }
        }
        sendWorldClocks(gameTime, updated);
    }

    private void sendWorldClocks(long gameTime, List<WorldClock> updated) {
        try {
            channel.write(encoder.setTime(gameTime, updated));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver the world clocks: " + exception);
            return;
        }
        // Said whenever the rate changes rather than once: a clock that starts or stops is the
        // event worth seeing, and the first line of a session says nothing about that.
        String rates = updated.stream().map(clock -> clock.registryIndex() + "@" + clock.rate())
                .collect(java.util.stream.Collectors.joining(","));
        if (loggedClockRates.add(rates)) {
            safeLog("EndlinkJava told the Java client the time: " + updated);
        }
    }

    /**
     * The state id every inventory packet carries.
     *
     * <p>A Java client answers a click with the state id it last saw, and the server uses that to
     * notice a click made against a stale view. Nothing here accepts clicks yet, so this only has to
     * move when the contents do, which is what makes a single counter enough.
     */
    private int inventoryStateId() {
        return inventoryStateId.incrementAndGet() & Integer.MAX_VALUE;
    }

    /** Names an item that would not translate, once per identifier, rather than guessing at it. */
    private void noteUntranslatedItem(ItemData item) {
        if (item == null || item.isNull() || item.getCount() <= 0) {
            return;
        }
        if (inventory.translate(item).isEmpty()) {
            logUnhandled("Bedrock item with no Java counterpart: " + BedrockInventory.nameOf(item));
        }
        notePlaceholderItems();
    }

    /**
     * Names each of the backend's own items the first time it is drawn as a placeholder.
     *
     * <p>Not a fault - the item is drawn, with its own name on it - but it is the list an operator
     * needs to write mapping lines against, and it is the one that says which of the palette a
     * player actually meets rather than which of it exists.
     */
    private void notePlaceholderItems() {
        for (String identifier : inventory.placeholderItems()) {
            if (reportedPlaceholderItems.add(identifier)) {
                safeLog("EndlinkJava drew the backend's own item " + identifier
                        + " as a placeholder carrying its own name");
            }
        }
    }

    private void deliverSystemMessage(String message) {
        deliverSystemMessage(Java776Text.literal(trimmed(message)));
    }

    private void deliverSystemMessage(Java776Text message) {
        synchronized (bedrockLock) {
            if (!joined) {
                if (queuedMessages.size() < MAX_QUEUED_BEDROCK_PACKETS) {
                    queuedMessages.addLast(message);
                }
                return;
            }
        }
        sendSystemMessage(message);
    }

    private void flushQueuedMessages() {
        while (true) {
            Java776Text message;
            synchronized (bedrockLock) {
                message = queuedMessages.pollFirst();
            }
            if (message == null) {
                return;
            }
            sendSystemMessage(message);
        }
    }

    private void sendSystemMessage(String message) {
        sendSystemMessage(Java776Text.literal(trimmed(message)));
    }

    private void sendSystemMessage(Java776Text message) {
        try {
            channel.write(encoder.systemChat(message, false));
        } catch (IOException | RuntimeException exception) {
            safeLog("Could not deliver a chat message to the Java client: " + exception);
        }
    }

    /** The name this player carries on the Bedrock side, prefix included. */
    private String prefixedName() {
        return namePrefix + profile.username();
    }

    private static String trimmed(String message) {
        String value = message == null ? "" : message;
        return value.length() <= 1_024 ? value : value.substring(0, 1_024);
    }

    private void safeLog(String message) {
        try {
            logger.accept(message);
        } catch (RuntimeException ignored) {
            // Play relay must not depend on the host logger still accepting messages.
        }
    }
}
