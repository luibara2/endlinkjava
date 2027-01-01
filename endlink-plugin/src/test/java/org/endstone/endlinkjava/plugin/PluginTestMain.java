/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import io.netty.util.ReferenceCountUtil;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityLinkData;
import org.cloudburstmc.protocol.bedrock.packet.InteractPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ServerboundDecoder;
import org.endstone.endlinkjava.transport.JavaConnectionPhase;
import org.cloudburstmc.nbt.NBTOutputStream;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.nbt.NbtUtils;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.packet.RequestAbilityPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetPlayerGameTypePacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAbilitiesPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdatePlayerGameTypePacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkChunkPublisherUpdatePacket;
import org.cloudburstmc.protocol.bedrock.packet.ChunkRadiusUpdatedPacket;
import org.cloudburstmc.protocol.bedrock.packet.MovePlayerPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundMatchmakingStatePacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundPlayAudioContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundUpdateSoundDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetPassengerOfBlockPacket;
import org.cloudburstmc.protocol.bedrock.data.sound.SetVolumeSoundData;
import org.cloudburstmc.protocol.bedrock.data.sound.StopSoundData;
import org.cloudburstmc.protocol.bedrock.packet.CorrectPlayerMovePredictionPacket;
import org.cloudburstmc.protocol.bedrock.data.Ability;
import org.cloudburstmc.protocol.bedrock.data.AbilityLayer;
import org.cloudburstmc.protocol.bedrock.data.AttributeData;
import org.cloudburstmc.protocol.bedrock.data.BlockChangeEntry;
import org.cloudburstmc.protocol.bedrock.data.BlockPropertyData;
import org.cloudburstmc.protocol.bedrock.data.GameRuleData;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.data.GameType;
import org.cloudburstmc.protocol.bedrock.data.PlayerPermission;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddItemEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.DeathInfoPacket;
import org.cloudburstmc.protocol.bedrock.packet.EntityEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.RespawnPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAttributesPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateSubChunkBlocksPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkStackLatencyPacket;
import org.cloudburstmc.protocol.bedrock.data.clock.InitializeRegistryData;
import org.cloudburstmc.protocol.bedrock.data.clock.SyncStateData;
import org.cloudburstmc.protocol.bedrock.data.clock.SyncWorldClockStateData;
import org.cloudburstmc.protocol.bedrock.data.clock.WorldClockData;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerId;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.PlaceAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.TakeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseContainer;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseSlot;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.RecipeUnlockingRequirement;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapedRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapelessRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.DefaultDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptorWithCount;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemTagDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ConsumeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftRecipeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftResultsDeprecatedAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemEnchantment;
import org.cloudburstmc.protocol.bedrock.data.inventory.EnchantData;
import org.cloudburstmc.protocol.bedrock.data.inventory.EnchantOptionData;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.cloudburstmc.protocol.bedrock.packet.MobEquipmentPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerHotbarPacket;
import org.cloudburstmc.protocol.bedrock.packet.SyncWorldClocksPacket;
import org.cloudburstmc.protocol.bedrock.packet.TakeItemEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.WorldClock;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityMotionPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayStatusPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddPlayerPacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityDeltaPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.ChangeDimensionPacket;
import org.cloudburstmc.protocol.bedrock.data.SubChunkData;
import org.cloudburstmc.protocol.bedrock.data.SubChunkRequestResult;
import org.cloudburstmc.protocol.bedrock.packet.SubChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerActionPacket;
import org.cloudburstmc.protocol.bedrock.packet.RemoveObjectivePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetDisplayObjectivePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetScorePacket;
import org.cloudburstmc.protocol.bedrock.data.ScoreInfo;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.PredictionType;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.PlayerActionType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryActionData;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventorySource;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.ItemUseTransaction;
import org.endstone.endlinkjava.protocol.latest.Java776Packets;
import org.cloudburstmc.protocol.bedrock.packet.AnimatePacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackRequestPacket;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseStatus;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponse;
import org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData;
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket;
import org.cloudburstmc.protocol.bedrock.data.ServerboundLoadingScreenPacketType;
import org.cloudburstmc.protocol.bedrock.packet.ClientCacheStatusPacket;
import org.cloudburstmc.protocol.bedrock.packet.RequestChunkRadiusPacket;
import org.cloudburstmc.protocol.bedrock.packet.ServerboundLoadingScreenPacket;
import org.cloudburstmc.protocol.bedrock.packet.RespawnPacket;
import org.cloudburstmc.protocol.bedrock.packet.SubChunkRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackStackPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePacksInfoPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetLocalPlayerAsInitializedPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TextPacket;
import org.cloudburstmc.protocol.bedrock.packet.CommandOutputPacket;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOutputMessage;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOutputType;
import org.endstone.proxy.frontend.AuthenticatedFrontendIdentity;
import org.endstone.proxy.frontend.FrontendAcceptor;
import org.endstone.proxy.frontend.FrontendConnection;
import org.endstone.proxy.frontend.FrontendDescriptor;
import org.endstone.proxy.frontend.FrontendOpenRequest;
import org.endstone.proxy.frontend.FrontendOpenResult;
import org.endstone.proxy.frontend.FrontendTransport;
import org.endstone.proxy.config.ProxyConfig;
import org.endstone.proxy.plugin.PluginContext;
import org.endstone.proxy.plugin.PluginRuntime;
import org.endstone.proxy.plugin.TrustedListenerSpec;
import org.endstone.proxy.protocol.CanonicalProtocol;
import org.endstone.proxy.protocol.PacketTranslator;
import org.endstone.endlinkjava.auth.AuthenticationAdmission;
import org.endstone.endlinkjava.auth.AuthenticatedProfile;
import org.endstone.endlinkjava.auth.AuthenticationException;
import org.endstone.endlinkjava.auth.JavaOnlineCrypto;
import org.endstone.endlinkjava.auth.ProfileProperty;
import org.endstone.endlinkjava.auth.SessionVerificationRequest;
import org.endstone.endlinkjava.auth.SessionVerifier;
import org.endstone.endlinkjava.protocol.latest.Java776BlockStates;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.TabListEntry;
import org.endstone.endlinkjava.protocol.latest.Java776Facts;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk;
import org.cloudburstmc.protocol.bedrock.data.command.CommandData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandEnumConstraint;
import org.cloudburstmc.protocol.bedrock.data.command.CommandEnumData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOverloadData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandParam;
import org.cloudburstmc.protocol.bedrock.data.command.CommandParamData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandPermission;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.data.command.SoftEnumUpdateType;
import org.cloudburstmc.protocol.bedrock.packet.BossEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateSoftEnumPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.transport.JavaCompression;
import org.endstone.endlinkjava.transport.JavaFrameDecoder;
import org.endstone.endlinkjava.transport.JavaPacketReader;
import org.endstone.endlinkjava.transport.JavaPacketStream;
import org.endstone.endlinkjava.transport.JavaPacketWriter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Executable loopback tests for the actual Endlink plugin listener and online-login composition. */
public final class PluginTestMain {
    private static final int PRE_AUTH_FRAME_BYTES = 8_192;
    private static final int FRAME_BYTES = 1_048_576;
    private static final int UNCOMPRESSED_BYTES = 1_048_576;
    private static final int EXPANSION_RATIO = 1_024;
    private static final JavaFrameDecoder.FrameAdmission UNLIMITED =
            JavaFrameDecoder.FrameAdmission.unlimited();

    private int passed;

    private void blockEntityStates() throws Exception {
        Java776Facts facts = Java776Facts.load();
        int air = facts.requireBlockStateId("minecraft:air");
        BedrockLiveBlockEntities live = new BedrockLiveBlockEntities(air);
        live.remember(1, 2, 3, NbtMap.builder().putString("id", "Banner").putInt("Base", 1).build());
        equal(13239 + 2, live.adjust(1, 2, 3, 13183 + 2), "a red wall banner keeps its facing");
        equal(13151 + 8, live.adjust(1, 2, 3, 12927 + 8), "a red standing banner keeps its rotation");
        live.remember(4, 2, 3, NbtMap.builder().putString("id", "Bed").putByte("color", (byte) 1).build());
        equal(1947 + 5, live.adjust(4, 2, 3, 1931 + 5), "a bed takes its colour from the block entity");
        live.remember(5, 2, 3, NbtMap.builder().putString("id", "FlowerPot")
                .putCompound("PlantBlock", NbtMap.builder().putString("name", "minecraft:poppy").build())
                .build());
        equal(10643, live.adjust(5, 2, 3, 10629), "a pot with a poppy is the potted poppy");
        equal(air, live.adjust(5, 2, 3, air), "a broken pot is air");
        equal(10629, live.adjust(5, 2, 3, 10629), "and what was in it is forgotten");
        live.remember(6, 2, 3, NbtMap.builder().putString("id", "Skull").putFloat("Rotation", 90F).build());
        equal(10931 + 4, live.adjust(6, 2, 3, 10931), "a skull turns with its block entity");
        live.remember(7, 2, 3, NbtMap.builder().putString("id", "ShulkerBox").putByte("facing", (byte) 2).build());
        equal(14864, live.adjust(7, 2, 3, 14868), "a shulker box faces where its block entity says");
        live.remember(9, 2, 3, NbtMap.builder().putString("id", "Chest").build());
        check(live.hasLid(9, 2, 3) && !live.hasLid(1, 2, 3), "only a lidded block opens");
        equal(582 + 6 * 50 + 7 * 2, live.noteState(582, 5, 7), "Bedrock's glockenspiel is Java's bell");
        NbtMap ring = NbtMap.builder().putString("id", "Bell").putBoolean("Ringing", true)
                .putInt("Direction", 2).putInt("Ticks", 0).build();
        equal(2, live.bell(8, 2, 3, ring).orElseThrow().parameter(), "a bell hit from the north");
    }

    private void blockEntityData() throws Exception {
        BedrockBlockEntities translator = new BedrockBlockEntities(Java776Facts.load());
        Java776Chunk.BlockEntity banner = translator.translate(NbtMap.builder()
                .putString("id", "Banner")
                .putList("Patterns", NbtType.COMPOUND, List.of(NbtMap.builder()
                        .putString("Pattern", "bs").putInt("Color", 1).build()))
                .build()).orElseThrow();
        String written = new String(banner.nbt(), StandardCharsets.ISO_8859_1);
        check(written.contains("minecraft:stripe_bottom") && written.contains("red"),
                "a banner layer is named the Java way");
        check(!BedrockBlockEntities.hasData(translator.translate(
                NbtMap.builder().putString("id", "Chest").build()).orElseThrow()),
                "a chest has nothing to send after it exists");
    }

    private void signEdit() throws Exception {
        BedrockLiveBlockEntities live = new BedrockLiveBlockEntities(0);
        live.remember(1, 2, 3, NbtMap.builder().putString("id", "Sign")
                .putCompound("FrontText", NbtMap.builder().putString("Text", "old").build())
                .putCompound("BackText", NbtMap.builder().putString("Text", "back").build())
                .build());
        NbtMap edited = live.editedSign(1, 2, 3, true, List.of("new", "text", "", ""),
                live.shownSignLines(1, 2, 3));
        equal("new\ntext", edited.getCompound("FrontText").getString("Text"), "the edited face");
        equal("back", edited.getCompound("BackText").getString("Text"), "the other face");
        NbtMap fresh = live.editedSign(4, 5, 6, true, List.of("first", "", "", ""), null);
        equal("first", fresh.getCompound("FrontText").getString("Text"), "a sign nothing was known about");
        check(fresh.containsKey("BackText"), "still names both faces, or the backend refuses the text");
    }

    public static void main(String[] arguments) throws Exception {
        new PluginTestMain().runAll();
    }

    private void runAll() throws Exception {
        test("Bedrock particles encode as Java particles", WorldEventsTests::particles);
        test("block sound states exist in the Bedrock palette", WorldEventsTests::blockSoundHashes);
        test("block cracking, weather and own actions", WorldEventsTests::cracksWeatherAndOwnActions);
        test("a cartography table makes its result", MenuTests::cartography);
        test("a loom weaves the chosen pattern", MenuTests::loom);
        test("a banner in a slot keeps its patterns", MenuTests::bannerItems);
        test("a chest the backend never described is drawn", MenuTests::undescribedChests);
        test("a placed banner keeps its colour", this::placedBanner);
        test("redstone and copper text is coloured, not crossed out", MenuTests::materialColours);
        test("a beacon is levelled and paid", MenuTests::beacon);
        test("a mount shows its own inventory", MenuTests::horse);
        test("a container is laid out the way its pack draws it", MenuTests::screen);
        test("a menu button draws two lines and an icon", MenuTests::buttons);
        test("a badge a pack adds is measured as wide as it is", MenuTests::badgeWidths);
        test("a tag lowers the action bar and is hidden", MenuTests::actionBarTag);
        test("a panel behind the action bar takes no width", MenuTests::actionBarPanel);
        test("a refused break puts a player back on the ground", MovementTests::brokenGround);
        test("small corrections are eased", MovementTests::easing);
        test("enchanted gear changes how a player moves and mines", MovementTests::enchantedGear);
        test("a sleeping player lies in the bed the backend names", MovementTests::beds);
        test("a crouching player is drawn crouching", MovementTests::crouching);
        test("a climb takes the backend along at its own speed", MovementTests::climbing);
        test("every mob colour lands on the field the client reads", MobLooksTests::layouts);
        test("mobs are drawn in the colour the backend gave them", MobLooksTests::colours);
        test("a mob that changes is redrawn, one that does not is left alone", MobLooksTests::changes);
        test("cats, rabbits and babies keep their Java size", MobLooksTests::sizes);
        test("dyed and trimmed armour keeps its colours", MobLooksTests::armour);
        test("items newer than the oldest client are drawn by those that have them", MobLooksTests::laterItems);
        test("mobs dance, aim, cast and stand up, and bosses have a name", MobLooksTests::states);
        test("a player stands on a floor and never a hair below it", MovementTests::feetOnTheFloor);
        test("redstone wire joins and climbs", BlockShapesTests::redstoneWire);
        test("a placed wire reshapes its neighbours", BlockShapesTests::liveRedstone);
        test("tripwire, chorus, kelp and snowy grass take their neighbours' shape", BlockShapesTests::otherShapes);
        test("paired chests and invisible bedrock", BlockShapesTests::doubleChest);
        test("default configuration is materialized and bounded", this::defaultConfig);
        test("Endlink plugin lifecycle binds and closes listener", this::pluginLifecycle);
        test("2193->2225 upgrade translator drops, splits and passes through", this::upgradeTranslator);
        test("2225->2259 upgrade translator drops, renumbers and passes through", this::newerUpgradeTranslator);
        test("blocks newer than the palette are drawn as a relative", this::newerBlocks);
        test("sign text wraps at the sign width like Bedrock", this::signWrap);
        test("Bedrock language lines become Java fallback formats", this::bedrockLang);
        test("block entity data picks the Java state", this::blockEntityStates);
        test("frame blocks become item frame entities", this::itemFrames);
        test("pistons extend, animate once and settle", this::pistons);
        test("live block entity data becomes Java NBT", this::blockEntityData);
        test("an edited sign keeps the face that was not touched", this::signEdit);
        test("status and ping round trip over a real socket", this::statusRoundTrip);
        test("absolute handshake deadline defeats slow trickle", this::slowHandshakeDeadline);
        test("per-address connection admission rejects socket floods", this::perAddressConnectionBound);
        test("silent connections cannot keep players out", this::silentConnectionsGiveWay);
        test("a failed accept does not end the listener", this::acceptFailureIsTransient);
        test("Java players beyond the limit are told the server is full", this::fullForJavaPlayers);
        test("Java and Bedrock players share one count and one limit", this::sharedPlayerCount);
        test("only listed Java accounts get in", this::allowlistedLogin);
        test("the Java allowlist follows accounts, not names", this::allowlistRules);
        test("an IPv6 network counts as one address", this::ipv6Network);
        test("listener close cannot miss a concurrently accepted socket", this::listenerCloseAcceptRace);
        test("shutdown never writes after its terminal login packet", this::shutdownFinalPacketOrdering);
        test("listener shutdown hard closes after its encryption request", this::shutdownAfterEncryptionRequest);
        test("a client on another protocol is refused at the handshake, by name",
                this::unsupportedProtocolIsRefusedAtTheHandshake);
        test("malformed encryption response closes without plaintext", this::malformedEncryptionBoundary);
        test("partial encryption response closes without plaintext", this::partialEncryptionBoundary);
        test("absolute login deadline interrupts session verification", this::authenticationDeadline);
        test("online login uses canonical identity and direct Endlink frontend", this::authenticatedBridge);
        test("a 26.4 client logs in through the key exchange", this::keyExchangeLogin);
        test("a custom form is drawn and answered in its own order", this::customForms);
        test("session verification failure is encrypted and fail closed", this::authenticationFailure);
        test("missing finish-configuration acknowledgment closes the session",
                this::configurationAcknowledgmentTimeout);
        test("untranslated configuration packets are tolerated, not fatal",
                this::configurationTolerance);
        test("a client that never finishes configuration fails closed",
                this::configurationNeverFinishes);
        test("movement and chat relay between the Java client and the backend", this::playRelay);
        test("a kick shows the server's own words", this::kickReason);
        test("a deep backlog is worked off before more columns are built", this::deepBacklog);
        test("the proxy's own goodbye and refusal are shown", this::proxyReason);
        test("untranslated play packets are tolerated, not fatal", this::playTolerance);
        test("the Bedrock client handshake runs and every packet it sends encodes",
                this::bedrockClientHandshake);
        test("the Bedrock block mapping resolves both addressing modes", this::bedrockBlockMapping);
        test("Education Edition blocks are drawn as the nearest Java block, not as air",
                this::educationBlocks);
        test("Bedrock effects reach Java as the same effect, and speed as Java's own modifier",
                this::mobEffects);
        test("a Java player's skin: signed for Java players, as pixels for Bedrock ones",
                this::javaSkins);
        test("a Bedrock skin, custom geometry and all, becomes a Java 64x64 skin",
                this::bedrockSkinConversion);
        test("a block state hashes into the runtime id the backend sends for it",
                this::bedrockBlockHash);
        test("the backend's own block declarations become the ids its chunks carry",
                this::bedrockCustomBlockDeclarations);
        test("a Bedrock entity's data is carried across rather than interpreted",
                this::bedrockEntityAppearanceTranslation);
        test("a name tag of several lines is stood up one entity per line",
                this::bedrockNameLines);
        test("an item carries the name and the lore the backend gave it",
                this::bedrockItemNamesAndLore);
        test("an item carries the enchantments the backend put on it",
                this::bedrockItemEnchantments);
        test("which Bedrock banner is which colour is the backend's own answer",
                this::bannerColoursAreDerivedFromTheBackendsOwnRecipes);
        test("the content directories are created and read", this::endlinkJavaContentDirectories);
        test("nobody can hold the resource pack server", this::packServerCannotBeHeld);
        test("the resource pack server answers its own paths and refuses everything else",
                this::endlinkJavaPackServer);
        test("packs an operator drops in packs/ are read and served",
                this::endlinkJavaServedPacks);
        test("Bedrock entity links become Java passengers and leads, and a driven boat is reported",
                this::ridingAndEntityLinks);
        test("a Bedrock chunk section decodes into Java state ids", this::bedrockChunkDecode);
        test("a sub-chunk reply carries its own section index", this::bedrockSubChunkDecode);
        test("Bedrock chat becomes a Java component", this::bedrockChatConversion);
        test("stair corners are resolved from neighbours", this::stairCorners);
        test("fences, walls and panes reach their neighbours", this::blockJoints);
        test("a chunk seam is settled once its other side arrives", this::chunkSeams);
        test("the liquid layer waterlogs the block layer", this::bedrockLiquidLayer);
        test("no block arrives already holding water", this::bedrockNothingArrivesWet);
        test("a sub-chunk reply carries the block entities that follow its section",
                this::bedrockBlockEntities);
        test("a Bedrock player list becomes a Java tab list", this::bedrockTabList);
        test("a whole view of columns is not asked for in one burst", this::subChunkRequestBurst);
        test("tab list changes relay to the Java client", this::tabListRelay);
        test("a renamed player is redrawn in the tab list and above their head",
                this::playerNameTagRelay);
        test("a Bedrock scoreboard becomes a Java one, in the order Java needs it",
                this::bedrockScoreboard);
        test("the scoreboard relays to the Java client", this::scoreboardRelay);
        test("a backend switch reaches the Java client as a world change", this::worldSwitch);
        test("the new backend is told the switch's loading screen ended",
                this::worldSwitchLoadingScreen);
        test("a Java client's movement becomes the input a Bedrock client would send",
                this::bedrockMovementInput);
        test("the keys a Java client is holding become the input the backend simulates from",
                this::bedrockMovementInputFromKeys);
        test("a teleport does not wait behind a view of columns", this::teleportOvertakesColumns);
        test("a block update waits for its column instead of building it", this::blockUpdatesWaitForQueuedColumns);
        test("a block entity's data waits for its column instead of building it",
                this::blockEntitiesWaitForQueuedColumns);
        test("a block event waits for its column instead of building it",
                this::blockEventsWaitForQueuedColumns);
        test("a backend's latency probe is answered and a restated block costs nothing",
                this::latencyProbeAndRestatedBlocks);
        test("a block of the backend's own placed while playing is drawn", this::liveCustomBlockUpdate);

        test("the backend's corrections and launches reach the Java client",
                this::backendMovementCorrections);
        test("the sprint a Java client states beats the sprint key it is holding",
                this::statedSprintBeatsTheSprintKey);
        test("how far the two editions may disagree depends on how fast the player is going",
                this::correctionToleranceScalesWithSpeed);
        test("a client that claims an impossible speed does not widen its own tolerance",
                this::claimedSpeedCannotWidenTheTolerance);
        test("the backend's own speed is what the disagreement bound is scaled by",
                this::theBackendsOwnSpeedScalesTheBound);
        test("a client that claims it never lands does not stay immune to corrections",
                this::claimedFlightDoesNotOutlastALaunch);
        test("a Bedrock inventory becomes a Java one, hotbar and all", this::bedrockInventoryLayout);
        test("the inventory, the held slot and the time relay to the Java client",
                this::inventoryAndClockRelay);
        test("a Bedrock world clock becomes a Java one, stopped when it is stopped",
                this::bedrockWorldClocks);
        test("the entity tracker names, moves and forgets an entity", this::bedrockEntityTracker);
        test("another player's body is drawn, moved and removed", this::playerBodyRelay);
        test("using, releasing and dropping match a real client's own packets",
                this::bedrockItemActions);
        test("a Java slot is addressed the way a stack request addresses it",
                this::bedrockRequestSlots);
        test("a block action rides the next input tick", this::bedrockBlockActionsRideTheInput);
        test("an item the backend gives straight back reaches the client anyway",
                this::refusedDropReachesTheClient);
        test("a refused click puts back exactly what it moved", this::refusedClickIsUndone);
        test("a click is read from what the client says its own click did",
                this::clicksAreReadFromTheClientsOwnAnswer);
        test("a container is drawn as the menu its own size names", this::containerSizeDecidesTheMenu);
        test("a window's slots are named twice and this side knows both",
                this::containerSlotsAreNumberedTwice);
        test("a chest opens and its slots are named as the backend names them",
                this::chestOpensAndItsSlotsAreNamed);
        test("a shift click is carried out one move at a time", this::shiftClickIsOneMoveAtATime);
        test("dropped stacks are drawn however many came before", this::droppedStacksStayVisible);
        test("a locked item stays in its slot", this::lockedItemsStay);
        test("an item locked in the inventory moves but never leaves", this::inventoryLock);
        test("the swap key exchanges both hands", this::swapHandsKey);
        test("a spear stab reaches the backend as an attack", this::spearStab);
        test("an item Bedrock never flattened is drawn rather than dropped",
                this::bedrockItemsWithAVariantInTheirDamage);
        test("the client chunk centre follows the player", this::chunkCentreFollowsThePlayer);
        test("terrain sent ahead of a teleport survives the old place's movement",
                this::terrainAheadOfATeleportIsKept);
        test("water comes and goes inside a block", this::waterInsideBlocks);
        test("a section stored as one block is read", this::singleBlockSection);
        test("a client that falls behind keeps only the newest movement", this::outboundQueue);
        test("blocks Java lacks are drawn as a relative", this::standIns);
        test("the locator bar follows other players", this::locatorBar);
        test("paintings hang where Bedrock hangs them", this::paintings);
        test("a fishing bobber belongs to its angler and dips on a bite", this::fishingBobbers);
        test("a refused pack ends the session and a failed one draws vanilla items", this::packAnswers);
        test("blocks drawn before the packs are there are drawn again", this::blocksAreDrawnAgainWithThePacks);
        test("locks, NPC words and toasts", this::locksDialoguesAndToasts);
        test("a teleport replaces one the client has not confirmed", this::teleportReplacesAnUnconfirmedOne);
        test("movement from before a teleport does not undo it",
                this::staleMovementDoesNotUndoATeleport);
        test("a fill reaches the client as whole sections, in order",
                this::filledBlocksTravelTogether);
        test("a column sent again while it is being asked for is asked for again",
                this::repeatedColumnIsAskedForAgain);
        test("a column the backend could not find is not drawn as air",
                this::missingColumnIsNotAir);
        test("a column request nobody answers is made again", this::unansweredColumnIsAskedForAgain);
        test("the view follows the client, the cap and the backend's grant",
                this::viewRadiusFollowsClientCapAndGrant);
        test("a packed column reads and changes as the one it was made from",
                this::packedColumnKeepsItsBlocks);
        test("a packed column changes a block without repacking its section",
                this::packedColumnChangesInPlace);
        test("a column the backend stops publishing is unloaded", this::unpublishedColumnsAreForgotten);
        test("a block the backend changed reaches the client",
                this::backendBlockUpdatesReachTheClient);
        test("hearts sent before the client has a player wait for it",
                this::earlyHeartsWaitForJoinGame);
        test("the hearts, the hunger and dying reach the client",
                this::healthAndDeathReachTheClient);
        test("a dropped stack is drawn and being hurt makes a noise",
                this::droppedItemsAndHurtEventsReachTheClient);
        test("hitting a mob reaches the backend", this::hittingAMobReachesTheBackend);
        test("a hurt mob is heard, and the player is not heard twice",
                this::aHurtMobIsHeard);
        test("picking a stack up is announced, which is what makes the pop",
                this::pickingUpAStackIsAnnounced);
        test("a mob's voice is named by what it is", this::mobVoices);
        test("one input tick per client tick", this::oneInputTickPerClientTick);
        test("a Bedrock form becomes a menu Java can draw", this::bedrockFormMenus);
        test("the crafting grids are where a real client put things",
                this::theCraftingGridsAreWhereARealClientPutThem);
        test("a grid is matched against the backend's own recipe list",
                this::gridsAreMatchedAgainstTheBackendsOwnRecipes);
        test("taking a crafting result asks the backend for the recipe",
                this::takingACraftingResultAsksForTheRecipe);
        test("shift-clicking an anvil result renames the whole stack rather than one of it",
                this::shiftClickingAnAnvilResultTakesTheWholeStack);
        test("an item picked from the creative menu is asked for from the backend's creative inventory",
                this::creativePickIsRequested);
        test("a click that fills an anvil is not refused for the result the client draws beside it",
                this::fillingAnAnvilIgnoresThePredictedResult);
        test("a repair spends as many of the material as the client says it does",
                this::aRepairSpendsWhatTheClientSaysItSpends);
        test("shift-clicking a crafting result makes as many as the grid allows",
                this::shiftClickingAResultCraftsAllOfThem);
        test("a villager's offers are drawn and a trade is paid and taken", this::villagerTrade);
        test("a brewing stand keeps Bedrock's ingredient first", this::brewingStandSlots);
        test("map colours land on Java's palette", this::mapPalette);
        test("the recipe book is encoded the way the game encodes it",
                this::theRecipeBookIsEncodedTheWayTheGameEncodesIt);
        test("a click on a recipe book entry is read", this::aRecipeBookClickIsRead);
        test("a recipe book entry is laid out into the grid", this::aRecipeBookEntryIsLaidOut);
        test("the recipe book leaves out what it cannot name",
                this::theRecipeBookLeavesOutWhatItCannotName);
        test("a recipe with no makings is drawn as a ghost, under its own tab",
                this::aRecipeWithNoMakingsIsDrawnAsAGhost);
        test("a recipe asking for less than another already asks for is not listed twice",
                this::narrowerRepeatsAreNotListed);
        test("every name the two editions disagree on really is a Java item",
                this::everyRenamedItemIsRealAndResolves);
        test("a boss bar is kept, recoloured and taken down again", this::bossBarsAreTranslated);
        test("a command list becomes a tree a client can complete from",
                this::commandsBecomeATree);
        test("a completion is answered from the backend's own list", this::completionsAreAnswered);
        test("a soft enum the backend changes mid-session completes from its new values",
                this::softEnumsFollowTheBackend);
        test("every Bedrock game mode becomes one a Java client has",
                this::gameModesAreNamedRatherThanPassedThrough);
        test("what a player may do is every ability layer merged, not the base one",
                this::abilityLayersAreMerged);
        test("the game mode, flight and a toggle of it relay both ways",
                this::gameModeAndFlightRelay);
        test("a toggle of flight reaches the backend as an ability and as an input",
                this::flightTogglesReachTheInput);
        test("letting go while flying stops the client dead, the way the backend does",
                this::lettingGoWhileFlyingStopsTheGlide);
        test("an operator's pack address names the way in and the route is added to it",
                this::packAddressNamesTheWayIn);
        test("a block's display faces the way the backend turned the block",
                this::blockDisplaysFaceTheWayTheBackendTurnedThem);
        test("a hidden entity with a hitbox is a box to tap and nothing else",
                this::aHiddenEntityWithAHitboxIsABoxAndNothingElse);
        test("a model's always visible name hangs over its box and not at its feet",
                this::aModelsNameHangsOverItsBox);
        test("a glyph line reads back into its words, colours, facing and size",
                this::glyphLinesReadBackIntoWords);
        test("entity properties are read by name whichever index space the backend numbers them in",
                this::entityPropertiesAreReadByName);
        test("an HTTP client ends with the plugin that opened it", this::anHttpClientEndsWithItsOwner);
        test("a model's body follows its head, and a statue stays as it was turned",
                this::aModelsBodyFollowsItsHead);
        test("a rig's own animation is evaluated against the properties it carries",
                this::aRigsAnimationIsEvaluated);
        test("a limb is posed about its own pivot and carried by what it hangs from",
                this::aLimbIsCarriedDownItsRig);
        System.out.println("EndlinkJava plugin tests passed: " + passed);
    }

    /**
     * A block drawn as a display faces the way the backend turned it, on all four sides.
     *
     * <p>What is asserted is the whole chain rather than one number: a Bedrock turn of r degrees is
     * counter-clockwise seen from above, the converter writes it as a blockstate turn of -r, this
     * side gives the display a quaternion turn, and the game's own ItemDisplayRenderer then turns
     * the item half way round before drawing it. The first live join found the half turn: only the
     * blocks facing east or west came out right, because two errors cancelled for them alone.
     */
    /**
     * An entity mapped hidden with a hitbox reaches the client as an interaction box and nothing else.
     *
     * <p>That is what the converter writes for an entity whose own pack gives it no body but answers
     * a tap - a hub's invisible click target. What is asserted is the whole of what the client is
     * sent: the spawn, then the box's own two sizes and nothing between them. A stand-in body would
     * have been followed by the way its head points, and an armour stand's fields written onto an
     * interaction entity land on its width.
     */
    private void aModelsNameHangsOverItsBox() throws Exception {
        Path root = Files.createTempDirectory("endlinkjava-name");
        try {
            Files.createDirectories(root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY));
            Files.writeString(
                    root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY).resolve("a.properties"),
                    String.join("\n",
                            "entity.example:npc = display",
                            "entity-model.example:npc = example:npc",
                            "entity-hitbox.example:npc = 0.8 2.0"));
            EndlinkJavaContent.install(root);
            RecordingAcceptor acceptor = new RecordingAcceptor();
            try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                    Client client = Client.connect(listener.localAddress())) {
                completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
                client.send(new byte[] {0x03}, FRAME_BYTES);
                sendBackendStartGame(acceptor, 42L);
                readJoinSequence(client);

                AddEntityPacket npc = new AddEntityPacket();
                npc.setRuntimeEntityId(906L);
                npc.setUniqueEntityId(906L);
                npc.setIdentifier("example:npc");
                npc.setPosition(Vector3f.from(3.5F, 65F, 3.5F));
                npc.setRotation(Vector2f.ZERO);
                npc.setMotion(Vector3f.ZERO);
                npc.getMetadata().putType(EntityDataTypes.NAME, "Shopkeeper");
                npc.getMetadata().setFlag(EntityFlag.ALWAYS_SHOW_NAME, true);
                acceptor.transport.get().sendToFrontend(npc);

                List<Integer> spawned = new ArrayList<>();
                List<Integer> named = new ArrayList<>();
                String shownWithoutAName = new String(new byte[] {2, 6, 0, 3, 8, 1}, StandardCharsets.ISO_8859_1);
                for (int attempt = 0; attempt < 32 && named.isEmpty(); attempt++) {
                    byte[] packet = client.read(FRAME_BYTES);
                    check(!new String(packet, StandardCharsets.ISO_8859_1).contains(shownWithoutAName),
                            "no body shows a tag it has no words for, which Java fills with the entity type");
                    JavaPacketReader reader = new JavaPacketReader(packet);
                    int id = reader.readVarInt();
                    if (id == 0x01) {
                        spawned.add(reader.readVarInt());
                    } else if (id == 0x63) {
                        int entity = reader.readVarInt();
                        if (new String(packet, StandardCharsets.ISO_8859_1).contains("Shopkeeper")) {
                            named.add(entity);
                        }
                    }
                }
                equal(2, spawned.size(), "a model and the box beside it");
                equal(List.of(spawned.get(1)), named, "the name is on the box, which is as tall as the model");
            }
        } finally {
            EndlinkJavaContent.uninstall();
        }
    }

    private void aHiddenEntityWithAHitboxIsABoxAndNothingElse() throws Exception {
        Path root = Files.createTempDirectory("endlinkjava-box");
        try {
            Files.createDirectories(root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY));
            Files.writeString(
                    root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY).resolve("a.properties"),
                    String.join("\n",
                            "entity.example:pad = hidden",
                            "entity-hitbox.example:pad = 1.2 2.0"));
            EndlinkJavaContent.install(root);
            RecordingAcceptor acceptor = new RecordingAcceptor();
            try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                    Client client = Client.connect(listener.localAddress())) {
                completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
                client.send(new byte[] {0x03}, FRAME_BYTES);
                sendBackendStartGame(acceptor, 42L);
                readJoinSequence(client);

                AddEntityPacket pad = new AddEntityPacket();
                pad.setRuntimeEntityId(905L);
                pad.setUniqueEntityId(905L);
                pad.setIdentifier("example:pad");
                pad.setPosition(Vector3f.from(3.5F, 65F, 3.5F));
                pad.setRotation(Vector2f.ZERO);
                pad.setMotion(Vector3f.ZERO);
                acceptor.transport.get().sendToFrontend(pad);

                JavaPacketReader drawn = new JavaPacketReader(readUntil(client, 0x01));
                int entityId = drawn.readVarInt();

                JavaPacketReader box = new JavaPacketReader(client.read(FRAME_BYTES));
                equal(0x63, box.readVarInt(),
                        "the spawn is followed by the box's own data, not by where a head points");
                equal(entityId, box.readVarInt(), "for the same entity");
                equal(8, box.readUnsignedByte(), "whose first field is the interaction's width");
                box.readVarInt();
                equal(1.2F, box.readFloat(), "the width the mapping gave it");
                equal(9, box.readUnsignedByte(), "then its height");
                box.readVarInt();
                equal(2.0F, box.readFloat(), "the height the mapping gave it");
            }
        } finally {
            EndlinkJavaContent.uninstall();
        }
    }

    /**
     * One row of glyph text read back out of its slot properties: a value is glyph plus colour
     * times the multiplier, blank slots at either end are the backend's centring and are dropped,
     * one colour is one run, and the flag bit, the tilt and the size come from their own
     * properties.
     */
    private void glyphLinesReadBackIntoWords() {
        int[] glyphs = new int[95];
        for (int index = 0; index < glyphs.length; index++) {
            glyphs[index] = index == 0 ? ' ' : 32 + index;
        }
        EndlinkJavaContent.TextSpec spec = new EndlinkJavaContent.TextSpec(128,
                List.of("t:s0", "t:s1", "t:s2", "t:s3"), glyphs, new String[] {"ffffff", "ff5555"},
                "t:scale", 3.0F, "t:flags", 16384, "t:pitch");
        Map<String, Number> red = Map.of("t:s1", ('H' - 32) + 128, "t:s2", ('i' - 32) + 128);
        check(!BedrockGlyphText.render(spec, red).hasExtra(),
                "a word in one colour is one run, with the blank slots round it dropped");
        Map<String, Number> mixed = Map.of("t:s1", ('H' - 32) + 128, "t:s2", 'i' - 32);
        check(BedrockGlyphText.render(spec, mixed).hasExtra(),
                "a change of colour starts a new run");
        check(!BedrockGlyphText.render(spec, Map.of()).hasExtra(),
                "a row with every slot blank is nothing at all");
        check(BedrockGlyphText.flipped(spec, Map.of("t:flags", 16384 + 5)),
                "the flip bit turns the row round whatever else the flags hold");
        check(!BedrockGlyphText.flipped(spec, Map.of("t:flags", 5)), "and without it nothing does");
        equal(20F, BedrockGlyphText.pitch(spec, Map.of("t:pitch", 20F)), "the tilt is carried");
        equal(90F, BedrockGlyphText.pitch(spec, Map.of("t:pitch", 400F)), "and bounded");
        check(Math.abs(BedrockGlyphText.scale(spec, Map.of("t:scale", 0.3F)) - 0.9F) < 1e-5F,
                "the size is the property times the factor the converter measured");
        equal(1.0F, BedrockGlyphText.scale(spec, Map.of()), "and one when nothing says");
    }

    /**
     * A property value means nothing without the declaration it indexes, and whether ints and
     * floats share one index space is decided from the values themselves: both numberings are
     * given and both must land every value on the property it belongs to.
     */
    private void entityPropertiesAreReadByName() {
        BedrockEntityProperties properties = new BedrockEntityProperties();
        org.cloudburstmc.nbt.NbtMap declaration = org.cloudburstmc.nbt.NbtMap.builder()
                .putString("type", "example:rig")
                .putList("properties", org.cloudburstmc.nbt.NbtType.COMPOUND, List.of(
                        org.cloudburstmc.nbt.NbtMap.builder().putString("name", "example:held")
                                .putInt("type", 0).build(),
                        org.cloudburstmc.nbt.NbtMap.builder().putString("name", "example:scale")
                                .putInt("type", 1).build(),
                        org.cloudburstmc.nbt.NbtMap.builder().putString("name", "example:hat")
                                .putInt("type", 0).build()))
                .build();
        equal("example:rig", properties.define(declaration), "a declaration names its type");

        org.cloudburstmc.protocol.bedrock.data.entity.EntityProperties shared =
                new org.cloudburstmc.protocol.bedrock.data.entity.EntityProperties();
        shared.getIntProperties().add(
                new org.cloudburstmc.protocol.bedrock.data.entity.IntEntityProperty(0, 5));
        shared.getIntProperties().add(
                new org.cloudburstmc.protocol.bedrock.data.entity.IntEntityProperty(2, 7));
        shared.getFloatProperties().add(
                new org.cloudburstmc.protocol.bedrock.data.entity.FloatEntityProperty(1, 1.5F));
        Map<String, Number> one = properties.read("example:rig", shared);
        equal(5, one.get("example:held"), "numbered in one list, the first int is the first property");
        equal(7, one.get("example:hat"), "the third is the third");
        equal(1.5F, one.get("example:scale"), "and the float between them is the second");

        org.cloudburstmc.protocol.bedrock.data.entity.EntityProperties apart =
                new org.cloudburstmc.protocol.bedrock.data.entity.EntityProperties();
        apart.getIntProperties().add(
                new org.cloudburstmc.protocol.bedrock.data.entity.IntEntityProperty(0, 5));
        apart.getIntProperties().add(
                new org.cloudburstmc.protocol.bedrock.data.entity.IntEntityProperty(1, 7));
        apart.getFloatProperties().add(
                new org.cloudburstmc.protocol.bedrock.data.entity.FloatEntityProperty(0, 1.5F));
        Map<String, Number> two = properties.read("example:rig", apart);
        equal(7, two.get("example:hat"), "numbered apart, the second int is the second int property");
        equal(1.5F, two.get("example:scale"), "and the first float the first float property");
        check(properties.read("example:unknown", shared).isEmpty(),
                "a type never declared reads as nothing rather than as a guess");
    }

    /**
     * The Molang a rig's root animation is written in, evaluated against its properties: a style
     * that cancels the body's yaw, a size, a condition, time at rest, and the quaternion the turn
     * becomes - the same sense about y, because the display's frame mirrors z and so undoes
     * Bedrock's clockwise turn there.
     */
    private void aRigsAnimationIsEvaluated() {
        Map<String, Number> values = Map.of("example:style", 7, "example:size", 2);
        equal(-90.0, BedrockMolang.evaluate(
                "q.property('example:style') == 7 ? -query.body_y_rotation : 0", values, 90, 0),
                "a style can cancel the body's own yaw");
        equal(1.7, BedrockMolang.evaluate(
                "q.property('example:size') == 2 ? 1.7 : (q.property('example:size') == 0 ? 0.55 : 1.0)",
                values, 0, 1), "a nested choice picks its branch");
        equal(0.0, BedrockMolang.evaluate("math.sin(query.life_time * 34) * 1.6", values, 0, 0),
                "without a clock a bob is still");
        check(Math.abs(BedrockMolang.evaluate("math.sin(query.life_time * 45) * 3", values, 0, 2, 0) - 3) < 1e-9,
                "and with one it bobs");
        check(Math.abs(BedrockMolang.evaluate("math.sin(90)", values, 0, 0) - 1.0) < 1e-9,
                "Molang's trigonometry is in degrees");
        equal(0.0, BedrockMolang.evaluate("v.unknown + q.something_else", values, 0, 1),
                "what is not understood is zero, so a sum of two unknowns is nothing at all");
        equal(4.0, BedrockMolang.evaluate("((1 + 1) * 2", values, 0, 4),
                "and an expression that does not parse is the default rather than an error");

        EndlinkJavaContent.EntityTransform transform = new EndlinkJavaContent.EntityTransform(
                new float[] {0, 0, 0}, new String[] {"0", "q.property('example:turn')", "0"},
                new String[] {"0", "0", "0"}, new String[] {"2", "2", "2"});
        float[][] placed = BedrockMolang.transform(transform, Map.of("example:turn", 90), 0, 1.5F);
        check(Math.abs(placed[1][1] + Math.sqrt(0.5)) < 1e-5 && Math.abs(placed[1][3] - Math.sqrt(0.5)) < 1e-5,
                "a Bedrock quarter turn about y goes the way a yaw does, as the logo beside a real client shows");
        equal(3.0F, placed[2][0], "the animation's size multiplies the size the model is fitted at");
        equal(0F, placed[0][1], "a turn about a pivot at the origin moves nothing");
    }

    /**
     * A child's body at half size with an arm raised straight ahead: the arm turns about its
     * shoulder, the shoulder is carried down by the body's size, and the arm is as small.
     */
    private void aLimbIsCarriedDownItsRig() {
        String[] rest = {"0", "0", "0"};
        String[] unit = {"1", "1", "1"};
        EndlinkJavaContent.Rig rig = new EndlinkJavaContent.Rig(Map.of(
                "body", new EndlinkJavaContent.RigBone(null, new float[] {0, 12, 0}, new float[3],
                        rest, rest, new String[] {"0.5", "0.5", "0.5"}),
                "arm", new EndlinkJavaContent.RigBone("body", new float[] {-5, 22, 0}, new float[3],
                        new String[] {"q.property('example:raise')", "0", "0"}, rest, unit)));
        float[][] arm = BedrockMolang.rigTransform(rig, "arm", Map.of("example:raise", -90), 0, 2F);
        check(Math.abs(arm[1][0] + Math.sqrt(0.5)) < 1e-5 && Math.abs(arm[1][3] - Math.sqrt(0.5)) < 1e-5,
                "a quarter turn about x stays a quarter turn about x");
        equal(1F, arm[2][1], "the body's size carries down to the arm");
        // Where the shoulder lands: the arm's own turn keeps it, the body's size pulls it down.
        double[] shoulder = {-5 / 16.0, 22 / 16.0, 0};
        double[] turned = {shoulder[0], shoulder[2], -shoulder[1]};
        double landedY = arm[0][1] + 0.5 * turned[1];
        double landedZ = arm[0][2] + 0.5 * turned[2];
        check(Math.abs(arm[0][0] + 0.5 * turned[0] - (-2.5 / 16)) < 1e-5
                && Math.abs(landedY - 17 / 16.0) < 1e-5 && Math.abs(landedZ) < 1e-5,
                "the shoulder is where the half-sized body carried it");
        EndlinkJavaContent.Rig alive = new EndlinkJavaContent.Rig(Map.of(
                "body", new EndlinkJavaContent.RigBone(null, new float[3], new float[3],
                        rest, new String[] {"0", "math.sin(q.life_time * 90) * 16", "0"}, unit),
                "arm", new EndlinkJavaContent.RigBone("body", new float[3], new float[3], rest, rest, unit)));
        check(BedrockMolang.moves(alive, "arm") && !BedrockMolang.moves(rig, "arm"),
                "a limb moves when anything it hangs from does");
        equal(1F, BedrockMolang.rigTransform(alive, "arm", Map.of(), 0, 1F, 1)[0][1], "and is carried along");
        check(BedrockMolang.rigTransform(rig, "tail", Map.of(), 0, 1F) == null,
                "a limb the rig does not have is not placed");
    }

    private void anHttpClientEndsWithItsOwner() throws Exception {
        OwnedHttpClient owned = new OwnedHttpClient(java.net.http.HttpClient::newHttpClient);
        check(!owned.isOpen(), "nothing is opened until it is asked for");
        long before = httpThreads();
        check(owned.get() == owned.get() && httpThreads() == before + 1, "one client, with its own thread");
        owned.close();
        check(!owned.isOpen(), "closing lets go of it");
        if (Runtime.version().feature() >= 21) {
            for (int wait = 0; wait < 50 && httpThreads() > before; wait++) {
                Thread.sleep(100);
            }
            equal(before, httpThreads(), "and its thread ends");
        }
    }

    private static long httpThreads() {
        return Thread.getAllStackTraces().keySet().stream()
                .filter(thread -> thread.getName().endsWith("SelectorManager")).count();
    }

    private void aModelsBodyFollowsItsHead() {
        equal(153F, BedrockEntityTracker.spawnFacing(-180F, 153F, 153F), "a body already turned to the player");
        equal(45F, BedrockEntityTracker.spawnFacing(45F, 45F, 45F), "a statue as it was placed");
        equal(90F, BedrockEntityTracker.spawnFacing(90F, 0F, 0F), "a backend that says only the yaw");
        BedrockEntityTracker tracker = new BedrockEntityTracker(1);
        BedrockEntityTracker.Tracked model = tracker.spawn(7L, 7L, new UUID(0, 7), 0, 0, 0, -180F, 0F, -180F,
                1, "minecraft:item_display");
        equal(null, BedrockEntityTracker.bodyTurn(model, null, 153F), "a mob's body is the client's own to turn");
        model.setItemDisplay("example:npc", 1F);
        equal(153F, BedrockEntityTracker.bodyTurn(model, null, 153F), "a model's follows its head");
        equal(-90F, BedrockEntityTracker.bodyTurn(model, -90F, 153F), "unless the backend turned it itself");
        equal(null, BedrockEntityTracker.bodyTurn(model, null, null), "and a plain move turns nothing");
        check(!model.nameOnBox(), "a model without a box carries its own name");
        model.setInteraction(2, 0.8F, 2F);
        check(model.nameOnBox(), "and with one the box carries it");
    }

    private void blockDisplaysFaceTheWayTheBackendTurnedThem() {
        equal(180, JavaPlaySession.blockDisplayTurn(0),
                "an unturned block is turned half way to undo the renderer's own half turn");
        for (int bedrockTurn = 0; bedrockTurn < 360; bedrockTurn += 90) {
            int mappingYaw = Math.floorMod(-bedrockTurn, 360);
            int drawn = Math.floorMod(JavaPlaySession.blockDisplayTurn(mappingYaw) + 180, 360);
            equal(bedrockTurn, drawn, "a block the backend turned " + bedrockTurn
                    + " degrees is drawn turned that far, after the renderer's half turn");
        }
        equal(JavaPlaySession.blockDisplayTurn(90), JavaPlaySession.blockDisplayTurn(450),
                "a turn past a whole one is the same turn");
    }

    private void serverIcon(Path directory, EndlinkJavaConfig config) throws Exception {
        List<String> said = new java.util.ArrayList<>();
        check(JavaServerIcon.load(directory, said::add) == null && said.isEmpty(), "no icon file is no complaint");
        Path file = directory.resolve(JavaServerIcon.FILE_NAME);
        try {
            Files.writeString(file, "not a picture");
            check(JavaServerIcon.load(directory, said::add) == null && said.size() == 1, "only a PNG is an icon");
            java.io.ByteArrayOutputStream wrong = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(32, 64, 1), "png", wrong);
            Files.write(file, wrong.toByteArray());
            check(JavaServerIcon.load(directory, said::add) == null && said.get(1).contains("32x64"), "only 64x64");
            java.io.ByteArrayOutputStream right = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(64, 64, 1), "png", right);
            byte[] largest = java.util.Arrays.copyOf(right.toByteArray(), JavaServerIcon.MAXIMUM_BYTES);
            Files.write(file, largest);
            String icon = JavaServerIcon.load(directory, said::add);
            JavaPacketReader status = new JavaPacketReader(new Java776ClientboundEncoder(UNCOMPRESSED_BYTES)
                    .statusResponse(new Java776ClientboundEncoder.StatusSnapshot(
                            config.statusDescription(), config.maximumPlayers(), 0, icon)));
            status.readVarInt();
            check(status.readString(32_767).contains("\"favicon\":\"data:image/png;base64,iVBOR"),
                    "the largest icon beside the largest description still fits what a client reads");
            Files.write(file, new byte[JavaServerIcon.MAXIMUM_BYTES + 1]);
            check(JavaServerIcon.load(directory, said::add) == null, "a larger file is refused");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private void defaultConfig() throws Exception {
        Path directory = Files.createTempDirectory("endlinkjava-config-test-");
        try {
            EndlinkJavaConfig config = EndlinkJavaConfig.load(directory);
            equal("0.0.0.0", config.listenerAddress(), "default listener address");
            equal(25_565, config.listenerPort(), "default listener port");
            equal(80, config.maximumPlayers(), "default player bound");
            equal(4, config.maximumConnectionsPerAddress(), "default per-address connection bound");
            check(Files.isRegularFile(directory.resolve(EndlinkJavaConfig.FILE_NAME)), "config file created");
            EndlinkJavaConfig escapedStatus = testConfig(
                    25_565,
                    "\"".repeat(1_024),
                    Duration.ofSeconds(1),
                    4,
                    false
            );
            byte[] encodedStatus = new Java776ClientboundEncoder(UNCOMPRESSED_BYTES).statusResponse(
                    new Java776ClientboundEncoder.StatusSnapshot(
                            escapedStatus.statusDescription(),
                            escapedStatus.maximumPlayers(),
                            0
                    )
            );
            check(encodedStatus.length < PRE_AUTH_FRAME_BYTES,
                    "largest configured escaped status fits the pre-auth frame cap");
            serverIcon(directory, escapedStatus);
            expectThrows(
                    IllegalArgumentException.class,
                    () -> testConfig(
                            25_565,
                            "界".repeat(1_025),
                            Duration.ofSeconds(1),
                            4,
                            false
                    ),
                    "status descriptions above the safe bound are rejected"
            );
            expectThrows(
                    IllegalArgumentException.class,
                    () -> new EndlinkJavaConfig(
                            "127.0.0.1",
                            25_565,
                            100,
                            4,
                            "test",
                            256,
                            Duration.ofSeconds(1),
                            Duration.ofSeconds(1),
                            Duration.ofSeconds(1),
                            false,
                            120,
                            32,
                            12,
                            3,
                            Duration.ofSeconds(30),
                            0,
                            "",
                            "",
                            false,
                            "",
                            "",
                            false,
                            8,
                            false,
                            "closed"
                    ),
                    "one hundred players exceeds declared target"
            );
        } finally {
            deleteTree(directory);
        }
    }

    private void statusRoundTrip() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("status must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(acceptor, unusedVerifier)) {
            try (Client client = Client.connect(listener.localAddress())) {
                client.send(handshake(776, listener.localAddress().getPort(), 1), PRE_AUTH_FRAME_BYTES);
                client.send(new byte[] {0}, PRE_AUTH_FRAME_BYTES);

                JavaPacketReader response = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(0, response.readVarInt(), "status response id");
                String json = response.readString(32_767);
                response.requireFullyRead();
                check(json.contains("\"protocol\":776"), "status advertises protocol 776");
                check(json.contains("Standalone test"), "status description");
                check(json.contains("\"online\":0"), "status excludes unauthenticated TCP sessions");

                JavaPacketWriter ping = new JavaPacketWriter(16);
                ping.writeVarInt(1).writeLong(0x1234_5678_9abc_def0L);
                client.send(ping.toByteArray(), PRE_AUTH_FRAME_BYTES);
                JavaPacketReader pong = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(1, pong.readVarInt(), "pong id");
                equal(0x1234_5678_9abc_def0L, pong.readLong(), "pong payload");
                pong.requireFullyRead();
            }
        }
        equal(0, acceptor.openCalls.get(), "status did not open Endlink frontend");
    }

    private void slowHandshakeDeadline() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("incomplete handshake must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(
                acceptor,
                unusedVerifier,
                Duration.ofSeconds(1),
                4,
                false
        ); Socket socket = rawClient(listener.localAddress())) {
            OutputStream output = socket.getOutputStream();
            output.write(100);
            output.flush();
            long stopAt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1_300);
            while (System.nanoTime() < stopAt) {
                try {
                    output.write(0);
                    output.flush();
                } catch (IOException expected) {
                    break;
                }
                Thread.sleep(125);
            }
            assertSocketClosed(socket, "absolute deadline closes a trickling frame");
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(2),
                    "trickling session retired");
        }
        equal(0, acceptor.openCalls.get(), "slow trickle never opens Endlink frontend");
    }

    private void perAddressConnectionBound() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("idle sockets must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(
                acceptor,
                unusedVerifier,
                Duration.ofSeconds(5),
                1,
                false
        ); Socket first = rawClient(listener.localAddress())) {
            check(first.isConnected(), "first socket connected");
            waitUntil(() -> listener.activeConnections() == 1, Duration.ofSeconds(2),
                    "first address slot admitted");
            try (Socket rejected = rawClient(listener.localAddress())) {
                assertSocketClosed(rejected, "second socket from one address is rejected");
            }
            equal(1, listener.activeConnections(), "rejected socket does not consume a worker slot");
        }
    }

    private void silentConnectionsGiveWay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        List<Socket> silent = new ArrayList<>();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier(), Duration.ofSeconds(20), 8, false)) {
            for (int number = 0; number < JavaTcpListener.MAXIMUM_WAITING + 24; number++) {
                silent.add(rawClient(listener.localAddress(), 10 + number / 8));
            }
            assertSocketClosed(silent.get(0), "the oldest silent connection gives way");
            check(listener.activeConnections() <= JavaTcpListener.MAXIMUM_WAITING, "the waiting room is bounded");
            equal(0, listener.authenticatedConnections(), "nobody silent counts as a player");
            try (Client client = Client.connect(listener.localAddress())) {
                completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
                equal(1, listener.authenticatedConnections(), "and a player still gets in");
            }
        } finally {
            for (Socket socket : silent) {
                socket.close();
            }
        }
    }

    private void acceptFailureIsTransient() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier())) {
            java.util.concurrent.atomic.AtomicInteger failures = new java.util.concurrent.atomic.AtomicInteger();
            listener.accepting = socket -> {
                if (failures.incrementAndGet() <= 3) {
                    throw new IOException("Too many open files");
                }
                return socket.accept();
            };
            rawClient(listener.localAddress()).close();
            try (Client client = Client.connect(listener.localAddress())) {
                completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            }
            check(failures.get() > 3, "the failures happened");
        }
    }

    private void fullForJavaPlayers() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        List<Client> players = new ArrayList<>();
        try (JavaTcpListener listener = listener(acceptor, request -> new AuthenticatedProfile(
                UUID.randomUUID(), request.username(), List.of()), Duration.ofSeconds(20), 8, false)) {
            int port = listener.localAddress().getPort();
            for (int number = 0; number < 9; number++) {
                Client client = new Client(rawClient(listener.localAddress(), 10 + number / 3));
                players.add(client);
                client.send(handshake(776, port, 2), PRE_AUTH_FRAME_BYTES);
                client.send(loginStart("canonical_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
                client.completeEncryptionHandshake();
                JavaPacketReader compression = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                compression.readVarInt();
                client.enableCompression(compression.readVarInt());
                client.read(FRAME_BYTES);
                client.send(new byte[] {3}, FRAME_BYTES);
                byte[] first = client.read(FRAME_BYTES);
                if (number < 8) {
                    assertBrandMessage(first);
                } else {
                    equal(2, new JavaPacketReader(first).readVarInt(), "the ninth player is disconnected");
                }
            }
        } finally {
            for (Client client : players) {
                client.close();
            }
        }
    }

    private void sharedPlayerCount() throws Exception {
        AtomicInteger everybody = new AtomicInteger(12);
        int port = unusedPort();
        EndlinkJavaConfig config = withAllowlist(testConfig(port, "Standalone test",
                Duration.ofSeconds(5), 4, false), false);
        RecordingAcceptor acceptor = new RecordingAcceptor();
        acceptor.port.set(port);
        try (JavaTcpListener listener = new JavaTcpListener(config, acceptor,
                JavaOnlineCrypto.generateRsaKeyPair(), canonicalVerifier(), null, null,
                new ProxyRoom(everybody::get, 30), ignored -> { })) {
            listener.start();
            for (int online : new int[] {12, 29, 30, 31}) {
                everybody.set(online);
                try (Client client = Client.connect(listener.localAddress())) {
                    client.send(handshake(776, port, 1), PRE_AUTH_FRAME_BYTES);
                    client.send(new byte[] {0}, PRE_AUTH_FRAME_BYTES);
                    JavaPacketReader status = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                    status.readVarInt();
                    String json = status.readString(32_767);
                    check(json.contains("\"online\":" + Math.min(online, 30)) && json.contains("\"max\":30"),
                            "everybody on the proxy is counted: " + json);
                }
                try (Client client = Client.connect(listener.localAddress())) {
                    byte[] packet = firstConfigurationPacket(client, 776, port);
                    if (online < 30) {
                        assertBrandMessage(packet);
                    } else {
                        equal(2, new JavaPacketReader(packet).readVarInt(), "disconnected");
                        check(new String(packet, StandardCharsets.UTF_8).contains("The server is full"),
                                "because there is no room left for anybody");
                    }
                }
            }
        }
    }

    private void allowlistRules() throws Exception {
        Path directory = Files.createTempDirectory("endlinkjava-allowlist-test-");
        try {
            Path file = directory.resolve(JavaAllowlist.FILE_NAME);
            JavaAllowlist list = new JavaAllowlist(file, ignored -> { });
            UUID first = UUID.randomUUID();
            UUID second = UUID.randomUUID();
            check(!list.admits(first, "Tester"), "a missing file lets nobody in");
            list.createIfMissing();
            check(!list.admits(first, "Tester"), "an empty list lets nobody in");
            Files.writeString(file, Files.readString(file) + "tester\n");
            check(!list.admits(second, "Tester2"), "a longer name is another name");
            check(list.admits(first, "Tester"), "the name in any case");
            check(Files.readString(file).contains("Tester " + first), "the account id is saved");
            check(Files.readString(file).startsWith("#"), "the notes stay");
            check(!list.admits(second, "Tester"), "another account under the same name stays out");
            check(list.admits(first, "Renamed"), "the same account under a new name gets in");
            Files.writeString(file, "\uFEFFother\r\nbroken line here\r\nbad not-an-id\r\n");
            check(list.admits(second, "Other"), "an edit applies at once, past lines that cannot be read");
            check(!list.admits(first, "bad"), "a broken id is not a bare name");
            check(!list.admits(first, "Tester"), "a removed account stays out");
            Files.delete(file);
            Files.createDirectory(file);
            check(!list.admits(second, "Other"), "an unreadable list lets nobody in");
        } finally {
            deleteTree(directory);
        }
    }

    private void allowlistedLogin() throws Exception {
        Path directory = Files.createTempDirectory("endlinkjava-allowlist-test-");
        try {
            Path file = directory.resolve(JavaAllowlist.FILE_NAME);
            JavaAllowlist list = new JavaAllowlist(file, ignored -> { });
            list.createIfMissing();
            for (int protocol : new int[] {776, 778, 779}) {
                for (boolean listed : new boolean[] {false, true}) {
                    if (listed) {
                        Files.writeString(file, "canonical_1\n");
                    }
                    RecordingAcceptor acceptor = new RecordingAcceptor();
                    int port = unusedPort();
                    acceptor.port.set(port);
                    EndlinkJavaConfig config = withAllowlist(testConfig(port, "Standalone test",
                            Duration.ofSeconds(5), 4, false));
                    try (JavaTcpListener listener = new JavaTcpListener(config, acceptor,
                            JavaOnlineCrypto.generateRsaKeyPair(), canonicalVerifier(), list, ignored -> { })) {
                        listener.start();
                        for (int attempt = 0; attempt < (listed ? 1 : 10); attempt++) {
                            try (Client client = Client.connect(listener.localAddress())) {
                                byte[] packet = firstConfigurationPacket(client, protocol, port);
                                if (listed) {
                                    assertBrandMessage(packet);
                                } else {
                                    equal(2, new JavaPacketReader(packet).readVarInt(), "disconnected");
                                    check(new String(packet, StandardCharsets.UTF_8).contains("closed"),
                                            "with the operator's text");
                                }
                            }
                        }
                    }
                }
                Files.writeString(file, "");
            }
        } finally {
            deleteTree(directory);
        }
    }

    private static byte[] firstConfigurationPacket(Client client, int protocol, int port) throws Exception {
        client.send(handshake(protocol, port, 2), PRE_AUTH_FRAME_BYTES);
        client.send(loginStart("canonical_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
        if (protocol == 776) {
            client.completeEncryptionHandshake();
        } else {
            client.completeKeyExchange(protocol, "canonical_1");
        }
        JavaPacketReader compression = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
        compression.readVarInt();
        int threshold = compression.readVarInt();
        if (protocol == 776) {
            client.enableCompression(threshold);
        }
        client.read(FRAME_BYTES);
        client.send(new byte[] {3}, FRAME_BYTES);
        if (protocol != 776) {
            client.enableCompression(threshold);
        }
        return client.read(FRAME_BYTES);
    }

    private static EndlinkJavaConfig withAllowlist(EndlinkJavaConfig c) {
        return withAllowlist(c, true);
    }

    private static EndlinkJavaConfig withAllowlist(EndlinkJavaConfig c, boolean enabled) {
        return new EndlinkJavaConfig(c.listenerAddress(), c.listenerPort(), c.maximumPlayers(),
                c.maximumConnectionsPerAddress(), c.statusDescription(), c.compressionThreshold(),
                c.handshakeTimeout(), c.loginTimeout(), c.configurationTimeout(), c.verifyClientIp(),
                c.authenticationGlobalAttemptsPerMinute(), c.authenticationGlobalBurst(),
                c.authenticationAddressAttemptsPerMinute(), 20,
                c.authenticationUpstreamBackoff(), c.resourcePackPort(), c.resourcePackBindAddress(),
                c.resourcePackUrl(), c.resourcePackRequired(), c.captureDirectory(), c.mineskinApiKey(),
                c.geyserSkinLookup(), c.viewDistance(), enabled, "closed");
    }

    private void ipv6Network() throws Exception {
        byte[] one = AuthenticationAdmission.network(InetAddress.getByName("2001:db8:1:2:3:4:5:6"));
        byte[] two = AuthenticationAdmission.network(InetAddress.getByName("2001:db8:1:2:ffff::1"));
        byte[] other = AuthenticationAdmission.network(InetAddress.getByName("2001:db8:1:3::1"));
        check(java.util.Arrays.equals(one, two), "neighbours share a limit");
        check(!java.util.Arrays.equals(one, other), "other networks do not");
        equal(4, AuthenticationAdmission.network(InetAddress.getByName("192.0.2.1")).length, "IPv4 is whole");
    }

    private void listenerCloseAcceptRace() throws Exception {
        for (int iteration = 0; iteration < 16; iteration++) {
            RecordingAcceptor acceptor = new RecordingAcceptor();
            SessionVerifier unusedVerifier = request -> {
                throw new AssertionError("shutdown race must not invoke authentication");
            };
            JavaTcpListener listener = listener(acceptor, unusedVerifier);
            InetSocketAddress address = listener.localAddress();
            CountDownLatch start = new CountDownLatch(1);
            AtomicReference<Socket> connected = new AtomicReference<>();
            AtomicReference<Throwable> unexpected = new AtomicReference<>();
            Thread connector = new Thread(() -> {
                try {
                    start.await();
                    connected.set(rawClient(address));
                } catch (IOException expected) {
                    // Closing the listener is allowed to win the connect race.
                } catch (Throwable failure) {
                    unexpected.set(failure);
                }
            }, "endlinkjava-close-race-client-" + iteration);
            connector.setDaemon(true);
            connector.start();
            start.countDown();
            listener.close();
            connector.join(6_000);
            check(!connector.isAlive(), "racing connector terminates");
            Throwable failure = unexpected.get();
            if (failure != null) {
                throw new AssertionError("racing connector failed unexpectedly", failure);
            }
            Socket socket = connected.get();
            if (socket != null) {
                try (socket) {
                    assertSocketClosed(socket, "accepted socket cannot survive listener close");
                }
            }
            equal(0, listener.activeConnections(), "listener retains no raced session");
        }
    }

    private void shutdownAfterEncryptionRequest() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("shutdown before encryption must not invoke authentication");
        };
        JavaTcpListener listener = listener(acceptor, unusedVerifier);
        try (Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            JavaPacketReader request = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(1, request.readVarInt(), "shutdown test encryption request id");
            equal(1, listener.activeConnections(), "login session is active before listener shutdown");
            listener.close();
            client.expectClosedWithoutPacket(
                    PRE_AUTH_FRAME_BYTES,
                    "shutdown emits no possibly-plaintext packet after the encryption request"
            );
            equal(0, listener.activeConnections(), "shutdown retires all listener sessions");
        } finally {
            listener.close();
        }
    }

    private void shutdownFinalPacketOrdering() throws Exception {
        for (int iteration = 0; iteration < 24; iteration++) {
            RecordingAcceptor acceptor = new RecordingAcceptor();
            SessionVerifier unusedVerifier = request -> {
                throw new AssertionError("shutdown ordering race must not invoke authentication");
            };
            JavaTcpListener listener = listener(acceptor, unusedVerifier);
            try (Client client = Client.connect(listener.localAddress())) {
                client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
                client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
                listener.close();

                boolean terminalDisconnectSeen = false;
                int packetsRead = 0;
                try {
                    for (; packetsRead < 3; packetsRead++) {
                        byte[] packet = client.readOrNull(PRE_AUTH_FRAME_BYTES);
                        if (packet == null) {
                            break;
                        }
                        check(!terminalDisconnectSeen, "no packet follows a terminal login disconnect");
                        int packetId = new JavaPacketReader(packet).readVarInt();
                        check(packetId == 0 || packetId == 1,
                                "shutdown emits only login disconnect or encryption request");
                        terminalDisconnectSeen = packetId == 0;
                    }
                } catch (SocketTimeoutException exception) {
                    throw new AssertionError("shutdown-ordering socket remained open", exception);
                } catch (IOException expected) {
                    // A reset is a valid terminal outcome.
                }
                check(packetsRead < 3, "shutdown output is bounded");
            } finally {
                listener.close();
            }
        }
    }

    /**
     * A client on any other protocol is refused at the handshake, by name, before it costs anything.
     *
     * <p>It was always refused - the decoder threw - but while the connection was still in the
     * handshake phase, which has no disconnect packet, so the player saw a bare socket reset and the
     * version that would have explained it went only to the log. This asserts all three properties
     * that matter: the session verifier is never called, no frontend is opened, and the reason
     * reaches the client naming both versions.
     */
    private void unsupportedProtocolIsRefusedAtTheHandshake() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("an unsupported protocol must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(acceptor, unusedVerifier);
                Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(770, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            JavaPacketReader disconnect = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(0, disconnect.readVarInt(), "a login disconnect, so the client renders the reason");
            String reason = disconnect.readString(512);
            check(reason.contains("776") && reason.contains("770"),
                    "which names the version wanted and the one that arrived, not "
                            + reason);
        }
        equal(0, acceptor.openCalls.get(), "an unsupported protocol never opens an Endlink frontend");
    }

    private void malformedEncryptionBoundary() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier unusedVerifier = request -> {
            throw new AssertionError("invalid RSA material must not invoke authentication");
        };
        try (JavaTcpListener listener = listener(acceptor, unusedVerifier);
                Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            JavaPacketReader request = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(1, request.readVarInt(), "malformed-response encryption request id");

            JavaPacketWriter malformed = new JavaPacketWriter(16);
            malformed.writeVarInt(1).writeByteArray(new byte[] {1}, 256).writeByteArray(new byte[] {2}, 256);
            client.send(malformed.toByteArray(), PRE_AUTH_FRAME_BYTES);
            client.expectClosedWithoutPacket(PRE_AUTH_FRAME_BYTES,
                    "server emits no plaintext after receiving an encryption response");
        }
        equal(0, acceptor.openCalls.get(), "malformed encryption never opens Endlink frontend");
    }

    private void partialEncryptionBoundary() throws Exception {
        List<byte[]> fragments = List.of(
                new byte[] {(byte) 0x80},
                new byte[] {5, 1}
        );
        for (byte[] fragment : fragments) {
            RecordingAcceptor acceptor = new RecordingAcceptor();
            SessionVerifier unusedVerifier = request -> {
                throw new AssertionError("partial encryption material must not invoke authentication");
            };
            JavaTcpListener listener = listener(acceptor, unusedVerifier);
            try (Client client = Client.connect(listener.localAddress())) {
                client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
                client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
                JavaPacketReader request = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(1, request.readVarInt(), "partial-response encryption request id");
                client.writeRaw(fragment);
                listener.close();
                client.expectClosedWithoutPacket(
                        PRE_AUTH_FRAME_BYTES,
                        "partial encryption response never causes a plaintext disconnect"
                );
            } finally {
                listener.close();
            }
            equal(0, acceptor.openCalls.get(), "partial encryption response never opens Endlink frontend");
        }
    }

    private void authenticationDeadline() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        CountDownLatch verifierEntered = new CountDownLatch(1);
        CountDownLatch verifierInterrupted = new CountDownLatch(1);
        CountDownLatch neverComplete = new CountDownLatch(1);
        SessionVerifier slowVerifier = request -> {
            verifierEntered.countDown();
            try {
                neverComplete.await();
            } catch (InterruptedException exception) {
                verifierInterrupted.countDown();
                Thread.currentThread().interrupt();
                throw new AuthenticationException(
                        AuthenticationException.Reason.INTERRUPTED,
                        "synthetic verifier interruption",
                        exception
                );
            }
            throw new AssertionError("synthetic verifier should only finish through interruption");
        };

        try (JavaTcpListener listener = listener(
                acceptor,
                slowVerifier,
                Duration.ofSeconds(5),
                Duration.ofSeconds(2),
                4,
                false
        ); Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            client.completeEncryptionHandshake();
            check(verifierEntered.await(2, TimeUnit.SECONDS), "slow verifier was entered");
            client.expectClosedWithoutPacket(
                    PRE_AUTH_FRAME_BYTES,
                    "absolute login deadline closes an authenticating socket"
            );
            check(verifierInterrupted.await(2, TimeUnit.SECONDS), "login deadline interrupts verifier work");
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(2),
                    "deadline-expired authentication session retired");
        }
        equal(0, acceptor.openCalls.get(), "deadline-expired authentication never opens Endlink frontend");
    }


    /**
     * Where a client is told to fetch the shipped pack from.
     *
     * <p>The route carries the pack's own hash and the pack changes whenever the fonts do, so an
     * address written down as far as the file name stops resolving the next time EndlinkJava is
     * updated. The pack is required, so that is not a cosmetic failure - it is a server nobody can
     * join. An operator therefore gives the way in and the route is added here; an operator hosting
     * the file themselves says so by naming a {@code .zip}, and then it is used exactly as written.
     */
    private void packAddressNamesTheWayIn() throws Exception {
        String route = EndlinkJavaPackServer.routeFor("a".repeat(40));
        equal("/endlinkjava-" + "a".repeat(40) + ".zip", route, "the route is the pack's own hash");

        equal("http://play.example.com:25566" + route,
                packAddress("http://play.example.com:25566", route),
                "an address that names the way in gets the route added to it");
        equal("http://play.example.com:25566" + route,
                packAddress("http://play.example.com:25566/", route),
                "and a trailing slash does not become a second one");
        equal("https://packs.example.com/endlinkjava" + route,
                packAddress("https://packs.example.com/endlinkjava", route),
                "a path in front of it is kept, because that is the way in too");

        // An operator hosting the file themselves owns the address, hash and all.
        equal("https://cdn.example.com/mine.zip",
                packAddress("https://cdn.example.com/mine.zip", route),
                "an address naming a file is used exactly as written");
        equal("https://cdn.example.com/Mine.ZIP",
                packAddress("https://cdn.example.com/Mine.ZIP", route),
                "and naming it is not a matter of how it is spelled");

        // Blank builds one, which needs a host a client can reach rather than every host.
        equal("http://10.0.0.4:25566" + route, packAddress("", route),
                "blank builds the address out of what is being served on");
        check(packAddressOnEveryAddress(route).isEmpty(),
                "and cannot build one out of a bind to every address, so it says nothing");
    }

    private String packAddress(String configured, String route) throws Exception {
        return loadPackConfig("10.0.0.4", configured)
                .resourcePackAddress(25_566, route);
    }

    private String packAddressOnEveryAddress(String route) throws Exception {
        return loadPackConfig("0.0.0.0", "").resourcePackAddress(25_566, route);
    }

    private EndlinkJavaConfig loadPackConfig(String listener, String url) throws Exception {
        Path directory = Files.createTempDirectory("endlinkjava-pack-url-test-");
        try {
            Files.writeString(directory.resolve(EndlinkJavaConfig.FILE_NAME), """
                    listener-address=%s
                    listener-port=25565
                    max-java-players=8
                    max-connections-per-address=4
                    status-description=Pack address test
                    compression-threshold=256
                    handshake-timeout-seconds=5
                    login-timeout-seconds=5
                    configuration-timeout-seconds=5
                    verify-client-ip=false
                    auth-global-attempts-per-minute=120
                    auth-global-burst=32
                    auth-address-attempts-per-minute=12
                    auth-address-burst=3
                    auth-upstream-backoff-seconds=30
                    resource-pack-url=%s
                    """.formatted(listener, url));
            return EndlinkJavaConfig.load(directory);
        } finally {
            deleteTree(directory);
        }
    }

    private void pluginLifecycle() throws Exception {
        Path directory = Files.createTempDirectory("endlinkjava-plugin-test-");
        int port = unusedPort();
        Files.writeString(directory.resolve(EndlinkJavaConfig.FILE_NAME), """
                listener-address=127.0.0.1
                listener-port=%d
                max-java-players=8
                max-connections-per-address=4
                status-description=Lifecycle test
                compression-threshold=256
                handshake-timeout-seconds=5
                login-timeout-seconds=5
                configuration-timeout-seconds=5
                verify-client-ip=false
                auth-global-attempts-per-minute=120
                auth-global-burst=32
                auth-address-attempts-per-minute=12
                auth-address-burst=3
                auth-upstream-backoff-seconds=30
                """.formatted(port));
        RecordingAcceptor acceptor = new RecordingAcceptor();
        List<String> log = new java.util.concurrent.CopyOnWriteArrayList<>();
        EndlinkJavaPlugin plugin = new EndlinkJavaPlugin();
        try {
            plugin.onEnable(new TestPluginContext(directory, log));
            // The Java frontend presents as 2169; the 2193->2225 upgrade edge completes the chain
            // to 26.6x backends, so it must be registered exactly once and nowhere else.
            check(log.stream().filter(line -> line.startsWith("protocol-upgrade:")).count() == 2,
                    "EndlinkJava must register exactly two protocol upgrades, got " + log);
            check(log.contains("protocol-upgrade:2193->2225"),
                    "EndlinkJava must register the 2193->2225 upgrade edge for 26.6x backends");
            check(log.contains("protocol-upgrade:2225->2259"),
                    "EndlinkJava must register the 2225->2259 upgrade edge for 26.7x backends");
            PluginRuntime runtime = () -> descriptor -> {
                equal("java", descriptor.id(), "registered frontend id");
                // Not cosmetic: this prefix reaches the backend inside the forged login's display
                // name, and a Bedrock server refuses an illegal one with Disconnect(INVALID_NAME)
                // before the handshake. "*" was the original choice and is one of the refused
                // characters. See EndlinkJavaConfig#namePrefix for the swept alphabet.
                equal("_", descriptor.namePrefix(), "registered prefix");
                return acceptor;
            };
            plugin.onProxyReady(runtime);
            try (Client client = Client.connect(new InetSocketAddress("127.0.0.1", port))) {
                client.send(handshake(776, port, 1), PRE_AUTH_FRAME_BYTES);
                client.send(new byte[] {0}, PRE_AUTH_FRAME_BYTES);
                JavaPacketReader status = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(0, status.readVarInt(), "lifecycle status id");
                String json = status.readString(32_767);
                check(json.contains("Lifecycle test"), "configured description used");
                check(json.contains("\"max\":30") && json.contains("\"online\":0"),
                        "the list shows the proxy's own limit, not max-java-players: " + json);
            }
            check(Files.isDirectory(directory.resolve("protocols")), "protocol module directory created");
            check(log.stream().anyMatch(message -> message.contains("online authentication required")),
                    "listener startup logged");
        } finally {
            plugin.onDisable();
            deleteTree(directory);
        }
        check(Boolean.TRUE.equals(acceptor.closed.get()), "frontend acceptor closed on disable");
        expectThrows(
                IOException.class,
                () -> Client.connect(new InetSocketAddress("127.0.0.1", port)),
                "listener no longer accepts after disable"
        );
    }

    private void keyExchangeLogin() throws Exception {
        for (int protocol : new int[] {778, 779}) {
            AtomicReference<SessionVerificationRequest> verification = new AtomicReference<>();
            SessionVerifier verifier = request -> {
                verification.set(request);
                return canonicalVerifier().verify(request);
            };
            try (JavaTcpListener listener = listener(new RecordingAcceptor(), verifier);
                    Client client = Client.connect(listener.localAddress())) {
                client.send(handshake(protocol, 24_444, 2), PRE_AUTH_FRAME_BYTES);
                client.send(loginStart("canonical_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
                String digest = client.completeKeyExchange(protocol, "canonical_1");
                equal(digest, verification.get().serverDigest(), "the digest both sides derived");

                JavaPacketReader compression = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
                equal(3, compression.readVarInt(), "setup compression id");
                int threshold = compression.readVarInt();
                JavaPacketReader success = new JavaPacketReader(client.read(FRAME_BYTES));
                equal(2, success.readVarInt(), "login finished id");
                success.readUuid();
                equal("Canonical_1", success.readString(16), "canonical name");
                equal(0, success.readVarInt(), "no properties");
                success.readUuid();
                equal(2, success.readUnsignedByte(), "compression starts with the acknowledgment");
                success.requireFullyRead();
                client.send(new byte[] {3}, FRAME_BYTES);
                client.enableCompression(threshold);
                assertBrandMessage(client.read(FRAME_BYTES));
            }
        }
    }

    private void authenticatedBridge() throws Exception {
        UUID claimedId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        UUID canonicalId = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");
        AuthenticatedProfile canonical = new AuthenticatedProfile(
                canonicalId,
                "Canonical_1",
                List.of(new ProfileProperty("textures", "value", "signature"))
        );
        AtomicReference<SessionVerificationRequest> verification = new AtomicReference<>();
        SessionVerifier verifier = request -> {
            verification.set(request);
            return canonical;
        };
        RecordingAcceptor acceptor = new RecordingAcceptor();
        acceptor.connection.throwAfterClose = true;

        try (JavaTcpListener listener = listener(acceptor, verifier);
                Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, 24_444, 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("canonical_1", claimedId), PRE_AUTH_FRAME_BYTES);
            client.completeEncryptionHandshake();

            JavaPacketReader compressionPacket = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(3, compressionPacket.readVarInt(), "set compression id");
            int threshold = compressionPacket.readVarInt();
            equal(256, threshold, "compression threshold");
            compressionPacket.requireFullyRead();
            client.enableCompression(threshold);

            JavaPacketReader success = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(2, success.readVarInt(), "login success id");
            equal(canonicalId, success.readUuid(), "Mojang UUID replaces claimed UUID");
            equal("Canonical_1", success.readString(16), "Mojang name replaces claimed name");
            equal(1, success.readVarInt(), "profile property count");
            equal("textures", success.readString(64), "profile property name");
            equal("value", success.readString(32_767), "profile property value");
            check(success.readBoolean(), "profile property signature present");
            equal("signature", success.readString(32_767), "profile property signature");
            UUID connectionSessionId = success.readUuid();
            check(!connectionSessionId.equals(new UUID(0, 0)), "connection session id is non-nil");
            success.requireFullyRead();

            client.send(new byte[] {3}, FRAME_BYTES);
            assertBrandMessage(client.read(FRAME_BYTES));
            assertKnownPackOffer(client.read(FRAME_BYTES));
            client.send(clientSettings("cs_CZ"), FRAME_BYTES);
            client.send(selectedCorePack(), FRAME_BYTES);
            assertFeatureOffer(client.read(FRAME_BYTES));
            assertRegistryCatalog(client);
            assertFinishConfiguration(client.read(FRAME_BYTES));
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);

            JoinSequence join = readJoinSequence(client);
            equal(1, join.entityId, "Java entity id");
            check(Math.abs(join.spawnY - 64D) < 1e-3,
                    "the Bedrock spawn is lowered from eye height to feet: " + join.spawnY);

            check(acceptor.opened.await(5, TimeUnit.SECONDS), "frontend opened");
        }
        waitUntil(() -> acceptor.connection.closeCalls.get() >= 1, Duration.ofSeconds(2),
                "socket/session cleanup survives a throwing Endlink close");

        SessionVerificationRequest verifyRequest = verification.get();
        check(verifyRequest != null, "session verifier invoked");
        equal("canonical_1", verifyRequest.username(), "login name used only for session lookup");
        check(!verifyRequest.serverDigest().isBlank(), "signed server digest supplied");
        check(!verifyRequest.includesRemoteAddress(), "client IP verification follows secure default setting");

        FrontendOpenRequest opened = acceptor.request.get();
        equal(canonicalId, opened.identity().accountId(), "Endlink receives canonical Mojang UUID");
        equal("Canonical_1", opened.identity().accountName(), "Endlink receives canonical Mojang name");
        equal("cs_CZ", opened.locale(), "Endlink receives Java locale");
        equal("localhost:24444", opened.virtualHost(), "virtual host retains selected port");
        equal("_", acceptor.descriptor().namePrefix(), "Endlink applies Java presentation prefix");
        // Ownership passes to EndlinkJava on entry. A packet delivered before the play state exists is
        // buffered rather than dropped, so release happens on drain or close rather than immediately.
        equal(0, acceptor.offered.get().refCnt(),
                "the reference-counted backend packet was released exactly once");
        check(acceptor.connection.closeCalls.get() == 1, "frontend connection closed exactly once");
    }

    private void authenticationFailure() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        SessionVerifier verifier = request -> {
            throw new AuthenticationException(
                    AuthenticationException.Reason.NOT_AUTHENTICATED,
                    "synthetic authentication miss"
            );
        };
        try (JavaTcpListener listener = listener(acceptor, verifier);
                Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("Player_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            client.completeEncryptionHandshake();

            JavaPacketReader disconnect = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(0, disconnect.readVarInt(), "login disconnect id");
            check(disconnect.readString(32_767).contains("authentication failed"),
                    "authentication miss fails closed");
            disconnect.requireFullyRead();
        }
        equal(0, acceptor.openCalls.get(), "failed authentication never opens Endlink frontend");
    }

    private void configurationAcknowledgmentTimeout() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(
                        acceptor,
                        canonicalVerifier(),
                        Duration.ofSeconds(5),
                        Duration.ofSeconds(5),
                        Duration.ofMillis(750),
                        4,
                        false
                );
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());

            // The client never sends Finish Configuration; only the absolute deadline can end this.
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(4),
                    "unacknowledged configuration is retired by its absolute deadline");
            try {
                byte[] last = client.readOrNull(FRAME_BYTES);
                if (last != null) {
                    equal(0x20, new JavaPacketReader(last).readVarInt(), "only a play disconnect may precede the close");
                    equal(null, client.readOrNull(FRAME_BYTES), "and nothing follows it");
                }
            } catch (SocketTimeoutException exception) {
                throw new AssertionError("socket remained open after the deadline", exception);
            } catch (IOException expected) {
                check(true, "a reset is a close");
            }
        }
        equal(1, acceptor.connection.closeCalls.get(), "frontend closed exactly once after the deadline");
    }

    /**
     * A real 26.2 client sends its own brand and other packets EndlinkJava does not translate. Those
     * must not end the connection - refusing them is what kept every live join in configuration.
     */
    private void configurationTolerance() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            client.send(handshake(776, listener.localAddress().getPort(), 2), PRE_AUTH_FRAME_BYTES);
            client.send(loginStart("canonical_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
            client.completeEncryptionHandshake();
            JavaPacketReader compression = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
            equal(3, compression.readVarInt(), "set compression id");
            client.enableCompression(compression.readVarInt());
            JavaPacketReader success = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(2, success.readVarInt(), "login success id");
            client.send(new byte[] {3}, FRAME_BYTES);

            assertBrandMessage(client.read(FRAME_BYTES));
            assertKnownPackOffer(client.read(FRAME_BYTES));

            // The client's own brand, then settings, then an identifier we do not implement.
            client.send(serverboundBrand(0x02), FRAME_BYTES);
            client.send(clientSettings("en_US"), FRAME_BYTES);
            client.send(new byte[] {0x05, 0, 0, 0, 0}, FRAME_BYTES);
            client.send(selectedCorePack(), FRAME_BYTES);

            assertFeatureOffer(client.read(FRAME_BYTES));
            assertRegistryCatalog(client);
            assertFinishConfiguration(client.read(FRAME_BYTES));

            // And one more untranslated packet before the acknowledgment.
            client.send(serverboundBrand(0x02), FRAME_BYTES);
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 5L);
            readJoinSequence(client);
        }
    }

    /** Tolerance is bounded: a client that never acknowledges still fails closed. */
    private void configurationNeverFinishes() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());

            try {
                for (int index = 0; index < 20; index++) {
                    client.send(serverboundBrand(0x02), FRAME_BYTES);
                }
            } catch (java.net.SocketException expected) {
            }

            // Outbound is already PLAY, so the refusal must use the Play Disconnect identifier.
            JavaPacketReader disconnect = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x20, disconnect.readVarInt(), "play disconnect id");
            check(readNbtText(disconnect.readRemaining()).contains("Invalid Java protocol sequence"),
                    "an endless configuration fails closed");
            client.expectClosedWithoutPacket(FRAME_BYTES, "no packet follows the refusal");
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(2), "session retired");
        }
        equal(1, acceptor.connection.closeCalls.get(), "frontend closed exactly once after the refusal");
    }

    /**
     * The play packets a vanilla client sends immediately after joining, and the ones it sends when
     * the player does anything. None of them is translated yet; none may end the session.
     */
    private void playTolerance() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 7L);
            readJoinSequence(client);

            client.send(clientInformation(0x0e), FRAME_BYTES);   // play client_information
            client.send(serverboundBrand(0x16), FRAME_BYTES);    // play custom_payload
            client.send(new byte[] {0x3f, 0x00}, FRAME_BYTES);   // swing
            client.send(new byte[] {0x28, 0x00}, FRAME_BYTES);   // player_abilities
            client.send(new byte[] {0x35, 0x00, 0x00}, FRAME_BYTES); // set_carried_item

            // The session must still be alive and still relaying.
            client.send(chatMessage("still here"), FRAME_BYTES);
            TextPacket text = awaitPacket(acceptor, TextPacket.class, "chat after untranslated packets");
            equal("still here", text.getMessage(), "chat still reaches the backend");
        }
    }

    /**
     * The backend never sees a real Bedrock client, so EndlinkJava has to produce its half of the join
     * itself. Every packet it produces is run through the actual 2168 codec: a field left null here
     * would fail at encode time on a live backend and silently lose movement or the spawn
     * acknowledgment, which is exactly what left the first live session unable to chat.
     */
    private void bedrockClientHandshake() throws Exception {
        List<BedrockPacket> captured = new java.util.ArrayList<>();
        BedrockClientHandshake handshake = new BedrockClientHandshake(
                packet -> captured.add(packet),
                5,
                message -> { }
        );

        // The two pack stages take different answers. Collapsing them to COMPLETED leaves a real
        // backend waiting at the first stage and Start Game never arrives.
        check(handshake.handle(new ResourcePacksInfoPacket()), "resource pack info is consumed");
        // A real client says whether it keeps a blob cache before it says anything else, and a
        // backend that is never told may send chunks as hashes this cannot read at all.
        check(captured.get(0) instanceof ClientCacheStatusPacket, "the blob cache is declared first");
        check(!((ClientCacheStatusPacket) captured.get(0)).isSupported(), "and declared absent");
        check(handshake.handle(new ResourcePackStackPacket()), "resource pack stack is consumed");
        equal(3, captured.size(), "both resource pack exchanges are answered");
        equal(ResourcePackClientResponsePacket.Status.HAVE_ALL_PACKS,
                ((ResourcePackClientResponsePacket) captured.get(1)).getStatus(),
                "the pack list is answered with HAVE_ALL_PACKS");
        equal(ResourcePackClientResponsePacket.Status.COMPLETED,
                ((ResourcePackClientResponsePacket) captured.get(2)).getStatus(),
                "the pack stack is answered with COMPLETED");

        StartGamePacket start = new StartGamePacket();
        start.setRuntimeEntityId(77L);
        start.setBlockNetworkIdsHashed(true);
        start.setDimensionId(0);
        check(!handshake.handle(start), "start game is observed but still translated");
        check(handshake.started(), "handshake recorded the start");
        equal(77L, handshake.runtimeEntityId(), "runtime entity id is recorded");
        check(handshake.blockNetworkIdsHashed(), "hashed block id mode is recorded");
        check(captured.get(3) instanceof RequestChunkRadiusPacket, "a chunk radius is requested");
        // Every column a backend streams costs a sub-chunk request back to it, so what is asked for
        // is what the session renders and not a block more.
        equal(5, ((RequestChunkRadiusPacket) captured.get(3)).getRadius(),
                "and it is the radius this session renders");

        // Input must not flow before the backend says the player exists.
        handshake.sendInput(1, 2, 3, 0, 0, true, false, null);
        equal(5, captured.size(), "no input is sent before the spawn confirmation");

        PlayStatusPacket spawn = new PlayStatusPacket();
        spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
        check(handshake.handle(spawn), "player spawn is consumed");
        check(handshake.spawned(), "handshake marked the player spawned");
        check(captured.get(6) instanceof SetLocalPlayerAsInitializedPacket,
                "the player is marked initialized, without which a backend ignores chat");
        equal(77L, ((SetLocalPlayerAsInitializedPacket) captured.get(6)).getRuntimeEntityId(),
                "initialization names the backend runtime entity");
        // A backend that is never told the loading screen went away keeps the player where it put
        // them, however far their own client walks.
        ServerboundLoadingScreenPacket started = (ServerboundLoadingScreenPacket) captured.get(4);
        equal(ServerboundLoadingScreenPacketType.START_LOADING_SCREEN, started.getType(),
                "the loading screen is reported opened once the world is named");
        ServerboundLoadingScreenPacket ended = (ServerboundLoadingScreenPacket) captured.get(5);
        equal(ServerboundLoadingScreenPacketType.END_LOADING_SCREEN, ended.getType(),
                "and the loading screen is reported gone before the player is declared ready,"
                        + " which is the order a real client uses");

        // Respawning is a handshake: a backend that says it is ready holds the player until the
        // client says the same, which reads from this side as a player frozen where they spawned.
        RespawnPacket respawn = new RespawnPacket();
        respawn.setState(RespawnPacket.State.SERVER_READY);
        respawn.setPosition(org.cloudburstmc.math.vector.Vector3f.from(1F, 65F, 2F));
        respawn.setRuntimeEntityId(77L);
        check(handshake.handle(respawn), "a backend respawn is consumed");
        RespawnPacket answered = (RespawnPacket) captured.get(7);
        equal(RespawnPacket.State.CLIENT_READY, answered.getState(), "and answered as ready");
        equal(77L, answered.getRuntimeEntityId(), "naming the backend runtime entity");
        equal(org.cloudburstmc.math.vector.Vector3f.from(1F, 65F, 2F), answered.getPosition(),
                "at the position the backend named");

        RespawnPacket searching = new RespawnPacket();
        searching.setState(RespawnPacket.State.SERVER_SEARCHING);
        check(handshake.handle(searching), "a backend still searching is consumed");
        equal(8, captured.size(), "and not answered, because it is not ready yet");

        handshake.sendInput(10.5, 64, -3.25, 90, 10, true, false, null);
        PlayerAuthInputPacket input = (PlayerAuthInputPacket) captured.get(8);
        equal(10.5F, input.getPosition().getX(), "input carries the position");
        equal(1L, input.getTick(), "input ticks start at one");
        check(input.getInputData().contains(PlayerAuthInputData.BLOCK_BREAKING_DELAY_ENABLED),
                "and the flags a real client sets on every tick");

        // Half a block further along Z, which facing west (yaw 90) is a step to the player's left.
        handshake.sendInput(10.5, 64, -2.75, 90, 10, true, false, null);
        PlayerAuthInputPacket moved = (PlayerAuthInputPacket) captured.get(9);
        equal(2L, moved.getTick(), "input ticks advance");
        check(Math.abs(moved.getDelta().getZ() - 0.5F) < 1e-4F,
                "the input carries the tick's own movement, which is what the backend simulates from");
        check(moved.getInputData().contains(PlayerAuthInputData.LEFT), "and the key that produced it");
        check(moved.getRawMoveVector().getX() > 0.9F, "with the raw move axis to match");
        // Read off a real client's own input rather than chosen: a keyboard client leaves the
        // analogue stick alone, repeats its rotation, and reports where it is looking as a unit
        // vector - movement is resolved against the camera, and a camera pointing nowhere carries a
        // player nowhere.
        equal(Vector2f.ZERO, moved.getAnalogMoveVector(), "a keyboard client holds no analogue stick");
        equal(Vector2f.from(10F, 90F), moved.getInteractRotation(), "the rotation is repeated");

        // A backend's correction names the tick it is answering about, and that tick is seconds old.
        // What the player did since it has to be replayed on top of the answer, or a player who is
        // simply walking is corrected backwards, walks forward, and is corrected again - which is
        // what a correction that "re-applies the movement and corrects it again" is.
        equal(Vector3f.from(10.5F, 64F, -3.25F), handshake.reportedPositionAt(1L),
                "the position reported on a tick is remembered, so a correction can be measured"
                        + " against the tick it names rather than against where the player is now");
        equal(Vector3f.from(10.5F, 64F, -2.75F), handshake.reportedPositionAt(2L), "and the next");
        check(handshake.reportedPositionAt(0L) == null, "ticks run from one");
        check(handshake.reportedPositionAt(9_999L) == null, "a tick never sent is not invented");
        handshake.settle();
        check(handshake.reportedPositionAt(2L) == null, "a tick from before a teleport is not measured against");
        check(Math.abs(moved.getCameraOrientation().length() - 1F) < 1e-4F,
                "and the camera orientation is a unit vector, not nothing");
        check(moved.getCameraOrientation().getX() < -0.9F,
                "pointing west, which is where yaw 90 looks");

        // Every codec a backend can be reached on, not only the one this side declares: a packet
        // built here crosses to a 1.26.50 backend as the same object, and it is that backend's codec
        // that writes it. A field 2193 made mandatory and this side leaves null fails there alone.
        for (CanonicalProtocol protocol : List.of(
                CanonicalProtocol.V1_26_40, CanonicalProtocol.V1_26_45, CanonicalProtocol.V1_26_50)) {
            BedrockCodec codec = protocol.codec();
            BedrockCodecHelper helper = codec.createHelper();
            for (BedrockPacket packet : captured) {
                ByteBuf buffer = Unpooled.buffer();
                try {
                    codec.tryEncode(helper, buffer, packet);
                    check(buffer.readableBytes() >= 0, "encoded " + packet.getClass().getSimpleName()
                            + " for protocol " + protocol.protocolVersion());
                } finally {
                    buffer.release();
                }
            }
        }
    }

    /**
     * Bedrock's Education Edition blocks, which the generated mapping has no Java block for.
     *
     * <p>The ids are ones PowerNukkitX's SkyGen really sent on 2026-09-26, each named by hashing
     * every state in Mojang's own 1.26.50 block list: its border walls and its allow and deny blocks
     * all arrived as air, and a Java player saw through the walls and walked into them.
     */
    /** RGBA of a w x h image with one pixel set, the rest transparent. */
    private static byte[] rgbaWith(int width, int height, int x, int y, int argb) {
        byte[] rgba = new byte[width * height * 4];
        int at = (y * width + x) * 4;
        rgba[at] = (byte) (argb >> 16);
        rgba[at + 1] = (byte) (argb >> 8);
        rgba[at + 2] = (byte) argb;
        rgba[at + 3] = (byte) (argb >>> 24);
        return rgba;
    }

    private void bedrockSkinConversion() throws Exception {
        String classic = "{\"geometry\":{\"default\":\"geometry.humanoid.custom\"}}";
        // A classic skin is already Java's layout: the face's first pixel stays where it is.
        BedrockSkinConverter.JavaSkin plain = BedrockSkinConverter.convert(64, 64,
                rgbaWith(64, 64, 8, 8, 0xFF112233), classic, "", "wide").orElseThrow();
        equal(0xFF112233, plain.argb()[8 * 64 + 8], "a classic skin keeps its face");
        check(!plain.slim(), "and its wide arms");
        // Twice the size: every pixel of the 64x64 layout is one 2x2 block.
        BedrockSkinConverter.JavaSkin big = BedrockSkinConverter.convert(128, 128,
                rgbaWith(128, 128, 16, 16, 0xFF445566), classic, "", "slim").orElseThrow();
        equal(0xFF445566, big.argb()[8 * 64 + 8], "a 128x128 skin is brought down to 64x64");
        check(big.slim(), "slim arms stay slim");
        // A 64x32 legacy skin grows its lower half.
        check(BedrockSkinConverter.convert(64, 32, new byte[64 * 32 * 4], classic, "", "wide").isPresent(),
                "a legacy skin converts");

        // A persona-style geometry that puts the head somewhere else on a 128x64 texture: its front
        // face (box UV at 64,0, a cube of 8) starts at 64+8, 0+8.
        String geometry = "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":"
                + "{\"identifier\":\"geometry.persona_test\",\"texture_width\":128,\"texture_height\":64},"
                + "\"bones\":[{\"name\":\"head\",\"cubes\":[{\"size\":[8,8,8],\"uv\":[64,0]}]},"
                + "{\"name\":\"body\",\"cubes\":[{\"size\":[8,12,4],\"uv\":{\"north\":{\"uv\":[100,40],"
                + "\"uv_size\":[8,12]}}}]},"
                + "{\"name\":\"rightArm\",\"cubes\":[{\"size\":[3,12,4],\"uv\":[40,16]}]},"
                + "{\"name\":\"wings\",\"cubes\":[{\"size\":[20,20,1],\"uv\":[0,0]}]}]}]}";
        String patch = "{\"geometry\":{\"default\":\"geometry.persona_test\"}}";
        byte[] texture = rgbaWith(128, 64, 72, 8, 0xFF778899);
        int body = (40 * 128 + 100) * 4;
        texture[body] = 0x10;
        texture[body + 1] = 0x20;
        texture[body + 2] = 0x30;
        texture[body + 3] = (byte) 0xFF;
        BedrockSkinConverter.JavaSkin persona = BedrockSkinConverter.convert(128, 64, texture, patch,
                geometry, "wide").orElseThrow();
        equal(0xFF778899, persona.argb()[8 * 64 + 8], "the head's front face lands on Java's head front");
        // Java's body front face is at (16+4, 16+4); a per-face UV feeds it.
        equal(0xFF102030, persona.argb()[20 * 64 + 20], "a per-face UV lands on the body front");
        check(persona.slim(), "a three-wide arm makes the skin slim");
        check(BedrockSkinConverter.convert(64, 64, new byte[10], classic, "", "wide").isEmpty(),
                "pixels that do not fill the image are no skin");
        check(BedrockSkinConverter.convert(128, 64, texture, patch,
                        geometry.replace("\"name\":\"head\"", "\"name\":\"hair\""), "wide").isEmpty(),
                "a geometry with no head is not guessed at");
        // A persona: every body bone is there and has no cubes - only a worn item does.
        String personaGeometry = "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":"
                + "{\"identifier\":\"geometry.persona_x\",\"texture_width\":256,\"texture_height\":256},"
                + "\"bones\":[{\"name\":\"head\"},{\"name\":\"body\"},{\"name\":\"rightArm\"},"
                + "{\"name\":\"helmet\",\"cubes\":[{\"size\":[10,8,7],\"uv\":[1,1]}]}]}]}";
        check(BedrockSkinConverter.convert(256, 256, new byte[256 * 256 * 4],
                        "{\"geometry\":{\"default\":\"geometry.persona_x\"}}", personaGeometry, "wide").isEmpty(),
                "a persona, whose body is not on the wire, is left to someone who rendered it");
    }

    private void javaSkins() throws Exception {
        // A legacy 64x32 skin grows the left limbs as mirrors of the right ones, as Java draws it.
        int[] argb = new int[64 * 64];
        argb[20 * 64 + 0] = 0xFF112233;   // right leg, outer side, top-left pixel
        argb[20 * 64 + 40] = 0xFF445566;  // right arm, outer side, top-left pixel
        argb[64 * 40] = 0xFFFFFFFF;       // lower half, which a legacy image does not have
        JavaSkinPixels.expandLegacy(argb);
        // {0,20 -> +24,+32, 4 wide, mirrored}: x 0 lands at 24 + 3.
        equal(0xFF112233, argb[52 * 64 + 27], "the right leg's outside becomes the left leg's, mirrored");
        // {40,20 -> +0,+32, 4 wide, mirrored}: x 40 lands at 40 + 3.
        equal(0xFF445566, argb[52 * 64 + 43], "the right arm's outside becomes the left arm's, mirrored");
        equal(0, argb[64 * 40], "what was below the legacy image is cleared first");

        // A skin reaches Bedrock as straight RGBA, and a slim one says so.
        java.awt.image.BufferedImage image =
                new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        image.setRGB(8, 8, 0xFF10_2030);
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", png);
        org.endstone.proxy.frontend.FrontendSkin skin = JavaSkinPixels.decode(png.toByteArray(), true).orElseThrow();
        byte[] rgba = skin.rgba();
        int at = (8 * 64 + 8) * 4;
        equal(0x10, rgba[at] & 0xFF, "red");
        equal(0x20, rgba[at + 1] & 0xFF, "green");
        equal(0x30, rgba[at + 2] & 0xFF, "blue");
        equal(0xFF, rgba[at + 3] & 0xFF, "alpha");
        check(skin.slim(), "a slim skin stays slim");
        check(JavaSkinPixels.decode(new byte[] {1, 2, 3}, false).isEmpty(), "what is not a PNG is no skin");

        // Signed skins are lent to the other Java sessions, and a reconnect is not undone by the old
        // session's close.
        String player = "_Alex" + System.nanoTime() % 1000;
        List<org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty> first = List.of(
                new org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty("textures", "a", "sig-a"));
        List<org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty> second = List.of(
                new org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty("textures", "b", "sig-b"));
        JavaProfileSkins.register(player, first);
        equal(first, JavaProfileSkins.of(player), "a joined Java player's skin is held");
        JavaProfileSkins.register(player, second);
        JavaProfileSkins.unregister(player, first);
        equal(second, JavaProfileSkins.of(player), "the older session leaving keeps the newer skin");
        JavaProfileSkins.unregister(player, second);
        check(JavaProfileSkins.of(player).isEmpty(), "and the last one leaving takes it");
        JavaProfileSkins.register(player, List.of(
                new org.endstone.endlinkjava.protocol.latest.Java776Packets.ProfileProperty("textures", "c", null)));
        check(JavaProfileSkins.of(player).isEmpty(), "an unsigned skin is never lent: no Java client would draw it");

        JavaProfileSkins.register(player, first);
        BedrockTabList roster = new BedrockTabList();
        TabListEntry entry = roster.ensureListed(UUID.randomUUID(), player);
        equal(first, entry.properties(), "the tab entry of a Java player carries their signed skin");
        JavaProfileSkins.unregister(player, first);
        check(new BedrockTabList().ensureListed(UUID.randomUUID(), "Steve").properties().isEmpty(),
                "a Bedrock player's carries none");
    }

    private void mobEffects() throws Exception {
        equal(0, BedrockMobEffects.javaId(1), "speed");
        equal(7, BedrockMobEffects.javaId(8), "jump boost");
        equal(15, BedrockMobEffects.javaId(16), "night vision");
        equal(24, BedrockMobEffects.javaId(24), "levitation");
        equal(27, BedrockMobEffects.javaId(27), "slow falling");
        equal(32, BedrockMobEffects.javaId(30), "darkness");
        equal(34, BedrockMobEffects.javaId(36), "raid omen, which the two registries order apart");
        equal(39, BedrockMobEffects.javaId(37), "breath of the nautilus");
        equal(18, BedrockMobEffects.javaId(25), "fatal poison is drawn as poison");
        equal(-1, BedrockMobEffects.javaId(0), "no effect has id 0");
        equal(-1, BedrockMobEffects.javaId(38), "an id past the registry");

        BedrockMobEffects effects = new BedrockMobEffects();
        long now = System.nanoTime();
        check(effects.give(19, 0, 200, false, true, now) != null, "poison is held");
        check(effects.give(25, 1, 100, false, true, now) != null, "and fatal poison beside it");
        BedrockMobEffects.Active left = effects.take(25);
        check(left != null && left.javaId() == 18 && left.amplifier() == 0,
                "taking fatal poison leaves poison showing, not neither");
        check(effects.take(19) == null, "taking the last poison takes the Java effect too");
        check(effects.movementModifiers(false).isEmpty(), "no effect, no sprint: nothing on speed");

        effects.give(1, 1, -1, false, true, now);
        effects.give(2, 0, 100, false, true, now);
        List<org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.AttributeModifier> modifiers =
                effects.movementModifiers(true);
        equal(3, modifiers.size(), "sprint, speed and slowness");
        equal("minecraft:sprinting", modifiers.get(0).id(),
                "the client's own sprint is restated, or the packet takes it away");
        check(Math.abs(modifiers.get(1).amount() - 0.4) < 1e-9, "speed II is +40%");
        check(Math.abs(modifiers.get(2).amount() + 0.15) < 1e-9, "slowness I is -15%");
        equal(-1, effects.all().get(0).remainingTicks(now + 10_000_000_000L),
                "an effect that does not run out still does not");
        equal(0, effects.all().get(1).remainingTicks(now + 10_000_000_000L),
                "a 100-tick effect is spent after ten seconds");
        effects.clear();
        check(effects.isEmpty(), "a death or a new backend forgets them");
    }

    private void educationBlocks() throws Exception {
        org.endstone.endlinkjava.protocol.latest.Java776Facts facts =
                org.endstone.endlinkjava.protocol.latest.Java776Facts.load();
        BedrockEducationBlocks blocks = BedrockEducationBlocks.from(facts);
        // border_block, every side tall, on a post.
        equal(facts.borderWallState(2, 2, 2, 2, true), blocks.javaState(-1944462863),
                "a border wall with every side tall is the same wall on Java");
        // border_block, north and south tall, no post: a straight run.
        equal(facts.borderWallState(0, 2, 2, 0, false), blocks.javaState(-382423158),
                "a straight run of border wall is a straight run of wall");
        equal(facts.blockStateId("minecraft:lime_concrete").getAsInt(), blocks.javaState(846081725),
                "allow is a solid lime block");
        equal(facts.blockStateId("minecraft:red_concrete").getAsInt(), blocks.javaState(-1519603689),
                "deny is a solid red block");
        equal(BedrockBlockMapping.UNMAPPED, blocks.javaState(12345),
                "and nothing else is claimed");
    }

    private static int hangingSign(
            BedrockBlockMapping mapping, String wood, int attached, int facing, int ground, int hanging) {
        return mapping.javaStateForNetworkId(BedrockBlockHash.of("minecraft:" + wood + "_hanging_sign",
                java.util.Map.of("attached_bit", (byte) attached, "facing_direction", facing,
                        "ground_sign_direction", ground, "hanging", (byte) hanging)));
    }

    private void bedrockBlockMapping() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        check(mapping.size() > 10_000, "the Bedrock palette is loaded: " + mapping.size());
        java.util.function.IntFunction<Integer> hanging = facing -> mapping.javaStateForNetworkId(
                BedrockBlockHash.of("minecraft:oak_hanging_sign", java.util.Map.of(
                        "attached_bit", (byte) 0, "facing_direction", facing,
                        "ground_sign_direction", 0, "hanging", (byte) 1)));
        check(!hanging.apply(2).equals(hanging.apply(3)), "a hanging sign turns with its facing");
        check(!hanging.apply(2).equals(hanging.apply(4)), "a hanging sign turns a quarter with its facing");
        check(hanging.apply(5) - hanging.apply(3) == 24,
                "south and east differ by three quarter turns of the sign");
        java.util.Map<String, int[]> northAndWall = java.util.Map.ofEntries(
                java.util.Map.entry("oak", new int[] {5940, 6676}),
                java.util.Map.entry("spruce", new int[] {6004, 6684}),
                java.util.Map.entry("birch", new int[] {6068, 6692}),
                java.util.Map.entry("acacia", new int[] {6132, 6700}),
                java.util.Map.entry("cherry", new int[] {6196, 6708}),
                java.util.Map.entry("jungle", new int[] {6260, 6716}),
                java.util.Map.entry("dark_oak", new int[] {6324, 6724}),
                java.util.Map.entry("pale_oak", new int[] {6388, 6732}),
                java.util.Map.entry("crimson", new int[] {6452, 6748}),
                java.util.Map.entry("warped", new int[] {6516, 6756}),
                java.util.Map.entry("mangrove", new int[] {6580, 6740}),
                java.util.Map.entry("bamboo", new int[] {6644, 6764}));
        for (String wood : northAndWall.keySet()) {
            int ceiling = northAndWall.get(wood)[0];
            int wall = northAndWall.get(wood)[1];
            int[] turns = {0, 0, 8, 0, 4, 12};
            int[] sides = {0, 0, 0, 2, 4, 6};
            for (int facing = 2; facing <= 5; facing++) {
                equal(ceiling + turns[facing] * 2, hangingSign(mapping, wood, 0, facing, 0, 1),
                        wood + " under a block, facing " + facing);
                equal(wall + sides[facing], hangingSign(mapping, wood, 0, facing, 0, 0),
                        wood + " on the side of a block, facing " + facing);
            }
            for (int ground = 0; ground < 16; ground++) {
                int state = hangingSign(mapping, wood, 1, 2, ground, 1);
                equal(ceiling - 32 + ground * 2, state,
                        wood + " on a chain, turned " + ground);
            }
        }

        int mapped = 0;
        for (int index = 0; index < mapping.size(); index++) {
            if (mapping.javaStateForPaletteIndex(index) != BedrockBlockMapping.UNMAPPED) {
                mapped++;
            }
        }
        check(mapped > mapping.size() / 2,
                "most of the Bedrock palette resolves to Java: " + mapped + " of " + mapping.size());

        equal(BedrockBlockMapping.UNMAPPED, mapping.javaStateForPaletteIndex(-1),
                "a negative palette index resolves to nothing");
        equal(BedrockBlockMapping.UNMAPPED, mapping.javaStateForPaletteIndex(mapping.size()),
                "an out-of-range palette index resolves to nothing");
        equal(BedrockBlockMapping.UNMAPPED, mapping.javaStateForNetworkId(1),
                "an unknown network id resolves to nothing rather than a wrong block");
    }

    /**
     * The rule that turns a block state into the runtime id a backend's chunks carry.
     *
     * <p>Three things, and the third is the one that matters.
     *
     * <p>{@code FNV-1a} against its own published vectors, so a broken hash fails here rather than
     * as an empty plaza. The sort, because two servers may declare the same states in different
     * orders and a chunk from either has to resolve. And then the rule itself, against an oracle
     * that was already in this repository: the shipped Bedrock palette carries a network id for
     * every vanilla state, so hashing a vanilla state's name and states and finding the answer
     * <em>in that palette</em> is what says this computes what the game computes. Every name here is
     * a vanilla block's and every id is the palette's own; nothing is a value copied from anywhere.
     */
    private void bedrockBlockHash() throws Exception {
        equal(0x811c9dc5, BedrockBlockHash.fnv1a(new byte[0]),
                "FNV-1a of nothing is its own offset basis");
        equal(0xe40c292c, BedrockBlockHash.fnv1a("a".getBytes(StandardCharsets.US_ASCII)),
                "FNV-1a of \"a\"");
        equal(0xbf9cf968, BedrockBlockHash.fnv1a("foobar".getBytes(StandardCharsets.US_ASCII)),
                "FNV-1a of \"foobar\"");

        Map<String, Object> declared = new LinkedHashMap<>();
        declared.put("zebra", 1);
        declared.put("alpha", 0);
        Map<String, Object> reversed = new LinkedHashMap<>();
        reversed.put("alpha", 0);
        reversed.put("zebra", 1);
        equal(BedrockBlockHash.of("example:block", declared),
                BedrockBlockHash.of("example:block", reversed),
                "the states are sorted, so the order they were declared in cannot matter");
        check(BedrockBlockHash.of("example:block", declared)
                        != BedrockBlockHash.of("example:block", Map.of("alpha", 0, "zebra", 2)),
                "a different state value is a different id");
        check(BedrockBlockHash.of("example:block", Map.of())
                        != BedrockBlockHash.of("example:other", Map.of()),
                "a different identifier is a different id");
        expectThrows(IllegalArgumentException.class,
                () -> BedrockBlockHash.of("example:block", Map.of("bad", 1.5D)),
                "a value no block state can hold is refused rather than hashed");

        // Vanilla states, hashed here and looked for in the palette this build already ships. An id
        // the palette does not carry would mean the rule is wrong; it carries every one of these.
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        List<String> stateless = List.of(
                "minecraft:air", "minecraft:stone", "minecraft:glass", "minecraft:obsidian",
                "minecraft:bookshelf", "minecraft:glowstone", "minecraft:netherrack",
                "minecraft:end_stone", "minecraft:emerald_block", "minecraft:gold_block",
                "minecraft:diamond_block", "minecraft:iron_block", "minecraft:clay",
                "minecraft:crafting_table", "minecraft:mossy_cobblestone", "minecraft:soul_sand",
                "minecraft:packed_ice", "minecraft:slime", "minecraft:beacon");
        for (String block : stateless) {
            check(mapping.hasNetworkId(BedrockBlockHash.of(block, Map.of())),
                    "the palette carries the id computed for " + block);
        }
        // One with a state in it, both ways, which is what says a flag is written as a byte.
        check(mapping.hasNetworkId(
                        BedrockBlockHash.of("minecraft:bedrock", Map.of("infiniburn_bit", false))),
                "the palette carries minecraft:bedrock with its flag clear");
        check(mapping.hasNetworkId(
                        BedrockBlockHash.of("minecraft:bedrock", Map.of("infiniburn_bit", true))),
                "the palette carries minecraft:bedrock with its flag set");
        check(!mapping.hasNetworkId(
                        BedrockBlockHash.of("endlinkjava:a name no edition has", Map.of())),
                "and a name no edition has is not in it");
    }

    /**
     * A backend's own block declarations, expanded into the ids its chunks will carry.
     *
     * <p>The declaration built here has the shape Start Game sends - a list of state definitions,
     * each a name and the values it allows - and the check is that every combination of them comes
     * back under the id {@link BedrockBlockHash} gives it. That join is the whole of how a chunk full
     * of a server's own blocks stops being a chunk full of air.
     */
    private void bedrockCustomBlockDeclarations() throws Exception {
        NbtMap facingState = NbtMap.builder()
                .putString("name", "example:facing")
                .putList("enum", NbtType.INT, List.of(0, 1, 2, 3))
                .build();
        NbtMap litState = NbtMap.builder()
                .putString("name", "example:lit")
                .putList("enum", NbtType.BYTE, List.of((byte) 0, (byte) 1))
                .build();
        NbtMap properties = NbtMap.builder()
                .putList("properties", NbtType.COMPOUND, List.of(facingState, litState))
                .build();
        BedrockCustomBlocks learned = BedrockCustomBlocks.learn(List.of(
                new BlockPropertyData("example:beam", properties),
                new BlockPropertyData("example:rubble", NbtMap.EMPTY)));

        equal(2, learned.declared(), "both declarations were read");
        equal(0, learned.skipped(), "neither was skipped");
        equal(9, learned.stateCount(), "four facings times two lit states, and one stateless block");

        for (int facing = 0; facing < 4; facing++) {
            for (int lit = 0; lit < 2; lit++) {
                Map<String, Object> states = new LinkedHashMap<>();
                states.put("example:facing", facing);
                states.put("example:lit", (byte) lit);
                BedrockCustomBlocks.CustomBlock found =
                        learned.byRuntimeId(BedrockBlockHash.of("example:beam", states));
                check(found != null, "the beam is found by the id its chunk would carry: " + states);
                equal("example:beam", found.identifier(), "and named as the backend named it");
                equal(states, found.states(), "and carrying the state it was expanded for");
            }
        }
        BedrockCustomBlocks.CustomBlock rubble =
                learned.byRuntimeId(BedrockBlockHash.of("example:rubble", Map.of()));
        check(rubble != null, "a block with no states of its own is one state, not none");
        equal("example:rubble", rubble.describe(), "and it describes itself by its name alone");
        equal("example:beam[example:facing=1,example:lit=0]",
                learned.byRuntimeId(BedrockBlockHash.of("example:beam",
                        Map.of("example:facing", 1, "example:lit", (byte) 0))).describe(),
                "a state describes itself in the form a mapping file keys on");

        check(learned.byRuntimeId(BedrockBlockHash.of("example:beam", Map.of())) == null,
                "a combination the backend never declared is not answered for");
        check(BedrockCustomBlocks.learn(List.of()).isEmpty(),
                "a backend that declares nothing leaves nothing");
        check(BedrockCustomBlocks.learn(null).isEmpty(),
                "and neither does one that declares null");

        // A declaration in a shape this does not know costs that block and nothing else.
        BedrockCustomBlocks broken = BedrockCustomBlocks.learn(List.of(
                new BlockPropertyData("example:strange",
                        NbtMap.builder().putString("properties", "not a list").build()),
                new BlockPropertyData("example:plain", NbtMap.EMPTY)));
        equal(1, broken.skipped(), "the unreadable declaration is counted");
        check(!broken.notes().isEmpty(), "and what was wrong with it is kept for the log");
        check(broken.byRuntimeId(BedrockBlockHash.of("example:plain", Map.of())) != null,
                "the readable one beside it is still expanded");
    }


    /**
     * A name tag of several lines, which Java cannot draw and this side stands up instead.
     *
     * <p>Java's name tag is one line and cannot be made into more: its renderer never splits, so a
     * line break arrives at the font as a character it has no glyph for and is drawn as the small
     * box a missing glyph is drawn as. No resource pack changes that - a pack supplies glyphs and
     * where a line ends is layout. So a backend that writes three lines gets three entities, one
     * per line, a name tag's height apart.
     *
     * <p>What is asserted here is the bookkeeping, which is where this can go wrong quietly: the
     * extra ids come out of the same counter every entity's does and so cannot collide, they are
     * remembered on the entity that owns them, they are handed back when a later packet makes the
     * name shorter, and a removal takes every one of them with the body.
     */
    private void bedrockNameLines() throws Exception {
        BedrockEntityTracker tracker = new BedrockEntityTracker(1);
        BedrockEntityTracker.Tracked tracked = tracker.spawn(
                20L, 30L, java.util.UUID.randomUUID(), 1, 64, 2, 0F, 0F, 0F, 5,
                "minecraft:armor_stand");
        check(tracked != null, "the entity is tracked");
        equal(2, tracked.entityId(), "and takes the first id after the player's own");
        equal(0, tracked.nameLines().length, "a fresh entity stands no extra lines");

        int first = tracker.allocateEntityId();
        int second = tracker.allocateEntityId();
        check(first > tracked.entityId() && second > first,
                "extra lines take ids from the same counter, so they cannot collide with an entity");
        tracked.setNameLines(new int[] {first, second});
        equal(2, tracked.nameLines().length, "and the entity remembers the ones it stands");

        BedrockEntityTracker.Tracked other = tracker.spawn(
                21L, 31L, java.util.UUID.randomUUID(), 1, 64, 2, 0F, 0F, 0F, 5,
                "minecraft:armor_stand");
        check(other.entityId() != first && other.entityId() != second,
                "and the next entity does not reuse one of them");

        // A removal hands back what it forgot, so every line above the body goes with it.
        BedrockEntityTracker.Tracked removed = tracker.remove(30L);
        check(removed == tracked, "removing by unique id hands back the entity it forgot");
        equal(2, removed.nameLines().length, "with the lines it was standing");
        check(tracker.remove(30L) == null, "and forgetting it twice answers nothing");
        check(tracker.byRuntimeId(20L) == null, "it is gone from the runtime index too");

        // The line count follows the name: a shorter one gives its extra entities back.
        other.setNameLines(new int[] {tracker.allocateEntityId()});
        equal(1, other.nameLines().length, "a one-line-shorter name stands one fewer");
        other.setNameLines(BedrockEntityTracker.NO_NAME_LINES);
        equal(0, other.nameLines().length, "and a single-line name stands none at all");
        other.setNameLines(null);
        equal(0, other.nameLines().length, "which is also what nothing at all means");
    }

    /**
     * What a Bedrock entity looks like, carried across rather than interpreted.
     *
     * <p>This reads and it does not decide. An earlier version took a small bounding box to mean
     * "this is floating text rather than a thing" and drew the words with no body under them; that
     * was an inference about meaning taken off one server's habits, and it is gone. What is asserted
     * here is that every field the backend declares comes out the other side as the Java field that
     * says the same thing, and that a packet mentioning one of them does not read as one that
     * cleared the rest.
     */
    private void bedrockEntityAppearanceTranslation() throws Exception {
        EntityDataMap hologram = new EntityDataMap();
        hologram.putType(EntityDataTypes.NAME, "Welcome");
        hologram.putType(EntityDataTypes.WIDTH, 0.01F);
        hologram.putType(EntityDataTypes.HEIGHT, 0.01F);
        hologram.setFlag(EntityFlag.ALWAYS_SHOW_NAME, true);
        BedrockEntityAppearance text = BedrockEntityAppearance.read(hologram);
        equal("Welcome", text.name(), "the name is carried");
        equal(0.01F, text.width(), "and so is the box the backend declared");
        equal(Boolean.TRUE, text.wantsNameShown(),
                "a backend that says the name always shows gets a visible Java name tag, because"
                        + " that is what its own player sees");
        equal(0, text.javaSharedFlags(),
                "and nothing is raised that the backend did not raise - a hologram this backend"
                        + " never called invisible is not made invisible here");

        EntityDataMap npc = new EntityDataMap();
        npc.putType(EntityDataTypes.NAME, "Shop");
        npc.putType(EntityDataTypes.SCALE, 1.5F);
        npc.putType(EntityDataTypes.WIDTH, 0.6F);
        npc.putType(EntityDataTypes.HEIGHT, 1.8F);
        npc.setFlag(EntityFlag.HAS_GRAVITY, true);
        BedrockEntityAppearance visible = BedrockEntityAppearance.read(npc);
        check(visible.hasName(), "a named entity has a name");
        equal(1.5F, visible.scale(), "and the size the backend asked for");
        check(visible.wantsNameShown() == null,
                "a backend that names an entity and says nothing about showing it is not answered"
                        + " either way, so Java's own default stands and the tag hides until it is"
                        + " looked at - which is what its own player sees");
        equal(Boolean.FALSE, visible.javaNoGravity(), "and an entity that falls is told it falls");

        EntityDataMap lookedAt = new EntityDataMap();
        lookedAt.putType(EntityDataTypes.NAME, "Sell Prices");
        lookedAt.setFlag(EntityFlag.CAN_SHOW_NAME, true);
        equal(Boolean.FALSE, BedrockEntityAppearance.read(lookedAt).wantsNameShown(),
                "and a name the backend only allows is hidden until it is looked at, which is"
                        + " what the Bedrock client does with it");

        EntityDataMap floating = new EntityDataMap();
        floating.setFlag(EntityFlag.HAS_GRAVITY, false);
        equal(Boolean.TRUE, BedrockEntityAppearance.read(floating).javaNoGravity(),
                "and one that does not is told that instead");

        EntityDataMap quiet = new EntityDataMap();
        quiet.putType(EntityDataTypes.NAME, "Marker");
        quiet.setFlag(EntityFlag.CAN_SHOW_NAME, false);
        equal(Boolean.FALSE, BedrockEntityAppearance.read(quiet).wantsNameShown(),
                "and a backend that says outright the name is not to be shown is answered with a"
                        + " hidden one rather than left to a default");

        // The shape every stand-in on this backend arrives in: allowed to show a name, and given
        // an empty one. Java has no visible tag with nothing in it - told to show a name it does
        // not have, it draws the entity's TYPE - so a plaza came out under forty labels all
        // reading "Armor Stand" where Bedrock draws nothing at all.
        EntityDataMap unnamed = new EntityDataMap();
        unnamed.putType(EntityDataTypes.NAME, "");
        unnamed.setFlag(EntityFlag.CAN_SHOW_NAME, true);
        BedrockEntityAppearance blank = BedrockEntityAppearance.read(unnamed);
        check(blank.nameSet(), "an empty name is still a name the backend spoke about");
        check(!blank.hasName(), "but it is not one there is a tag to draw");
        equal(Boolean.FALSE, blank.wantsNameShown(),
                "so the tag is hidden however loudly the backend says it may be shown, because a"
                        + " visible one would be the entity's type rather than its name");

        EntityDataMap nameless = new EntityDataMap();
        nameless.setFlag(EntityFlag.HAS_GRAVITY, true);
        check(BedrockEntityAppearance.read(nameless).wantsNameShown() == null,
                "and a packet that says nothing about a name says nothing about its tag either");

        EntityDataMap invisible = new EntityDataMap();
        invisible.setFlag(EntityFlag.INVISIBLE, true);
        equal(0x20, BedrockEntityAppearance.read(invisible).javaSharedFlags(),
                "a backend that does call an entity invisible is answered with Java's own bit");

        EntityDataMap burning = new EntityDataMap();
        burning.setFlag(EntityFlag.ON_FIRE, true);
        burning.setFlag(EntityFlag.SNEAKING, true);
        equal(0x03, BedrockEntityAppearance.read(burning).javaSharedFlags(),
                "on fire and crouching are the first two Java flags");

        // A delta that mentions one field must not be read as one that cleared everything else.
        BedrockEntityAppearance merged = visible.merge(BedrockEntityAppearance.read(burning));
        equal("Shop", merged.name(), "a flag update does not take the name away");
        equal(1.5F, merged.scale(), "nor the scale");
        equal(0x03, merged.javaSharedFlags(), "and the flags it did carry are applied");
        equal(Boolean.FALSE, merged.javaNoGravity(), "nor what the backend said about gravity");

        check(BedrockEntityAppearance.read(new EntityDataMap()).isNothing(),
                "a map with nothing in it says nothing");
        check(BedrockEntityAppearance.read(null).isNothing(),
                "and neither does no map at all");
        check(!text.merge(BedrockEntityAppearance.NOTHING).isNothing(),
                "merging nothing into something leaves the something");
    }

    /**
     * An item's own name and lore, which is what tells one placeholder from another.
     *
     * <p>Both are in the Bedrock item's NBT and neither was read, so a backend's coin and its key
     * were the same blank object - and so was a compass a server had renamed.
     */
    private void bedrockItemNamesAndLore() throws Exception {
        Java776Facts facts = Java776Facts.load();
        BedrockInventory inventory = new BedrockInventory(facts);
        ItemDefinition compass = new SimpleItemDefinition("minecraft:compass", 1, false);
        NbtMap named = NbtMap.builder()
                .putCompound("display", NbtMap.builder()
                        .putString("Name", "§bServer Selector")
                        .putList("Lore", NbtType.STRING, List.of("Right click", "to choose"))
                        .build())
                .build();
        ItemStack translated = inventory.translate(
                ItemData.builder().definition(compass).count(1).tag(named).build()).orElseThrow();
        equal(facts.itemId("minecraft:compass").getAsInt(), translated.itemId(),
                "a compass is still a compass");
        check(translated.customName() != null, "and it carries the name the backend gave it");
        equal(2, translated.lore().size(), "and both lines of its lore");

        // An item no Java item answers for is drawn rather than dropped.
        ItemDefinition coin = new SimpleItemDefinition("example:coin", 2, true);
        check(inventory.translate(ItemData.builder().definition(coin).count(3).build()).isEmpty(),
                "an item with no Java counterpart is not given one, because a recipe reasons on this");
        ItemStack placeholder = inventory.translateForDisplay(
                ItemData.builder().definition(coin).count(3).build()).orElseThrow();
        equal(facts.itemId(EndlinkJavaContent.DEFAULT_ITEM).getAsInt(), placeholder.itemId(),
                "an item with no Java counterpart is drawn as the placeholder");
        equal(3, placeholder.count(), "carrying the count the backend sent");
        check(placeholder.customName() != null,
                "and named, because an unnamed placeholder is a blank square");
        check(inventory.placeholderItems().contains("example:coin"),
                "and the identifier is remembered for the log");

        check(inventory.translate(ItemData.builder()
                        .definition(new SimpleItemDefinition("minecraft:air", 0, false))
                        .count(1)
                        .build()).isEmpty(),
                "air is still nothing");
    }

    /**
     * The enchantments on an item, which are a list in Bedrock's NBT and a component on Java.
     *
     * <p>Every Java name in the measured table has to be an enchantment this build's own registry
     * carries, because the number written on the wire is a position in the list this side sends the
     * client at join - a name the catalog does not have has no such position, and an item would
     * quietly lose the enchantment it really has.
     */
    private void bedrockItemEnchantments() throws Exception {
        Java776Facts facts = Java776Facts.load();
        BedrockInventory inventory = new BedrockInventory(facts);

        // Every measured line resolves to an enchantment this build really has.
        for (int bedrockId = 0; bedrockId <= LAST_MEASURED_BEDROCK_ENCHANTMENT; bedrockId++) {
            String name = BedrockEnchantments.javaName(bedrockId);
            check(name != null, "Bedrock enchantment " + bedrockId + " has a Java name");
            check(facts.enchantmentId(name).isPresent(),
                    name + " is an enchantment this build's registry carries");
        }
        check(BedrockEnchantments.javaName(LAST_MEASURED_BEDROCK_ENCHANTMENT + 1) == null,
                "and nothing past the measured range is claimed");

        // Two on one sword, read out of the NBT the backend really sends.
        ItemDefinition sword = new SimpleItemDefinition("minecraft:diamond_sword", 3, false);
        NbtMap enchanted = NbtMap.builder()
                .putList("ench", NbtType.COMPOUND, List.of(
                        NbtMap.builder().putShort("id", (short) 9).putShort("lvl", (short) 4).build(),
                        NbtMap.builder().putShort("id", (short) 17).putShort("lvl", (short) 3).build()))
                .build();
        ItemStack translated = inventory.translate(ItemData.builder()
                .definition(sword).count(1).tag(enchanted).build()).orElseThrow();
        equal(2, translated.enchantments().size(), "both enchantments cross");
        equal(facts.enchantmentId("minecraft:sharpness").getAsInt(),
                translated.enchantments().get(0).enchantmentId(), "id 9 is Sharpness");
        equal(4, translated.enchantments().get(0).level(), "at the level the backend gave it");
        equal(facts.enchantmentId("minecraft:unbreaking").getAsInt(),
                translated.enchantments().get(1).enchantmentId(), "id 17 is Unbreaking");

        // An id this side has never measured is dropped rather than turned into a wrong one.
        NbtMap unknown = NbtMap.builder()
                .putList("ench", NbtType.COMPOUND, List.of(
                        NbtMap.builder().putShort("id", (short) 9).putShort("lvl", (short) 1).build(),
                        NbtMap.builder().putShort("id", (short) 900).putShort("lvl", (short) 1).build()))
                .build();
        ItemStack partial = inventory.translate(ItemData.builder()
                .definition(sword).count(1).tag(unknown).build()).orElseThrow();
        equal(1, partial.enchantments().size(),
                "an id with no measured name is dropped and the rest still cross");

        equal(0, inventory.translate(ItemData.builder().definition(sword).count(1).build())
                        .orElseThrow().enchantments().size(),
                "an item with no list carries none");

        EnchantOptionData offer = new EnchantOptionData(20, 0,
                List.of(new EnchantData(9, 3)), List.of(new EnchantData(17, 2)), List.of(), "hocus", 4849);
        ItemData used = ItemData.builder().definition(sword).count(1).netId(63)
                .tag(NbtMap.builder().putInt("Damage", 12).build()).build();
        ItemData made = BedrockEnchantments.enchanted(used, offer, null);
        equal(2, inventory.translate(made).orElseThrow().enchantments().size(),
                "an enchanted item carries every enchantment of its offer");
        equal(12, made.getTag().getInt("Damage"), "and keeps the wear it had");
        ItemDefinition enchantedBook = new SimpleItemDefinition("minecraft:enchanted_book", 5, false);
        ItemData book = ItemData.builder().definition(new SimpleItemDefinition("minecraft:book", 4, false))
                .count(1).build();
        equal("minecraft:enchanted_book", BedrockEnchantments.enchanted(book, offer, enchantedBook)
                .getDefinition().getIdentifier(), "a book becomes an enchanted book");
        check(BedrockEnchantments.enchanted(book, offer, null) == null,
                "a book is left alone where no enchanted book is known");
        for (int price : new int[]{3, 0}) {
            var actions = BedrockItemActions.enchant(-127, 4849, made,
                    BedrockItemActions.slot(ContainerSlotType.ENCHANTING_INPUT, 14, 63),
                    BedrockItemActions.slot(ContainerSlotType.ENCHANTING_MATERIAL, 15, 62), price)
                    .getRequests().get(0).getActions();
            equal(price == 0 ? "CRAFT_RECIPE CRAFT_RESULTS_DEPRECATED CONSUME PLACE"
                            : "CRAFT_RECIPE CRAFT_RESULTS_DEPRECATED CONSUME PLACE CONSUME",
                    java.util.Arrays.stream(actions).map(action -> action.getType().name())
                            .collect(java.util.stream.Collectors.joining(" ")),
                    "the lapis is spent last, and not at all in creative");
        }

        /*
         * The clue an enchanting table offer is, which is the same numbering read out of a
         * different packet. Bedrock splits an offer into three lists by when each enchantment acts
         * - worn, held, on the player - and Java draws one enchantment and one level per offer, so
         * the clue is the first entry there is, wherever it is.
         */
        java.util.function.ToIntFunction<String> resolve =
                name -> facts.enchantmentId(name).orElse(-1);
        ItemEnchantment held = BedrockEnchantments.clue(new EnchantOptionData(30, 0,
                List.of(), List.of(new EnchantData(9, 4)), List.of(), "hocus", 1), resolve);
        equal(facts.enchantmentId("minecraft:sharpness").getAsInt(), held.enchantmentId(),
                "an offer whose enchantment acts when the item is held is still clued");
        equal(4, held.level(), "at the level the offer names");

        ItemEnchantment worn0 = BedrockEnchantments.clue(new EnchantOptionData(5, 0,
                List.of(new EnchantData(0, 1)), List.of(), List.of(), "hocus", 2), resolve);
        equal(facts.enchantmentId("minecraft:protection").getAsInt(), worn0.enchantmentId(),
                "and so is one that acts when it is worn");

        check(BedrockEnchantments.clue(new EnchantOptionData(5, 0,
                        List.of(), List.of(), List.of(), "hocus", 3), resolve) == null,
                "an offer naming no enchantment at all is no clue rather than a wrong one");
        check(BedrockEnchantments.clue(new EnchantOptionData(5, 0,
                        List.of(new EnchantData(900, 1)), List.of(), List.of(), "hocus", 4),
                        resolve) == null,
                "and neither is one naming an id this side has never measured");
        check(BedrockEnchantments.clue(new EnchantOptionData(5, 0,
                        List.of(new EnchantData(9, 0)), List.of(), List.of(), "hocus", 5),
                        resolve) == null,
                "a level of zero is not an enchantment either");
        check(BedrockEnchantments.clue(null, resolve) == null, "and no offer is no clue");

        /*
         * Wear rides the same path, and it is *not* the damage field beside the count.
         *
         * Bedrock has two things that both get called damage. The wire field is an aux value - a
         * name, saying which bed or which banner - and the wear of a tool is an int called Damage
         * inside the item's own tag. Reading the first is what an earlier version of this did, and
         * it meant a worn sword was never worn and a red bed was drawn nearly broken. A live
         * session settled it: a real Bedrock client wore a pickaxe down and every item it sent
         * carried the tag with the wire field at zero throughout.
         */
        NbtMap worn = NbtMap.builder().putInt("Damage", 137).build();
        equal(137, inventory.translate(ItemData.builder()
                        .definition(sword).count(1).tag(worn).build())
                        .orElseThrow().damage(),
                "a worn sword carries how worn it is, out of its own tag");
        equal(0, inventory.translate(ItemData.builder().definition(sword).count(1).build())
                        .orElseThrow().damage(),
                "an item with no tag is not worn");
        ItemDefinition bed = new SimpleItemDefinition("minecraft:bed", 4, false);
        ItemStack red = inventory.translate(
                ItemData.builder().definition(bed).count(1).damage(14).build()).orElseThrow();
        equal(facts.itemId("minecraft:red_bed").getAsInt(), red.itemId(),
                "a bed's damage names which bed it is");
        equal(0, red.damage(),
                "and the aux value is never read as wear, which would draw a bed as nearly broken");
        equal(0, inventory.translate(ItemData.builder()
                        .definition(sword).count(1).damage(BedrockItemNames.ANY_DAMAGE).build())
                        .orElseThrow().damage(),
                "nor is the wildcard a recipe uses to mean any of them");
    }

    /**
     * The highest Bedrock enchantment id measured against the real backend.
     *
     * <p>The ids run 0 to 40 with no gap, and the backend refuses {@code /enchant} for exactly the
     * two Java enchantments left over. See {@link BedrockEnchantments}.
     */
    private static final int LAST_MEASURED_BEDROCK_ENCHANTMENT = 41;


    /**
     * The one listening socket EndlinkJava opens besides the game listener.
     *
     * <p>It exists because the pack is not optional - a client without it cannot draw a second line
     * of text - and asking every operator to host a file before their players can join is a step
     * most would not take. That makes it worth being sure about what it will and will not answer, so
     * this drives it over a real socket rather than testing the parsing underneath.
     */
    private void packServerCannotBeHeld() throws Exception {
        String route = EndlinkJavaPackServer.routeFor("0123456789abcdef0123456789abcdef01234567");
        List<Socket> held = new ArrayList<>();
        try (EndlinkJavaPackServer server = EndlinkJavaPackServer.start("127.0.0.1", 0,
                java.util.Map.of(route, new byte[32 << 20]), detail -> { },
                new EndlinkJavaPackServer.Deadlines(600, 1_500))) {
            InetSocketAddress address = new InetSocketAddress("127.0.0.1", server.port());
            for (int number = 0; number < EndlinkJavaPackServer.MAX_PER_NETWORK; number++) {
                Socket stalled = rawClient(address, 20);
                held.add(stalled);
                stalled.getOutputStream().write(
                        ("GET " + route + " HTTP/1.1\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                equal((int) 'H', stalled.getInputStream().read(), "a download starts");
            }
            Socket fifth = rawClient(address, 20);
            held.add(fifth);
            assertSocketClosed(fifth, "one address gets no more than its share");
            Socket other = rawClient(address, 21);
            held.add(other);
            other.getOutputStream().write("HEAD ".getBytes(StandardCharsets.US_ASCII));
            assertSocketClosed(other, "an unfinished request is dropped");
            waitUntil(() -> {
                try (Socket again = rawClient(address, 20)) {
                    again.getOutputStream().write(
                            ("HEAD " + route + " HTTP/1.1\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    return again.getInputStream().read() == 'H';
                } catch (IOException refused) {
                    return false;
                }
            }, Duration.ofSeconds(5), "downloads that never read are dropped and the address is free again");
        } finally {
            for (Socket socket : held) {
                socket.close();
            }
        }
    }

    private void endlinkJavaPackServer() throws Exception {
        byte[] pack = "not really a zip, but bytes are bytes".getBytes(StandardCharsets.UTF_8);
        String sha1 = "0123456789abcdef0123456789abcdef01234567";
        byte[] operatorPack = "a second pack, the operator's own".getBytes(StandardCharsets.UTF_8);
        String operatorSha1 = "89abcdef0123456789abcdef0123456789abcdef";
        String route = EndlinkJavaPackServer.routeFor(sha1);
        String operatorRoute = EndlinkJavaPackServer.routeFor(operatorSha1);
        java.util.Map<String, byte[]> served = new java.util.LinkedHashMap<>();
        served.put(route, pack);
        served.put(operatorRoute, operatorPack);
        try (EndlinkJavaPackServer server =
                EndlinkJavaPackServer.start("127.0.0.1", 0, served, detail -> { })) {
            equal("/endlinkjava-" + sha1 + ".zip", route,
                    "the address carries the pack's own hash, so a new pack is a new address");
            check(server.routes().contains(route) && server.routes().contains(operatorRoute),
                    "and every pack served has one of its own");
            check(server.port() > 0, "and it bound to a port");

            // More than one pack on the one socket: a server whose own content needs a Java pack
            // puts the file in packs/ and needs no web server of its own.
            String second = request(server.port(), "GET " + operatorRoute + " HTTP/1.1");
            check(second.startsWith("HTTP/1.1 200 OK"),
                    "the operator's own pack is answered too: " + second);
            check(second.endsWith(new String(operatorPack, StandardCharsets.UTF_8)),
                    "and it is that pack's bytes, not the other's");

            String ok = request(server.port(), "GET " + route + " HTTP/1.1");
            check(ok.startsWith("HTTP/1.1 200 OK"), "the pack's own path is answered: " + ok);
            check(ok.contains("Content-Length: " + pack.length),
                    "with the length of the pack, exactly");
            check(ok.contains("Connection: close"),
                    "and one answer per connection, so there is no second request behind it");
            check(ok.endsWith(new String(pack, StandardCharsets.UTF_8)),
                    "and the pack itself after the headers");

            String head = request(server.port(), "HEAD " + route + " HTTP/1.1");
            check(head.startsWith("HTTP/1.1 200 OK"), "a HEAD is answered");
            check(!head.endsWith(new String(pack, StandardCharsets.UTF_8)),
                    "and carries no body");

            // Everything else. There is no path to traverse - the route is a constant and nothing
            // from a request reaches a file system - but a 404 for each is what says so.
            for (String line : List.of(
                    "GET / HTTP/1.1",
                    "GET /endlinkjava-0000000000000000000000000000000000000000.zip HTTP/1.1",
                    "GET /../../etc/passwd HTTP/1.1",
                    "GET /..%2f..%2fetc%2fpasswd HTTP/1.1",
                    "POST " + route + " HTTP/1.1",
                    "PUT " + route + " HTTP/1.1",
                    "DELETE " + route + " HTTP/1.1",
                    "nonsense")) {
                String refused = request(server.port(), line);
                check(refused.startsWith("HTTP/1.1 404 Not Found"),
                        "refused, and told nothing else: " + line + " -> " + refused);
                check(!refused.contains("passwd") && !refused.contains("nonsense"),
                        "and nothing of the request is repeated back: " + line);
            }

            // A query string does not make a different path of it.
            check(request(server.port(), "GET " + route + "?x=1 HTTP/1.1")
                            .startsWith("HTTP/1.1 200 OK"),
                    "a query string is not part of the path");
        }
    }

    /** One request over a real socket, returning everything the server said back. */
    private static String request(int port, String requestLine) throws Exception {
        try (java.net.Socket socket = new java.net.Socket("127.0.0.1", port)) {
            socket.setSoTimeout(5_000);
            socket.getOutputStream().write(
                    (requestLine + "\r\nHost: localhost\r\n\r\n")
                            .getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            java.io.ByteArrayOutputStream answer = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = socket.getInputStream().read(buffer)) > 0) {
                answer.write(buffer, 0, read);
            }
            return answer.toString(StandardCharsets.UTF_8);
        }
    }

    /**
     * The two directories an operator configures content in, and what is read out of them.
     *
     * <p>Both are made on first run with their explanation in them. Nothing in them is required: an
     * empty pair is the defaults, and the defaults are what make every custom thing draw with no
     * configuration at all.
     */
    private void endlinkJavaContentDirectories() throws Exception {
        Path root = Files.createTempDirectory("endlinkjava-content");
        try {
            EndlinkJavaContent fresh = EndlinkJavaContent.load(root);
            check(Files.isDirectory(root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY)),
                    "the mappings directory is made");
            check(Files.isDirectory(root.resolve(EndlinkJavaContent.PACKS_DIRECTORY)),
                    "the packs directory is made");
            check(Files.isRegularFile(root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY)
                            .resolve("README.txt")),
                    "and each carries the note that says what it is for");
            check(fresh.isEmpty(), "an empty pair configures nothing");
            equal(EndlinkJavaContent.DEFAULT_BLOCK, fresh.block("example:beam", null).value(),
                    "so a block falls back to the default placeholder");
            equal(EndlinkJavaContent.DEFAULT_ITEM, fresh.item("example:coin").value(),
                    "and an item to its own");
            check(fresh.entity("example:hologram") == null,
                    "and nothing is said about an entity, which leaves the choice to the data");
            check(fresh.resourcePack().isEmpty(), "and there is no pack");

            Files.writeString(
                    root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY).resolve("a.properties"),
                    String.join("\n",
                            "default.block = minecraft:dirt",
                            "# every identifier is written plainly, with nothing escaped",
                            "",
                            "block.example:beam = minecraft:oak_log",
                            "block.example:beam[example:facing=1] = 4321",
                            "item.example:coin = minecraft:gold_nugget",
                            "item-model.example:coin = example:coin",
                            "item-name.example:coin = §6Coin",
                            "item-equipment.example:hat = example:hat head",
                            "item-glint.example:coin = true",
                            "block-seconds.example:machine = 1.0",
                            "entity.example:hologram = text",
                            "entity.example:marker = hidden",
                            "entity.example:guard = minecraft:armor_stand",
                            "entity.example:statue = display",
                            "entity-model.example:statue = example:statue",
                            "entity-scale.example:statue = 2",
                            "entity.example:broken = not an identifier",
                            "nonsense.key = value"),
                    StandardCharsets.UTF_8);
            Files.writeString(
                    root.resolve(EndlinkJavaContent.PACKS_DIRECTORY)
                            .resolve(EndlinkJavaContent.PACK_FILE),
                    String.join("\n",
                            "url = https://example.invalid/hub.zip",
                            "sha1 = 0123456789abcdef0123456789ABCDEF01234567",
                            "required = true",
                            "prompt = Our pack draws this server as itself"),
                    StandardCharsets.UTF_8);

            EndlinkJavaContent loaded = EndlinkJavaContent.load(root);
            check(!loaded.isEmpty(), "a configured pair is not empty");
            equal("minecraft:oak_log", loaded.block("example:beam", null).value(),
                    "a block is drawn as what the operator asked for");
            equal("4321", loaded.block("example:beam", "example:beam[example:facing=1]").value(),
                    "and one state of it beats the block as a whole");
            equal("minecraft:dirt", loaded.block("example:unnamed", null).value(),
                    "an unnamed block falls back to the operator's own default");
            equal("minecraft:gold_nugget", loaded.item("example:coin").value(), "an item likewise");
            equal("§6Coin", loaded.itemName("example:coin"), "an item can be given a name");
            equal("example:hat head", loaded.itemEquipment("example:hat"), "and an armour look");
            check(loaded.itemGlint("example:coin"), "and a glint");
            equal(1.0, loaded.blockSeconds("example:machine"), "and a block its break time");
            equal("example:coin", loaded.itemModel("example:coin"),
                    "and it names the model a pack supplies");
            equal(EndlinkJavaContent.EntityKind.TEXT, loaded.entity("example:hologram").kind(),
                    "an entity can be told to draw as text");
            equal(EndlinkJavaContent.EntityKind.HIDDEN, loaded.entity("example:marker").kind(),
                    "or as nothing at all");
            equal("minecraft:armor_stand", loaded.entity("example:guard").javaEntityId(),
                    "or as a Java entity of the operator's choosing");
            equal(EndlinkJavaContent.EntityKind.DISPLAY, loaded.entity("example:statue").kind(),
                    "or as a model out of the operator's own pack");
            equal("example:statue", loaded.entityModel("example:statue"),
                    "which the pack supplies and an entity-model line names");
            equal(2.0F, loaded.entityScale("example:statue"),
                    "grown back by however much the pack had to divide it down");
            equal(1.0F, loaded.entityScale("example:guard"),
                    "and an entity nothing scaled is drawn at the size its model is");
            check(loaded.entity("example:broken") == null,
                    "a value that is not an identifier is refused rather than guessed at");
            check(loaded.notes().size() >= 2,
                    "and the bad value and the unknown key are both recorded: " + loaded.notes());

            EndlinkJavaContent.ResourcePack pack = loaded.resourcePack().orElseThrow();
            equal("https://example.invalid/hub.zip", pack.url(), "the pack's address is read");
            equal("0123456789abcdef0123456789abcdef01234567", pack.sha1(),
                    "its hash is read and lower-cased");
            check(pack.required(), "and whether it is required");
            check(pack.prompt() != null, "and the line shown in the dialog");

            // A pack behind an address a client will not fetch is refused rather than pushed.
            Files.writeString(
                    root.resolve(EndlinkJavaContent.PACKS_DIRECTORY)
                            .resolve(EndlinkJavaContent.PACK_FILE),
                    "url = file:///etc/passwd\n", StandardCharsets.UTF_8);
            check(EndlinkJavaContent.load(root).resourcePack().isEmpty(),
                    "a pack address that is not http or https is refused");
        } finally {
            deleteTree(root);
        }
    }

    /**
     * The packs an operator drops in {@code packs/} for this side to serve.
     *
     * <p>A server whose own content needs a Java resource pack would otherwise have to host that
     * pack somewhere and write its address down. Dropping the file in is the whole of it instead:
     * every zip is read once, hashed, and answered from the socket the shipped pack is already on.
     */
    private void endlinkJavaServedPacks() throws Exception {
        Path root = Files.createTempDirectory("endlinkjava-served");
        try {
            EndlinkJavaContent.load(root);
            Path packs = root.resolve(EndlinkJavaContent.PACKS_DIRECTORY);
            List<String> notes = new java.util.ArrayList<>();
            check(EndlinkJavaContent.readServedPacks(root, notes).isEmpty(),
                    "an empty directory serves nothing");

            byte[] first = "the first pack".getBytes(StandardCharsets.UTF_8);
            byte[] second = "the second pack".getBytes(StandardCharsets.UTF_8);
            Files.write(packs.resolve("b-second.zip"), second);
            Files.write(packs.resolve("a-first.zip"), first);
            // The pack EndlinkJava writes there itself is pushed by its own route and must not be
            // read back out of the directory as though an operator had put it there.
            Files.write(packs.resolve(EndlinkJavaContent.SHIPPED_PACK_FILE), first);
            Files.writeString(packs.resolve("notes.txt"), "not a pack", StandardCharsets.UTF_8);

            List<EndlinkJavaContent.LoadedPack> loaded = EndlinkJavaContent.readServedPacks(root, notes);
            equal(2, loaded.size(), "both zips are read and nothing else is: " + notes);
            equal("a-first.zip", loaded.get(0).fileName(),
                    "in name order, which is the order a client applies them in");
            equal("b-second.zip", loaded.get(1).fileName(), "so a later file wins");
            equal(sha1Of(first), loaded.get(0).sha1(), "each carries its own hash");
            check(!loaded.get(0).sha1().equals(loaded.get(1).sha1()),
                    "and two different packs are two different addresses");

            check(EndlinkJavaContent.served().isEmpty(), "nothing is published until it is served");
            EndlinkJavaContent.publishServed(List.of(new EndlinkJavaContent.ServedPack(
                    java.util.UUID.nameUUIDFromBytes("test".getBytes(StandardCharsets.UTF_8)),
                    loaded.get(0).fileName(),
                    "http://127.0.0.1:1/" + loaded.get(0).sha1() + ".zip",
                    loaded.get(0).sha1())));
            equal(1, EndlinkJavaContent.served().size(), "and once served, every session sees it");
            EndlinkJavaContent.uninstall();
            check(EndlinkJavaContent.served().isEmpty(), "a disable puts that back");
        } finally {
            EndlinkJavaContent.uninstall();
            deleteTree(root);
        }
    }

    private static String sha1Of(byte[] bytes) throws Exception {
        return java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-1").digest(bytes));
    }

    /**
     * Feeds a hand-built Bedrock section through the reader. This covers the two things most likely
     * to be silently wrong: the bit packing, and the index order, which is x-major with Y fastest on
     * Bedrock and y-major with X fastest on Java.
     */
    private void bedrockChunkDecode() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        int first = -1;
        int second = -1;
        for (int index = 0; index < mapping.size() && second < 0; index++) {
            if (mapping.javaStateForPaletteIndex(index) == BedrockBlockMapping.UNMAPPED) {
                continue;
            }
            if (first < 0) {
                first = index;
            } else if (mapping.javaStateForPaletteIndex(index)
                    != mapping.javaStateForPaletteIndex(first)) {
                second = index;
            }
        }
        check(second > 0, "two distinguishable palette entries exist");

        ByteBuf data = Unpooled.buffer();
        try {
            data.writeByte(8);      // sub-chunk version with an explicit storage count
            data.writeByte(1);      // one storage
            data.writeByte((1 << 1) | 1);   // one bit per block, runtime ids
            // Bedrock index 0 selects palette entry 0, index 1 selects entry 1, the rest entry 0.
            int[] words = new int[(4096 + 31) / 32];
            words[0] = 0b10;
            for (int word : words) {
                data.writeIntLE(word);
            }
            writeBedrockVarInt(data, 2);
            writeBedrockVarInt(data, first);
            writeBedrockVarInt(data, second);

            BedrockChunkReader reader = new BedrockChunkReader(mapping, false,
                    Java776Facts.load().blockStates());
            BedrockChunkReader.Column column = reader.read(data, 1, 0, false);
            equal(1, column.sections().length, "one section decoded");
            int[] states = column.sections()[0];
            check(states != null, "the section carries block states");

            // Bedrock index 0 is x=0,z=0,y=0, which is Java index 0.
            equal(mapping.javaStateForPaletteIndex(first), states[0], "first block translated");
            // Bedrock index 1 is x=0,z=0,y=1, which is Java index 256 - the transposition under test.
            equal(mapping.javaStateForPaletteIndex(second), states[256], "Y-fastest order transposed");
            equal(mapping.javaStateForPaletteIndex(first), states[1], "the neighbour along X is unchanged");
            equal(0, column.unmapped(), "both palette entries resolved");
            check(column.unmappedIds().isEmpty(), "and none was named as missing");
        } finally {
            data.release();
        }
    }

    /**
     * A modern backend puts no block data in the chunk packet at all and answers a sub-chunk request
     * instead, one section per reply entry. Those sections are version 9, which carries its own
     * signed Y index - and that index, not the entry order, is what says where the section belongs.
     * Reading it as a plain column would stack every section at the bottom of the world.
     */
    private void bedrockSubChunkDecode() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        int entry = -1;
        for (int index = 0; index < mapping.size() && entry < 0; index++) {
            if (mapping.javaStateForPaletteIndex(index) != BedrockBlockMapping.UNMAPPED) {
                entry = index;
            }
        }
        check(entry >= 0, "a resolvable palette entry exists");

        ByteBuf data = Unpooled.buffer();
        try {
            data.writeByte(9);      // sub-chunk version carrying its own Y index
            data.writeByte(1);      // one storage
            data.writeByte(-3);     // section Y index, below zero as the overworld requires
            data.writeByte((1 << 1) | 1);   // one bit per block, runtime ids
            int[] words = new int[(4096 + 31) / 32];
            for (int word : words) {
                data.writeIntLE(word);
            }
            writeBedrockVarInt(data, 1);
            writeBedrockVarInt(data, entry);

            BedrockChunkReader reader = new BedrockChunkReader(mapping, false,
                    Java776Facts.load().blockStates());
            BedrockChunkReader.Column column = reader.read(data, 1, 0, true);
            equal(1, column.sections().length, "one section decoded");
            equal(-3, column.lowestIndex(), "the section reports the Y index it was sent with");
            check(column.sections()[0] != null, "the section carries block states");
            equal(mapping.javaStateForPaletteIndex(entry), column.sections()[0][0],
                    "the single palette entry fills the section");
            equal(0, column.unmapped(), "the palette entry resolved");
        } finally {
            data.release();
        }
    }

    /**
     * Bedrock styles text with section codes and sends server-generated messages as a rawtext
     * document. A Java 776 client renders a component, not a string, so passing either through
     * verbatim put "§r" in the middle of the sentence and showed a join message as its own JSON.
     */
    private void bedrockChatConversion() throws Exception {
        equal("<Steve> hello",
                nbtTextOf(BedrockChatText.convert("hello", "Steve")),
                "a spoken message keeps its speaker");
        equal("hello",
                nbtTextOf(BedrockChatText.convert("hello", "")),
                "a message with no speaker is delivered bare");

        // The codes themselves must not survive into the text.
        equal("<Steve> red then reset",
                nbtTextOf(BedrockChatText.convert("§cred then §rreset", "Steve")),
                "section codes become style rather than characters");
        check(new String(BedrockChatText.convert("§l§6VIP+", "").toNbt(),
                java.nio.charset.StandardCharsets.ISO_8859_1).contains("bold"),
                "a colour after bold keeps the bold, because only a reset clears it on Bedrock");
        check(new String(org.endstone.endlinkjava.protocol.latest.Java776Text.literal("Name").toNbtUpright(),
                java.nio.charset.StandardCharsets.ISO_8859_1).contains("italic"),
                "an item name from the pack is written as not italic, which a custom name is not by default");
        check(!nbtTextOf(BedrockChatText.convert("§cred", "§eSteve")).contains("§"),
                "no section sign reaches the client");

        // A rawtext document resolves to its parts, and a translation stays a key so the receiving
        // client localises it.
        String joined = nbtTextOf(BedrockChatText.convert(
                "{\"rawtext\":[{\"translate\":\"%multiplayer.player.joined\","
                        + "\"with\":{\"rawtext\":[{\"text\":\"_Player\"}]}}]}", ""));
        check(joined.contains("multiplayer.player.joined"), "the translation key survives");
        check(joined.contains("_Player"), "the translation argument survives");
        check(!joined.contains("rawtext"), "no JSON source reaches the client");

        // The backend writes the colour in front of the key, inside the key field itself. Read
        // whole, that is a key nothing resolves, and the player is shown the key.
        String coloured = nbtTextOf(BedrockChatText.convert(
                "{\"rawtext\":[{\"translate\":\"§e%multiplayer.player.joined\","
                        + "\"with\":{\"rawtext\":[{\"text\":\"_Player\"}]}}]}", ""));
        check(coloured.contains("multiplayer.player.joined"), "the key survives its own colour");
        check(!coloured.contains("%"), "the percent sign does not reach the client");
        check(!coloured.contains("§"), "the colour became style rather than characters");

        String badge = nbtTextOf(BedrockChatText.convert(
                "{\"rawtext\":[{\"translate\":\"§r§f\uE806§r\"}]}", ""));
        check(!badge.contains("§"), "a glyph with colour codes is styled text, not a key");
        check(!badge.contains("translate"), "a glyph with colour codes is not translated");

        String colouredRank = new String(BedrockChatText.convert(
                "{\"rawtext\":[{\"text\":\"§7\"},{\"text\":\"[§l§c\"},{\"translate\":\"NOBADGE\"},"
                        + "{\"text\":\"§r hi\"}]}", "").toNbt(), java.nio.charset.StandardCharsets.ISO_8859_1);
        check(colouredRank.contains("gray") && colouredRank.contains("red") && colouredRank.contains("bold"),
                "a colour set in one piece of a line carries on into the next");
        java.util.Map<String, String> badgeNames = new java.util.HashMap<>();
        BedrockLang.read(List.of("ROYALTY§r=§r§f\uE808", "[§r=§r", "]§r=§r"), badgeNames);
        BedrockLang.use(badgeNames);
        try {
            equal("\uE808 Mio", nbtTextOf(BedrockChatText.convert(
                    "{\"rawtext\":[{\"text\":\"§7\"},{\"translate\":\"[§r\"},{\"text\":\"§7§l§c\"},"
                            + "{\"translate\":\"ROYALTY§r\"},{\"text\":\"§r§7\"},{\"translate\":\"]§r\"},"
                            + "{\"text\":\" §sMio\"}]}", "")),
                    "a badge is looked up by its whole name, codes and all");
        } finally {
            BedrockLang.use(java.util.Map.of());
        }

        equal("it's \\u", nbtTextOf(BedrockChatText.convert(
                "{\"rawtext\":[{\"text\":\"it\\u0027s \\\\u\"}]}", "")), "an escaped character is read as itself");

        // Anything unparseable is still shown rather than swallowed.
        equal("{\"rawtext\":", nbtTextOf(BedrockChatText.convert("{\"rawtext\":", "")),
                "a truncated document falls back to its own text");

        // A message the backend marks for translation is a key inside a styled string, not a
        // sentence. Left alone it reaches the player as "%multiplayer.player.joined".
        String announced = nbtTextOf(BedrockChatText.convert(
                "\u00a7e%multiplayer.player.joined", "", java.util.List.of("_Player")));
        check(announced.contains("multiplayer.player.joined"), "the key becomes a translation");
        check(!announced.contains("%"), "the percent sign does not reach the client");
        check(announced.contains("_Player"), "the packet's own argument is carried with it");

        // The same string, not marked for translation, is text and stays text: an ordinary chat
        // line may hold a percent sign and must not have the word after it read as a key.
        equal("50% of.the time", nbtTextOf(BedrockChatText.convert("50% of.the time", "")),
                "a percent sign in ordinary chat is a percent sign");
        // A percentage inside a localised sentence is not a key either, because a key is dotted.
        check(nbtTextOf(BedrockChatText.convert("100% done", "", java.util.List.of()))
                        .contains("100% done"),
                "an undotted percent word is left as it was written");
    }

    /** The visible text of a component, via the wire form the client actually receives. */
    private static String nbtTextOf(org.endstone.endlinkjava.protocol.latest.Java776Text text)
            throws Exception {
        return readNbtText(text.toNbt());
    }

    /**
     * Bedrock stairs carry a direction and an upside-down flag and nothing else; its client decides
     * corners from the stairs around it, and a Java client does not. Left unresolved, every corner
     * in a translated world renders square, which reads as a stair facing the wrong way.
     */
    private void stairCorners() throws Exception {
        Java776BlockStates states = Java776Facts.load().blockStates();
        int air = Java776Facts.load().requireBlockStateId("minecraft:air");

        // A stair facing north, and one facing west in front of it. Java turns the first outward.
        int north = straightStair(states, Java776BlockStates.FACING_NORTH);
        int west = straightStair(states, Java776BlockStates.FACING_WEST);
        check(states.isStairs(north) && states.isStairs(west), "both are stairs");
        equal(Java776BlockStates.FACING_NORTH, states.stairFacing(north), "facing survives the lookup");

        int[][] sections = new int[][] {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(sections[0], air);
        // North is -Z, so the block a north-facing stair looks at is one step lower in Z.
        put(sections, 8, 0, 8, north);
        put(sections, 8, 0, 7, west);
        StairShapes.resolve(new ColumnNeighbourhood(sections), states);

        int resolved = at(sections, 8, 0, 8);
        check(resolved != north, "the stair is no longer straight");
        equal(states.stairFacing(north), states.stairFacing(resolved), "its facing is untouched");
        equal(north, states.withStairShape(resolved, Java776BlockStates.SHAPE_STRAIGHT),
                "only the shape changed");

        // A stair with nothing around it stays straight, and so does one at the column's edge whose
        // neighbour lives in the next chunk.
        int[][] lonely = new int[][] {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(lonely[0], air);
        put(lonely, 8, 0, 8, north);
        put(lonely, 0, 0, 0, north);
        StairShapes.resolve(new ColumnNeighbourhood(lonely), states);
        equal(north, at(lonely, 8, 0, 8), "an isolated stair stays straight");
        equal(north, at(lonely, 0, 0, 0), "a stair at the edge of the column stays straight");
    }

    /** Any block's straight, bottom-half stair state for {@code facing}. */
    private static int straightStair(Java776BlockStates states, int facing) {
        for (int candidate = 0; candidate < 40_000; candidate++) {
            if (states.isStairs(candidate)
                    && states.stairFacing(candidate) == facing
                    && !states.stairIsTop(candidate)
                    && states.withStairShape(candidate, Java776BlockStates.SHAPE_STRAIGHT) == candidate) {
                return candidate;
            }
        }
        throw new AssertionError("the catalog carries no stair states");
    }

    private static void put(int[][] sections, int x, int y, int z, int stateId) {
        sections[y >> 4][((y & 15) << 8) | (z << 4) | x] = stateId;
    }

    private static int at(int[][] sections, int x, int y, int z) {
        return sections[y >> 4][((y & 15) << 8) | (z << 4) | x];
    }

    /**
     * Bedrock puts no arms on a fence, a wall, a pane or an iron bar: it sends one state and its
     * client works the arms out from the neighbours, every frame. A Java client draws exactly the
     * state it is sent, so a translated fence line is a row of separate posts unless the same
     * decision is made here.
     */
    private void blockJoints() throws Exception {
        org.endstone.endlinkjava.protocol.latest.Java776Connections joints =
                org.endstone.endlinkjava.protocol.latest.Java776Connections.load();
        Java776Facts loaded = Java776Facts.load();
        int air = loaded.requireBlockStateId("minecraft:air");
        int stone = loaded.requireBlockStateId("minecraft:stone");

        int fence = -1;
        int wall = -1;
        for (int candidate = 0; candidate < joints.size() && (fence < 0 || wall < 0); candidate++) {
            if (!joints.joins(candidate)) {
                continue;
            }
            if (joints.hasPost(candidate)) {
                wall = wall < 0 ? candidate : wall;
            } else {
                fence = fence < 0 ? candidate : fence;
            }
        }
        check(fence >= 0 && wall >= 0, "the table carries a fence and a wall");
        int bareFence = joints.withArms(fence, 0, 0, 0, 0);

        // Three fences in a row along x. The middle one reaches both ways, the ends reach one way,
        // and the one at the column's edge reaches nothing across it.
        int[][] sections = new int[][] {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(sections[0], air);
        put(sections, 7, 0, 8, bareFence);
        put(sections, 8, 0, 8, bareFence);
        put(sections, 9, 0, 8, bareFence);
        put(sections, 0, 0, 0, bareFence);
        BlockJoints.resolve(new ColumnNeighbourhood(sections), joints);

        int middle = at(sections, 8, 0, 8);
        check(middle != bareFence, "a fence between two fences is no longer bare");
        equal(joints.withArms(bareFence, 0, 0,
                org.endstone.endlinkjava.protocol.latest.Java776Connections.ARM_LOW,
                org.endstone.endlinkjava.protocol.latest.Java776Connections.ARM_LOW), middle,
                "it reaches west and east and nowhere else");
        equal(joints.withArms(bareFence, 0, 0, 0,
                org.endstone.endlinkjava.protocol.latest.Java776Connections.ARM_LOW),
                at(sections, 7, 0, 8), "the western end reaches only east");
        equal(bareFence, at(sections, 0, 0, 0),
                "a fence at the edge of the column reaches nothing across it");

        // A wall with nothing on it and nothing beside it is a post. Put a solid block on it and
        // the arms it does have become tall.
        int[][] walls = new int[][] {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(walls[0], air);
        int bareWall = joints.withArms(wall, 0, 0, 0, 0);
        put(walls, 8, 0, 8, bareWall);
        put(walls, 8, 0, 7, bareWall);
        put(walls, 8, 0, 9, bareWall);
        put(walls, 8, 1, 8, stone);
        BlockJoints.resolve(new ColumnNeighbourhood(walls), joints);

        int tall = org.endstone.endlinkjava.protocol.latest.Java776Connections.ARM_TALL;
        equal(joints.withPost(joints.withArms(bareWall, tall, tall, 0, 0), false),
                at(walls, 8, 0, 8),
                "a wall under a solid block has tall arms, and a tall run through it needs no post");

        // The same wall in the open: a straight run through it needs no post.
        int[][] open = new int[][] {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(open[0], air);
        put(open, 8, 0, 8, bareWall);
        put(open, 8, 0, 7, bareWall);
        put(open, 8, 0, 9, bareWall);
        BlockJoints.resolve(new ColumnNeighbourhood(open), joints);
        int low = org.endstone.endlinkjava.protocol.latest.Java776Connections.ARM_LOW;
        equal(joints.withPost(joints.withArms(bareWall, low, low, 0, 0), false),
                at(open, 8, 0, 8), "a wall with a straight run through it has no post");
        equal(joints.withPost(joints.withArms(bareWall, 0, low, 0, 0), true),
                at(open, 8, 0, 7), "and the wall at the end of that run does");

        // What raises the post of a wall in a straight run is what stands on it. A block that
        // raises a post without covering the arms - a torch is one - is the only thing that tells
        // that path apart from the arms themselves.
        int raiser = -1;
        for (int candidate = 0; candidate < joints.size() && raiser < 0; candidate++) {
            if (!joints.raisesPost(candidate)) {
                continue;
            }
            boolean coversAnArm = false;
            for (int side = 0; side < 4; side++) {
                coversAnArm |= joints.makesArmTall(candidate, side);
            }
            if (!coversAnArm && !joints.isRaisedWallPost(candidate)) {
                raiser = candidate;
            }
        }
        check(raiser >= 0, "something raises a wall post without making its arms tall");

        int[][] raised = new int[][] {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(raised[0], air);
        put(raised, 8, 0, 8, bareWall);
        put(raised, 8, 0, 7, bareWall);
        put(raised, 8, 0, 9, bareWall);
        put(raised, 8, 1, 8, raiser);
        BlockJoints.resolve(new ColumnNeighbourhood(raised), joints);
        equal(joints.withPost(joints.withArms(bareWall, low, low, 0, 0), true),
                at(raised, 8, 0, 8), "a straight run under a raiser has a post after all");

        // A wall under a wall whose own post is up raises its own, which is only right if the
        // column is finished from the top down.
        int[][] stacked = new int[][] {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(stacked[0], air);
        put(stacked, 8, 0, 8, bareWall);
        put(stacked, 8, 0, 7, bareWall);
        put(stacked, 8, 0, 9, bareWall);
        put(stacked, 8, 1, 8, bareWall);
        BlockJoints.resolve(new ColumnNeighbourhood(stacked), joints);
        check(joints.isRaisedWallPost(at(stacked, 8, 1, 8)), "the wall on top is a post of its own");
        equal(joints.withPost(joints.withArms(bareWall, low, low, 0, 0), true),
                at(stacked, 8, 0, 8), "and the wall under it carries that post down");

        // Nothing that has no arms is touched, and a column with nothing joinable in it is left
        // exactly as it arrived.
        int[][] plain = new int[][] {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(plain[0], stone);
        int[] before = plain[0].clone();
        BlockJoints.resolve(new ColumnNeighbourhood(plain), joints);
        check(java.util.Arrays.equals(before, plain[0]), "a column of stone is left alone");
    }

    /**
     * A stair corner and a fence arm are decided from the blocks around them, and at a chunk
     * boundary one of those blocks lives in the next column. The column that arrives second can see
     * the first; the first was already sent with a seam of blocks reaching out to nothing, and those
     * blocks - only those - are worked out again and sent as single block updates.
     */
    private void chunkSeams() throws Exception {
        org.endstone.endlinkjava.protocol.latest.Java776Connections joints =
                org.endstone.endlinkjava.protocol.latest.Java776Connections.load();
        Java776Facts loaded = Java776Facts.load();
        Java776BlockStates states = loaded.blockStates();
        int air = loaded.requireBlockStateId("minecraft:air");

        int fence = -1;
        for (int candidate = 0; candidate < joints.size() && fence < 0; candidate++) {
            if (joints.joins(candidate) && !joints.hasPost(candidate)) {
                fence = candidate;
            }
        }
        check(fence >= 0, "the table carries a fence");
        int bare = joints.withArms(fence, 0, 0, 0, 0);
        int low = org.endstone.endlinkjava.protocol.latest.Java776Connections.ARM_LOW;

        // Two columns side by side in x, each with a fence hard against the shared edge.
        int[][] west = {new int[Java776Chunk.SECTION_BLOCKS]};
        int[][] east = {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(west[0], air);
        java.util.Arrays.fill(east[0], air);
        put(west, 15, 0, 8, bare);
        put(east, 0, 0, 8, bare);

        // The western column arrives first, with nothing beyond its edge to reach.
        BlockJoints.resolve(new ColumnNeighbourhood(west), joints);
        equal(bare, at(west, 15, 0, 8), "a fence at the edge reaches nothing across it yet");

        // The eastern one arrives second and can see the first, so it is right when it is sent.
        BlockJoints.resolve(
                new ColumnNeighbourhood(east, null, null, west, null), joints);
        equal(joints.withArms(bare, 0, 0, low, 0), at(east, 0, 0, 8),
                "the column that arrives second reaches back across the seam");

        // Settling the first column's own edge now moves exactly one block, and says which.
        java.util.List<String> moved = new java.util.ArrayList<>();
        BlockJoints.resolveEdge(
                new ColumnNeighbourhood(west, null, null, null, east),
                joints,
                org.endstone.endlinkjava.protocol.latest.Java776Connections.SIDE_EAST,
                (x, y, z, stateId) -> moved.add(x + "," + y + "," + z + "=" + stateId));
        equal(joints.withArms(bare, 0, 0, 0, low), at(west, 15, 0, 8),
                "and the first column reaches back once the seam is settled");
        equal(1, moved.size(), "one block moved");
        equal("15,0,8=" + at(west, 15, 0, 8), moved.get(0), "and it said which one");

        // Settling it a second time moves nothing: the rule is a fixpoint over its own output,
        // which is what lets a seam be settled without keeping the states the column arrived with.
        moved.clear();
        BlockJoints.resolveEdge(
                new ColumnNeighbourhood(west, null, null, null, east),
                joints,
                org.endstone.endlinkjava.protocol.latest.Java776Connections.SIDE_EAST,
                (x, y, z, stateId) -> moved.add("moved"));
        equal(0, moved.size(), "settling an already-settled seam moves nothing");

        // The same for a stair corner, which is the fault that showed this was still open: a
        // north-facing stair whose westward neighbour lives in the next column over.
        int north = straightStair(states, Java776BlockStates.FACING_NORTH);
        int westward = straightStair(states, Java776BlockStates.FACING_WEST);
        int[][] left = {new int[Java776Chunk.SECTION_BLOCKS]};
        int[][] right = {new int[Java776Chunk.SECTION_BLOCKS]};
        java.util.Arrays.fill(left[0], air);
        java.util.Arrays.fill(right[0], air);
        // North is -Z, so the stair a north-facing stair looks at is the one lower in z; put that
        // one in the column to the north.
        put(right, 8, 0, 0, north);
        put(left, 8, 0, 15, westward);
        BlockJoints.resolve(new ColumnNeighbourhood(right), joints);
        StairShapes.resolve(new ColumnNeighbourhood(right), states);
        equal(north, at(right, 8, 0, 0), "a stair at the edge stays straight with nothing beyond it");
        StairShapes.resolve(new ColumnNeighbourhood(right, left, null, null, null), states);
        check(at(right, 8, 0, 0) != north, "and turns a corner once the next column arrives");
        equal(north, states.withStairShape(at(right, 8, 0, 0), Java776BlockStates.SHAPE_STRAIGHT),
                "with nothing but its shape changed");
    }

    /**
     * Bedrock has no waterlogged property. A block standing in water keeps its own state in the
     * block layer and the water goes in a second one, so reading only the block layer leaves every
     * coral, sea pickle, fence and slab in water looking dry and loses the water entirely.
     */
    private void bedrockLiquidLayer() throws Exception {
        Java776Facts loaded = Java776Facts.load();
        Java776BlockStates states = loaded.blockStates();
        int water = loaded.requireBlockStateId("minecraft:water");
        int air = loaded.requireBlockStateId("minecraft:air");

        int dry = -1;
        for (int candidate = 0; candidate < 40_000 && dry < 0; candidate++) {
            if (states.waterlogged(candidate) != candidate) {
                dry = candidate;
            }
        }
        check(dry >= 0, "the catalog carries a waterloggable block");
        int wet = states.waterlogged(dry);
        check(wet != dry, "its waterlogged state is a different id");
        equal(wet, states.waterlogged(wet), "a block already underwater is left alone");
        equal(air, states.waterlogged(air), "a block that cannot hold water is left alone");

        // The merge itself: index 0 is a waterloggable block in water, index 1 is open water,
        // index 2 is a block that cannot hold water and must stay itself, index 3 is a liquid-layer
        // state that is not the water source, and index 4 has nothing in the liquid layer at all.
        //
        // Index 3 is what this used to get wrong, and it is deliberately a state the fold can know
        // nothing about: the layer is taken for whatever it holds, and air is the only value that
        // means "no liquid". On a real server the states that land there are
        // minecraft:water[level=1..15] - the flowing levels a waterfall is made of below its top
        // block - and comparing the layer against the source state alone kept exactly the sources.
        int solid = loaded.requireBlockStateId("minecraft:stone");
        int other = loaded.requireBlockStateId("minecraft:netherrack");
        int[] blocks = {dry, air, solid, air, solid};
        int[] liquid = {water, water, water, other, air};
        java.lang.reflect.Method merge = BedrockChunkReader.class
                .getDeclaredMethod("merge", int[].class, int[].class, int.class);
        merge.setAccessible(true);
        merge.invoke(new BedrockChunkReader(BedrockBlockMapping.load(), false, states),
                blocks, liquid, air);
        equal(wet, blocks[0], "a waterloggable block becomes its waterlogged self");
        equal(water, blocks[1], "open water in the liquid layer becomes water");
        equal(solid, blocks[2], "a block that cannot hold water keeps its own state");
        equal(other, blocks[3], "a liquid layer that is not the source is carried too");
        equal(solid, blocks[4], "and an empty liquid layer changes nothing");
    }

    /**
     * A chest, an ender chest or a sign has an empty block model on both editions: what draws it is a
     * renderer that only runs where a block entity exists. Bedrock puts those compounds after the
     * section data of a sub-chunk reply as little-endian NBT, and a reader that stops at the section
     * leaves the Java client a block that is solid, in the way, and invisible.
     */
    private void bedrockBlockEntities() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        int entry = -1;
        for (int index = 0; index < mapping.size() && entry < 0; index++) {
            if (mapping.javaStateForPaletteIndex(index) != BedrockBlockMapping.UNMAPPED) {
                entry = index;
            }
        }
        check(entry >= 0, "a resolvable palette entry exists");

        ByteBuf data = Unpooled.buffer();
        try {
            data.writeByte(9);      // sub-chunk version carrying its own Y index
            data.writeByte(1);      // one storage
            data.writeByte(0);      // section Y index
            data.writeByte((1 << 1) | 1);   // one bit per block, runtime ids
            for (int word = 0; word < (4096 + 31) / 32; word++) {
                data.writeIntLE(0);
            }
            writeBedrockVarInt(data, 1);
            writeBedrockVarInt(data, entry);

            // Two block entities, exactly as a backend writes them: Bedrock network NBT, with an
            // absolute position of their own. The sign's four lines are one newline-separated
            // string. Network NBT is not the plain little-endian form: its string lengths and
            // numbers are VarInts, and reading one as the other gets most of the way through a
            // compound before it fails.
            ByteArrayOutputStream tags = new ByteArrayOutputStream();
            try (NBTOutputStream writer = NbtUtils.createNetworkWriter(tags)) {
                writer.writeTag(NbtMap.builder()
                        .putString("id", "EnderChest")
                        .putInt("x", 0x21)
                        .putInt("y", 70)
                        .putInt("z", 0x35)
                        .build());
                writer.writeTag(NbtMap.builder()
                        .putString("id", "Sign")
                        .putInt("x", 1)
                        .putInt("y", 71)
                        .putInt("z", 2)
                        .putCompound("FrontText", NbtMap.builder()
                                .putString("Text", "first\nsecond")
                                .build())
                        .build());
            }
            data.writeBytes(tags.toByteArray());

            Java776Facts facts = Java776Facts.load();
            BedrockChunkReader reader = new BedrockChunkReader(mapping, false,
                    facts.blockStates());
            BedrockChunkReader.Column column = reader.read(data, 1, 0, true);
            equal(2, column.blockEntities().size(), "both block entities were read");

            BedrockBlockEntities translator = new BedrockBlockEntities(facts);
            Java776Chunk.BlockEntity chest = translator.translate(column.blockEntities().get(0))
                    .orElseThrow(() -> new AssertionError("an ender chest has a Java counterpart"));
            equal(facts.blockEntityTypeId("minecraft:ender_chest").getAsInt(), chest.typeId(),
                    "the ender chest keeps its own renderer type");
            equal(1, chest.x(), "the position is folded into its own column");
            equal(5, chest.z(), "the position is folded into its own column");
            equal(70, chest.y(), "the absolute height is kept");
            equal(1, chest.nbt().length, "a chest needs no data beyond its own existence");

            Java776Chunk.BlockEntity sign = translator.translate(column.blockEntities().get(1))
                    .orElseThrow(() -> new AssertionError("a sign has a Java counterpart"));
            equal(facts.blockEntityTypeId("minecraft:sign").getAsInt(), sign.typeId(),
                    "the sign keeps its own renderer type");
            String written = new String(sign.nbt(), StandardCharsets.ISO_8859_1);
            check(written.contains("front_text") && written.contains("back_text"),
                    "both faces are written, so an unwritten back does not fall back to the front");
            check(written.contains("first") && written.contains("second"),
                    "the newline-separated Bedrock lines become separate Java lines");

            // A Bedrock block entity Java draws from the block model instead - a bed - is left out
            // rather than given a type the client cannot resolve.
            check(translator.translate(NbtMap.builder().putString("id", "Bed").build()).isEmpty(),
                    "a block entity Java does not have is left to its block model");
        } finally {
            data.release();
        }
    }

    /**
     * Whether a block stands in water is the liquid layer's answer and nothing else's.
     *
     * <p>Bedrock has no waterlogged property. Where several Java states collapse onto one Bedrock
     * state the mapping now keeps the dry one, but it does not always have the choice: Bedrock
     * spends a live sea pickle's spare state on whether the pickle is dead rather than on the water,
     * so its only Java counterpart is a waterlogged one. Left alone, a plaza decorated with coral
     * and pickles arrives with a block of water inside every piece of it - water no backend sent,
     * and that nothing downstream can take away again.
     */
    private void bedrockNothingArrivesWet() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        Java776Facts facts = Java776Facts.load();
        Java776BlockStates states = facts.blockStates();

        // Draining is total: nothing in the palette survives it still holding water.
        int forcedWet = -1;
        int dryButWaterloggable = 0;
        for (int index = 0; index < mapping.size(); index++) {
            int javaState = mapping.javaStateForPaletteIndex(index);
            if (javaState == BedrockBlockMapping.UNMAPPED) {
                continue;
            }
            if (states.isWaterlogged(javaState)) {
                if (forcedWet < 0) {
                    forcedWet = index;
                }
                check(!states.isWaterlogged(states.dry(javaState)), "draining leaves nothing wet");
            } else if (states.waterlogged(javaState) != javaState) {
                dryButWaterloggable++;
            }
        }
        check(dryButWaterloggable > 0, "the palette resolves to blocks that can hold water");
        check(forcedWet >= 0, "the palette carries a state that can only be mapped wet");

        // And the reader does the draining, so a section carrying only that entry comes out dry.
        ByteBuf data = Unpooled.buffer();
        try {
            data.writeByte(9);      // sub-chunk version carrying its own Y index
            data.writeByte(1);      // one storage, so there is no liquid layer at all
            data.writeByte(0);      // section Y index
            data.writeByte((1 << 1) | 1);   // one bit per block, runtime ids
            for (int word = 0; word < (4096 + 31) / 32; word++) {
                data.writeIntLE(0);
            }
            writeBedrockVarInt(data, 1);
            writeBedrockVarInt(data, forcedWet);

            BedrockChunkReader reader = new BedrockChunkReader(mapping, false, states);
            BedrockChunkReader.Column column = reader.read(data, 1, 0, true);
            int decoded = column.sections()[0][0];
            check(!states.isWaterlogged(decoded), "a section with no liquid layer decodes dry");
            equal(states.dry(mapping.javaStateForPaletteIndex(forcedWet)), decoded,
                    "the block is otherwise the one the palette named");
        } finally {
            data.release();
        }

        // The property all of this rests on: index zero of a waterloggable run is the wet one.
        int dry = -1;
        for (int candidate = 0; candidate < 40_000 && dry < 0; candidate++) {
            if (states.waterlogged(candidate) != candidate) {
                dry = candidate;
            }
        }
        check(dry >= 0, "the catalog carries a waterloggable block");
        check(!states.isWaterlogged(dry), "a dry state does not claim to hold water");
        check(states.isWaterlogged(states.waterlogged(dry)), "its wet form does");
        equal(dry, states.dry(states.waterlogged(dry)), "draining is the inverse of waterlogging");
    }

    private static void writeBedrockVarInt(ByteBuf buffer, int value) {
        int zigzag = (value << 1) ^ (value >> 31);
        while ((zigzag & ~0x7f) != 0) {
            buffer.writeByte((zigzag & 0x7f) | 0x80);
            zigzag >>>= 7;
        }
        buffer.writeByte(zigzag);
    }

    private static byte[] clientInformation(int packetId) throws Exception {
        return clientInformation(packetId, 12);
    }

    private static byte[] clientInformation(int packetId, int viewDistance) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(128);
        packet.writeVarInt(packetId)
                .writeString("en_US", 32)
                .writeByte(viewDistance)
                .writeVarInt(0)
                .writeBoolean(true)
                .writeByte(0x7f)
                .writeVarInt(1)
                .writeBoolean(false)
                .writeBoolean(true)
                .writeVarInt(2);
        return packet.toByteArray();
    }

    private static byte[] serverboundBrand(int packetId) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(128);
        packet.writeVarInt(packetId)
                .writeString("minecraft:brand", 256)
                .writeString("vanilla", 128);
        return packet.toByteArray();
    }

    private void deepBacklog() throws Exception {
        long rest = 20_000_000L;
        equal(rest, JavaPlaySession.columnRest(rest, 0), "an empty queue keeps the usual rest");
        equal(rest, JavaPlaySession.columnRest(rest, JavaPlaySession.DEEP_BACKLOG - 1), "a short queue too");
        equal(JavaPlaySession.BACKLOG_COLUMN_REST_NANOS,
                JavaPlaySession.columnRest(rest, JavaPlaySession.DEEP_BACKLOG), "a deep one builds rarely");
        equal(900_000_000L, JavaPlaySession.columnRest(900_000_000L, 9_000), "a longer rest is kept");
    }

    private void kickReason() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            org.cloudburstmc.protocol.bedrock.packet.DisconnectPacket kick =
                    new org.cloudburstmc.protocol.bedrock.packet.DisconnectPacket();
            kick.setKickMessage("\u00a7cYou have been banned!\n\u00a7fReason: \u00a7etesting");
            acceptor.transport.get().sendToFrontend(kick);
            acceptor.transport.get().disconnectFrontend("disconnect.closed");
            String shown = goodbye(client);
            check(shown.contains("You have been banned!") && shown.contains("testing"), "the ban text: " + shown);
            check(shown.contains("red") && !shown.contains("\u00a7"), "the ban text keeps its colours: " + shown);
            waitUntil(() -> listener.activeConnections() == 0, Duration.ofSeconds(3), "session retired");
        }
        equal(1, acceptor.connection.closeCalls.get(), "frontend closed exactly once after the kick");
    }

    private static String goodbye(Client client) throws Exception {
        for (int read = 0; read < 400; read++) {
            JavaPacketReader packet = new JavaPacketReader(client.read(FRAME_BYTES));
            if (packet.readVarInt() == 0x20) {
                return new String(packet.readRemaining(), StandardCharsets.UTF_8);
            }
        }
        throw new AssertionError("no disconnect packet");
    }

    private void proxyReason() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            acceptor.transport.get().disconnectFrontend("Removed by the proxy");
            check(goodbye(client).contains("Removed by the proxy"), "the proxy's reason");
        }
        RecordingAcceptor reloading = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(reloading, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(reloading, 42L);
            readJoinSequence(client);
            reloading.transport.get().disconnectFrontend("Direct frontend stopped");
            String shown = goodbye(client);
            check(shown.contains("You can join again in a few seconds"), "a reload says so: " + shown);
            check(!shown.contains("frontend"), "without the proxy's own words: " + shown);
        }
    }

    private void playRelay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            SetLocalPlayerAsInitializedPacket initialized = awaitPacket(
                    acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            equal(42L, initialized.getRuntimeEntityId(), "initialization names the runtime entity");

            client.send(teleportConfirm(1), FRAME_BYTES);
            client.send(positionRotation(10.5, 64, -3.25, 90, 10, true), FRAME_BYTES);
            // A vanilla client ends every tick with tick_end, and that is what sends the input: one
            // per tick, so the movement the backend simulates from is one tick's worth.
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket move = awaitPacket(
                    acceptor, PlayerAuthInputPacket.class, "player movement");
            equal(10.5F, move.getPosition().getX(), "movement X reaches the backend");
            equal(-3.25F, move.getPosition().getZ(), "movement Z reaches the backend");
            check(move.getPosition().getY() > 64F,
                    "Java feet position is raised to the Bedrock anchor");

            client.send(chatMessage("hello backend"), FRAME_BYTES);
            TextPacket outgoing = awaitPacket(acceptor, TextPacket.class, "chat to the backend");
            equal(TextPacket.Type.CHAT, outgoing.getType(), "chat type");
            equal("_Canonical_1", outgoing.getSourceName(), "chat carries the prefixed name");
            equal("hello backend", outgoing.getMessage(), "chat text reaches the backend");

            TextPacket incoming = new TextPacket();
            incoming.setType(TextPacket.Type.CHAT);
            incoming.setSourceName("Steve");
            incoming.setMessage("hello java");
            incoming.setXuid("");
            acceptor.transport.get().sendToFrontend(incoming);

            // The move above crossed a chunk boundary, so the client is told where to keep its
            // world before anything else reaches it.
            JavaPacketReader centre = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x5e, centre.readVarInt(), "the chunk centre follows the player");
            equal(0, centre.readVarInt(), "into chunk x=0");
            equal(-1, centre.readVarInt(), "and chunk z=-1");
            centre.requireFullyRead();

            JavaPacketReader chat = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x79, chat.readVarInt(), "system chat id");
            byte[] remaining = chat.readRemaining();
            equal("<Steve> hello java",
                    readNbtText(Arrays.copyOf(remaining, remaining.length - 1)),
                    "backend chat reaches the Java client");

            // A command's reply is a packet of its own on the other edition, and was dropped.
            CommandOutputPacket reply = new CommandOutputPacket();
            reply.setType(CommandOutputType.ALL_OUTPUT);
            reply.setSuccessCount(1);
            reply.getMessages().add(new CommandOutputMessage(
                    true, "commands.time.query.daytime", new String[] {"13000"}, ""));
            acceptor.transport.get().sendToFrontend(reply);
            JavaPacketReader answer = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x79, answer.readVarInt(), "a command's reply is system chat");
            byte[] replied = answer.readRemaining();
            String shown = readNbtText(Arrays.copyOf(replied, replied.length - 1));
            check(shown.contains("commands.time.query.daytime") && shown.contains("13000"),
                    "the reply keeps its key and its value: " + shown);
            check(new String(replied, java.nio.charset.StandardCharsets.ISO_8859_1)
                            .contains("commands.time.query.daytime: %s"),
                    "a client without the key is shown the value through the fallback");
        }
    }

    private void bedrockTabList() throws Exception {
        BedrockTabList roster = new BedrockTabList();
        UUID gamertag = UUID.randomUUID();
        UUID coloured = UUID.randomUUID();
        UUID foreign = UUID.randomUUID();

        BedrockTabList.Update added = roster.apply(playerList(
                PlayerListPacket.Action.ADD,
                Map.of(gamertag, "Cool Guy 42", coloured, "§cRed§r", foreign, "こん")));
        equal(3, added.added().size(), "three players are new");
        check(added.removed().isEmpty(), "and none have left");
        Map<UUID, TabListEntry> byId = new java.util.HashMap<>();
        for (TabListEntry entry : added.added()) {
            byId.put(entry.playerId(), entry);
        }
        equal("Cool_Guy_42", byId.get(gamertag).name(), "a gamertag's spaces become underscores");
        check(byId.get(gamertag).displayName() != null, "and the real name is still drawn");
        equal("Red", byId.get(coloured).name(), "section codes are not part of a profile name");
        equal(foreign.toString().substring(0, 8), byId.get(foreign).name(),
                "a name with nothing legal in it falls back to the head of its own uuid");

        check(roster.apply(playerList(PlayerListPacket.Action.ADD, Map.of(gamertag, "Cool Guy 42")))
                .isEmpty(), "a player already listed under the same name is not added twice");
        equal(3, roster.snapshot().size(), "and the roster still holds three");

        check(roster.apply(playerList(PlayerListPacket.Action.ADD,
                        Map.of(gamertag, "§7[VIP]§r §6Cool Guy 42§r §7Money: §a$1,000"))).isEmpty(),
                "a rank and money the backend adds to a listed name leave the tab list as it was");
        equal("Cool Guy 42", BedrockTabList.plainName("§7[VIP+]§r §eCool Guy 42§r\n§7Money: §a$37"),
                "the tab list keeps the gamertag alone");
        equal("Cool Guy 42", BedrockTabList.plainName("[VIP+] [OWNER] Cool Guy 42 Money: $5"),
                "however many rank tags come first");
        equal("Steve", BedrockTabList.plainName("Steve"), "and a plain name stays as it is");
        check(new BedrockTabList().ensureListed(UUID.randomUUID(), "Steve").displayName() != null,
                "a name Java could write itself is still sent, or the rank and money of its team are drawn around it");

        UUID arriving = UUID.randomUUID();
        BedrockTabList.Update mixed = roster.apply(mixedPlayerList(arriving, "Late", gamertag));
        equal(1, mixed.added().size(), "one player arrived in a packet that also removed one");
        equal(arriving, mixed.added().get(0).playerId(), "and it is the one that was added");
        equal(List.of(gamertag), mixed.removed(), "the other left in the same packet");

        Map<UUID, String> crowd = new java.util.LinkedHashMap<>();
        for (int index = 0; index < BedrockTabList.MAX_ENTRIES + 8; index++) {
            crowd.put(UUID.randomUUID(), "Player" + index);
        }
        roster.apply(playerList(PlayerListPacket.Action.ADD, crowd));
        equal(BedrockTabList.MAX_ENTRIES, roster.snapshot().size(), "the roster is bounded");
    }

    /**
     * The scoreboard, translated as the hub's own board arrives.
     *
     * <p>The three things this pins are the three the editions disagree on: an objective is declared
     * by being shown, so a line that arrives before its objective has to wait rather than be lost; a
     * line is identified by a number rather than by its text, so two lines reading the same thing
     * stay two lines; and a sidebar Bedrock sorts ascending has to be sent negated, because Java's
     * own order is fixed.
     */
    private void bedrockScoreboard() throws Exception {
        BedrockScoreboard board = new BedrockScoreboard(
                entityId -> entityId == 77L ? "Steve" : null);

        // The hub sends its lines before it has said what objective they belong to.
        check(board.apply(scores(
                        fakeScore(1, "hub", 6, ""),
                        fakeScore(2, "hub", 5, "§fKills: §c0")))
                .isEmpty(), "a line for an objective Java has never heard of waits");

        List<BedrockScoreboard.Change> shown = board.apply(
                displayObjective("sidebar", "hub", "§sluibara2 §dNetwork", 1));
        check(shown.get(0) instanceof BedrockScoreboard.ObjectiveShown objective
                        && objective.objectiveId().equals("hub")
                        && !objective.alreadyDeclared(),
                "the objective is declared first");
        List<BedrockScoreboard.LineSet> lines = linesOf(shown);
        equal(2, lines.size(), "both held lines follow it");
        equal(6, lines.get(0).sortValue(), "a descending objective keeps its own scores");
        check(lines.get(0).drawnValue() == null, "and needs nothing drawn over them");
        check(!lines.get(0).owner().startsWith("#"),
                "an owner never begins with the character that hides a line");
        check(!lines.get(0).owner().equals(lines.get(1).owner()),
                "and two lines are two owners, whatever they read");
        BedrockScoreboard.Change last = shown.get(shown.size() - 1);
        check(last instanceof BedrockScoreboard.ObjectiveDisplayed displayed
                        && displayed.slot() == BedrockScoreboard.SLOT_SIDEBAR
                        && displayed.objectiveId().equals("hub"),
                "and the sidebar is what it is put in");

        // A hub restates its objective to change the title; re-declaring it would empty the board.
        List<BedrockScoreboard.Change> again = board.apply(
                displayObjective("sidebar", "hub", "§sluibara2 §dNetwork", 1));
        check(again.get(0) instanceof BedrockScoreboard.ObjectiveShown restated
                        && restated.alreadyDeclared(),
                "an objective already declared is changed rather than added");
        check(linesOf(again).isEmpty(), "and its lines are not sent a second time");

        // The player's own line is addressed to the player, because that is what Java matches the
        // tab list and the below-name slot against.
        List<BedrockScoreboard.Change> mine = board.apply(scores(
                new ScoreInfo(9, "hub", 12, ScoreInfo.ScorerType.PLAYER, 77L)));
        equal("Steve", linesOf(mine).get(0).owner(), "a line owned by a player carries their name");

        // A removal names a scoreboard id rather than an owner, so the owner it means is only
        // known from a line already held.
        List<BedrockScoreboard.Change> gone = board.apply(scores(new ScoreInfo(2, "hub", 0)));
        check(gone.get(0) instanceof BedrockScoreboard.LineReset reset
                        && reset.owner().equals(lines.get(1).owner())
                        && "hub".equals(reset.objectiveId()),
                "a removal that names its objective resets that line in it");
        check(board.apply(scores(new ScoreInfo(2, "hub", 0))).isEmpty(),
                "and removing a line already gone says nothing");
        check(board.apply(scores(new ScoreInfo(1, "", 0))).get(0)
                        instanceof BedrockScoreboard.LineReset everywhere
                        && everywhere.objectiveId() == null,
                "a removal with no objective at all resets that line in every objective");

        RemoveObjectivePacket removal = new RemoveObjectivePacket();
        removal.setObjectiveId("hub");
        check(board.apply(removal).get(0) instanceof BedrockScoreboard.ObjectiveRemoved,
                "and the objective itself can be taken away");
        check(board.isEmpty(), "which takes its lines with it");
        check(board.apply(removal).isEmpty(), "removing it again says nothing");

        // An ascending sidebar is the one Java cannot draw as it is told it.
        BedrockScoreboard ascending = new BedrockScoreboard(entityId -> null);
        ascending.apply(displayObjective("sidebar", "up", "Up", BedrockScoreboard.SORT_ASCENDING));
        BedrockScoreboard.LineSet line = linesOf(
                ascending.apply(scores(fakeScore(1, "up", 3, "third")))).get(0);
        equal(-3, line.sortValue(), "an ascending objective is sorted by the negated score");
        check(line.drawnValue() != null, "and draws the real number over it");

        BedrockScoreboard quiet = new BedrockScoreboard(entityId -> null, true);
        quiet.apply(scores(fakeScore(1, "side", 3, "third")));
        BedrockScoreboard.LineSet held = linesOf(quiet.apply(
                displayObjective("sidebar", "side", "Side", 1))).get(0);
        check(held.drawnValue() != null && Arrays.equals(held.drawnValue().toNbt(),
                        org.endstone.endlinkjava.protocol.latest.Java776Text.literal("").toNbt()),
                "a server can hide the numbers of its sidebar");
        equal(3, held.sortValue(), "which leaves the order alone");
        quiet.apply(displayObjective("belowname", "health", "HP", 1));
        check(linesOf(quiet.apply(scores(fakeScore(2, "health", 20, "x")))).get(0).drawnValue() == null,
                "and the numbers of any other place");
        List<BedrockScoreboard.Change> cleared = quiet.apply(displayObjective("sidebar", "", "", 0));
        check(cleared.size() == 1 && cleared.get(0) instanceof BedrockScoreboard.ObjectiveDisplayed empty
                        && empty.slot() == BedrockScoreboard.SLOT_SIDEBAR && empty.objectiveId().isEmpty(),
                "showing no objective empties the sidebar");
        check(quiet.apply(displayObjective("sidebar", "", "", 0)).isEmpty(), "once");
    }

    /** The scoreboard as the Java client is told it, read off the socket. */
    private void scoreboardRelay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);

            acceptor.transport.get().sendToFrontend(
                    displayObjective("sidebar", "hub", "§sluibara2 §dNetwork", 1));

            JavaPacketReader objective = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x6a, objective.readVarInt(), "set_objective reaches the client");
            equal("hub", objective.readString(64), "under the backend's own objective name");
            equal(Java776ClientboundEncoder.OBJECTIVE_ADD, objective.readUnsignedByte(),
                    "as a declaration");
            equal("luibara2 Network", readComponentText(objective), "with the title as a component");
            equal(0, objective.readVarInt(), "drawn as an integer");
            check(!objective.readBoolean(), "with no number format of its own");
            objective.requireFullyRead();

            JavaPacketReader displayed = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x62, displayed.readVarInt(), "set_display_objective follows it");
            equal(BedrockScoreboard.SLOT_SIDEBAR, displayed.readVarInt(), "in the sidebar");
            equal("hub", displayed.readString(64), "naming the same objective");
            displayed.requireFullyRead();

            acceptor.transport.get().sendToFrontend(
                    scores(fakeScore(4, "hub", 5, "§fKills: §c0")));

            JavaPacketReader score = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x6e, score.readVarInt(), "set_score carries the line");
            check(!score.readString(64).startsWith("#"),
                    "owned by something a Java client will draw");
            equal("hub", score.readString(64), "in that objective");
            equal(5, score.readVarInt(), "at the score the backend gave it");
            check(score.readBoolean(), "with its text as a display component");
            equal("Kills: 0", readComponentText(score), "which is what the line reads");
            check(!score.readBoolean(), "and the real number needs nothing drawn over it");
            score.requireFullyRead();
        }
    }

    /** Only the lines out of a batch of changes, in the order they were produced. */
    private static List<BedrockScoreboard.LineSet> linesOf(List<BedrockScoreboard.Change> changes) {
        List<BedrockScoreboard.LineSet> lines = new java.util.ArrayList<>();
        for (BedrockScoreboard.Change change : changes) {
            if (change instanceof BedrockScoreboard.LineSet line) {
                lines.add(line);
            }
        }
        return lines;
    }

    private static SetDisplayObjectivePacket displayObjective(
            String slot,
            String objectiveId,
            String title,
            int sortOrder
    ) {
        SetDisplayObjectivePacket packet = new SetDisplayObjectivePacket();
        packet.setDisplaySlot(slot);
        packet.setObjectiveId(objectiveId);
        packet.setDisplayName(title);
        packet.setCriteria("dummy");
        packet.setSortOrder(sortOrder);
        return packet;
    }

    private static ScoreInfo fakeScore(long scoreboardId, String objectiveId, int score, String name) {
        return new ScoreInfo(scoreboardId, objectiveId, score, name);
    }

    private static SetScorePacket scores(ScoreInfo... infos) {
        SetScorePacket packet = new SetScorePacket();
        packet.getInfos().addAll(List.of(infos));
        return packet;
    }

    /**
     * The visible text of one NBT component read out of the middle of a packet.
     *
     * <p>{@link #readNbtText} takes a whole payload; a scoreboard packet carries its component
     * between other fields, so this consumes exactly the component and leaves the reader on what
     * follows it.
     */
    private static String readComponentText(JavaPacketReader reader) throws Exception {
        equal(10, reader.readUnsignedByte(), "NBT root compound");
        StringBuilder text = new StringBuilder();
        readComponentBody(reader, text);
        return text.toString();
    }

    private static void readComponentBody(JavaPacketReader reader, StringBuilder text)
            throws Exception {
        while (true) {
            int tag = reader.readUnsignedByte();
            if (tag == 0) {
                return;
            }
            String name = readNbtString(reader);
            switch (tag) {
                case 1 -> reader.readUnsignedByte();
                case 8 -> {
                    String value = readNbtString(reader);
                    if ("text".equals(name) || "translate".equals(name)) {
                        text.append(value);
                    }
                }
                case 9 -> {
                    equal(10, reader.readUnsignedByte(), "NBT list of compounds");
                    int count = reader.readInt();
                    for (int index = 0; index < count; index++) {
                        readComponentBody(reader, text);
                    }
                }
                default -> throw new AssertionError("unexpected NBT tag " + tag + " for " + name);
            }
        }
    }

    /** An NBT string: a two-byte length and that many bytes, which is not a Java protocol string. */
    private static String readNbtString(JavaPacketReader reader) throws Exception {
        int length = reader.readUnsignedShort();
        return new String(reader.readBytes(length), java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * A backend switch, which reaches a Java client as a world change.
     *
     * <p>Endlink hands a player from one backend to the next inside one connection and tells the
     * client about it with a dimension change. This is the whole of what that has to become: the
     * client is respawned into the named world, put where the packet says, told its board is gone
     * and given its inventory back - and the backend is told the change landed, because Endlink
     * waits eight seconds for that before falling back to a timer.
     */
    private void worldSwitch() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);

            // A board from the server being left, so the removal that follows has something to take.
            acceptor.transport.get().sendToFrontend(
                    displayObjective("sidebar", "hub", "Hub", 1));
            expectPacketId(client, 0x6a, "the old server's objective");
            expectPacketId(client, 0x62, "shown in the sidebar");

            ChangeDimensionPacket change = new ChangeDimensionPacket();
            change.setDimension(1);
            change.setPosition(Vector3f.from(120.5F, 70.62F, -40.5F));
            change.setRespawn(true);
            acceptor.transport.get().sendToFrontend(change);

            JavaPacketReader respawn = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x52, respawn.readVarInt(), "respawn reaches the client");
            respawn.readVarInt();                                 // dimension type id
            equal("minecraft:the_nether", respawn.readString(256), "into the world named");
            respawn.readLong();                                   // hashed seed
            equal(0, (int) respawn.readByte(), "survival game mode");
            equal(-1, (int) respawn.readByte(), "and no previous one");
            check(!respawn.readBoolean(), "not a debug world");
            check(!respawn.readBoolean(), "not a flat one");
            check(!respawn.readBoolean(), "with no death location");
            equal(0, respawn.readVarInt(), "no portal cooldown");
            equal(32, respawn.readVarInt(), "the nether's own sea level");
            equal(Java776ClientboundEncoder.KEEP_ALL_DATA, (int) respawn.readByte(),
                    "keeping what a world change keeps rather than what a death does");
            respawn.requireFullyRead();

            JavaPacketReader centre = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x5e, centre.readVarInt(), "the chunk cache is recentred");
            equal(7, centre.readVarInt(), "on the column the player lands in");
            equal(-3, centre.readVarInt(), "on both axes");
            centre.requireFullyRead();

            JavaPacketReader teleport = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x48, teleport.readVarInt(), "and the player is put there");
            teleport.readVarInt();                                // teleport id
            equal(120.5, teleport.readDouble(), "the x the backend named");
            double arrivedY = teleport.readDouble();
            check(arrivedY >= 70.62 && arrivedY < 70.63, "never under the height the backend named");
            equal(-40.5, teleport.readDouble(), "and the z the backend named");

            JavaPacketReader gone = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x6a, gone.readVarInt(), "the old server's objective is taken away");
            equal("hub", gone.readString(64), "by name");
            equal(Java776ClientboundEncoder.OBJECTIVE_REMOVE, gone.readUnsignedByte(),
                    "as a removal, which carries nothing else");
            gone.requireFullyRead();

            PlayerActionPacket landed = awaitPacket(
                    acceptor, PlayerActionPacket.class, "the dimension change acknowledgment");
            equal(PlayerActionType.DIMENSION_CHANGE_SUCCESS, landed.getAction(),
                    "which is what Endlink advances the handover on");
        }
    }

    /**
     * The loading screen a backend switch opens, and the packet that closes it.
     *
     * <p>A handover reaches its new backend as an ordinary join, and this side declares a loading
     * screen for it exactly as a real client does. What a real client then does - and what this did
     * not - is end it once the new world has drawn. A backend never told the loading screen ended
     * holds the player at the spawn it chose: their input arrives and is acted on by nothing, their
     * own client walks away and their body does not, and nothing they stand on fires. Measured
     * before the fix: the backend's chunk publisher sat at {@code (0, 101, 0)} through an
     * eight-second sprint; after it, {@code (-16, 101, 0)} then {@code (-32, 98, 0)}.
     *
     * <p>The other half is <em>which</em> arrival ends it. A handover inside one dimension is sent
     * as two changes, through a dimension picked for being the wrong one, and ending the screen on
     * the first is not merely early - the host reads it as the acknowledgment for the whole handover
     * and finishes it before the real world has been named.
     */
    private void worldSwitchLoadingScreen() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);

            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            // The join's own pair: the screen is declared by Start Game and ended here. Awaiting the
            // initialization drains it, so what follows is only what the switch produces.
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);

            // The handover: the new backend's own Start Game, which is what declares the loading
            // screen this is about, and then the two changes the host bounces the player through.
            sendBackendStartGame(acceptor, 55L);
            ServerboundLoadingScreenPacket declared = awaitPacket(
                    acceptor, ServerboundLoadingScreenPacket.class, "the new loading screen");
            equal(ServerboundLoadingScreenPacketType.START_LOADING_SCREEN, declared.getType(),
                    "a new backend is joined with a loading screen, as a real client joins one");

            // The world the player only passes through. The backend declared the overworld.
            changeDimension(acceptor, 2, 2008.5F, 65.62F, 2008.5F);
            awaitPacket(acceptor, PlayerActionPacket.class, "the acknowledgment for that change");
            deliverAirColumn(acceptor, client, 125, 125);
            expectNoPacket(acceptor, ServerboundLoadingScreenPacket.class,
                    "a world passed through does not end the loading screen");

            // The world the backend itself declared, which is arriving. Endlink seeds it with empty
            // columns before the backend's own arrive, and an empty column is not ground: ending the
            // screen on it drops the player through the world before the real one lands.
            changeDimension(acceptor, 0, 8.5F, 65.62F, 8.5F);
            awaitPacket(acceptor, PlayerActionPacket.class, "the acknowledgment for that change");
            deliverAirColumn(acceptor, client, 0, 0);
            expectNoPacket(acceptor, ServerboundLoadingScreenPacket.class,
                    "a column of nothing does not end the loading screen");
            deliverSolidColumn(acceptor, client, 0, 0);
            ServerboundLoadingScreenPacket ended = awaitPacket(
                    acceptor, ServerboundLoadingScreenPacket.class, "the loading screen ending");
            equal(ServerboundLoadingScreenPacketType.END_LOADING_SCREEN, ended.getType(),
                    "which is what a backend waits on before it will simulate the player");
        }
    }

    private static void changeDimension(
            RecordingAcceptor acceptor,
            int dimension,
            float x,
            float y,
            float z
    ) {
        ChangeDimensionPacket change = new ChangeDimensionPacket();
        change.setDimension(dimension);
        change.setPosition(Vector3f.from(x, y, z));
        change.setRespawn(true);
        acceptor.transport.get().sendToFrontend(change);
    }

    /**
     * Delivers one column of nothing but air, the way a backend does: the column packet carries no
     * blocks and asks to be asked, and every section it is asked for is answered "all air".
     */
    private static void deliverAirColumn(
            RecordingAcceptor acceptor,
            Client client,
            int chunkX,
            int chunkZ
    ) throws Exception {
        LevelChunkPacket column = new LevelChunkPacket();
        column.setChunkX(chunkX);
        column.setChunkZ(chunkZ);
        column.setRequestSubChunks(true);
        column.setData(Unpooled.buffer(0));
        acceptor.transport.get().sendToFrontend(column);

        SubChunkRequestPacket request = awaitPacket(
                acceptor, SubChunkRequestPacket.class, "the column's own sub-chunk request");
        SubChunkPacket reply = new SubChunkPacket();
        reply.setCenterPosition(request.getSubChunkPosition());
        reply.setDimension(request.getDimension());
        reply.setCacheEnabled(false);
        for (Vector3i offset : request.getPositionOffsets()) {
            SubChunkData section = new SubChunkData();
            section.setPosition(offset);
            section.setResult(SubChunkRequestResult.SUCCESS_ALL_AIR);
            reply.getSubChunks().add(section);
        }
        acceptor.transport.get().sendToFrontend(reply);
        // The column reaching the client is what says it was assembled rather than dropped.
        readUntil(client, 0x2d);
    }

    /** The same column with every section filled with one real block, as a backend sends ground. */
    private static void deliverSolidColumn(
            RecordingAcceptor acceptor,
            Client client,
            int chunkX,
            int chunkZ
    ) throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        int solid = -1;
        for (int index = 1; index < mapping.size() && solid < 0; index++) {
            int state = mapping.javaStateForPaletteIndex(index);
            if (state != BedrockBlockMapping.UNMAPPED && state != 0) {
                solid = index;
            }
        }
        check(solid > 0, "the palette has a block that is not air");
        // Sub-chunk version 8, one storage, one bit a block, every block palette entry zero.
        ByteBuf section = Unpooled.buffer();
        section.writeByte(8).writeByte(1).writeByte((1 << 1) | 1);
        section.writeZero(4096 / 32 * 4);
        // The palette's size and its entry are zig-zag VarInts, as Bedrock writes them on the wire.
        section.writeByte(1 << 1);
        int value = solid << 1;
        while ((value & ~0x7f) != 0) {
            section.writeByte((value & 0x7f) | 0x80);
            value >>>= 7;
        }
        section.writeByte(value);
        byte[] bytes = new byte[section.readableBytes()];
        section.readBytes(bytes);
        section.release();

        LevelChunkPacket column = new LevelChunkPacket();
        column.setChunkX(chunkX);
        column.setChunkZ(chunkZ);
        column.setRequestSubChunks(true);
        column.setData(Unpooled.buffer(0));
        acceptor.transport.get().sendToFrontend(column);

        SubChunkRequestPacket request = awaitPacket(
                acceptor, SubChunkRequestPacket.class, "the column's own sub-chunk request");
        SubChunkPacket reply = new SubChunkPacket();
        reply.setCenterPosition(request.getSubChunkPosition());
        reply.setDimension(request.getDimension());
        reply.setCacheEnabled(false);
        for (Vector3i offset : request.getPositionOffsets()) {
            SubChunkData data = new SubChunkData();
            data.setPosition(offset);
            data.setResult(SubChunkRequestResult.SUCCESS);
            data.setData(Unpooled.wrappedBuffer(bytes));
            reply.getSubChunks().add(data);
        }
        acceptor.transport.get().sendToFrontend(reply);
        client.read(FRAME_BYTES);
    }

    /** Fails if a packet of this kind arrives at all within a bounded wait. */
    private static void expectNoPacket(
            RecordingAcceptor acceptor,
            Class<? extends BedrockPacket> type,
            String detail
    ) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(750);
        while (System.nanoTime() < deadline) {
            BedrockPacket packet = acceptor.connection.sent.poll(150, TimeUnit.MILLISECONDS);
            if (type.isInstance(packet)) {
                throw new AssertionError(detail);
            }
        }
    }

    private void tabListRelay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);

            UUID listed = UUID.randomUUID();
            acceptor.transport.get().sendToFrontend(
                    playerList(PlayerListPacket.Action.ADD, Map.of(listed, "Cool Guy")));

            JavaPacketReader update = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x46, update.readVarInt(), "player_info_update reaches the client");
            equal(0x29, update.readUnsignedByte(), "as a listed addition with a display name");
            equal(1, update.readVarInt(), "one entry");
            equal(listed, update.readUuid(), "the player who joined");
            equal("Cool_Guy", update.readString(16), "under a legal profile name");
            equal(0, update.readVarInt(), "with no skin");
            check(update.readBoolean(), "listed");
            check(update.readBoolean(), "and drawn under its real name");

            // Listing the same player again says nothing, which is what the removal that follows
            // proves: it is the next packet the client sees.
            acceptor.transport.get().sendToFrontend(
                    playerList(PlayerListPacket.Action.ADD, Map.of(listed, "Cool Guy")));
            acceptor.transport.get().sendToFrontend(
                    playerList(PlayerListPacket.Action.REMOVE, Map.of(listed, "")));

            JavaPacketReader removal = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x45, removal.readVarInt(), "player_info_remove reaches the client");
            equal(1, removal.readVarInt(), "one departure");
            equal(listed, removal.readUuid(), "the player who left");
            removal.requireFullyRead();
        }
    }

    private void playerNameTagRelay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);

            UUID other = UUID.randomUUID();
            acceptor.transport.get().sendToFrontend(
                    playerList(PlayerListPacket.Action.ADD, Map.of(other, "Caseoh10tons")));
            JavaPacketReader listed = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x46, listed.readVarInt(), "the player is listed");

            AddPlayerPacket add = new AddPlayerPacket();
            add.setUuid(other);
            add.setUsername("Caseoh10tons");
            add.setRuntimeEntityId(77L);
            add.setUniqueEntityId(78L);
            add.setPosition(Vector3f.from(1.5F, 65.62F, -2.25F));
            add.setRotation(Vector3f.from(0F, 90F, 0F));
            acceptor.transport.get().sendToFrontend(add);
            readUntil(client, 0x01);

            SetEntityDataPacket tag = new SetEntityDataPacket();
            tag.setRuntimeEntityId(77L);
            EntityDataMap metadata = new EntityDataMap();
            metadata.putType(EntityDataTypes.NAME, "§7[VIP]§r §eCaseoh10tons§r\n§7Money: §a$37,630");
            tag.setMetadata(metadata);
            acceptor.transport.get().sendToFrontend(tag);

            JavaPacketReader team = new JavaPacketReader(readUntil(client, 0x6D));
            equal("ve_" + other.toString().substring(0, 8), team.readString(16),
                    "their own scoreboard team carries the tag above the head");
            equal(0, team.readUnsignedByte(), "created");
            // display name, prefix and suffix components follow, then visibility, collision,
            // colour and flags - the components are NBT, so only the envelope is checked here.
        }
    }

    /**
     * One player list packet as the 1.26 codec produces it: the action belongs to each entry, and the
     * packet's own deprecated action carries only the first one.
     */
    @SuppressWarnings("deprecation")
    private static PlayerListPacket playerList(PlayerListPacket.Action action, Map<UUID, String> players) {
        PlayerListPacket packet = new PlayerListPacket();
        packet.setAction(action);
        for (Map.Entry<UUID, String> player : players.entrySet()) {
            PlayerListPacket.Entry entry = new PlayerListPacket.Entry(player.getKey());
            entry.setAction(action);
            entry.setName(player.getValue());
            packet.getEntries().add(entry);
        }
        return packet;
    }

    /** One packet that both adds and removes, which one entry-per-action packet is free to do. */
    private static PlayerListPacket mixedPlayerList(UUID arriving, String name, UUID leaving) {
        PlayerListPacket packet = new PlayerListPacket();
        PlayerListPacket.Entry added = new PlayerListPacket.Entry(arriving);
        added.setAction(PlayerListPacket.Action.ADD);
        added.setName(name);
        PlayerListPacket.Entry removed = new PlayerListPacket.Entry(leaving);
        removed.setAction(PlayerListPacket.Action.REMOVE);
        packet.getEntries().add(added);
        packet.getEntries().add(removed);
        return packet;
    }

    private void playerBodyRelay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);

            UUID other = UUID.randomUUID();
            acceptor.transport.get().sendToFrontend(
                    playerList(PlayerListPacket.Action.ADD, Map.of(other, "Steve")));
            JavaPacketReader listed = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x46, listed.readVarInt(), "the player is listed before their body arrives");

            AddPlayerPacket add = new AddPlayerPacket();
            add.setUuid(other);
            add.setUsername("Steve");
            add.setRuntimeEntityId(77L);
            add.setUniqueEntityId(78L);
            add.setPosition(org.cloudburstmc.math.vector.Vector3f.from(1.5F, 64F, -2.25F));
            add.setRotation(org.cloudburstmc.math.vector.Vector3f.from(-45F, 90F, 180F));
            acceptor.transport.get().sendToFrontend(add);

            JavaPacketReader spawn = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x01, spawn.readVarInt(), "add_entity reaches the client");
            int entityId = spawn.readVarInt();
            check(entityId != 1, "another player never takes the local player's own entity id");
            equal(other, spawn.readUuid(), "the body carries the uuid the tab list knows");
            check(spawn.readVarInt() > 0, "and a player entity type out of the generated catalog");
            equal(1.5D, spawn.readDouble(), "x");
            check(Math.abs(spawn.readDouble() - 64D) < 1e-3,
                    "a player is added where their feet are");
            equal(-2.25D, spawn.readDouble(), "z");
            equal(0, spawn.readUnsignedByte(), "at rest");
            equal(224, spawn.readUnsignedByte(), "pitch");
            equal(64, spawn.readUnsignedByte(), "yaw");
            equal(128, spawn.readUnsignedByte(), "head yaw");

            JavaPacketReader spawnHead = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x53, spawnHead.readVarInt(), "a spawned body is told which way its head points");
            equal(entityId, spawnHead.readVarInt(), "the same entity");
            JavaPacketReader spawnSkin = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x63, spawnSkin.readVarInt(), "a spawned player shows their outer skin layers");
            equal(entityId, spawnSkin.readVarInt(), "the same player");
            equal(16, spawnSkin.readByte() & 0xFF, "at the index Avatar keeps them in");
            equal(0, spawnSkin.readVarInt(), "as a byte");
            equal(0x7f, spawnSkin.readByte() & 0xFF, "every layer");

            // A delta that names only Z: everything else must come back from what was remembered.
            MoveEntityDeltaPacket move = new MoveEntityDeltaPacket();
            move.setRuntimeEntityId(77L);
            move.getFlags().add(MoveEntityDeltaPacket.Flag.HAS_Z);
            move.setZ(-8.5F);
            move.setOnGround(true);
            acceptor.transport.get().sendToFrontend(move);

            JavaPacketReader sync = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x23, sync.readVarInt(), "entity_position_sync reaches the client");
            equal(entityId, sync.readVarInt(), "the same entity");
            equal(1.5D, sync.readDouble(), "the x the delta did not name is remembered");
            check(Math.abs(sync.readDouble() - 64D) < 1e-3, "and so is the y");
            equal(-8.5D, sync.readDouble(), "and the z it did name has moved");
            for (int axis = 0; axis < 3; axis++) {
                sync.readDouble();
            }
            equal(90F, sync.readFloat(), "the yaw is remembered too");
            equal(-45F, sync.readFloat(), "and the pitch");
            check(sync.readBoolean(), "on ground");

            // The removal names the unique id, where every movement named the runtime one.
            RemoveEntityPacket remove = new RemoveEntityPacket();
            remove.setUniqueEntityId(78L);
            acceptor.transport.get().sendToFrontend(remove);

            JavaPacketReader removed = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x4d, removed.readVarInt(), "remove_entities reaches the client");
            equal(1, removed.readVarInt(), "one body left");
            equal(entityId, removed.readVarInt(), "and it is the one that was drawn");
            removed.requireFullyRead();
        }
    }

    private void bedrockEntityTracker() throws Exception {
        BedrockEntityTracker tracker = new BedrockEntityTracker(1);
        UUID first = UUID.randomUUID();
        BedrockEntityTracker.Tracked tracked =
                tracker.spawn(10L, 11L, first, 1.0, 64.0, 2.0, 90F, 0F, 90F, 156, "minecraft:pig");
        check(tracked != null, "a new entity is named");
        check(tracked.entityId() != 1, "and never takes the local player's own id");
        equal(156, tracked.entityType(), "it keeps the type it was drawn as");
        equal("minecraft:pig", tracked.javaIdentifier(),
                "and the name that goes with it, which is what names its voice");
        equal(0, tracked.itemCount(), "nothing that is not a stack carries a count");
        check(tracker.spawn(10L, 11L, first, 0, 0, 0, 0F, 0F, 0F, 156, "minecraft:pig") == null,
                "an entity that arrives twice is not drawn twice");
        check(tracker.spawn(10L, 99L, first, 0, 0, 0, 0F, 0F, 0F, 156, "minecraft:pig") == null,
                "nor when only its unique id is new");

        check(tracker.byRuntimeId(10L) == tracked, "movement finds it by its runtime id");
        check(tracker.byRuntimeId(11L) == null, "and not by its unique id");

        check(tracker.move(tracked, null, null, 8.0, null, null, null, false),
                "naming one axis is a move");
        equal(1.0D, tracked.x(), "the axes left out are remembered");
        equal(8.0D, tracked.z(), "and the one named has changed");
        check(!tracker.move(tracked, 1.0, 64.0, 8.0, 90F, 0F, 90F, false),
                "a repeat of what is already true is not a move");
        check(!tracker.turnHead(tracked, 90F), "and a head already pointing that way does not turn");
        check(tracker.turnHead(tracked, 180F), "one pointing elsewhere does");
        equal(180F, tracked.headYaw(), "and keeps it");

        equal(1, tracker.all().size(), "one entity is being drawn");
        // The removal hands back what it forgot rather than only its id, because one of the
        // backend's entities may be drawn by several of Java's - a name tag of three lines is one
        // per line - and every one of them has to go with it.
        check(tracker.remove(11L) == tracked, "the removal finds it by its unique id");
        check(tracker.remove(11L) == null, "removing it again finds nothing");
        check(tracker.byRuntimeId(10L) == null, "and its runtime id is forgotten with it");
        equal(0, tracker.size(), "nothing is left");

        for (int index = 0; index < BedrockEntityTracker.MAX_ENTITIES + 4; index++) {
            tracker.spawn(1_000L + index, 2_000_000L + index, UUID.randomUUID(),
                    0, 0, 0, 0F, 0F, 0F, 156, "minecraft:pig");
        }
        equal(BedrockEntityTracker.MAX_ENTITIES, tracker.size(), "the tracker is bounded");
    }

    private void bedrockMovementInput() throws Exception {
        BedrockMovementInput movement = new BedrockMovementInput();

        // The first tick has nothing to measure against, so it is a standing tick by construction.
        BedrockMovementInput.Tick first = movement.next(0, 64, 0, 0F, true, false, null, 50L);
        check(first.delta().getX() == 0F && first.delta().getZ() == 0F,
                "the first tick moved nothing horizontally");
        check(first.delta().getY() < 0F,
                "and reports the fall a real client reports while standing on the ground");
        check(first.input().contains(PlayerAuthInputData.BLOCK_BREAKING_DELAY_ENABLED),
                "a real client sets the block breaking delay on every tick, so this does too");
        check(first.input().contains(PlayerAuthInputData.VERTICAL_COLLISION),
                "standing on the ground is a vertical collision");
        check(!first.input().contains(PlayerAuthInputData.UP), "and nothing is being held");

        // Facing south (yaw 0), walking forward is +Z at about a walk's pace.
        BedrockMovementInput.Tick forward = movement.next(0, 64, 0.13, 0F, true, false, null, 100L);
        check(Math.abs(forward.delta().getZ() - 0.13F) < 1e-4F, "the delta is the tick's movement");
        check(forward.input().contains(PlayerAuthInputData.UP), "walking forward holds UP");
        check(!forward.input().contains(PlayerAuthInputData.DOWN)
                        && !forward.input().contains(PlayerAuthInputData.LEFT)
                        && !forward.input().contains(PlayerAuthInputData.RIGHT),
                "and nothing else");
        check(Math.abs(forward.move().getY() - 1F) < 1e-4F, "the move vector is a full axis forward");
        check(Math.abs(forward.move().getX()) < 1e-4F, "and nothing sideways");

        // Facing west (yaw 90), the same forward walk is -X in the world.
        BedrockMovementInput movingWest = new BedrockMovementInput();
        movingWest.next(0, 64, 0, 90F, true, false, null, 150L);
        BedrockMovementInput.Tick west = movingWest.next(-0.13, 64, 0, 90F, true, false, null, 200L);
        check(west.input().contains(PlayerAuthInputData.UP),
                "forward is forward whichever way the player faces");
        check(Math.abs(west.move().getY() - 1F) < 1e-4F, "and the move vector says so");

        // Strafing: positive strafe is to the player's left, which facing south is +X.
        BedrockMovementInput strafing = new BedrockMovementInput();
        strafing.next(0, 64, 0, 0F, true, false, null, 250L);
        BedrockMovementInput.Tick left = strafing.next(0.13, 64, 0, 0F, true, false, null, 300L);
        check(left.input().contains(PlayerAuthInputData.LEFT), "moving to the player's left holds LEFT");
        check(!left.input().contains(PlayerAuthInputData.UP), "and not forward");

        // A diagonal is named twice: by each axis, and in its own right.
        BedrockMovementInput diagonal = new BedrockMovementInput();
        diagonal.next(0, 64, 0, 0F, true, false, null, 350L);
        BedrockMovementInput.Tick both = diagonal.next(0.09, 64, 0.09, 0F, true, false, null, 400L);
        check(both.input().contains(PlayerAuthInputData.UP)
                        && both.input().contains(PlayerAuthInputData.LEFT)
                        && both.input().contains(PlayerAuthInputData.UP_LEFT),
                "a forward-left diagonal");

        // Leaving the ground upwards is a jump, and only on the tick it starts.
        BedrockMovementInput jumping = new BedrockMovementInput();
        jumping.next(0, 64, 0, 0F, true, false, null, 450L);
        BedrockMovementInput.Tick leaving = jumping.next(0, 64.42, 0, 0F, false, false, null, 500L);
        check(leaving.input().contains(PlayerAuthInputData.START_JUMPING)
                        && leaving.input().contains(PlayerAuthInputData.JUMPING),
                "the tick that leaves the ground upwards is a jump");
        check(!leaving.input().contains(PlayerAuthInputData.VERTICAL_COLLISION),
                "and it is no longer standing on anything");
        BedrockMovementInput.Tick rising = jumping.next(0, 64.75, 0, 0F, false, false, null, 550L);
        check(!rising.input().contains(PlayerAuthInputData.START_JUMPING),
                "the ticks after it are not");

        // A collision the client reports is passed on, because the backend simulates against it.
        BedrockMovementInput colliding = new BedrockMovementInput();
        check(colliding.next(0, 64, 0, 0F, true, true, null, 600L).input()
                        .contains(PlayerAuthInputData.HORIZONTAL_COLLISION),
                "a horizontal collision reaches the backend");

        // A tick_end that arrived late is still one tick of movement. Dividing by the milliseconds
        // that were measured instead makes the velocity reported to a backend a function of network
        // jitter, and only ever downwards - a client that is early is clamped back to one tick and a
        // client that is 10ms late has its velocity divided by 1.2 - so a backend simulating from it
        // walks a slower player than the one walking about, falls behind, and corrects.
        BedrockMovementInput jittered = new BedrockMovementInput();
        jittered.next(0, 64, 0, 0F, true, false, null, 1_000L);
        BedrockMovementInput.Tick late = jittered.next(0, 64, 0.28, 0F, true, false, null, 1_069L);
        check(Math.abs(late.delta().getZ() - 0.28F) < 1e-4F,
                "a tick that arrived 19ms late is still one tick of movement, not 1.4 of one");
        BedrockMovementInput.Tick early = jittered.next(0, 64, 0.56, 0F, true, false, null, 1_100L);
        check(Math.abs(early.delta().getZ() - 0.28F) < 1e-4F, "and so is one that arrived early");

        // A gap that is genuinely several ticks long - a pause, or a client that was not being
        // reported at all - is still credited as several, which is the only thing the division was
        // ever needed for.
        BedrockMovementInput paced = new BedrockMovementInput();
        paced.next(0, 64, 0, 0F, true, false, null, 1_000L);
        BedrockMovementInput.Tick fourTicks = paced.next(0, 64, 0.52, 0F, true, false, null, 1_200L);
        check(Math.abs(fourTicks.delta().getZ() - 0.13F) < 1e-4F,
                "four ticks of walking in one call is still one tick of delta");
        check(fourTicks.input().contains(PlayerAuthInputData.UP), "and it is still walking forward");
        BedrockMovementInput.Tick sameMillisecond =
                paced.next(0, 64, 0.65, 0F, true, false, null, 1_200L);
        check(Math.abs(sameMillisecond.delta().getZ() - 0.13F) < 1e-4F,
                "and two calls in the same millisecond are one tick apart, not none");

        // Drift far below a walk is not a held key.
        BedrockMovementInput drifting = new BedrockMovementInput();
        drifting.next(0, 64, 0, 0F, true, false, null, 650L);
        BedrockMovementInput.Tick drift = drifting.next(0.0004, 64, 0.0004, 0F, true, false, null, 700L);
        equal(Vector2f.ZERO, drift.move(), "a tick that barely moved holds nothing");
        check(!drift.input().contains(PlayerAuthInputData.UP), "and presses nothing");
    }

    /**
     * The keys a Java client is holding are the very thing a Bedrock backend simulates from, and it
     * sends them itself. Inferring them from how far the player had moved could see neither sprint
     * nor the difference between walking and being thrown.
     */
    private void bedrockMovementInputFromKeys() throws Exception {
        BedrockMovementInput movement = new BedrockMovementInput();
        BedrockMovementInput.Keys none = BedrockMovementInput.Keys.of(0);

        // Sprinting forward. The delta is still measured, because it is the velocity the backend
        // rewinds against, but what is held is what the client says it is holding.
        BedrockMovementInput.Tick sprint = movement.next(0, 64, 0, 0F, true, false,
                BedrockMovementInput.Keys.of(0x01 | 0x40), 50L);
        check(sprint.input().contains(PlayerAuthInputData.UP), "forward is held");
        check(sprint.input().contains(PlayerAuthInputData.SPRINTING)
                        && sprint.input().contains(PlayerAuthInputData.SPRINT_DOWN),
                "and sprint is held, which is the difference between 5.6 m/s and 4.3");
        check(sprint.input().contains(PlayerAuthInputData.START_SPRINTING),
                "the tick it starts on says so");
        check(Math.abs(sprint.move().getY() - 1F) < 1e-4F, "the move vector is a full axis forward");

        BedrockMovementInput.Tick stillSprinting = movement.next(0, 64, 0.28, 0F, true, false,
                BedrockMovementInput.Keys.of(0x01 | 0x40), 100L);
        check(!stillSprinting.input().contains(PlayerAuthInputData.START_SPRINTING),
                "and the ticks after it do not");
        check(stillSprinting.input().contains(PlayerAuthInputData.SPRINTING), "but it is still held");

        BedrockMovementInput.Tick released = movement.next(0, 64, 0.4, 0F, true, false, none, 150L);
        check(released.input().contains(PlayerAuthInputData.STOP_SPRINTING),
                "letting go of sprint is named as well");
        check(!released.input().contains(PlayerAuthInputData.SPRINTING), "and it is no longer held");

        // Being launched off a plate is not walking. The old inference read the flight as full
        // forward, so the backend accelerated a player who was pressing nothing.
        check(!released.input().contains(PlayerAuthInputData.UP),
                "a player holding nothing holds nothing, however far the tick carried them");
        check(Math.abs(released.delta().getZ() - 0.12F) < 1e-4F,
                "while the delta still reports how far that was");

        // Sneak, and a diagonal named by each axis and in its own right.
        BedrockMovementInput crouching = new BedrockMovementInput();
        BedrockMovementInput.Tick sneaking = crouching.next(0, 64, 0, 0F, true, false,
                BedrockMovementInput.Keys.of(0x01 | 0x04 | 0x20), 200L);
        check(sneaking.input().contains(PlayerAuthInputData.SNEAKING)
                        && sneaking.input().contains(PlayerAuthInputData.SNEAK_DOWN)
                        && sneaking.input().contains(PlayerAuthInputData.START_SNEAKING),
                "sneak is held and named as it starts");
        check(sneaking.input().contains(PlayerAuthInputData.UP)
                        && sneaking.input().contains(PlayerAuthInputData.LEFT)
                        && sneaking.input().contains(PlayerAuthInputData.UP_LEFT),
                "a forward-left diagonal");
        check(Math.abs(sneaking.move().getX() - 0.7071F) < 1e-3F
                        && Math.abs(sneaking.move().getY() - 0.7071F) < 1e-3F,
                "whose move vector is a unit vector rather than two full axes");

        // A held jump only starts a jump on the tick the player is still standing on something.
        BedrockMovementInput leaping = new BedrockMovementInput();
        BedrockMovementInput.Tick takeOff = leaping.next(0, 64, 0, 0F, true, false,
                BedrockMovementInput.Keys.of(0x10), 250L);
        check(takeOff.input().contains(PlayerAuthInputData.START_JUMPING)
                        && takeOff.input().contains(PlayerAuthInputData.JUMPING)
                        && takeOff.input().contains(PlayerAuthInputData.JUMP_DOWN),
                "the tick a standing player presses jump");
        BedrockMovementInput.Tick airborne = leaping.next(0, 64.42, 0, 0F, false, false,
                BedrockMovementInput.Keys.of(0x10), 300L);
        check(!airborne.input().contains(PlayerAuthInputData.START_JUMPING),
                "and not the ticks it spends in the air still holding it");
        check(airborne.input().contains(PlayerAuthInputData.JUMPING), "which is still held");

        // A player the backend has moved is measured from where they now are, not from where they
        // were, and the tick that takes the new position up says the teleport landed.
        BedrockMovementInput corrected = new BedrockMovementInput();
        corrected.next(0, 64, 0, 0F, true, false, none, 350L);
        corrected.resettle(0, 64, -40);
        BedrockMovementInput.Tick landed = corrected.next(0, 64, -40, 0F, true, false, none, 400L);
        check(Math.abs(landed.delta().getZ()) < 1e-4F,
                "a correction is not forty blocks of movement in one tick");
        check(landed.input().contains(PlayerAuthInputData.HANDLE_TELEPORT),
                "and it is named as the teleport it is");
        check(!corrected.next(0, 64, -40, 0F, true, false, none, 450L).input()
                        .contains(PlayerAuthInputData.HANDLE_TELEPORT),
                "once, on the tick that takes it up");
    }

    /**
     * The two editions do not move alike, so the backend's own answer has to reach the Java client.
     *
     * <p>Both of these were on the wire and both were dropped, which is how a player running around
     * the hub found their Bedrock body somewhere else entirely: the backend corrected its own player
     * and nothing corrected the Java one, and the plate that launched the Bedrock body left the Java
     * one standing on it.
     */
    private void teleportOvertakesColumns() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);

            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);
            client.send(positionRotation(8.5, 64, 8.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the player's own movement");

            JavaPlaySession.columnBuildDelayMillis = 60;
            int columns = 30;
            byte[] sections = solidSections(8);
            for (int index = 0; index < columns; index++) {
                LevelChunkPacket column = new LevelChunkPacket();
                column.setChunkX(index % 6 - 3);
                column.setChunkZ(index / 6 - 2);
                column.setSubChunksLength(8);
                column.setData(Unpooled.wrappedBuffer(sections));
                acceptor.transport.get().sendToFrontend(column);
            }
            MovePlayerPacket teleport = new MovePlayerPacket();
            teleport.setRuntimeEntityId(42L);
            teleport.setMode(MovePlayerPacket.Mode.TELEPORT);
            teleport.setPosition(Vector3f.from(20.5F, 65.62F, 20.5F));
            teleport.setRotation(Vector3f.from(0F, 0F, 0F));
            acceptor.transport.get().sendToFrontend(teleport);

            int before = 0;
            int after = 0;
            boolean moved = false;
            while (before + after < columns || !moved) {
                int packetId = new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt();
                if (packetId == 0x48) {
                    moved = true;
                } else if (packetId == 0x2d && moved) {
                    after++;
                } else if (packetId == 0x2d) {
                    before++;
                }
            }
            check(before < columns / 2, "the teleport went out ahead of the columns, after " + before);
            equal(columns, before + after, "and every column still arrived");
        } finally {
            JavaPlaySession.columnBuildDelayMillis = 0;
        }
    }

    private void blockUpdatesWaitForQueuedColumns() throws Exception {
        changesWaitForQueuedColumns(0);
    }

    private void blockEntitiesWaitForQueuedColumns() throws Exception {
        changesWaitForQueuedColumns(1);
    }

    private void blockEventsWaitForQueuedColumns() throws Exception {
        changesWaitForQueuedColumns(2);
    }

    private void changesWaitForQueuedColumns(int kind) throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);
            client.send(positionRotation(8.5, 64, 8.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the player's own movement");

            BedrockBlockMapping mapping = BedrockBlockMapping.load();
            int changed = -1;
            for (int index = 1; index < mapping.size() && changed < 0; index++) {
                int state = mapping.javaStateForPaletteIndex(index);
                if (state != BedrockBlockMapping.UNMAPPED && state != 0) {
                    changed = index;
                }
            }

            JavaPlaySession.columnBuildDelayMillis = 60;
            int columns = 30;
            int updated = 12;
            byte[] sections = solidSections(8);
            for (int index = 0; index < columns; index++) {
                LevelChunkPacket column = new LevelChunkPacket();
                column.setChunkX(index % 6 - 3);
                column.setChunkZ(index / 6 - 2);
                column.setSubChunksLength(8);
                column.setData(Unpooled.wrappedBuffer(sections));
                acceptor.transport.get().sendToFrontend(column);
            }
            for (int index = columns - updated; index < columns; index++) {
                Vector3i at = Vector3i.from((index % 6 - 3) * 16 + 1, -60, (index / 6 - 2) * 16 + 1);
                if (kind == 2) {
                    org.cloudburstmc.protocol.bedrock.packet.BlockEventPacket event =
                            new org.cloudburstmc.protocol.bedrock.packet.BlockEventPacket();
                    event.setBlockPosition(at);
                    event.setEventType(1);
                    event.setEventData(1);
                    acceptor.transport.get().sendToFrontend(event);
                } else if (kind == 1) {
                    org.cloudburstmc.protocol.bedrock.packet.BlockEntityDataPacket data =
                            new org.cloudburstmc.protocol.bedrock.packet.BlockEntityDataPacket();
                    data.setBlockPosition(at);
                    data.setData(NbtMap.builder().putString("id", "Chest").build());
                    acceptor.transport.get().sendToFrontend(data);
                } else {
                    UpdateSubChunkBlocksPacket update = new UpdateSubChunkBlocksPacket();
                    update.setPosition(Vector3i.ZERO);
                    update.getStandardBlocks().add(new BlockChangeEntry(at,
                            bedrockBlock(changed), 0, 0, BlockChangeEntry.MessageType.NONE));
                    acceptor.transport.get().sendToFrontend(update);
                }
            }
            MovePlayerPacket teleport = new MovePlayerPacket();
            teleport.setRuntimeEntityId(42L);
            teleport.setMode(MovePlayerPacket.Mode.TELEPORT);
            teleport.setPosition(Vector3f.from(20.5F, 65.62F, 20.5F));
            teleport.setRotation(Vector3f.from(0F, 0F, 0F));
            acceptor.transport.get().sendToFrontend(teleport);

            java.util.Set<Long> seen = new java.util.HashSet<>();
            int before = 0;
            int arrived = 0;
            int updates = 0;
            boolean moved = false;
            while (arrived < columns || (kind != 2 && updates < updated) || !moved) {
                JavaPacketReader packet = new JavaPacketReader(client.read(FRAME_BYTES));
                int packetId = packet.readVarInt();
                if (packetId == 0x48) {
                    moved = true;
                } else if (packetId == 0x2d) {
                    int chunkX = packet.readInt();
                    int chunkZ = packet.readInt();
                    seen.add(((long) chunkX << 32) ^ (chunkZ & 0xFFFFFFFFL));
                    arrived++;
                    if (!moved) {
                        before++;
                    }
                } else if (packetId == 0x08) {
                    long position = packet.readLong();
                    int blockX = (int) (position >> 38);
                    int blockZ = (int) (position << 26 >> 38);
                    long own = ((long) (blockX >> 4) << 32) ^ ((blockZ >> 4) & 0xFFFFFFFFL);
                    check(seen.contains(own), "a block update came after the column it is in");
                    updates++;
                }
            }
            check(before < updated / 2,
                    "the updates did not each build their column ahead of the teleport, after " + before);
            equal(columns, arrived, "and every column still arrived");
            if (kind != 2) {
                equal(updated, updates, "and every update still arrived");
            }
        } finally {
            JavaPlaySession.columnBuildDelayMillis = 0;
        }
    }

    private void latencyProbeAndRestatedBlocks() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            LevelChunkPacket column = new LevelChunkPacket();
            column.setChunkX(0);
            column.setChunkZ(0);
            column.setSubChunksLength(8);
            column.setData(Unpooled.wrappedBuffer(solidSections(8)));
            acceptor.transport.get().sendToFrontend(column);
            NetworkStackLatencyPacket probe = new NetworkStackLatencyPacket();
            probe.setTimestamp(123_456_000_000L);
            probe.setFromServer(true);
            acceptor.transport.get().sendToFrontend(probe);
            NetworkStackLatencyPacket answer =
                    awaitPacket(acceptor, NetworkStackLatencyPacket.class, "latency answer");
            equal(123_456_000_000L, answer.getTimestamp(), "the probe's own timestamp");
            check(!answer.isFromServer(), "marked as the client's answer");
            readUntil(client, 0x2d);

            BedrockBlockMapping mapping = BedrockBlockMapping.load();
            int first = -1;
            int other = -1;
            for (int index = 1; index < mapping.size() && other < 0; index++) {
                int state = mapping.javaStateForPaletteIndex(index);
                if (state == BedrockBlockMapping.UNMAPPED || state == 0) {
                    continue;
                }
                if (first < 0) {
                    first = index;
                } else if (state != mapping.javaStateForPaletteIndex(first)) {
                    other = index;
                }
            }
            for (int runtimeId : new int[] {first, first, other}) {
                UpdateSubChunkBlocksPacket restated = new UpdateSubChunkBlocksPacket();
                restated.setPosition(Vector3i.ZERO);
                restated.getStandardBlocks().add(new BlockChangeEntry(Vector3i.from(1, -60, 1),
                        bedrockBlock(runtimeId), 0, 0, BlockChangeEntry.MessageType.NONE));
                acceptor.transport.get().sendToFrontend(restated);
            }
            List<Integer> states = new ArrayList<>();
            while (!states.contains(mapping.javaStateForPaletteIndex(other))) {
                JavaPacketReader update = new JavaPacketReader(readUntil(client, 0x08));
                update.readLong();
                states.add(update.readVarInt());
            }
            check(states.size() <= 2, "the restatement was not sent twice: " + states);
        }
    }

    private void liveCustomBlockUpdate() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            StartGamePacket start = new StartGamePacket();
            start.setRuntimeEntityId(42L);
            start.setBlockNetworkIdsHashed(true);
            start.setPlayerPosition(org.cloudburstmc.math.vector.Vector3f.from(8.5F, 65.62F, 8.5F));
            start.setRotation(org.cloudburstmc.math.vector.Vector2f.ZERO);
            start.getBlockProperties().add(new BlockPropertyData("example:machine", NbtMap.EMPTY));
            acceptor.transport.get().sendToFrontend(start);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            LevelChunkPacket column = new LevelChunkPacket();
            column.setSubChunksLength(8);
            column.setData(Unpooled.wrappedBuffer(solidSections(8)));
            acceptor.transport.get().sendToFrontend(column);
            readUntil(client, 0x2d);

            UpdateSubChunkBlocksPacket placed = new UpdateSubChunkBlocksPacket();
            placed.setPosition(Vector3i.ZERO);
            placed.getStandardBlocks().add(new BlockChangeEntry(Vector3i.from(1, 2, 1),
                    bedrockBlock(BedrockBlockHash.of("example:machine", Map.of())), 0, 0,
                    BlockChangeEntry.MessageType.NONE));
            acceptor.transport.get().sendToFrontend(placed);
            JavaPacketReader update = new JavaPacketReader(readUntil(client, 0x08));
            update.readLong();
            check(update.readVarInt() > 0, "a backend's own block placed while playing is drawn");
        }
    }

    private static byte[] solidSections(int count) throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        int solid = -1;
        for (int index = 1; index < mapping.size() && solid < 0; index++) {
            int state = mapping.javaStateForPaletteIndex(index);
            if (state != BedrockBlockMapping.UNMAPPED && state != 0) {
                solid = index;
            }
        }
        ByteBuf out = Unpooled.buffer();
        for (int section = 0; section < count; section++) {
            out.writeByte(8).writeByte(1).writeByte((1 << 1) | 1);
            out.writeZero(4096 / 32 * 4);
            out.writeByte(1 << 1);
            int value = solid << 1;
            while ((value & ~0x7f) != 0) {
                out.writeByte((value & 0x7f) | 0x80);
                value >>>= 7;
            }
            out.writeByte(value);
        }
        byte[] bytes = new byte[out.readableBytes()];
        out.readBytes(bytes);
        out.release();
        return bytes;
    }

    private void backendMovementCorrections() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);

            client.send(teleportConfirm(1), FRAME_BYTES);
            client.send(positionRotation(8.5, 64, 8.5, 0, 0, true), FRAME_BYTES);
            // A real client ends its tick, and that is the one thing that reports it: exactly one
            // input tick per client tick, because the backend runs the player's physics on them.
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the player's own movement");

            // The backend's own correction of where it has the player, far enough out to be worth
            // interrupting the client's prediction for. It names tick 1, which is the one just
            // reported at (8.5, 65.62, 8.5), so the disagreement is measured against that.
            acceptor.transport.get().sendToFrontend(correction(8.5F, 65.62F, -40F, 1L));
            Reposition pulled = readReposition(client);
            equal(0, pulled.relativeFlags(), "a correction is absolute");
            check(Math.abs(pulled.z() + 40) < 1e-3, "and puts the client where the backend has them");
            check(Math.abs(pulled.y() - 64) < 1e-3, "with Bedrock's eye anchor taken back off");
            // And that is the whole of it: a correction sends no input tick of its own. The number
            // of those packets is the clock the backend runs the player's physics on, so one sent
            // outside the client's own tick runs it fast, and it would do so exactly while
            // corrections are firing. The client's next tick is what takes the correction up.
            check(drain(acceptor, 100).stream().noneMatch(sent -> sent instanceof PlayerAuthInputPacket),
                    "a correction sends no input tick of its own");
            client.send(positionRotation(8.5, 64, -40, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket landed = awaitPacket(
                    acceptor, PlayerAuthInputPacket.class, "the tick that takes the correction up");
            check(landed.getInputData().contains(PlayerAuthInputData.HANDLE_TELEPORT),
                    "which tells the backend its own teleport landed");

            // A second correction just behind the first is a backend that disagrees persistently,
            // and turning that into a teleport every tick is a fight rather than a correction.
            acceptor.transport.get().sendToFrontend(correction(8.5F, 65.62F, -80F, 2L));
            // A correction inside the tolerance is the ordinary state of two editions predicting the
            // same player, and is left to stand. Tick 2 was reported at (8.5, 65.62, -40), so this
            // one is four tenths of a block out.
            acceptor.transport.get().sendToFrontend(correction(8.5F, 65.62F, -40.4F, 2L));

            // A launch plate. It is an event, not a disagreement, so there is no distance to clear:
            // the player stood on the plate and the plate threw them. Reading it also proves the two
            // corrections above sent nothing, because it is the next thing the client is told.
            SetEntityMotionPacket launch = new SetEntityMotionPacket();
            launch.setRuntimeEntityId(42L);
            launch.setMotion(Vector3f.from(-0.36F, 0.85F, -2.67F));
            acceptor.transport.get().sendToFrontend(launch);
            Reposition launched = readReposition(client);
            equal(0x1f, launched.relativeFlags(),
                    "a launch moves the player nowhere and sets their velocity outright");
            check(Math.abs(launched.deltaZ() + 2.67) < 1e-3, "and the velocity is the backend's own");
            check(Math.abs(launched.deltaY() - 0.85) < 1e-3, "on every axis");

            // And now the one that made the plate unusable. The backend applies a launch to its own
            // simulation a tick before the client can - measured live, the correction arrived eight
            // milliseconds after the velocity and disagreed by exactly one tick of it - so obeying
            // it teleports the player a tick's worth forward and then the velocity carries them the
            // same tick again. A launch is left alone until it lands.
            acceptor.transport.get().sendToFrontend(correction(8.5F, 65.62F, -80F, 2L));

            // A teleport the backend meant outright is obeyed however small and whenever it comes,
            // launch or no launch.
            MovePlayerPacket teleport = new MovePlayerPacket();
            teleport.setRuntimeEntityId(42L);
            teleport.setMode(MovePlayerPacket.Mode.TELEPORT);
            teleport.setPosition(Vector3f.from(100.5F, 65.62F, 100.5F));
            teleport.setRotation(Vector3f.from(0F, 90F, 90F));
            acceptor.transport.get().sendToFrontend(teleport);
            Reposition teleported = readReposition(client);
            check(Math.abs(teleported.x() - 100.5) < 1e-3 && Math.abs(teleported.z() - 100.5) < 1e-3,
                    "the next thing the client is told is the teleport, so neither correction ran");
        }
    }

    /**
     * The two editions cut the inventory up differently, and the difference is not a copy.
     *
     * <p>Bedrock puts the hotbar at the front of its 36 carried slots and Java puts it at the back of
     * a 46-slot window with the crafting grid and armour in front, so the two halves swap places.
     * Armour and the off hand arrive as containers of their own.
     */
    private void bedrockInventoryLayout() throws Exception {
        BedrockInventory inventory = new BedrockInventory(Java776Facts.load());

        equal(36, BedrockInventory.javaSlot(ContainerId.INVENTORY, 0).getAsInt(),
                "Bedrock's first hotbar slot is Java's first hotbar slot");
        equal(44, BedrockInventory.javaSlot(ContainerId.INVENTORY, 8).getAsInt(),
                "and its last is Java's last");
        equal(9, BedrockInventory.javaSlot(ContainerId.INVENTORY, 9).getAsInt(),
                "the pack begins where Java's does, which is in front of the hotbar rather than behind");
        equal(35, BedrockInventory.javaSlot(ContainerId.INVENTORY, 35).getAsInt(), "and ends there");
        check(BedrockInventory.javaSlot(ContainerId.INVENTORY, 36).isEmpty(),
                "a Bedrock inventory has 36 slots and nothing past them");
        equal(5, BedrockInventory.javaSlot(ContainerId.ARMOR, 0).getAsInt(),
                "armour is its own container and lands on the helmet slot");
        equal(8, BedrockInventory.javaSlot(ContainerId.ARMOR, 3).getAsInt(), "down to the boots");
        equal(45, BedrockInventory.javaSlot(ContainerId.OFFHAND, 1).getAsInt(),
                "and the off hand is a container whose one slot Bedrock numbers 1");
        check(BedrockInventory.javaSlot(60, 0).isEmpty(),
                "a chest is a window this does not model, and must not land in the player's pack");

        // The item join is by identifier, because the two editions agree on nearly every name.
        check(inventory.set(36, bedrockItem("minecraft:compass", 1)).isPresent(),
                "an item the player is given changes the slot");
        equal(1063, inventory.contents().get(36).itemId(), "and it is the Java compass");
        check(inventory.set(36, bedrockItem("minecraft:compass", 1)).isEmpty(),
                "the same item again changes nothing, so nothing is sent");
        check(inventory.set(37, bedrockItem("minecraft:diamond_sword", 1)).isPresent(), "a sword");
        equal(964, inventory.contents().get(37).itemId(), "is the Java diamond sword");
        check(inventory.set(9, bedrockItem("minecraft:stone", 64)).isPresent(), "a stack of stone");
        equal(64, inventory.contents().get(9).count(), "keeps its count");

        // An item this edition has no counterpart for is drawn as a placeholder carrying its own
        // name. It used to be left empty on the reasoning that a wrong item is worse than an empty
        // slot, and that was right while the placeholder would have been anonymous: it is a
        // different trade once the slot can say what it holds. An empty slot tells a player nothing
        // and cannot be clicked; a named piece of paper is at least the truth about what is there.
        check(inventory.set(38, bedrockItem("example:nothing_like_this", 1)).isPresent(),
                "an item with no Java counterpart is drawn rather than dropped");
        ItemStack drawn = inventory.contents().get(38);
        check(drawn != null, "so the slot is not empty");
        equal(Java776Facts.load().itemId(EndlinkJavaContent.DEFAULT_ITEM).getAsInt(), drawn.itemId(),
                "and it holds the placeholder");
        check(drawn.customName() != null, "named, so it is not an anonymous sheet of paper");
        check(inventory.translate(bedrockItem("minecraft:air", 1)).isEmpty(), "air is nothing");
        check(inventory.translate(null).isEmpty(), "and so is no item at all");

        // The held slot is remembered so the two sides are not told what they already know.
        check(inventory.holdHotbarSlot(3), "selecting a new hotbar slot is a change");
        check(!inventory.holdHotbarSlot(3), "and selecting it again is not");
        equal(3, inventory.heldHotbarSlot(), "which is the slot that is held");
        check(inventory.rawHotbarItem(0) != null,
                "the backend's own item is kept beside the translation, for the equipment packet");
    }

    /**
     * A Java client is never told the time and so keeps its own, which is why a player who joined an
     * always-day server watched night fall on it anyway.
     */
    private void bedrockWorldClocks() throws Exception {
        BedrockWorldClocks clocks = new BedrockWorldClocks(Java776Facts.load().catalog());
        check(clocks.isEmpty(), "nothing is known before the backend says anything");

        List<WorldClock> initial = clocks.apply(new InitializeRegistryData(List.of(
                new WorldClockData(7L, "overworld", 6_000, true, List.of()),
                new WorldClockData(8L, "the_end", 18_000, false, List.of()))));
        equal(2, initial.size(), "both of the backend's clocks are translated");
        WorldClock overworld = initial.get(0);
        equal(0, overworld.registryIndex(), "the overworld is the first world clock in the registry");
        equal(6_000L, overworld.totalTicks(), "carrying the backend's own time");
        equal(0.0F, overworld.rate(), "and stopped, because the backend's clock is paused");
        equal(1.0F, initial.get(1).rate(), "a running clock runs");
        equal(6_000L, clocks.gameTime(), "the game time beside them is the overworld's");

        // A later update names the clock by the backend's own id and by nothing else.
        List<WorldClock> resumed = clocks.apply(new SyncStateData(List.of(
                new SyncWorldClockStateData(7L, 12_000, false))));
        equal(2, resumed.size(), "every clock is sent, not only the one that moved");
        equal(12_000L, resumed.get(0).totalTicks(), "the overworld moved on");
        equal(1.0F, resumed.get(0).rate(), "and is running again");
        check(clocks.apply(new SyncStateData(List.of(
                new SyncWorldClockStateData(7L, 12_000, false)))).isEmpty(),
                "the same state again changes nothing, so nothing is sent");
        check(clocks.apply(new SyncStateData(List.of(
                new SyncWorldClockStateData(99L, 1, false)))).isEmpty(),
                "and a clock the backend never introduced is not invented");

        // The game rule overrules the clocks. This hub's own clock says it is running while its
        // sun stands still, and the rule is what says otherwise.
        List<WorldClock> stopped = clocks.applyGameRules(
                List.of(new GameRuleData<>("dodaylightcycle", Boolean.FALSE)));
        equal(2, stopped.size(), "switching the cycle off changes every clock");
        equal(0.0F, stopped.get(0).rate(), "each of which now stands still");
        equal(0.0F, stopped.get(1).rate(), "both of them");
        equal(12_000L, stopped.get(0).totalTicks(), "at the hour they had reached");
        check(clocks.applyGameRules(
                        List.of(new GameRuleData<>("dodaylightcycle", Boolean.FALSE))).isEmpty(),
                "and saying it again changes nothing");
        List<WorldClock> running = clocks.applyGameRules(
                List.of(new GameRuleData<>("dodaylightcycle", Boolean.TRUE)));
        equal(1.0F, running.get(0).rate(),
                "switching it back on starts the clocks that were not paused in their own right");

        // A server that only ever states it in Start Game, which is this hub.
        BedrockWorldClocks fromStartGame = new BedrockWorldClocks(Java776Facts.load().catalog());
        List<WorldClock> stated = fromStartGame.applyStartGame(
                1_000, List.of(new GameRuleData<>("dodaylightcycle", Boolean.FALSE)));
        equal(1, stated.size(), "the overworld clock is stated by Start Game alone");
        equal(1_000L, stated.get(0).totalTicks(), "standing at the hour the cycle stopped at");
        equal(0.0F, stated.get(0).rate(), "and stopped");
        check(new BedrockWorldClocks(Java776Facts.load().catalog())
                        .applyStartGame(1_000, List.of()).isEmpty(),
                "a stop time with no rule behind it is not a stopped sun");
        check(new BedrockWorldClocks(Java776Facts.load().catalog())
                        .applyStartGame(-1, List.of(
                                new GameRuleData<>("dodaylightcycle", Boolean.FALSE))).isEmpty(),
                "and a stop time outside a day is not an hour");
    }

    /** The same three, end to end: read off the Java socket rather than out of a translator. */
    private void inventoryAndClockRelay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // The whole carried inventory, hotbar first, the way a backend sends it.
            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(bedrockItem("minecraft:compass", 1));
            for (int slot = 1; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket content = new InventoryContentPacket();
            content.setContainerId(ContainerId.INVENTORY);
            content.setContents(carried);
            acceptor.transport.get().sendToFrontend(content);

            JavaPacketReader window = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x12, window.readVarInt(), "container set content id");
            equal(0, window.readVarInt(), "the player's own window");
            window.readVarInt();    // the state id, which only has to move
            equal(46, window.readVarInt(), "a Java player window is 46 slots");
            for (int slot = 0; slot < 46; slot++) {
                int count = window.readVarInt();
                if (slot == 36) {
                    equal(1, count, "the compass is in the first hotbar slot, which is Java's slot 36");
                    equal(1063, window.readVarInt(),
                            "and is the compass, written as its plain registry id, because the"
                                    + " holder codec adds nothing whatever its name suggests");
                    equal(0, window.readVarInt(), "with no components added");
                    equal(0, window.readVarInt(), "and none removed");
                } else {
                    equal(0, count, "every other slot is empty, in one byte");
                }
            }
            equal(0, window.readVarInt(), "and nothing on the cursor");
            window.requireFullyRead();

            // One slot changing is one packet, not a rebuild.
            InventorySlotPacket single = new InventorySlotPacket();
            single.setContainerId(ContainerId.INVENTORY);
            single.setSlot(9);
            single.setItem(bedrockItem("minecraft:stone", 32));
            acceptor.transport.get().sendToFrontend(single);
            JavaPacketReader one = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x14, one.readVarInt(), "container set slot id");
            equal(0, one.readVarInt(), "the player's own window");
            one.readVarInt();
            equal(9, (int) one.readShort(), "Bedrock's slot 9 is Java's slot 9, and the index is a short");
            equal(32, one.readVarInt(), "a stack of thirty-two");
            equal(1, one.readVarInt(), "of stone, as its own id");

            // The backend choosing a hotbar slot for the player.
            PlayerHotbarPacket hotbar = new PlayerHotbarPacket();
            hotbar.setSelectedHotbarSlot(4);
            hotbar.setContainerId(ContainerId.INVENTORY);
            hotbar.setSelectHotbarSlot(true);
            acceptor.transport.get().sendToFrontend(hotbar);
            JavaPacketReader held = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x69, held.readVarInt(), "set held slot id");
            equal(4, held.readVarInt(), "the slot the backend chose");
            held.requireFullyRead();

            // And the Java client choosing one, which the backend has to be told about.
            client.send(setCarriedItem(7), FRAME_BYTES);
            PlayerHotbarPacket chosen = awaitPacket(
                    acceptor, PlayerHotbarPacket.class, "the player's own hotbar choice");
            equal(7, chosen.getSelectedHotbarSlot(), "reaches the backend as the slot they chose");
            MobEquipmentPacket equipped = awaitPacket(
                    acceptor, MobEquipmentPacket.class, "and as what is now in their hand");
            equal(7, equipped.getHotbarSlot(), "naming the same slot");

            // The time, which a client that is never told keeps for itself.
            SyncWorldClocksPacket sync = new SyncWorldClocksPacket();
            sync.setData(new InitializeRegistryData(List.of(
                    new WorldClockData(1L, "overworld", 6_000, true, List.of()))));
            acceptor.transport.get().sendToFrontend(sync);
            JavaPacketReader time = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x71, time.readVarInt(), "set time id");
            equal(6_000L, time.readLong(), "the game time");
            equal(1, time.readVarInt(), "one clock");
            equal(0, time.readVarInt(),
                    "the overworld, as its plain registry index: naming the next clock instead"
                            + " stops the End's sun and leaves the overworld's running");
            equal(6_000L, time.readVarLong(), "at the backend's own time");
            equal(0.0F, time.readFloat(), "with no partial tick");
            equal(0.0F, time.readFloat(),
                    "and a rate of zero, which is the only thing that stops a Java client's own clock");
            time.requireFullyRead();
        }
    }

    /**
     * The packets an action becomes, field for field against a real client's own.
     *
     * <p>Every expectation here is a line of a capture taken beside this backend rather than a
     * reading of the protocol, because the reading was wrong: the research this was built from had
     * item use riding the input packet, and a real 1.26.44 client sends its own
     * {@code InventoryTransactionPacket} for it. What does ride the input tick is block breaking,
     * which is the next test.
     */
    private void bedrockItemActions() throws Exception {
        ItemData bow = bedrockItem("minecraft:bow", 1);
        Vector3f eye = Vector3f.from(0.5F, 99.62001F, 0.5F);

        // Drawing the bow. The capture: ITEM_USE actionType=1 block=(0, 0, 0) face=255
        // click=(0.0, 0.0, 0.0) trigger=PLAYER_INPUT prediction=FAILURE actions=0.
        InventoryTransactionPacket air = BedrockItemActions.useOnAir(0, bow, eye);
        equal(InventoryTransactionType.ITEM_USE, air.getTransactionType(), "using is a transaction");
        equal(1, air.getActionType(), "on nothing, which is action type 1");
        equal(Vector3i.ZERO, air.getBlockPosition(), "and names no block");
        equal(255, air.getBlockFace(), "whose face reads back as 255 rather than -1");
        equal(eye, air.getPlayerPosition(), "the player is at their eyes, not their feet");
        equal(Vector3f.ZERO, air.getClickPosition(), "and clicked nowhere on a block");
        equal(ItemUseTransaction.TriggerType.PLAYER_INPUT, air.getTriggerType(),
                "a player did this, rather than a simulation tick repeating it");
        equal(ItemUseTransaction.PredictedResult.FAILURE, air.getClientInteractPrediction(),
                "and predicted nothing, which is what a real client sends here");
        equal(0, air.getBlockDefinition().getRuntimeId(), "the block is no block");
        equal(bow.getDefinition(), air.getItemInHand().getDefinition(),
                "the backend's own item goes back, not a translation of it");
        equal(0, air.getItemInHand().getNetId(),
                "named without its stack network id, which is what every captured use carries");
        check(air.getActions().isEmpty(), "and a use carries no legacy actions");

        // Using it on a block. The capture: actionType=0 block=(0, 97, 0) face=1
        // click=(0.5, 1.0, 0.4972043) prediction=SUCCESS, on every place the backend applied.
        ItemData held = bedrockItem("minecraft:dirt", 7).toBuilder()
                .usingNetId(true)
                .netId(306)
                .blockDefinition(() -> -2108756090)
                .build();
        // The block named is the one the ray hit, together with the backend's own id for it: a use
        // naming a block the backend does not agree is there is discarded whole, and this side sent
        // no id at all. A capture beside a real client carries the id of a grass block, then of a
        // short grass twice, then of the dirt that had replaced one of them.
        InventoryTransactionPacket onBlock = BedrockItemActions.useOnBlock(
                -292, 0, held, eye, Vector3i.from(0, 97, 0), -567203660, 1,
                Vector3f.from(0.5F, 1F, 0.4972043F));
        equal(0, onBlock.getActionType(), "using on a block is action type 0");
        equal(Vector3i.from(0, 97, 0), onBlock.getBlockPosition(), "and names the block that was hit");
        equal(-567203660, onBlock.getBlockDefinition().getRuntimeId(),
                "by the backend's own id for it, which is what it checks before acting on any of it");
        equal(1, onBlock.getBlockFace(), "and the face it was hit on, which is where it goes from there");
        equal(Vector3f.from(0.5F, 1F, 0.4972043F), onBlock.getClickPosition(),
                "and where on that face, which Java measures the same way and so crosses unchanged");
        equal(ItemUseTransaction.PredictedResult.SUCCESS, onBlock.getClientInteractPrediction(),
                "and says the placement worked, which is the only thing a backend that simulates "
                        + "the player will act on");
        equal(held.getDefinition(), onBlock.getItemInHand().getDefinition(),
                "holding the backend's own item");
        equal(7, onBlock.getItemInHand().getCount(), "with the count the backend gave it");
        equal(0, onBlock.getItemInHand().getNetId(),
                "and its stack network id dropped, the way a real client's own use does");
        // The capture: legacySlots=1 legacyRequest=-292 actions=1, on every place the backend
        // applied and on none of the ones it ignored. The backend runs a server authoritative
        // inventory, so a use that will cost the player something has to name the slot it comes
        // out of and carry an id to be answered by.
        equal(-292, onBlock.getLegacyRequestId(), "a placement is asked for under a legacy id");
        equal(1, onBlock.getLegacySlots().size(), "naming one slot list");
        equal(0, onBlock.getLegacySlots().get(0).getContainerId(), "of the carried inventory");
        equal(1, onBlock.getLegacySlots().get(0).getSlots().length, "holding the one slot");
        equal((byte) 0, onBlock.getLegacySlots().get(0).getSlots()[0], "which is the held one");
        equal(1, onBlock.getActions().size(), "and one action");
        equal(7, onBlock.getActions().get(0).getFromItem().getCount(), "seven before");
        equal(306, onBlock.getActions().get(0).getFromItem().getNetId(),
                "the stack being spent keeps the id the backend gave it");
        equal(6, onBlock.getActions().get(0).getToItem().getCount(), "and six after");
        equal(0, onBlock.getActions().get(0).getToItem().getNetId(),
                "and the stack that comes after it has no id, because only the backend issues one");

        // A door, a button and a chest are opened by a use of something that is not a block, and
        // that use has always worked. Nothing about it changes: an item with no block behind it
        // costs the player nothing, so it declares nothing.
        ItemData compass = bedrockItem("minecraft:compass", 1);
        InventoryTransactionPacket opening = BedrockItemActions.useOnBlock(
                -294, 2, compass, eye, Vector3i.from(0, 97, 0), -567203660, 1,
                Vector3f.from(0.5F, 1F, 0.5F));
        equal(0, opening.getLegacyRequestId(), "a use that places nothing carries no legacy id");
        check(opening.getLegacySlots().isEmpty(), "names no slot");
        check(opening.getActions().isEmpty(), "and claims no inventory change");

        ItemData sign = bedrockItem("minecraft:oak_sign", 3).toBuilder()
                .blockDefinition(() -> BedrockItemActions.HASHED_AIR)
                .build();
        InventoryTransactionPacket signUse = BedrockItemActions.useOnBlock(
                -296, 0, sign, eye, Vector3i.from(0, 97, 0), -567203660, 1,
                Vector3f.from(0.5F, 1F, 0.5F));
        check(signUse.getItemInHand().getBlockDefinition() == null,
                "an item whose block is air is used as an item without a block");
        equal(-296, signUse.getLegacyRequestId(), "and still declared as a placement");
        check(signUse.getActions().get(0).getFromItem().getBlockDefinition() == null
                        && signUse.getActions().get(0).getToItem().getBlockDefinition() == null,
                "without the air in the slot change either");
        check(onBlock.getItemInHand().getBlockDefinition() != null, "a real block keeps its definition");

        JavaPlaySession.SignToOpen waiting =
                new JavaPlaySession.SignToOpen(Vector3i.from(0, 97, 0), true, 1_000L);
        check(!waiting.due(true, 1_000L), "the sign text opens after the block had time to arrive");
        check(waiting.due(true, 100_001_000L), "and once it is there");
        check(!waiting.due(false, 500_001_000L), "not while there is still air");
        check(waiting.due(false, 1_000_001_000L), "but it does not wait forever");

        // Descending in twos from -2: below -1 and even, which is the pair of conditions the codec
        // writes the slot list under, and never repeating within a session.
        equal(-2, BedrockItemActions.nextLegacyRequestId(0), "the first id is -2");
        equal(-4, BedrockItemActions.nextLegacyRequestId(-2), "and they descend in twos");
        equal(-2, BedrockItemActions.nextLegacyRequestId(Integer.MIN_VALUE + 1),
                "and start again rather than wrapping into ids whose slots are never written");

        // Loosing it. The capture: ITEM_RELEASE actionType=0 head=(0.5, 99.62001, 0.5), and the
        // player position field empty - it is a different branch of the same packet.
        InventoryTransactionPacket release = BedrockItemActions.release(0, bow, eye);
        equal(InventoryTransactionType.ITEM_RELEASE, release.getTransactionType(),
                "letting go is its own transaction type, and it is what fires the bow");
        equal(0, release.getActionType(), "letting go rather than finishing a consumption");
        equal(eye, release.getHeadPosition(), "which carries the head position");
        check(release.getPlayerPosition() == null, "and not the player one");

        // Dropping. The capture: NORMAL with two actions, out of the slot and into the world.
        ItemData arrows = bedrockItem("minecraft:arrow", 3);
        InventoryTransactionPacket drop = BedrockItemActions.drop(8, arrows, 1);
        equal(InventoryTransactionType.NORMAL, drop.getTransactionType(),
                "dropping from the hotbar is still a legacy transaction on a modern client");
        equal(2, drop.getActions().size(), "and it is two actions rather than one");
        InventoryActionData outOfTheSlot = drop.getActions().get(0);
        equal(InventorySource.Type.CONTAINER, outOfTheSlot.getSource().getType(),
                "the first leaves the carried container");
        equal(8, outOfTheSlot.getSlot(), "from the slot it was in");
        equal(3, outOfTheSlot.getFromItem().getCount(), "which held three");
        equal(2, outOfTheSlot.getToItem().getCount(), "and now holds two");
        InventoryActionData intoTheWorld = drop.getActions().get(1);
        equal(InventorySource.Type.WORLD_INTERACTION, intoTheWorld.getSource().getType(),
                "the second arrives in the world");
        equal(InventorySource.Flag.DROP_ITEM, intoTheWorld.getSource().getFlag(),
                "as a drop rather than anything else");
        equal(1, intoTheWorld.getToItem().getCount(), "carrying the one that was dropped");

        InventoryTransactionPacket dropAll = BedrockItemActions.drop(8, arrows, Integer.MAX_VALUE);
        check(dropAll.getActions().get(0).getToItem().isNull(),
                "dropping the whole stack leaves the slot empty");
        equal(3, dropAll.getActions().get(1).getToItem().getCount(), "and all three in the world");

        ItemData unsettled = arrows.toBuilder().usingNetId(true).netId(-7).build();
        ItemData struck = BedrockItemActions.useOnEntity(9L, true, 0, unsettled, eye, null).getItemInHand();
        equal(0, struck.getNetId(), "a hit never names an item by a negative id");
        check(!struck.isUsingNetId(), "nor claims to have one");
        equal(3, struck.getCount(), "and still says what is in the hand");
        equal(0, BedrockItemActions.release(0, unsettled, eye).getItemInHand().getNetId(),
                "nor does letting go");
        InventoryTransactionPacket unsettledDrop = BedrockItemActions.drop(8, unsettled, 1);
        equal(0, unsettledDrop.getActions().get(0).getFromItem().getNetId(), "nor a drop out of the slot");
        equal(0, unsettledDrop.getActions().get(0).getToItem().getNetId(), "nor what it leaves there");
        equal(0, unsettledDrop.getActions().get(1).getToItem().getNetId(), "nor what lands in the world");
        equal(0, BedrockItemActions.named(unsettled).getNetId(), "nor choosing it in the hotbar");
        ItemData settled = arrows.toBuilder().usingNetId(true).netId(7).build();
        equal(7, BedrockItemActions.useOnEntity(9L, true, 0, settled, eye, null).getItemInHand().getNetId(),
                "an id the backend gave out crosses unchanged");
        check(BedrockItemActions.named(null).isNull(), "an empty hand is air");

        equal(AnimatePacket.Action.SWING_ARM, BedrockItemActions.swing(7L).getAction(),
                "a swing is a swing");
    }

    /**
     * How a stack request names a slot, which is not how a container packet names it.
     *
     * <p>A request names the <em>kind</em> of container and the index within the Bedrock container,
     * so the same carried container is {@code HOTBAR[0]} at one end and {@code INVENTORY[9]} at the
     * other - which is exactly what the capture of a real click shows.
     */
    private void bedrockRequestSlots() throws Exception {
        equal(ContainerSlotType.HOTBAR,
                BedrockInventory.bedrockSlot(36).orElseThrow().container(),
                "Java's first hotbar slot is Bedrock's hotbar");
        equal(0, BedrockInventory.bedrockSlot(36).orElseThrow().slot(), "and its first slot");
        equal(ContainerSlotType.INVENTORY,
                BedrockInventory.bedrockSlot(9).orElseThrow().container(),
                "Java's first pack slot is Bedrock's inventory");
        equal(9, BedrockInventory.bedrockSlot(9).orElseThrow().slot(),
                "numbered 9, because Bedrock's hotbar is the nine before it");
        equal(ContainerSlotType.ARMOR,
                BedrockInventory.bedrockSlot(5).orElseThrow().container(), "armour is its own kind");
        equal(ContainerSlotType.OFFHAND,
                BedrockInventory.bedrockSlot(45).orElseThrow().container(), "and so is the off hand");
        equal(1, BedrockInventory.bedrockSlot(45).orElseThrow().slot(),
                "whose one slot Bedrock numbers 1");
        // The player's own 2x2 grid, read off a real client crafting sticks: it filled
        // CRAFTING_INPUT[28] to [31] and then consumed [28] and [30], and two planks make a stick
        // only one above the other - so the grid is two rows of two and 28 is its top left.
        equal(ContainerSlotType.CRAFTING_INPUT,
                BedrockInventory.bedrockSlot(1).orElseThrow().container(),
                "the grid is a container kind of its own");
        equal(28, BedrockInventory.bedrockSlot(1).orElseThrow().slot(), "starting at 28");
        equal(31, BedrockInventory.bedrockSlot(4).orElseThrow().slot(), "and ending at 31");
        equal(1, BedrockInventory.javaSlot(ContainerId.UI, 28).getAsInt(),
                "and it comes back the other way out of the UI container");
        equal(4, BedrockInventory.javaSlot(ContainerId.UI, 31).getAsInt(), "to the last of the four");
        check(BedrockInventory.javaSlot(ContainerId.UI, 50).isEmpty(),
                "while the rest of that container - the created output among it - is claimed by "
                        + "nothing here");
        check(BedrockInventory.bedrockSlot(0).isEmpty(),
                "the crafting result is not a slot anything can be moved into: what is in it was "
                        + "never put there, and taking it is a recipe rather than a move");

        // A legacy transaction names the carried slot instead, with no kind beside it.
        equal(8, BedrockInventory.carriedSlot(44).getAsInt(),
                "the last hotbar slot is carried slot 8");
        equal(35, BedrockInventory.carriedSlot(35).getAsInt(), "and the last pack slot is 35");
        check(BedrockInventory.carriedSlot(45).isEmpty(), "the off hand is not a carried slot");

        // The cursor is a container of its own, and what it holds keeps the backend's stack id.
        BedrockInventory inventory = new BedrockInventory(Java776Facts.load());
        equal(0, inventory.cursorNetId(), "an empty cursor names no stack");
        inventory.holdOnCursor(ItemData.builder()
                .definition(new SimpleItemDefinition("minecraft:bow", 1, false))
                .count(1)
                .netId(1036)
                .build());
        equal(1036, inventory.cursorNetId(),
                "and a full one names the very id the backend gave the stack");
        inventory.holdOnCursor(null);
        check(inventory.cursor() == null, "putting it down empties it");
    }

    /**
     * Breaking a block is the one action with no packet of its own.
     *
     * <p>It hangs off the {@code PlayerAuthInputPacket} the movement relay is already sending every
     * tick, and that tick raises {@code PERFORM_BLOCK_ACTIONS} to say so. Read off a real client:
     * {@code input=[PERFORM_BLOCK_ACTIONS, ...] blockActions=[START_BREAK@(0, 97, 0)/1]}.
     */
    private void bedrockBlockActionsRideTheInput() throws Exception {
        List<BedrockPacket> sent = new java.util.ArrayList<>();
        BedrockClientHandshake handshake =
                new BedrockClientHandshake(packet -> sent.add(packet), 5, message -> { });
        // Input only flows once the backend says the player exists, so the join is walked first.
        handshake.handle(new ResourcePacksInfoPacket());
        handshake.handle(new ResourcePackStackPacket());
        StartGamePacket start = new StartGamePacket();
        start.setRuntimeEntityId(77L);
        start.setDimensionId(0);
        handshake.handle(start);
        PlayStatusPacket spawn = new PlayStatusPacket();
        spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
        handshake.handle(spawn);
        check(handshake.spawned(), "the player is spawned, so input flows");

        handshake.sendInput(0, 64, 0, 0F, 0F, true, false, null);
        PlayerAuthInputPacket quiet = (PlayerAuthInputPacket) sent.get(sent.size() - 1);
        check(!quiet.getInputData().contains(PlayerAuthInputData.PERFORM_BLOCK_ACTIONS),
                "an ordinary tick says nothing about blocks");
        check(quiet.getPlayerActions().isEmpty(), "and carries no block actions");

        handshake.queueBlockAction(PlayerActionType.START_BREAK, Vector3i.from(0, 97, 0), 1);
        handshake.queueInputFlag(PlayerAuthInputData.START_USING_ITEM);
        handshake.sendInput(0, 64, 0, 0F, 0F, true, false, null);
        PlayerAuthInputPacket breaking = (PlayerAuthInputPacket) sent.get(sent.size() - 1);
        check(breaking.getInputData().contains(PlayerAuthInputData.PERFORM_BLOCK_ACTIONS),
                "the tick that carries a block action says it does");
        equal(1, breaking.getPlayerActions().size(), "and carries it");
        equal(PlayerActionType.START_BREAK, breaking.getPlayerActions().get(0).getAction(),
                "which is the action the client asked for");
        equal(Vector3i.from(0, 97, 0), breaking.getPlayerActions().get(0).getBlockPosition(),
                "at the block it named");
        equal(1, breaking.getPlayerActions().get(0).getFace(), "on the face it named");
        check(breaking.getInputData().contains(PlayerAuthInputData.START_USING_ITEM),
                "a one-tick flag rides the same tick");

        handshake.sendInput(0, 64, 0, 0F, 0F, true, false, null);
        PlayerAuthInputPacket after = (PlayerAuthInputPacket) sent.get(sent.size() - 1);
        check(after.getPlayerActions().isEmpty(), "and the tick after it carries neither again");
        check(!after.getInputData().contains(PlayerAuthInputData.START_USING_ITEM),
                "because both belong to one tick rather than to a state");
    }

    private static ItemData bedrockItem(String identifier, int count) {
        return ItemData.builder()
                .definition(new SimpleItemDefinition(identifier, 1, false))
                .count(count)
                .build();
    }

    /**
     * A drop the backend refuses still has to reach the Java client.
     *
     * <p>This is the bug that made four drops empty a hub player's inventory. A Java client does not
     * wait to be told what a drop did: it empties the slot itself. The hub refused every drop and
     * resent the inventory it already had, which was identical to this side's view - so nothing had
     * "changed", nothing was sent, and the client went on believing its own guess. Any unrelated
     * action resent the whole window and everything reappeared at once, which is what made it look
     * intermittent rather than wrong.
     *
     * <p>The test is therefore the awkward case on purpose: the backend says <em>exactly what it
     * said before</em>, and the client must still be told.
     */
    private void refusedDropReachesTheClient() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(bedrockItem("minecraft:bow", 1));
            for (int slot = 1; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket content = new InventoryContentPacket();
            content.setContainerId(ContainerId.INVENTORY);
            content.setContents(carried);
            acceptor.transport.get().sendToFrontend(content);
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the window arrives once the backend has said what is in it");

            // The player drops the held bow. The client has already emptied the slot itself.
            client.send(dropHeldItem(), FRAME_BYTES);
            InventoryTransactionPacket drop = awaitPacket(
                    acceptor, InventoryTransactionPacket.class, "the drop reaches the backend");
            equal(InventoryTransactionType.NORMAL, drop.getTransactionType(),
                    "as the legacy transaction a hotbar drop still is");

            // The hub refuses it by resending the inventory it already had - byte for byte what this
            // side already believes.
            InventoryContentPacket unchanged = new InventoryContentPacket();
            unchanged.setContainerId(ContainerId.INVENTORY);
            unchanged.setContents(carried);
            acceptor.transport.get().sendToFrontend(unchanged);

            // The drop carried a sequence, so its acknowledgment comes first - without which the
            // client would stop predicting block interactions altogether.
            JavaPacketReader acknowledgment = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x04, acknowledgment.readVarInt(), "the interaction sequence is answered");
            equal(1, acknowledgment.readVarInt(), "naming the sequence the client sent");
            acknowledgment.requireFullyRead();

            JavaPacketReader window = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x12, window.readVarInt(),
                    "and the client is told the window again anyway, because it is the client's"
                            + " guess that changed and not the backend's answer");
            equal(0, window.readVarInt(), "the player's own window");
            window.readVarInt();
            equal(46, window.readVarInt(), "all 46 slots");
            for (int slot = 0; slot < 46; slot++) {
                int count = window.readVarInt();
                if (slot == 36) {
                    equal(1, count, "the bow is still in the first hotbar slot");
                    window.readVarInt();
                    window.readVarInt();
                    window.readVarInt();
                } else {
                    equal(0, count, "and every other slot is still empty");
                }
            }
            equal(0, window.readVarInt(), "with nothing on the cursor");
            window.requireFullyRead();
        }
    }

    /**
     * A click the backend refuses has to leave the window exactly as it found it.
     *
     * <p>A click is applied to this side's view as it is sent, because both ends predict it. The
     * refusal names only which request failed - never what the slot held before it - so without
     * keeping that, resending the window sends the refused move all over again: the slot the client
     * had already emptied stays empty on both sides, and the item comes back only when the backend
     * next happens to say something different. That is an item disappearing out of the inventory
     * screen until an unrelated click brings it back.
     */
    private void refusedClickIsUndone() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(bedrockItem("minecraft:compass", 1));
            for (int slot = 1; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket content = new InventoryContentPacket();
            content.setContainerId(ContainerId.INVENTORY);
            content.setContents(carried);
            acceptor.transport.get().sendToFrontend(content);
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the window arrives once the backend has said what is in it");

            // The player picks the compass up off its hotbar slot, which is Java's slot 36.
            client.send(pickUp(36, 1063, 1), FRAME_BYTES);
            ItemStackRequestPacket request = awaitPacket(
                    acceptor, ItemStackRequestPacket.class, "the click reaches the backend");
            int requestId = request.getRequests().get(0).getRequestId();
            TakeAction take = (TakeAction) request.getRequests().get(0).getActions()[0];
            check(take.getSource().getContainerName().getDynamicId() == null,
                    "and it names no dynamic container, which is what a real client omits and what"
                            + " a zero here made the backend refuse");
            check(take.getDestination().getContainerName().getDynamicId() == null,
                    "on both ends of the move");
            // Nothing is sent to the client yet: it has drawn the result of its own click, and this
            // side owes it either the same answer or a correction once the backend has spoken.

            // The backend refuses it, the way this hub refuses every one of them today.
            ItemStackResponsePacket refusal = new ItemStackResponsePacket();
            refusal.getEntries().add(new ItemStackResponse(
                    ItemStackResponseStatus.FAILED_TO_VALIDATE_SRC_SLOT, requestId, List.of()));
            acceptor.transport.get().sendToFrontend(refusal);

            JavaPacketReader window = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x12, window.readVarInt(), "the window is sent again");
            equal(0, window.readVarInt(), "the player's own window");
            window.readVarInt();
            equal(46, window.readVarInt(), "all 46 slots");
            for (int slot = 0; slot < 46; slot++) {
                int count = window.readVarInt();
                if (slot == 36) {
                    equal(1, count,
                            "with the compass back where it was, because a refused click moved"
                                    + " nothing and this side has to say so");
                    equal(1063, window.readVarInt(), "and it is still the compass");
                    window.readVarInt();
                    window.readVarInt();
                } else {
                    equal(0, count, "and every other slot still empty");
                }
            }
            equal(0, window.readVarInt(), "and nothing left on the cursor");
            window.requireFullyRead();
        }
    }

    /**
     * A click is read out of what the client says its own click did, not worked out again here.
     *
     * <p>These are the shapes that make the difference: an exchange, which has to become one action
     * rather than two moves that would each put a stack down where another is standing; a shift
     * click, which is one stack leaving and several arriving; and a claim that cannot be honoured.
     */
    private void clicksAreReadFromTheClientsOwnAnswer() {
        // Picking a stack up: the slot empties and the cursor fills.
        WindowClickPlan.Plan pickup = WindowClickPlan.plan(
                Map.of(36, new WindowClickPlan.Stack(7, 12),
                        WindowClickPlan.CURSOR, WindowClickPlan.Stack.EMPTY),
                Map.of(36, WindowClickPlan.Stack.EMPTY,
                        WindowClickPlan.CURSOR, new WindowClickPlan.Stack(7, 12)),
                false);
        equal(1, pickup.moves().size(), "a pick-up is one move");
        equal(36, pickup.moves().get(0).from(), "out of the slot");
        equal(WindowClickPlan.CURSOR, pickup.moves().get(0).to(), "and onto the cursor");
        equal(12, pickup.moves().get(0).count(), "carrying the whole stack");

        // An exchange: two different items change places between a slot and the cursor.
        WindowClickPlan.Plan swap = WindowClickPlan.plan(
                Map.of(9, new WindowClickPlan.Stack(7, 3),
                        WindowClickPlan.CURSOR, new WindowClickPlan.Stack(8, 5)),
                Map.of(9, new WindowClickPlan.Stack(8, 5),
                        WindowClickPlan.CURSOR, new WindowClickPlan.Stack(7, 3)),
                false);
        equal(1, swap.moves().size(), "an exchange is one move, not two");
        check(swap.moves().get(0).swap(),
                "and it is a swap: putting one down where the other stands is refused by any"
                        + " container, so reading it as two transfers would break every such click");

        // A shift click: one stack leaves and the client has already decided where it lands.
        WindowClickPlan.Plan quickMove = WindowClickPlan.plan(
                Map.of(44, new WindowClickPlan.Stack(7, 64),
                        9, new WindowClickPlan.Stack(7, 60),
                        10, WindowClickPlan.Stack.EMPTY,
                        WindowClickPlan.CURSOR, WindowClickPlan.Stack.EMPTY),
                Map.of(44, WindowClickPlan.Stack.EMPTY,
                        9, new WindowClickPlan.Stack(7, 64),
                        10, new WindowClickPlan.Stack(7, 60),
                        WindowClickPlan.CURSOR, WindowClickPlan.Stack.EMPTY),
                false);
        equal(2, quickMove.moves().size(),
                "a shift click is as many moves as the client says it filled slots - the merge into"
                        + " the partial stack and the remainder into the empty one");
        int moved = 0;
        for (WindowClickPlan.Move move : quickMove.moves()) {
            equal(44, move.from(), "every one of them out of the slot that was clicked");
            moved += move.count();
        }
        equal(64, moved, "and between them they carry the whole stack");

        // Nothing is invented. A slot that gains what no slot lost is a click this side will not make.
        WindowClickPlan.Plan invented = WindowClickPlan.plan(
                Map.of(9, WindowClickPlan.Stack.EMPTY,
                        WindowClickPlan.CURSOR, WindowClickPlan.Stack.EMPTY),
                Map.of(9, new WindowClickPlan.Stack(7, 64),
                        WindowClickPlan.CURSOR, WindowClickPlan.Stack.EMPTY),
                false);
        check(invented.refused(), "an item arriving from nowhere refuses the whole click");

        // A stack leaving with nowhere to go is a throw, and only the clicks that really throw
        // one are allowed to say so.
        Map<Integer, WindowClickPlan.Stack> before = Map.of(
                9, new WindowClickPlan.Stack(7, 2), WindowClickPlan.CURSOR, WindowClickPlan.Stack.EMPTY);
        Map<Integer, WindowClickPlan.Stack> after = Map.of(
                9, WindowClickPlan.Stack.EMPTY, WindowClickPlan.CURSOR, WindowClickPlan.Stack.EMPTY);
        check(WindowClickPlan.plan(before, after, false).refused(),
                "a stack vanishing out of an ordinary click is refused");
        WindowClickPlan.Plan thrown = WindowClickPlan.plan(before, after, true);
        equal(1, thrown.moves().size(), "and is a throw when the click was a throw");
        equal(WindowClickPlan.DROPPED, thrown.moves().get(0).to(), "out of the window entirely");
    }

    /**
     * A container's size comes off the wire, because nothing else says it.
     *
     * <p>{@code ContainerOpenPacket} carries the kind and not the size, and a chest and a double
     * chest are both {@code CONTAINER}. Java has a different menu per size and draws exactly what the
     * menu says, so opening the window on the packet that announces it would mean guessing - and the
     * guess is wrong for every double chest, which is the common case a player notices.
     */
    private void containerSizeDecidesTheMenu() throws Exception {
        Java776Facts facts = Java776Facts.load();
        BedrockInventory player = new BedrockInventory(facts);
        BedrockContainerWindow chest = BedrockContainerWindow
                .open(3, 3, ContainerType.CONTAINER, 27, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(facts.menuId("minecraft:generic_9x3").getAsInt(), chest.menuId(),
                "a 27-slot container is three rows");
        equal(27 + 36, chest.slotCount(), "and Java draws the player's pack and hotbar under it");

        BedrockContainerWindow doubleChest = BedrockContainerWindow
                .open(3, 3, ContainerType.CONTAINER, 54, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(facts.menuId("minecraft:generic_9x6").getAsInt(), doubleChest.menuId(),
                "a 54-slot container is six");

        BedrockContainerWindow hopper = BedrockContainerWindow
                .open(3, 3, ContainerType.HOPPER, 5, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(facts.menuId("minecraft:hopper").getAsInt(), hopper.menuId(), "a hopper is a hopper");

        BedrockContainerWindow furnace = BedrockContainerWindow
                .open(3, 3, ContainerType.FURNACE, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(facts.menuId("minecraft:furnace").getAsInt(), furnace.menuId(),
                "a furnace is a furnace rather than a three-slot chest");
        equal(3 + 36, furnace.slotCount(), "with the player's own slots under its three");

        // A window whose size is fixed is refused when the backend sends a different number, rather
        // than drawn short: a menu with three slots in it and two items sent is a slot a Java client
        // will let the player click and nothing on this side can name.
        check(BedrockContainerWindow.open(3, 3, ContainerType.FURNACE, 2, BedrockContainerWindow.Chestlike.CHEST, facts, player).isEmpty(),
                "and a furnace that did not send three slots is refused rather than drawn short");

        // Every kind still without a slot mapping stays refused. Drawing one as a chest would let a
        // player put an item into a slot that means something else.
        for (ContainerType unmodelled : List.of(
                ContainerType.STONECUTTER, ContainerType.TRADE)) {
            for (int size = 1; size <= 5; size++) {
                check(BedrockContainerWindow.open(3, 3, unmodelled, size, BedrockContainerWindow.Chestlike.CHEST, facts, player).isEmpty(),
                        unmodelled + " is refused rather than guessed at");
            }
        }

        // The window's own slots come first and the player's own follow, which is Java's layout and
        // not a choice - so the same physical slot has a different number in every window.
        equal(BedrockInventory.JAVA_PACK_START, chest.playerSlot(27),
                "the first slot after a 27-slot chest is the first of the player's pack");
        equal(BedrockInventory.JAVA_HOTBAR_START, chest.playerSlot(27 + 27),
                "and the hotbar comes after the pack");
        equal(BedrockContainerWindow.NOT_THE_PLAYERS, chest.playerSlot(26),
                "while the chest's own last slot is the chest's");
    }

    /**
     * Bedrock numbers a window's slots twice, and the two numberings are not the same.
     *
     * <p>This is the fact every kind but a chest turns on, and it is invisible from either side
     * alone. {@code InventoryContentPacket} carries a window's contents in the container's own
     * order, counted from zero; an {@code ItemStackRequest} names a slot by its container kind and
     * its position in one fixed game-wide numbering. For a chest the two agree, which is why the
     * chest path worked with only one of them modelled. For an anvil they do not: its first content
     * is {@code ANVIL_INPUT[1]}.
     *
     * <p>Every address checked here was sent by a real 1.26.44 client against this backend, or - for
     * the enchanting table's first slot, noted below - is what is left once the measured ones are
     * removed. Nothing is counted off a screenshot and nothing is taken from the enum's declaration
     * order.
     */
    private void containerSlotsAreNumberedTwice() throws Exception {
        Java776Facts facts = Java776Facts.load();
        BedrockInventory player = new BedrockInventory(facts);

        // A chest, where both numberings agree and always have.
        BedrockContainerWindow chest = BedrockContainerWindow
                .open(3, 3, ContainerType.CONTAINER, 27, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(5, chest.windowSlotOfContentIndex(5).getAsInt(),
                "a chest's fifth content is its fifth slot");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.LEVEL_ENTITY, 5),
                chest.slotAddress(5).orElseThrow(), "and a request names it by the same number");

        // A furnace: Java's order is ingredient, fuel, result, and the backend's contents arrive in
        // that same order - which the block itself proved by lighting when raw ore went into content
        // index 0 and coal into content index 1.
        BedrockContainerWindow furnace = BedrockContainerWindow
                .open(3, 3, ContainerType.FURNACE, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.FURNACE_INGREDIENT, 0),
                furnace.slotAddress(0).orElseThrow(),
                "a furnace's first slot is what is being smelted");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.FURNACE_FUEL, 1),
                furnace.slotAddress(1).orElseThrow(), "its second is the fuel");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.FURNACE_RESULT, 2),
                furnace.slotAddress(2).orElseThrow(),
                "and its third is a result a stack really does move out of");

        // A blast furnace and a smoker differ from it in one slot type and nothing else.
        equal(ContainerSlotType.BLAST_FURNACE_INGREDIENT,
                BedrockContainerWindow.open(3, 3, ContainerType.BLAST_FURNACE, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player)
                        .orElseThrow().slotAddress(0).orElseThrow().container(),
                "a blast furnace names its ingredient slot its own way");
        equal(ContainerSlotType.SMOKER_INGREDIENT,
                BedrockContainerWindow.open(3, 3, ContainerType.SMOKER, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player)
                        .orElseThrow().slotAddress(0).orElseThrow().container(),
                "and so does a smoker");

        // An anvil, where the two numberings part company: content 0 is request slot 1.
        BedrockContainerWindow anvil = BedrockContainerWindow
                .open(3, 3, ContainerType.ANVIL, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(0, anvil.windowSlotOfContentIndex(0).getAsInt(),
                "an anvil's first content is its first slot");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.ANVIL_INPUT, 1),
                anvil.slotAddress(0).orElseThrow(),
                "and a request names that slot 1, not 0 - which is the whole reason for this test");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.ANVIL_MATERIAL, 2),
                anvil.slotAddress(1).orElseThrow(), "with the material at 2");
        check(anvil.slotAddress(2).isEmpty(),
                "while its result has no address at all: Bedrock does not move a stack out of one");

        // A loom, whose three inputs run 9, 10, 11 and whose fourth slot Java draws and Bedrock does
        // not address.
        BedrockContainerWindow loom = BedrockContainerWindow
                .open(3, 3, ContainerType.LOOM, 4, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.LOOM_INPUT, 9),
                loom.slotAddress(0).orElseThrow(), "a loom's banner is 9");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.LOOM_DYE, 10),
                loom.slotAddress(1).orElseThrow(), "its dye 10");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.LOOM_MATERIAL, 11),
                loom.slotAddress(2).orElseThrow(), "its pattern 11");
        check(loom.slotAddress(3).isEmpty(), "and its result nothing");

        BedrockContainerWindow cartography = BedrockContainerWindow
                .open(3, 3, ContainerType.CARTOGRAPHY, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.CARTOGRAPHY_INPUT, 12),
                cartography.slotAddress(0).orElseThrow(), "a cartography table's map is 12");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.CARTOGRAPHY_ADDITIONAL, 13),
                cartography.slotAddress(1).orElseThrow(), "and its paper 13");

        BedrockContainerWindow grindstone = BedrockContainerWindow
                .open(3, 3, ContainerType.GRINDSTONE, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.GRINDSTONE_INPUT, 16),
                grindstone.slotAddress(0).orElseThrow(), "a grindstone's input is 16");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.GRINDSTONE_ADDITIONAL, 17),
                grindstone.slotAddress(1).orElseThrow(), "and its second input 17");

        BedrockContainerWindow beacon = BedrockContainerWindow
                .open(3, 3, ContainerType.BEACON, 1, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.BEACON_PAYMENT, 27),
                beacon.slotAddress(0).orElseThrow(), "a beacon's payment slot is 27");

        // The enchanting table is the one window here whose first slot was never seen on the wire.
        // The run it sits in is what settles it: the cartography table ends at 13 and the grindstone
        // begins at 16, which leaves exactly two numbers for a window with exactly two slots, and
        // the second of the two is measured. So 14 is what is left rather than what looked likely.
        BedrockContainerWindow enchanting = BedrockContainerWindow
                .open(3, 3, ContainerType.ENCHANTMENT, 2, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.ENCHANTING_INPUT, 14),
                enchanting.slotAddress(0).orElseThrow(), "the enchanting table's item slot is 14");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.ENCHANTING_MATERIAL, 15),
                enchanting.slotAddress(1).orElseThrow(), "and its lapis 15");
        equal(2, enchanting.size(), "and it has no result slot at all, on either side");

        // A smithing table: four slots on Java where Bedrock sends three, and the fourth is a
        // result with no address. Its three contents are always empty at open - the items live in
        // the UI container - so what matters is that each Java slot names the right request address.
        BedrockContainerWindow smithing = BedrockContainerWindow
                .open(3, 3, ContainerType.SMITHING_TABLE, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player).orElseThrow();
        equal(4, smithing.size(), "a smithing table draws four slots where the backend sends three");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.SMITHING_TABLE_TEMPLATE, 53),
                smithing.slotAddress(0).orElseThrow(), "Java draws the template first, and it is 53");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.SMITHING_TABLE_INPUT, 51),
                smithing.slotAddress(1).orElseThrow(), "the base second, which is 51");
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.SMITHING_TABLE_MATERIAL, 52),
                smithing.slotAddress(2).orElseThrow(), "the addition third, which is 52");
        check(smithing.slotAddress(3).isEmpty(), "and its result has no address");

        // The window's own numbers, which are not its slots and are numbered differently again.
        // Java reads a furnace's fire from property 0 over 1 and its arrow from 2 over 3; Bedrock
        // sends tick count as 0, lit time as 1 and lit duration as 2. So none of the three that
        // cross keep their number, which is exactly why this is a table.
        BedrockContainerWindow.WindowData cooking = furnace.data();
        equal(2, cooking.javaProperty(0).getAsInt(),
                "Bedrock's tick count is Java's cooking progress");
        equal(0, cooking.javaProperty(1).getAsInt(),
                "its lit time is Java's fire remaining");
        equal(1, cooking.javaProperty(2).getAsInt(),
                "and its lit duration is Java's fire total");
        check(cooking.javaProperty(3).isEmpty(),
                "while the stored experience is a number Java's furnace menu has nowhere for");
        check(cooking.javaProperty(99).isEmpty(), "and a property out of range is not drawn either");
        equal(2, cooking.onOpen().length,
                "one number is sent at open because Bedrock never sends it: how long a smelt takes");
        equal(3, cooking.onOpen()[0], "which is Java's fourth furnace property");
        equal(200, cooking.onOpen()[1], "and 200 ticks in a furnace");
        equal(100, BedrockContainerWindow.open(3, 3, ContainerType.SMOKER, 3, BedrockContainerWindow.Chestlike.CHEST, facts, player)
                        .orElseThrow().data().onOpen()[1],
                "where a smoker cooks in half that");
        equal(0, chest.data().onOpen().length, "a chest has no numbers of its own at all");
        check(chest.data().javaProperty(0).isEmpty(), "and draws none");

        // A chest, a barrel and a shulker box are one kind and one size on the wire and three
        // different containers in a request. A real client addressed a chest as LEVEL_ENTITY, a
        // barrel as BARREL and a shulker box as SHULKER_BOX, all with the container's own index, so
        // drawing all three as chests named two of them to the backend as something they are not.
        BedrockContainerWindow barrel = BedrockContainerWindow.open(3, 3, ContainerType.CONTAINER, 27,
                BedrockContainerWindow.Chestlike.BARREL, facts, player).orElseThrow();
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.BARREL, 5),
                barrel.slotAddress(5).orElseThrow(), "a barrel's slots are the barrel's");
        BedrockContainerWindow shulker = BedrockContainerWindow.open(3, 3, ContainerType.CONTAINER, 27,
                BedrockContainerWindow.Chestlike.SHULKER_BOX, facts, player).orElseThrow();
        equal(new BedrockInventory.BedrockSlot(ContainerSlotType.SHULKER_BOX, 5),
                shulker.slotAddress(5).orElseThrow(), "and a shulker box's the shulker box's");
        equal(facts.menuId("minecraft:generic_9x3").getAsInt(), barrel.menuId(),
                "while all three are drawn in the same menu, because all three really are that shape");

        // The backend's own word for each, which is what separates them: nothing else in the open
        // packet does.
        equal(BedrockContainerWindow.Chestlike.BARREL,
                BedrockContainerWindow.Chestlike.ofBlockEntity("Barrel").orElseThrow(),
                "the block entity the backend states is what names a barrel");
        equal(BedrockContainerWindow.Chestlike.SHULKER_BOX,
                BedrockContainerWindow.Chestlike.ofBlockEntity("ShulkerBox").orElseThrow(),
                "and a shulker box");
        equal(BedrockContainerWindow.Chestlike.CHEST,
                BedrockContainerWindow.Chestlike.ofBlockEntity("Chest").orElseThrow(),
                "and a chest");
        check(BedrockContainerWindow.Chestlike.ofBlockEntity("Furnace").isEmpty(),
                "while a block entity that is not one of the three names none of them");
        check(BedrockContainerWindow.Chestlike.ofBlockEntity(null).isEmpty(),
                "nor does a block entity with no id at all");

        // A rename, written out rather than waited for. The backend answers an accepted anvil craft
        // with one word and no changed slot, so the item this side draws afterwards is the only one
        // the player sees until some later container reopens - which is what left a renamed item
        // showing its old name in a live test.
        ItemData plain = ItemData.builder()
                .definition(new org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition(
                        "minecraft:paper", 1, false))
                .count(3)
                .build();
        ItemData named = BedrockItemText.renamed(plain, "Papersss");
        equal("Papersss", named.getTag().getCompound("display").getString("Name"),
                "a renamed item carries the typed name where the game keeps one");
        equal(3, named.getCount(), "and is otherwise the item that went in");
        check(plain.getTag() == null || plain.getTag().isEmpty(),
                "while the item it was made from is left alone");
        check(BedrockItemText.renamed(named, "").getTag().getCompound("display").isEmpty(),
                "and an empty name takes the name off rather than writing an empty one");
        check(BedrockItemText.renamed(null, "x") == null, "renaming nothing is nothing");

        // An anvil's result is made rather than moved, which is why it has no address and why a
        // click on it cannot be planned as a move.
        BedrockContainerWindow.Combiner combiner = anvil.combiner();
        check(combiner != null, "an anvil says its result is a craft");
        equal(2, combiner.resultSlot(), "which is the slot Java draws the result in");
        equal(2, combiner.inputSlots().length, "made out of its two inputs");
        check(combiner.named(), "and carrying the typed name, which no other window does");
        check(chest.combiner() == null, "while a chest makes nothing");
        check(furnace.combiner() == null,
                "and neither does a furnace, whose result really is a slot a stack moves out of");

        // Read the other way round, which is what an accepted move's answer needs: the backend names
        // the slot it changed the way a request does, and this side has to find the slot it drew.
        equal(1, anvil.windowSlotOfBedrockSlot(ContainerSlotType.ANVIL_MATERIAL, 2).getAsInt(),
                "an answer about the anvil's material lands on the slot the material is drawn in");
        check(anvil.windowSlotOfBedrockSlot(ContainerSlotType.ANVIL_INPUT, 0).isEmpty(),
                "and an answer naming a slot this window does not have matches nothing");
        check(anvil.windowSlotOfBedrockSlot(ContainerSlotType.LOOM_DYE, 1).isEmpty(),
                "nor does one naming another window's kind at an index this one uses");
    }

    /**
     * A chest opens, draws, and its slots are named to the backend the way the backend names them.
     *
     * <p>Three things have to be right at once and none of them is visible from either side alone:
     * the Java menu has to match the size the backend sent, the window's lower half has to be the
     * player's own inventory renumbered, and a click on one of the chest's own slots has to name the
     * container kind Bedrock validates it against rather than the player's hotbar.
     */
    private void chestOpensAndItsSlotsAreNamed() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            List<ItemData> carried = new java.util.ArrayList<>();
            for (int slot = 0; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket inventory = new InventoryContentPacket();
            inventory.setContainerId(ContainerId.INVENTORY);
            inventory.setContents(carried);
            acceptor.transport.get().sendToFrontend(inventory);
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the player's own window arrives first");

            ContainerOpenPacket open = new ContainerOpenPacket();
            open.setId((byte) 3);
            open.setType(ContainerType.CONTAINER);
            open.setBlockPosition(org.cloudburstmc.math.vector.Vector3i.from(1, 2, 3));
            acceptor.transport.get().sendToFrontend(open);

            List<ItemData> chest = new java.util.ArrayList<>();
            chest.add(itemWithNetId("minecraft:compass", 1, 4242));
            for (int slot = 1; slot < 27; slot++) {
                chest.add(ItemData.AIR);
            }
            InventoryContentPacket contents = new InventoryContentPacket();
            contents.setContainerId(3);
            contents.setContents(chest);
            acceptor.transport.get().sendToFrontend(contents);

            JavaPacketReader screen = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x3b, screen.readVarInt(), "the window is opened only once its size is known");
            equal(3, screen.readVarInt(), "under the backend's own container id");
            equal(Java776Facts.load().menuId("minecraft:generic_9x3").getAsInt(), screen.readVarInt(),
                    "as the three-row menu the 27 slots the backend sent call for");

            JavaPacketReader window = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x12, window.readVarInt(), "and its contents follow");
            equal(3, window.readVarInt(), "for the same window");
            window.readVarInt();
            equal(27 + 36, window.readVarInt(),
                    "with the player's pack and hotbar drawn under the chest's own slots");
            equal(1, window.readVarInt(), "the compass is in the chest's first slot");
            equal(1063, window.readVarInt(), "and is a compass");
            window.readVarInt();
            window.readVarInt();
            for (int slot = 1; slot < 27 + 36; slot++) {
                equal(0, window.readVarInt(), "and every other slot is empty");
            }
            equal(0, window.readVarInt(), "with nothing on the cursor");
            window.requireFullyRead();

            // The player picks the compass up out of the chest, which is window slot 0.
            client.send(containerClick(3, 0, 0, Java776Packets.ContainerClickKind.PICKUP,
                    new int[][] {{0, 1063, 0}}, new int[] {1063, 1}), FRAME_BYTES);
            ItemStackRequestPacket request = awaitPacket(
                    acceptor, ItemStackRequestPacket.class, "the click reaches the backend");
            TakeAction take = (TakeAction) request.getRequests().get(0).getActions()[0];
            equal(ContainerSlotType.LEVEL_ENTITY,
                    take.getSource().getContainerName().getContainer(),
                    "and names the chest as a block entity's container rather than as the hotbar,"
                            + " which is the field the backend validates the slot against");
            equal(0, take.getSource().getSlot(), "at the chest's own slot 0");
            equal(4242, take.getSource().getStackNetworkId(),
                    "carrying the stack network id the backend itself gave that stack");
        }
    }

    /**
     * A shift click is several moves, and they go out one at a time for a reason.
     *
     * <p>Bedrock gives a stack a new network id every time its count changes, and a request naming
     * the id a stack had before the last move is refused on exactly the field that refused the very
     * first click this project ever sent. So the second move of a shift click cannot be planned from
     * ids read before the first: it has to be planned from what the backend said in answer to it.
     */
    private void shiftClickIsOneMoveAtATime() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // A full stack in the first hotbar slot and a partial one in the pack, which is the
            // arrangement that makes a shift click two moves rather than one.
            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(itemWithNetId("minecraft:arrow", 64, 100));
            for (int slot = 1; slot < 9; slot++) {
                carried.add(ItemData.AIR);
            }
            carried.add(itemWithNetId("minecraft:arrow", 60, 101));
            for (int slot = 10; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket content = new InventoryContentPacket();
            content.setContainerId(ContainerId.INVENTORY);
            content.setContents(carried);
            acceptor.transport.get().sendToFrontend(content);
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the window arrives once the backend has said what is in it");

            // Java slot 36 is Bedrock hotbar slot 0; Java slot 9 is the pack slot with sixty in it.
            // The client says: the hotbar slot empties, the partial stack tops up to sixty-four,
            // and the next pack slot takes the sixty that are left.
            client.send(containerClick(0, 36, 0, Java776Packets.ContainerClickKind.QUICK_MOVE,
                    new int[][] {{36, 923, 0}, {9, 923, 64},
                            {10, 923, 60}}, null), FRAME_BYTES);

            ItemStackRequestPacket first = awaitPacket(
                    acceptor, ItemStackRequestPacket.class, "the first move reaches the backend");
            PlaceAction merge = (PlaceAction) first.getRequests().get(0).getActions()[0];
            equal(4, merge.getCount(),
                    "the first move tops the partial stack up, which is four of them");
            equal(100, merge.getSource().getStackNetworkId(), "out of the stack the backend named");
            equal(101, merge.getDestination().getStackNetworkId(),
                    "and into the one it is merging with");

            // The backend accepts it and renumbers both stacks, which is what the next move needs:
            // a request naming an id from before the last move is refused on that field.
            acceptor.transport.get().sendToFrontend(accepted(
                    first.getRequests().get(0).getRequestId(),
                    new ItemStackResponseContainer(ContainerSlotType.HOTBAR,
                            List.of(new ItemStackResponseSlot(0, 0, 60, 900, "", 0, "")),
                            new FullContainerName(ContainerSlotType.HOTBAR, null)),
                    new ItemStackResponseContainer(ContainerSlotType.INVENTORY,
                            List.of(new ItemStackResponseSlot(9, 9, 64, 901, "", 0, "")),
                            new FullContainerName(ContainerSlotType.INVENTORY, null))));

            ItemStackRequestPacket second = awaitPacket(
                    acceptor, ItemStackRequestPacket.class, "the second move follows the answer");
            PlaceAction rest = (PlaceAction) second.getRequests().get(0).getActions()[0];
            equal(60, rest.getCount(), "and carries what is left of the stack");
            equal(900, rest.getSource().getStackNetworkId(),
                    "naming the id the backend gave the stack in its answer, not the one it had"
                            + " before the first move - which is the whole reason the moves are"
                            + " sent one at a time");
            equal(0, rest.getDestination().getStackNetworkId(), "into a slot that holds nothing");

            acceptor.transport.get().sendToFrontend(accepted(
                    second.getRequests().get(0).getRequestId(),
                    new ItemStackResponseContainer(ContainerSlotType.HOTBAR,
                            List.of(new ItemStackResponseSlot(0, 0, 0, 0, "", 0, "")),
                            new FullContainerName(ContainerSlotType.HOTBAR, null)),
                    new ItemStackResponseContainer(ContainerSlotType.INVENTORY,
                            List.of(new ItemStackResponseSlot(10, 10, 60, 902, "", 0, "")),
                            new FullContainerName(ContainerSlotType.INVENTORY, null))));

            JavaPacketReader window = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x12, window.readVarInt(),
                    "and the client is told once, at the end of the whole click rather than in the"
                            + " middle of it");
            equal(0, window.readVarInt(), "the player's own window");
            window.readVarInt();
            equal(46, window.readVarInt(), "all 46 slots");
            for (int slot = 0; slot < 46; slot++) {
                int count = window.readVarInt();
                if (slot == 9 || slot == 10) {
                    equal(slot == 9 ? 64 : 60, count, "with the arrows where the client put them");
                    equal(923, window.readVarInt(), "and they are still arrows");
                    window.readVarInt();
                    window.readVarInt();
                } else {
                    equal(0, count, "and the hotbar slot emptied");
                }
            }
            equal(0, window.readVarInt(), "with nothing on the cursor");
            window.requireFullyRead();

            ContainerOpenPacket own = new ContainerOpenPacket();
            own.setId((byte) 7);
            own.setType(ContainerType.INVENTORY);
            own.setBlockPosition(org.cloudburstmc.math.vector.Vector3i.ZERO);
            acceptor.transport.get().sendToFrontend(own);
            Thread.sleep(100);
            client.send(new JavaPacketWriter(4).writeVarInt(0x13).writeVarInt(0).toByteArray(), FRAME_BYTES);
            equal(7, (int) awaitPacket(acceptor,
                    org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket.class,
                    "closing the inventory reaches the backend").getId(),
                    "under the id the backend opened it with, or it never opens another container");
            ContainerOpenPacket late = new ContainerOpenPacket();
            late.setId((byte) 8);
            late.setType(ContainerType.INVENTORY);
            late.setBlockPosition(org.cloudburstmc.math.vector.Vector3i.ZERO);
            acceptor.transport.get().sendToFrontend(late);
            equal(8, (int) awaitPacket(acceptor,
                    org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket.class,
                    "an inventory opened after the player closed theirs is closed again").getId(),
                    "under its own id");
        }
    }

    private void enterPlay(RecordingAcceptor acceptor, Client client, JavaTcpListener listener) throws Exception {
        completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
        client.send(new byte[] {0x03}, FRAME_BYTES);
        sendBackendStartGame(acceptor, 42L);
        readJoinSequence(client);
        awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
        PlayStatusPacket spawn = new PlayStatusPacket();
        spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
        acceptor.transport.get().sendToFrontend(spawn);
        awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
        Thread.sleep(50);
        client.send(teleportConfirm(1), FRAME_BYTES);
    }

    private static ItemData locked(String identifier, int netId, int mode) {
        return itemWithNetId(identifier, 1, netId).toBuilder()
                .tag(org.cloudburstmc.nbt.NbtMap.builder().putByte("minecraft:item_lock", (byte) mode).build())
                .build();
    }

    private static void sendCarried(RecordingAcceptor acceptor, Client client, Map<Integer, ItemData> items)
            throws Exception {
        List<ItemData> carried = new java.util.ArrayList<>();
        for (int slot = 0; slot < 36; slot++) {
            carried.add(items.getOrDefault(slot, ItemData.AIR));
        }
        InventoryContentPacket content = new InventoryContentPacket();
        content.setContainerId(ContainerId.INVENTORY);
        content.setContents(carried);
        acceptor.transport.get().sendToFrontend(content);
        readUntil(client, 0x12);
    }

    private static byte[] swapHands() throws Exception {
        return new JavaPacketWriter(32).writeVarInt(0x29)
                .writeVarInt(Java776Packets.PlayerActionType.SWAP_ITEM_WITH_OFFHAND.ordinal())
                .writeLong(0).writeByte(0).writeVarInt(1).toByteArray();
    }

    private static void refusedHere(RecordingAcceptor acceptor, Client client, byte[] packet, String detail)
            throws Exception {
        client.send(packet, FRAME_BYTES);
        readUntil(client, 0x12);
        for (BedrockPacket sent = acceptor.connection.sent.poll(); sent != null;
                sent = acceptor.connection.sent.poll()) {
            check(!(sent instanceof ItemStackRequestPacket) && !(sent instanceof InventoryTransactionPacket),
                    detail + " never reaches the backend");
        }
    }

    private void droppedStacksStayVisible() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            enterPlay(acceptor, client, listener);
            for (long id = 1_000; id < 1_600; id++) {
                AddItemEntityPacket dropped = new AddItemEntityPacket();
                dropped.setRuntimeEntityId(id);
                dropped.setUniqueEntityId(id);
                dropped.setPosition(Vector3f.from(4.5F, 65F, 4.5F));
                dropped.setItemInHand(bedrockItem("minecraft:compass", 3));
                acceptor.transport.get().sendToFrontend(dropped);
                int entityId = new JavaPacketReader(readUntil(client, 0x01)).readVarInt();
                equal(entityId, new JavaPacketReader(readUntil(client, 0x63)).readVarInt(),
                        "stack " + id + " is told what it is");
                org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket gone =
                        new org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket();
                gone.setUniqueEntityId(id);
                acceptor.transport.get().sendToFrontend(gone);
            }
        }
    }

    private void lockedItemsStay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            enterPlay(acceptor, client, listener);
            sendCarried(acceptor, client, Map.of(
                    0, itemWithNetId("minecraft:arrow", 5, 100), 8, locked("minecraft:arrow", 101, 1)));
            refusedHere(acceptor, client, pickUp(44, 923, 1), "picking it up");
            refusedHere(acceptor, client, containerClick(0, 36, 8, Java776Packets.ContainerClickKind.SWAP,
                    new int[][] {{36, 923, 1}, {44, 923, 5}}, null), "a number key swap");
            refusedHere(acceptor, client, containerClick(0, 44, 0, Java776Packets.ContainerClickKind.QUICK_MOVE,
                    new int[][] {{44, 923, 0}, {9, 923, 1}}, null), "a shift click");
            refusedHere(acceptor, client, containerClick(0, 44, 0, Java776Packets.ContainerClickKind.THROW,
                    new int[][] {{44, 923, 0}}, null), "throwing it out of the window");
            client.send(setCarriedItem(8), FRAME_BYTES);
            Thread.sleep(50);
            refusedHere(acceptor, client, dropHeldItem(), "the drop key");
            refusedHere(acceptor, client, swapHands(), "the swap key");
            client.send(pickUp(36, 923, 5), FRAME_BYTES);
            awaitPacket(acceptor, ItemStackRequestPacket.class, "an unlocked stack still moves");
        }
    }

    private void inventoryLock() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            enterPlay(acceptor, client, listener);
            sendCarried(acceptor, client, Map.of(0, locked("minecraft:arrow", 100, 2)));
            refusedHere(acceptor, client, containerClick(0, 36, 0, Java776Packets.ContainerClickKind.THROW,
                    new int[][] {{36, 923, 0}}, null), "throwing it");
            refusedHere(acceptor, client, containerClick(0, 36, 0, Java776Packets.ContainerClickKind.SWAP,
                    new int[][] {{36, 923, 0}, {1, 923, 1}}, null), "crafting with it");
            client.send(containerClick(0, 36, 0, Java776Packets.ContainerClickKind.QUICK_MOVE,
                    new int[][] {{36, 923, 0}, {9, 923, 1}}, null), FRAME_BYTES);
            awaitPacket(acceptor, ItemStackRequestPacket.class, "moving it within the inventory");
        }
    }

    private void swapHandsKey() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            enterPlay(acceptor, client, listener);
            sendCarried(acceptor, client, Map.of(0, itemWithNetId("minecraft:arrow", 5, 100)));
            client.send(swapHands(), FRAME_BYTES);
            awaitPacket(acceptor, org.cloudburstmc.protocol.bedrock.packet.InteractPacket.class,
                    "the inventory is opened first");
            ItemStackRequestPacket first = awaitPacket(acceptor, ItemStackRequestPacket.class, "the hand empties");
            PlaceAction place = (PlaceAction) first.getRequests().get(0).getActions()[0];
            equal(5, place.getCount(), "the whole stack");
            equal(ContainerSlotType.OFFHAND, place.getDestination().getContainerName().getContainer(), "to the off hand");
            acceptor.transport.get().sendToFrontend(accepted(first.getRequests().get(0).getRequestId(),
                    new ItemStackResponseContainer(ContainerSlotType.HOTBAR,
                            List.of(new ItemStackResponseSlot(0, 0, 0, 0, "", 0, "")),
                            new FullContainerName(ContainerSlotType.HOTBAR, null)),
                    new ItemStackResponseContainer(ContainerSlotType.OFFHAND,
                            List.of(new ItemStackResponseSlot(1, 1, 5, 200, "", 0, "")),
                            new FullContainerName(ContainerSlotType.OFFHAND, null))));
            awaitPacket(acceptor, org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket.class,
                    "and closed again, as Java never opened it");
            JavaPacketReader window = new JavaPacketReader(readUntil(client, 0x12));
            window.readVarInt();
            window.readVarInt();
            equal(46, window.readVarInt(), "all 46 slots");
            for (int slot = 0; slot < 45; slot++) {
                equal(0, window.readVarInt(), "nothing left in slot " + slot);
            }
            equal(5, window.readVarInt(), "the off hand holds the stack");

            sendCarried(acceptor, client, Map.of(0, itemWithNetId("minecraft:arrow", 5, 300)));
            client.send(swapHands(), FRAME_BYTES);
            ItemStackRequestPacket both = awaitPacket(
                    acceptor, ItemStackRequestPacket.class, "two like stacks still change places");
            var swap = (org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.SwapAction)
                    both.getRequests().get(0).getActions()[0];
            equal(300, swap.getSource().getStackNetworkId(), "the held one");
            equal(200, swap.getDestination().getStackNetworkId(), "for the other");
            ItemStackResponsePacket refused = new ItemStackResponsePacket();
            refused.getEntries().add(new ItemStackResponse(ItemStackResponseStatus.ERROR,
                    both.getRequests().get(0).getRequestId(), List.of()));
            acceptor.transport.get().sendToFrontend(refused);
            awaitPacket(acceptor, org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket.class,
                    "a refused swap closes the inventory too");
            readUntil(client, 0x12);
        }
    }

    private static byte[] stab() throws Exception {
        return new JavaPacketWriter(32).writeVarInt(0x29)
                .writeVarInt(Java776Packets.PlayerActionType.STAB.ordinal())
                .writeLong(0).writeByte(0).writeVarInt(0).toByteArray();
    }

    private void spearStab() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            enterPlay(acceptor, client, listener);
            sendCarried(acceptor, client, Map.of(0, itemWithNetId("minecraft:diamond_spear", 1, 100)));
            acceptor.connection.sent.clear();
            client.send(stab(), FRAME_BYTES);
            InventoryTransactionPacket sent = awaitPacket(
                    acceptor, InventoryTransactionPacket.class, "the stab is passed on");
            equal(InventoryTransactionType.ITEM_USE, sent.getTransactionType(), "as an item use");
            equal(3, sent.getActionType(), "of the kind that attacks");
            equal(0, sent.getHotbarSlot(), "from the held slot");
            equal("minecraft:diamond_spear", sent.getItemInHand().getDefinition().getIdentifier(),
                    "with the held spear");
            equal(0, sent.getItemInHand().getNetId(), "named without its stack id, as every use is");
            equal(255, sent.getBlockFace(), "on no block");
            Thread.sleep(200);
            int more = 0;
            for (BedrockPacket packet = acceptor.connection.sent.poll(); packet != null;
                    packet = acceptor.connection.sent.poll()) {
                if (packet instanceof InventoryTransactionPacket) {
                    more++;
                }
                if (packet instanceof PlayerAuthInputPacket input) {
                    check(!input.getInputData().contains(PlayerAuthInputData.START_USING_ITEM),
                            "a stab does not start a charge");
                }
            }
            equal(0, more, "one stab is one attack");

            sendCarried(acceptor, client, Map.of());
            acceptor.connection.sent.clear();
            client.send(stab(), FRAME_BYTES);
            Thread.sleep(200);
            for (BedrockPacket packet = acceptor.connection.sent.poll(); packet != null;
                    packet = acceptor.connection.sent.poll()) {
                check(!(packet instanceof InventoryTransactionPacket), "an empty hand stabs nothing");
            }
        }
    }

    /** One accepted item-stack response, which is how a backend hands back its new ids. */
    private static ItemStackResponsePacket accepted(
            int requestId, ItemStackResponseContainer... containers) {
        ItemStackResponsePacket packet = new ItemStackResponsePacket();
        packet.getEntries().add(new ItemStackResponse(
                ItemStackResponseStatus.OK, requestId, List.of(containers)));
        return packet;
    }

    /**
     * The two grids are where a real client was watched putting things, and nowhere else.
     *
     * <p>The player's own 2x2 is at {@code CRAFTING_INPUT[28]}; a crafting table's 3x3 is at
     * {@code [32]}, three to a row. Neither was inferred from the other. The 3x3 comes from four
     * crafts in one capture: a wooden pickaxe spent 32, 33, 34, 36 and 39, a wooden axe spent 32,
     * 33, 35, 36 and 39, and a wooden pressure plate spent 32 and 33 - which are the pickaxe's top
     * row and centre column, the axe's left-hand corner, and the plate's two side by side, and fit
     * no other layout of nine squares.
     */
    private void theCraftingGridsAreWhereARealClientPutThem() throws Exception {
        Java776Facts facts = Java776Facts.load();
        BedrockInventory player = new BedrockInventory(facts);
        for (int square = 0; square < 4; square++) {
            BedrockInventory.BedrockSlot slot =
                    player.slotAddress(JavaWindow.JAVA_GRID_START + square).orElseThrow();
            equal(ContainerSlotType.CRAFTING_INPUT, slot.container(),
                    "the player's own grid is the UI container's crafting input");
            equal(BedrockInventory.BEDROCK_CRAFTING_START + square, slot.slot(),
                    "and its squares run from 28");
        }
        check(player.slotAddress(JavaWindow.JAVA_RESULT_SLOT).isEmpty(),
                "while the result is no slot at all: nothing was ever put there, and taking it is a"
                        + " recipe being made rather than a stack being moved");

        BedrockContainerWindow bench =
                BedrockContainerWindow.openWorkbench(2, 2, facts, player).orElseThrow();
        equal(facts.menuId("minecraft:crafting").getAsInt(), bench.menuId(),
                "a crafting table is Java's own crafting menu");
        equal(10 + 36, bench.slotCount(),
                "the result, nine squares, and the player's pack and hotbar under them");
        for (int square = 0; square < 9; square++) {
            BedrockInventory.BedrockSlot slot =
                    bench.slotAddress(JavaWindow.JAVA_GRID_START + square).orElseThrow();
            equal(ContainerSlotType.CRAFTING_INPUT, slot.container(),
                    "the table's grid is the same container");
            equal(BedrockContainerWindow.BEDROCK_WORKBENCH_START + square, slot.slot(),
                    "and its squares run from 32");
        }
        check(bench.slotAddress(JavaWindow.JAVA_RESULT_SLOT).isEmpty(),
                "and its result is no slot either");
        equal(BedrockInventory.JAVA_PACK_START, bench.playerSlot(10),
                "the player's pack begins after the table's ten slots");

        // The backend answers a craft by naming the UI slots it emptied, so the mapping has to run
        // the other way too - and 36 is the centre square, not the twenty-seventh of anything.
        equal(5, bench.windowSlotOfBedrockSlot(ContainerSlotType.CRAFTING_INPUT, 36).getAsInt(),
                "CRAFTING_INPUT[36] is the middle square of the table's grid");
        check(bench.windowSlotOfBedrockSlot(ContainerSlotType.CRAFTING_INPUT, 28).isEmpty(),
                "while 28 is the player's own grid, which this window does not draw");
        check(bench.windowSlotOfBedrockSlot(ContainerSlotType.LEVEL_ENTITY, 0).isEmpty(),
                "and a chest's own slot kind names nothing here");
    }

    /**
     * A grid is matched against the backend's own recipe list and against nothing else.
     *
     * <p>Java sends no recipes and works out no results, so every one of these answers has to come
     * out of {@code CraftingDataPacket}. What is checked here is the shape of the matching: a shape
     * smaller than the grid standing anywhere in it, the same shape mirrored, an extra ingredient
     * beside a finished shape refusing the match, and a shapeless recipe pairing in any order.
     *
     * <p>And the one ingredient Bedrock does not name by an item. A tag is resolved through the
     * generated Java catalog's tag of the same name, against the real catalog rather than a stub,
     * because the whole question is whether that name finds anything; a tag it has no list for
     * leaves the recipe out and is named in the log rather than treated as matching nothing.
     */
    private void gridsAreMatchedAgainstTheBackendsOwnRecipes() throws Exception {
        CraftingDataPacket packet = new CraftingDataPacket();
        packet.getShapedData().add(ShapedRecipeData.shaped(
                "minecraft:stick", 1, 2,
                List.of(ingredient("minecraft:planks"), ingredient("minecraft:planks")),
                List.of(bedrockItem("minecraft:stick", 4)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 1443, false,
                RecipeUnlockingRequirement.INVALID));
        packet.getShapedData().add(ShapedRecipeData.shaped(
                "minecraft:wooden_pickaxe", 3, 3,
                List.of(ingredient("minecraft:planks"), ingredient("minecraft:planks"),
                        ingredient("minecraft:planks"),
                        ItemDescriptorWithCount.EMPTY, ingredient("minecraft:stick"),
                        ItemDescriptorWithCount.EMPTY,
                        ItemDescriptorWithCount.EMPTY, ingredient("minecraft:stick"),
                        ItemDescriptorWithCount.EMPTY),
                List.of(bedrockItem("minecraft:wooden_pickaxe", 1)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 1593, false,
                RecipeUnlockingRequirement.INVALID));
        // Asymmetric on purpose: it is only matched in one hand unless the mirror is tried.
        packet.getShapedData().add(ShapedRecipeData.shaped(
                "test:flag", 2, 1,
                List.of(ingredient("minecraft:stick"), ingredient("minecraft:planks")),
                List.of(bedrockItem("minecraft:torch", 1)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 4001, false,
                RecipeUnlockingRequirement.INVALID));
        packet.getShapelessData().add(ShapelessRecipeData.shapeless(
                "test:mix",
                List.of(ingredient("minecraft:stick"), ingredient("minecraft:coal")),
                List.of(bedrockItem("minecraft:torch", 4)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 4002, RecipeUnlockingRequirement.INVALID));
        // Two that must not be indexed: one for another block, and one whose ingredient is a tag
        // this wire never says the membership of.
        packet.getShapelessData().add(ShapelessRecipeData.shapeless(
                "test:cut", List.of(ingredient("minecraft:stone")),
                List.of(bedrockItem("minecraft:stone_brick", 1)), UUID.randomUUID(),
                "stonecutter", 0, 4003, RecipeUnlockingRequirement.INVALID));
        packet.getShapelessData().add(ShapelessRecipeData.shapeless(
                "test:tagged",
                List.of(new ItemDescriptorWithCount(
                        new ItemTagDescriptor("minecraft:not_a_java_tag"), 1)),
                List.of(bedrockItem("minecraft:stick", 4)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 4004, RecipeUnlockingRequirement.INVALID));
        // And the case the whole of this backend's early game turns on: two of anything in the
        // planks tag, one above the other, which is how a stick is really written on this wire.
        packet.getShapedData().add(ShapedRecipeData.shaped(
                "test:tagged_stick", 1, 2,
                List.of(new ItemDescriptorWithCount(new ItemTagDescriptor("minecraft:planks"), 1),
                        new ItemDescriptorWithCount(new ItemTagDescriptor("minecraft:planks"), 1)),
                List.of(bedrockItem("minecraft:stick", 4)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 4005, false, RecipeUnlockingRequirement.INVALID));

        Java776Facts facts = Java776Facts.load();
        BedrockRecipes recipes = BedrockRecipes.read(packet, facts::itemTagMembers);
        equal(5, recipes.size(),
                "five of the seven are indexed: the stonecutter's belongs to a window this side does"
                        + " not draw, and one names a tag the catalog has no list for");
        check(recipes.summary().contains("minecraft:not_a_java_tag x1"),
                "the tag it could not resolve is named in the log rather than passed over: "
                        + recipes.summary());
        check(!recipes.summary().contains("minecraft:planks x"),
                "while the one it could is not, because that recipe was indexed: "
                        + recipes.summary());

        ItemData plank = bedrockItem("minecraft:planks", 1);
        ItemData stick = bedrockItem("minecraft:stick", 1);
        // Two planks one above the other in the left column of a 2x2, which is the capture's own
        // arrangement: CRAFTING_INPUT 28 and 30 were consumed for a stick.
        int[] noJavaItems = new int[9];
        java.util.Arrays.fill(noJavaItems, BedrockRecipes.NO_JAVA_ITEM);
        equal(1443, recipes.match(new ItemData[] {plank, null, plank, null}, noJavaItems, 2, 2)
                .orElseThrow().netId(), "a 1x2 shape stands in the left column of a 2x2");
        equal(1443, recipes.match(new ItemData[] {null, plank, null, plank}, noJavaItems, 2, 2)
                .orElseThrow().netId(), "and in the right one, because a shape may stand anywhere");
        check(recipes.match(new ItemData[] {plank, plank, plank, null}, noJavaItems, 2, 2).isEmpty(),
                "a plank standing beside a finished shape is an ingredient no recipe asked for");
        check(recipes.match(new ItemData[] {null, null, null, null}, noJavaItems, 2, 2).isEmpty(),
                "and an empty grid makes nothing");

        equal(1593, recipes.match(new ItemData[] {plank, plank, plank,
                null, stick, null,
                null, stick, null}, noJavaItems, 3, 3).orElseThrow().netId(),
                "the pickaxe is the shape a real client spent 32, 33, 34, 36 and 39 on");
        check(recipes.match(new ItemData[] {plank, plank, plank,
                null, stick, null,
                null, stick, null}, noJavaItems, 2, 2).isEmpty(),
                "and it does not fit in the player's own 2x2 at all");

        equal(4001, recipes.match(new ItemData[] {stick, plank, null, null}, noJavaItems, 2, 2)
                .orElseThrow().netId(), "an asymmetric shape matches the way it was written");
        equal(4001, recipes.match(new ItemData[] {plank, stick, null, null}, noJavaItems, 2, 2)
                .orElseThrow().netId(),
                "and mirrored, which is the game's own rule on both editions");

        ItemData coal = bedrockItem("minecraft:coal", 1);
        equal(4002, recipes.match(new ItemData[] {null, coal, stick, null}, noJavaItems, 2, 2)
                .orElseThrow().netId(), "a shapeless recipe pairs in any order and any square");
        check(recipes.match(new ItemData[] {coal, coal, stick, null}, noJavaItems, 2, 2).isEmpty(),
                "and refuses a grid holding more than it asked for");

        check(BedrockRecipes.EMPTY.match(new ItemData[] {plank, null, plank, null},
                new int[] {0, 0, 0, 0}, 2, 2).isEmpty(),
                "a backend whose list has not arrived makes nothing, which is what an unread"
                        + " CraftingDataPacket looks like from the player's side");

        // An ingredient named by a tag. The grid holds real oak planks, which the catalog's own
        // minecraft:planks holds, and the match happens on the Java id rather than the Bedrock name.
        ItemData oak = bedrockItem("minecraft:oak_planks", 1);
        int oakId = facts.itemId("minecraft:oak_planks").getAsInt();
        int stickId = facts.itemId("minecraft:stick").getAsInt();
        equal(4005, recipes.match(new ItemData[] {oak, null, oak, null},
                new int[] {oakId, 0, oakId, 0}, 2, 2).orElseThrow().netId(),
                "two of anything in the planks tag, one above the other, makes what the tagged"
                        + " recipe makes - which is the stick, and sixty-five others on this"
                        + " backend that name an ingredient the same way");
        check(recipes.match(new ItemData[] {stick, null, stick, null},
                new int[] {stickId, 0, stickId, 0}, 2, 2).isEmpty(),
                "and something the tag does not hold satisfies it no more than the wrong item would");
        check(recipes.match(new ItemData[] {oak, null, oak, null},
                new int[] {BedrockRecipes.NO_JAVA_ITEM, 0, BedrockRecipes.NO_JAVA_ITEM, 0}, 2, 2)
                        .isEmpty(),
                "and a square Java has no item for satisfies no tag at all, rather than the first"
                        + " one that happens to be checked");
    }

    /**
     * Which Bedrock banner is which colour, which the backend states and nothing else does.
     *
     * <p>Bedrock keeps one banner with the colour in the aux value beside the count, and it does
     * <em>not</em> number them the way it numbers the dyes - so unlike the bed, the sixteen cannot
     * be a list indexed by that value. The recipe list is the statement: sixteen recipes each
     * pairing a coloured wool with a banner of one aux value.
     *
     * <p>The numbering used below is deliberately not the dye one - orange is 12 here and 1 there -
     * because a derivation that happened to agree with the dye order would prove nothing.
     */
    private void bannerColoursAreDerivedFromTheBackendsOwnRecipes() throws Exception {
        CraftingDataPacket packet = new CraftingDataPacket();
        packet.getShapedData().add(bannerRecipe("minecraft:white_wool", 15, 5001));
        packet.getShapedData().add(bannerRecipe("minecraft:orange_wool", 12, 5002));
        // Stated the other way round, because a backend may write either grid.
        packet.getShapelessData().add(ShapelessRecipeData.shapeless(
                "test:banner_black",
                List.of(ingredient("minecraft:black_wool"), ingredient("minecraft:stick")),
                List.of(banner(0)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 5003, RecipeUnlockingRequirement.INVALID));
        // An older backend that names the wool by the dye index instead of by its own name.
        packet.getShapedData().add(ShapedRecipeData.shaped(
                "test:banner_lime", 1, 2,
                List.of(new ItemDescriptorWithCount(new DefaultDescriptor(
                        new SimpleItemDefinition("minecraft:wool", 1, false), 5), 1),
                        ingredient("minecraft:stick")),
                List.of(banner(10)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 5004, false,
                RecipeUnlockingRequirement.INVALID));
        // Three that must teach it nothing: a banner made of two different wools, a recipe for
        // something else that happens to take wool, and a banner whose aux value is not a colour.
        packet.getShapelessData().add(ShapelessRecipeData.shapeless(
                "test:mixed",
                List.of(ingredient("minecraft:red_wool"), ingredient("minecraft:blue_wool")),
                List.of(banner(3)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 5005, RecipeUnlockingRequirement.INVALID));
        packet.getShapelessData().add(ShapelessRecipeData.shapeless(
                "test:carpet", List.of(ingredient("minecraft:red_wool")),
                List.of(bedrockItem("minecraft:carpet", 3)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 5006, RecipeUnlockingRequirement.INVALID));
        packet.getShapelessData().add(ShapelessRecipeData.shapeless(
                "test:ominous", List.of(ingredient("minecraft:cyan_wool")),
                List.of(banner(29)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, 5007, RecipeUnlockingRequirement.INVALID));

        BedrockBannerColours colours = BedrockBannerColours.read(packet);
        equal(4, colours.size(), "four banner colours were stated and four were read");
        equal("minecraft:white_banner", colours.javaName("minecraft:banner", 15),
                "the aux value the backend paired with white wool is the white banner");
        equal("minecraft:orange_banner", colours.javaName("minecraft:banner", 12),
                "and it is read as the backend numbered it rather than as the dyes are numbered");
        equal("minecraft:black_banner", colours.javaName("minecraft:banner", 0),
                "a shapeless statement is read too");
        equal("minecraft:lime_banner", colours.javaName("minecraft:banner", 10),
                "and so is a wool that names its colour by the dye index it really does follow");
        check(colours.javaName("minecraft:banner", 3) == null,
                "a banner made of two different wools states nothing");
        check(colours.javaName("minecraft:banner", 29) == null,
                "and neither does one whose aux value is outside the sixteen");
        check(colours.javaName("minecraft:bed", 15) == null,
                "nothing but a banner is answered from here");
        check(BedrockBannerColours.read(new CraftingDataPacket()).size() == 0,
                "a backend with no banner recipe teaches it nothing");
        check(BedrockBannerColours.read(null).size() == 0, "and neither does no list at all");

        // And the whole point of it: the item a slot draws.
        Java776Facts facts = Java776Facts.load();
        BedrockInventory inventory = new BedrockInventory(facts);
        ItemData carried = ItemData.builder()
                .definition(new SimpleItemDefinition("minecraft:banner", 1, false))
                .damage(12).count(1).build();
        check(inventory.translate(carried).isEmpty(),
                "before the recipe list arrives a banner is an item this side cannot name");
        inventory.banners(colours);
        equal(facts.itemId("minecraft:orange_banner").getAsInt(),
                inventory.translate(carried).orElseThrow().itemId(),
                "and after it, it is the orange banner the backend said it was");
    }

    /** A banner recipe in the shape vanilla writes it: wool over wool over a stick. */
    private static ShapedRecipeData bannerRecipe(String wool, int aux, int netId) {
        return ShapedRecipeData.shaped(
                "test:banner_" + aux, 1, 3,
                List.of(ingredient(wool), ingredient(wool), ingredient("minecraft:stick")),
                List.of(banner(aux)), UUID.randomUUID(),
                BedrockRecipes.CRAFTING_TABLE, 0, netId, false,
                RecipeUnlockingRequirement.INVALID);
    }

    /** One banner of one aux value, which is the only way Bedrock says which colour it is. */
    private static ItemData banner(int aux) {
        return ItemData.builder()
                .definition(new SimpleItemDefinition("minecraft:banner", 1, false))
                .damage(aux)
                .count(1)
                .build();
    }

    /** One ingredient named by an item, which is the only way this side can read one. */
    private static ItemDescriptorWithCount ingredient(String identifier) {
        return new ItemDescriptorWithCount(
                new DefaultDescriptor(new SimpleItemDefinition(identifier, 1, false), 0), 1);
    }

    /**
     * Taking a crafting result asks the backend for the recipe by the number the backend gave it.
     *
     * <p>The whole of what makes a craft different from every other click: the result slot is not a
     * slot anything moves out of, and the request that empties it names a recipe rather than a
     * source. It was read off a real Bedrock client on this wire - the recipe, what it makes, one
     * {@code CONSUME} per occupied square with that square's own stack network id, and the result
     * taken out of {@code CREATED_OUTPUT[50]} under the request's own id.
     */
    private void takingACraftingResultAsksForTheRecipe() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            CraftingDataPacket recipes = new CraftingDataPacket();
            recipes.getShapedData().add(ShapedRecipeData.shaped(
                    "minecraft:stick", 1, 2,
                    List.of(ingredient("minecraft:oak_planks"), ingredient("minecraft:oak_planks")),
                    List.of(bedrockItem("minecraft:stick", 4)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 1443, false,
                    RecipeUnlockingRequirement.INVALID));
            acceptor.transport.get().sendToFrontend(recipes);

            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(itemWithNetId("minecraft:oak_planks", 2, 500));
            for (int slot = 1; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket content = new InventoryContentPacket();
            content.setContainerId(ContainerId.INVENTORY);
            content.setContents(carried);
            acceptor.transport.get().sendToFrontend(content);
            equal(0x12, nextIgnoringTheRecipeBook(client).readVarInt(),
                    "the window arrives once the backend has said what is in it");

            // A plank into the top left square of the player's own grid and another into the square
            // below it, which is the only arrangement two planks make a stick in.
            placeOnePlank(acceptor, client, 1, 500, 501, 1, 28, 601);
            JavaPacketReader offered = placeOnePlank(acceptor, client, 3, 501, 0, 0, 30, 602);

            equal(0x12, offered.readVarInt(), "the window comes back once the click has settled");
            equal(0, offered.readVarInt(), "the player's own window");
            offered.readVarInt();
            equal(46, offered.readVarInt(), "all 46 slots");
            for (int slot = 0; slot < 46; slot++) {
                int count = offered.readVarInt();
                if (slot == 0) {
                    equal(4, count,
                            "and the result slot now offers what the grid makes, which is the whole"
                                    + " of what a Java client draws there");
                    equal(974, offered.readVarInt(), "four sticks");
                    offered.readVarInt();
                    offered.readVarInt();
                } else if (slot == 1 || slot == 3) {
                    equal(1, count, "with a plank in each of the two squares");
                    offered.readVarInt();
                    offered.readVarInt();
                    offered.readVarInt();
                } else {
                    equal(0, count, "and nothing anywhere else");
                }
            }
            offered.readVarInt();
            offered.requireFullyRead();

            // The player takes the sticks. The client has already emptied both squares and put the
            // sticks on its cursor, which is exactly what a real Java client predicts.
            client.send(containerClick(0, 0, 0, Java776Packets.ContainerClickKind.PICKUP,
                    new int[][] {{0, 974, 0}, {1, 63, 0}, {3, 63, 0}}, new int[] {974, 4}),
                    FRAME_BYTES);
            ItemStackRequestPacket craft = awaitPacket(
                    acceptor, ItemStackRequestPacket.class, "the craft reaches the backend");
            ItemStackRequestAction[] actions = craft.getRequests().get(0).getActions();
            int requestId = craft.getRequests().get(0).getRequestId();
            equal(5, actions.length,
                    "the recipe, what it makes, one square each, and the result being taken");

            CraftRecipeAction recipe = (CraftRecipeAction) actions[0];
            equal(1443, recipe.getRecipeNetworkId(),
                    "asked for by the number the backend gave it, which nothing a Java client sends"
                            + " carries and nothing here could derive");
            equal(1, recipe.getNumberOfRequestedCrafts(), "once");
            CraftResultsDeprecatedAction results = (CraftResultsDeprecatedAction) actions[1];
            equal(1, results.getTimesCrafted(), "and the deprecated echo a real client still sends");
            equal(4, results.getResultItems()[0].getCount(), "naming the four sticks");

            ConsumeAction first = (ConsumeAction) actions[2];
            equal(ContainerSlotType.CRAFTING_INPUT,
                    first.getSource().getContainerName().getContainer(), "the first square spent");
            equal(28, first.getSource().getSlot(), "is the top left of the player's own grid");
            equal(601, first.getSource().getStackNetworkId(),
                    "named by the id the backend gave that stack in its answer to the move that put"
                            + " it there");
            ConsumeAction second = (ConsumeAction) actions[3];
            equal(30, second.getSource().getSlot(), "and the second is the square below it");
            equal(602, second.getSource().getStackNetworkId(), "with its own id");

            TakeAction taken = (TakeAction) actions[4];
            equal(ContainerSlotType.CREATED_OUTPUT,
                    taken.getSource().getContainerName().getContainer(),
                    "the result comes out of a container of its own");
            equal(BedrockItemActions.CREATED_OUTPUT_SLOT, taken.getSource().getSlot(),
                    "at slot 50");
            equal(requestId, taken.getSource().getStackNetworkId(),
                    "carrying the request's own id, because the stack it names does not exist until"
                            + " this request is answered");
            equal(4, taken.getCount(), "all four sticks");
            equal(ContainerSlotType.CURSOR,
                    taken.getDestination().getContainerName().getContainer(),
                    "onto the cursor, which is what makes it a TAKE rather than a PLACE");
        }
    }

    /**
     * A click that fills an anvil is not refused for the result the client invents beside it.
     *
     * <p>A Java client works out an anvil's result itself and reports it in the <em>same</em> click
     * that filled the input, so a diamond dropped into an anvil arrives as two changes - one of them
     * an item appearing in a slot that nothing left. That is the exact shape the plan refuses, and it
     * refused the whole click: the diamond sprang back and nothing could be repaired. The plan's own
     * words for it were "a slot gained an item that left no other slot".
     *
     * <p>A result slot is dropped from the comparison instead. Nothing on this side is ever true
     * about it - the backend does not fill it, and taking what it offers is a craft rather than a
     * move.
     */
    private void fillingAnAnvilIgnoresThePredictedResult() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(itemWithNetId("minecraft:diamond", 1, 988));
            for (int slot = 1; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket inventory = new InventoryContentPacket();
            inventory.setContainerId(ContainerId.INVENTORY);
            inventory.setContents(carried);
            acceptor.transport.get().sendToFrontend(inventory);
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the player's own window arrives first");

            ContainerOpenPacket open = new ContainerOpenPacket();
            open.setId((byte) 5);
            open.setType(ContainerType.ANVIL);
            open.setBlockPosition(org.cloudburstmc.math.vector.Vector3i.from(1, 2, 3));
            acceptor.transport.get().sendToFrontend(open);

            InventoryContentPacket contents = new InventoryContentPacket();
            contents.setContainerId(5);
            contents.setContents(List.of(
                    itemWithNetId("minecraft:diamond_pickaxe", 1, 982), ItemData.AIR, ItemData.AIR));
            acceptor.transport.get().sendToFrontend(contents);
            equal(0x3b, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the anvil opens");
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "and its contents follow");

            Java776Facts facts = Java776Facts.load();
            int diamond = facts.itemId("minecraft:diamond").getAsInt();
            int pickaxe = facts.itemId("minecraft:diamond_pickaxe").getAsInt();
            // Shift-click the diamond out of the hotbar. The client reports three changes: the
            // hotbar slot emptying, the material slot filling, and the repaired pickaxe it has
            // decided the anvil would make - which nothing gave it.
            client.send(containerClick(5, ANVIL_HOTBAR_FIRST_SLOT, 0,
                    Java776Packets.ContainerClickKind.QUICK_MOVE,
                    new int[][] {{ANVIL_HOTBAR_FIRST_SLOT, 0, 0}, {1, diamond, 1}, {2, pickaxe, 1}},
                    null), FRAME_BYTES);

            ItemStackRequestPacket request = awaitPacket(acceptor, ItemStackRequestPacket.class,
                    "the click reaches the backend rather than being refused whole");
            ItemStackRequestAction[] actions = request.getRequests().get(0).getActions();
            check(actions[0] instanceof PlaceAction, "the diamond is placed");
            PlaceAction place = (PlaceAction) actions[0];
            equal(1, place.getCount(), "one of it");
            equal(ContainerSlotType.ANVIL_MATERIAL, place.getDestination().getContainerName().getContainer(),
                    "into the anvil's material slot, which is where the client put it");
            equal(2, place.getDestination().getSlot(),
                    "at the index a real client names that slot by");

            /*
             * And the window that goes back must not say the result slot is empty.
             *
             * The client runs the anvil's own menu locally and works the result out for itself.
             * `container_set_content` sets the slots without asking the menu to recompute, so a
             * window that asserts an empty result destroys it for good: the repaired item appeared
             * for the instant between the click and the answer and then went, and the only way to
             * bring it back was to type in the name box, which makes the client recompute. A player
             * reported exactly that - "for a millisecond it flashes and then it's gone".
             */
            acceptor.transport.get().sendToFrontend(accepted(
                    request.getRequests().get(0).getRequestId(),
                    new ItemStackResponseContainer(ContainerSlotType.ANVIL_MATERIAL,
                            List.of(new ItemStackResponseSlot(2, 2, 1, 997, "", 0, "")),
                            new FullContainerName(ContainerSlotType.ANVIL_MATERIAL, null))));

            JavaPacketReader back = windowFor(client, 5);
            back.readVarInt();
            int slots = back.readVarInt();
            check(slots > 2, "the anvil's own slots come first");
            readOptionalItemCount(back);
            readOptionalItemCount(back);
            check(readOptionalItemCount(back) > 0,
                    "and the result slot still holds what the client worked out, rather than the"
                            + " emptiness this side would otherwise assert over it");
        }
    }

    private void creativePickIsRequested() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            List<ItemData> empty = new java.util.ArrayList<>();
            for (int slot = 0; slot < 36; slot++) {
                empty.add(ItemData.AIR);
            }
            InventoryContentPacket inventory = new InventoryContentPacket();
            inventory.setContainerId(ContainerId.INVENTORY);
            inventory.setContents(empty);
            acceptor.transport.get().sendToFrontend(inventory);

            org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket creative =
                    new org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket();
            creative.getContents().add(org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData
                    .builder().item(itemWithNetId("minecraft:diamond", 1, 0)).netId(77).groupId(0).build());
            acceptor.transport.get().sendToFrontend(creative);
            Thread.sleep(300);

            int diamond = Java776Facts.load().itemId("minecraft:diamond").getAsInt();
            JavaPacketWriter pick = new JavaPacketWriter(32);
            pick.writeVarInt(0x38).writeShort(36).writeVarInt(3).writeVarInt(diamond)
                    .writeVarInt(0).writeVarInt(0);
            client.send(pick.toByteArray(), FRAME_BYTES);

            ItemStackRequestPacket request = awaitPacket(acceptor, ItemStackRequestPacket.class,
                    "the pick reaches the backend as an item request");
            ItemStackRequestAction[] actions = request.getRequests().get(0).getActions();
            check(actions[0] instanceof org.cloudburstmc.protocol.bedrock.data.inventory.itemstack
                            .request.action.CraftCreativeAction,
                    "it asks for the creative item");
            equal(77, ((org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action
                            .CraftCreativeAction) actions[0]).getCreativeItemNetworkId(),
                    "by the id the backend gave it");
            check(actions[actions.length - 1] instanceof PlaceAction,
                    "and puts the result into the slot the client named");
        }
    }

    private void mapPalette() {
        BedrockMaps maps = new BedrockMaps();
        equal(34, maps.paletteIndex(0xffffffff) & 0xff, "white is the snow colour at full brightness");
        equal(0, maps.paletteIndex(0x00ffffff) & 0xff, "a clear pixel stays clear");
    }

    private void brewingStandSlots() {
        BedrockContainerWindow.Kind kind = BedrockContainerWindow.kindOf(
                ContainerType.BREWING_STAND, 5, BedrockContainerWindow.Chestlike.CHEST).orElseThrow();
        equal(0, kind.slots()[3].contentIndex(), "Java's ingredient is Bedrock's first slot");
        equal(ContainerSlotType.BREWING_INPUT, kind.slots()[3].requestType(), "named as the input");
        equal(1, kind.slots()[0].contentIndex(), "the first bottle is Bedrock's second slot");
        equal(4, kind.slots()[4].contentIndex(), "and the fuel stays last");
    }

    @SuppressWarnings("deprecation")
    private void villagerTrade() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            StartGamePacket start = new StartGamePacket();
            start.setRuntimeEntityId(42L);
            start.setDimensionId(0);
            start.setBlockNetworkIdsHashed(false);
            start.setPlayerPosition(org.cloudburstmc.math.vector.Vector3f.from(8.5F, 65.62F, 8.5F));
            start.setRotation(org.cloudburstmc.math.vector.Vector2f.ZERO);
            start.setItemDefinitions(List.of(
                    new SimpleItemDefinition("minecraft:emerald", 1, false),
                    new SimpleItemDefinition("minecraft:bread", 2, false)));
            acceptor.transport.get().sendToFrontend(start);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(itemWithNetId("minecraft:emerald", 10, 700));
            for (int slot = 1; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket inventory = new InventoryContentPacket();
            inventory.setContainerId(ContainerId.INVENTORY);
            inventory.setContents(carried);
            acceptor.transport.get().sendToFrontend(inventory);
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the player's own window arrives first");

            NbtMap offer = NbtMap.builder()
                    .putCompound("buyA", NbtMap.builder()
                            .putString("Name", "minecraft:emerald")
                            .putByte("Count", (byte) 1).build())
                    .putInt("buyCountA", 3)
                    .putCompound("sell", NbtMap.builder()
                            .putString("Name", "minecraft:bread")
                            .putByte("Count", (byte) 6).build())
                    .putInt("netId", 77)
                    .putInt("maxUses", 16)
                    .putInt("tier", 0)
                    .build();
            org.cloudburstmc.protocol.bedrock.packet.UpdateTradePacket trade =
                    new org.cloudburstmc.protocol.bedrock.packet.UpdateTradePacket();
            trade.setContainerId(6);
            trade.setContainerType(ContainerType.TRADE);
            trade.setNewTradingUi(true);
            trade.setDisplayName("entity.villager.farmer");
            trade.setTradeTier(0);
            trade.setOffers(NbtMap.builder().putList("Recipes", NbtType.COMPOUND, List.of(offer)).build());
            acceptor.transport.get().sendToFrontend(trade);
            expectPacketId(client, 0x3b, "the merchant window");
            expectPacketId(client, 0x12, "its contents");
            JavaPacketReader offers = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x34, offers.readVarInt(), "merchant offers id");
            equal(6, offers.readVarInt(), "for the open window");
            equal(1, offers.readVarInt(), "one offer");
            Java776Facts facts = Java776Facts.load();
            equal(facts.itemId("minecraft:emerald").getAsInt(), offers.readVarInt(), "it costs emeralds");
            equal(3, offers.readVarInt(), "at the adjusted price");

            JavaPacketWriter select = new JavaPacketWriter(16);
            select.writeVarInt(0x33).writeVarInt(0);
            client.send(select.toByteArray(), FRAME_BYTES);
            ItemStackRequestPacket payment = awaitPacket(acceptor, ItemStackRequestPacket.class,
                    "selecting a trade moves the payment in");
            PlaceAction place = (PlaceAction) payment.getRequests().get(0).getActions()[0];
            equal(10, place.getCount(), "every emerald");
            equal(ContainerSlotType.TRADE2_INGREDIENT_1,
                    place.getDestination().getContainerName().getContainer(), "into the first ingredient");
            equal(4, place.getDestination().getSlot(), "at the game-wide index");
            acceptor.transport.get().sendToFrontend(accepted(payment.getRequests().get(0).getRequestId()));
            windowFor(client, 6);

            int bread = facts.itemId("minecraft:bread").getAsInt();
            client.send(containerClick(6, 2, 0, Java776Packets.ContainerClickKind.PICKUP,
                    new int[][] {{2, 0, 0}}, new int[] {bread, 6}), FRAME_BYTES);
            ItemStackRequestPacket taken = awaitPacket(acceptor, ItemStackRequestPacket.class,
                    "taking the result is a craft");
            ItemStackRequestAction[] actions = taken.getRequests().get(0).getActions();
            equal(77, ((CraftRecipeAction) actions[0]).getRecipeNetworkId(), "of that offer");
            equal(3, ((org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action
                    .ConsumeAction) actions[2]).getCount(), "paying its price");
        }
    }

    /** Reads the next window this client is sent for one container id, skipping the others. */
    private static JavaPacketReader windowFor(Client client, int containerId) throws Exception {
        for (int attempt = 0; attempt < 8; attempt++) {
            JavaPacketReader packet = new JavaPacketReader(client.read(FRAME_BYTES));
            if (packet.readVarInt() != 0x12) {
                continue;
            }
            if (packet.readVarInt() == containerId) {
                return packet;
            }
        }
        throw new AssertionError("no window arrived for container " + containerId);
    }

    /**
     * How many are in the next optional item stack, and nothing else about it.
     *
     * <p>An empty stack is a single zero; anything else is a count, an item id, and the two
     * component counts of a patch that these vectors never populate.
     */
    private static int readOptionalItemCount(JavaPacketReader packet) throws Exception {
        int count = packet.readVarInt();
        if (count == 0) {
            return 0;
        }
        packet.readVarInt();
        int added = packet.readVarInt();
        int removed = packet.readVarInt();
        if (added != 0 || removed != 0) {
            throw new AssertionError("these vectors do not carry components: " + added + "/" + removed);
        }
        return count;
    }

    /**
     * A repair spends as many of the material as the craft really costs, not one.
     *
     * <p>A damaged tool eats as much material as the damage needs - three diamonds out of four to
     * mend a pickaxe, one plank to mend a barely-worn wooden one - and working that out here would
     * need every item's maximum durability, which this side does not have. The Java client runs the
     * anvil's menu locally and has already done the arithmetic, and it reports the answer in the
     * changed slots of the very click that takes the result.
     *
     * <p>Spending one of each is what this did before, and it is why a wooden pickaxe and a plank
     * repaired while a diamond pickaxe and four diamonds came back
     * {@code ITEM_REQUEST_ACTION_HANDLER_COMMIT_FAILED} - the two requests were identical in shape
     * and differed only in a number.
     */
    private void aRepairSpendsWhatTheClientSaysItSpends() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            List<ItemData> carried = new java.util.ArrayList<>();
            for (int slot = 0; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket inventory = new InventoryContentPacket();
            inventory.setContainerId(ContainerId.INVENTORY);
            inventory.setContents(carried);
            acceptor.transport.get().sendToFrontend(inventory);
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the player's own window arrives first");

            ContainerOpenPacket open = new ContainerOpenPacket();
            open.setId((byte) 7);
            open.setType(ContainerType.ANVIL);
            open.setBlockPosition(org.cloudburstmc.math.vector.Vector3i.from(1, 2, 3));
            acceptor.transport.get().sendToFrontend(open);

            NbtMap worn = NbtMap.builder().putInt("Damage", 1004).build();
            InventoryContentPacket contents = new InventoryContentPacket();
            contents.setContainerId(7);
            contents.setContents(List.of(
                    ItemData.builder()
                            .definition(new SimpleItemDefinition("minecraft:diamond_pickaxe", 40, false))
                            .count(1).netId(1082).usingNetId(true).tag(worn).build(),
                    itemWithNetId("minecraft:diamond", 4, 1083),
                    ItemData.AIR));
            acceptor.transport.get().sendToFrontend(contents);
            equal(0x3b, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(), "the anvil opens");
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(), "with its contents");

            int pickaxe = Java776Facts.load().itemId("minecraft:diamond_pickaxe").getAsInt();
            int diamond = Java776Facts.load().itemId("minecraft:diamond").getAsInt();
            // Take the result. The client says the tool goes and three of the four diamonds with it.
            client.send(containerClick(7, 2, 0, Java776Packets.ContainerClickKind.PICKUP,
                    new int[][] {{0, 0, 0}, {1, diamond, 1}},
                    new int[] {pickaxe, 1}), FRAME_BYTES);

            ItemStackRequestPacket craft = awaitPacket(acceptor, ItemStackRequestPacket.class,
                    "the craft reaches the backend");
            ItemStackRequestAction[] actions = craft.getRequests().get(0).getActions();
            equal(4, actions.length, "a recipe, two consumes and a take");
            equal(1, ((ConsumeAction) actions[1]).getCount(),
                    "one of the tool, because there is only one of it");
            equal(3, ((ConsumeAction) actions[2]).getCount(),
                    "and three of the four diamonds, which is what the client says the repair costs"
                            + " - one of them is what the backend refuses");

            /*
             * And what lands is repaired, in the one case this side can state exactly.
             *
             * How much a unit of material mends is a quarter of that item's maximum durability and
             * this side has no maximum for anything - but the game's own loop stops when either the
             * damage reaches zero or the material runs out, so spending three of four means it
             * stopped on the damage. The item came out with none left.
             */
            acceptor.transport.get().sendToFrontend(accepted(
                    craft.getRequests().get(0).getRequestId(),
                    new ItemStackResponseContainer(ContainerSlotType.CURSOR,
                            List.of(new ItemStackResponseSlot(0, 0, 1, 1129, "", 0, "")),
                            new FullContainerName(ContainerSlotType.CURSOR, null))));
            JavaPacketReader landed = windowFor(client, 7);
            landed.readVarInt();
            int slots = landed.readVarInt();
            for (int slot = 0; slot < slots; slot++) {
                readOptionalItemCount(landed);
            }
            equal(1, landed.readVarInt(), "one tool is on the cursor");
            landed.readVarInt();
            equal(0, landed.readVarInt(),
                    "carrying no components at all - which is to say no damage, because the craft"
                            + " spent fewer units than were there and so ran the wear out");
            equal(0, landed.readVarInt(), "and none removed");
        }
    }

    /**
     * Where the player's hotbar begins in an anvil window: three of the anvil's own slots, then the
     * twenty-seven of the pack, then the nine of the hotbar.
     */
    private static final int ANVIL_HOTBAR_FIRST_SLOT = 30;

    /**
     * Shift-clicking an anvil's result renames the whole stack, not one of it.
     *
     * <p>How many come out of a combiner used to be read off what the client said it would be
     * holding on the cursor after the click. That is the whole result for an ordinary click and
     * <b>nothing at all</b> for a shift-click, because a quick move never touches the cursor - so a
     * stack of thirty-seven went out as one in and one out and the backend refused every one of
     * them. The input is the answer for both kinds of click, and that is what this pins.
     */
    private void shiftClickingAnAnvilResultTakesTheWholeStack() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            List<ItemData> carried = new java.util.ArrayList<>();
            for (int slot = 0; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket inventory = new InventoryContentPacket();
            inventory.setContainerId(ContainerId.INVENTORY);
            inventory.setContents(carried);
            acceptor.transport.get().sendToFrontend(inventory);
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the player's own window arrives first");

            ContainerOpenPacket open = new ContainerOpenPacket();
            open.setId((byte) 5);
            open.setType(ContainerType.ANVIL);
            open.setBlockPosition(org.cloudburstmc.math.vector.Vector3i.from(1, 2, 3));
            acceptor.transport.get().sendToFrontend(open);

            // An anvil sends three: input, material, result. The stack to rename is the first.
            InventoryContentPacket contents = new InventoryContentPacket();
            contents.setContainerId(5);
            contents.setContents(List.of(
                    itemWithNetId("minecraft:paper", 37, 958), ItemData.AIR, ItemData.AIR));
            acceptor.transport.get().sendToFrontend(contents);

            JavaPacketReader screen = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x3b, screen.readVarInt(), "the anvil is opened");
            equal(5, screen.readVarInt(), "under the backend's own container id");
            equal(Java776Facts.load().menuId("minecraft:anvil").getAsInt(), screen.readVarInt(),
                    "as the anvil menu");
            equal(0x12, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "and its contents follow");

            // The typed name travels in a packet of its own; without it there is no rename to make.
            JavaPacketWriter rename = new JavaPacketWriter(32);
            rename.writeVarInt(0x30).writeString("Thirty Seven", 50);
            client.send(rename.toByteArray(), FRAME_BYTES);

            // Shift-click the result. The cursor stays empty, which is the whole of the old bug.
            client.send(containerClick(5, 2, 0, Java776Packets.ContainerClickKind.QUICK_MOVE,
                    new int[][] {{0, 0, 0}}, null), FRAME_BYTES);

            ItemStackRequestPacket craft = awaitPacket(acceptor, ItemStackRequestPacket.class,
                    "the craft reaches the backend");
            ItemStackRequestAction[] actions = craft.getRequests().get(0).getActions();
            equal(3, actions.length, "a recipe, a consume and a take");
            check(actions[1] instanceof ConsumeAction, "the input is consumed");
            equal(37, ((ConsumeAction) actions[1]).getCount(),
                    "all thirty-seven of them, because a rename spends as many as it makes");
            check(actions[2] instanceof PlaceAction,
                    "and the result goes into the player's own slots rather than onto the cursor");
            equal(37, ((PlaceAction) actions[2]).getCount(),
                    "carrying all thirty-seven, which is what the backend refuses to disagree with");
            equal("Thirty Seven", craft.getRequests().get(0).getFilterStrings()[0],
                    "and the typed name rides beside the request rather than inside the action");
        }
    }

    /**
     * Shift-clicking a crafting result makes as many as the grid allows, not one.
     *
     * <p>The client cannot say how many, and this is the whole of why. Java repeats the move while
     * the result slot still holds the same thing, and on a client that slot empties after the first
     * - only a server refills it. So a client predicts exactly one craft however many the grid could
     * make, and a side that read the number off the client made the player shift-click once per
     * item. The grid's barest square is the answer instead.
     */
    private void shiftClickingAResultCraftsAllOfThem() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            CraftingDataPacket recipes = new CraftingDataPacket();
            recipes.getShapedData().add(ShapedRecipeData.shaped(
                    "minecraft:stick", 1, 2,
                    List.of(ingredient("minecraft:oak_planks"), ingredient("minecraft:oak_planks")),
                    List.of(bedrockItem("minecraft:stick", 4)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 1443, false,
                    RecipeUnlockingRequirement.INVALID));
            acceptor.transport.get().sendToFrontend(recipes);

            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(itemWithNetId("minecraft:oak_planks", 6, 500));
            for (int slot = 1; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket content = new InventoryContentPacket();
            content.setContainerId(ContainerId.INVENTORY);
            content.setContents(carried);
            acceptor.transport.get().sendToFrontend(content);
            equal(0x12, nextIgnoringTheRecipeBook(client).readVarInt(), "the window arrives");

            // Three planks into each of the two squares, by clicking them there. It has to be done
            // this way round: a backend sends no inventory content for the UI container the grid
            // lives in, so the answer to the move that filled a square is the only word about it.
            fillGridSquare(acceptor, client, 1, 28, 500, 3, 501, 628);
            fillGridSquare(acceptor, client, 3, 30, 501, 0, 0, 630);

            // Shift-click the result. The client claims one craft, because one is all it can
            // predict: its own result slot empties and nothing on its side refills it.
            client.send(containerClick(0, 0, 0, Java776Packets.ContainerClickKind.QUICK_MOVE,
                    new int[][] {{0, 974, 0}, {1, 63, 2}, {3, 63, 2}}, null), FRAME_BYTES);

            int crafted = 0;
            for (int planks = 2; planks >= 0; planks--) {
                ItemStackRequestPacket craft = awaitPacket(acceptor, ItemStackRequestPacket.class,
                        "a craft reaches the backend");
                ItemStackRequestAction[] actions = craft.getRequests().get(0).getActions();
                equal(1443, ((CraftRecipeAction) actions[0]).getRecipeNetworkId(),
                        "the recipe the grid makes");
                check(actions[actions.length - 1] instanceof PlaceAction,
                        "and the result goes into the player's own slots rather than onto the"
                                + " cursor, which is what a shift-click asks for");
                crafted++;
                acceptor.transport.get().sendToFrontend(accepted(
                        craft.getRequests().get(0).getRequestId(),
                        new ItemStackResponseContainer(ContainerSlotType.CRAFTING_INPUT,
                                List.of(new ItemStackResponseSlot(28, 28, planks, planks == 0 ? 0
                                                : 700 + planks, "", 0, ""),
                                        new ItemStackResponseSlot(30, 30, planks, planks == 0 ? 0
                                                : 800 + planks, "", 0, "")),
                                new FullContainerName(ContainerSlotType.CRAFTING_INPUT, null))));
            }
            equal(3, crafted,
                    "three of them, one per plank in the barest square - not the one the client"
                            + " predicted, which is all a client can ever predict here");
        }
    }

    /**
     * One plank moved out of the hotbar into one square of the player's own grid, answered.
     *
     * <p>The only way to put anything in the grid: a backend sends no contents for the UI container
     * as it changes, so the answer to the move that filled a square is the whole of what this side
     * knows about it.
     *
     * @return the window the client is sent once the move has settled
     */
    private JavaPacketReader placeOnePlank(
            RecordingAcceptor acceptor,
            Client client,
            int javaGridSlot,
            int heldNetId,
            int remainingNetId,
            int remainingCount,
            int bedrockGridSlot,
            int placedNetId
    ) throws Exception {
        client.send(containerClick(0, javaGridSlot, 0, Java776Packets.ContainerClickKind.PICKUP,
                new int[][] {{36, 63, remainingCount}, {javaGridSlot, 63, 1}}, null), FRAME_BYTES);
        ItemStackRequestPacket request = awaitPacket(
                acceptor, ItemStackRequestPacket.class, "the move reaches the backend");
        PlaceAction place = (PlaceAction) request.getRequests().get(0).getActions()[0];
        equal(ContainerSlotType.CRAFTING_INPUT,
                place.getDestination().getContainerName().getContainer(),
                "a square of the grid is the UI container's crafting input");
        equal(bedrockGridSlot, place.getDestination().getSlot(), "at the square the client named");
        equal(heldNetId, place.getSource().getStackNetworkId(), "out of the stack the backend named");
        acceptor.transport.get().sendToFrontend(accepted(
                request.getRequests().get(0).getRequestId(),
                new ItemStackResponseContainer(ContainerSlotType.HOTBAR,
                        List.of(new ItemStackResponseSlot(0, 0, remainingCount, remainingNetId,
                                "", 0, "")),
                        new FullContainerName(ContainerSlotType.HOTBAR, null)),
                new ItemStackResponseContainer(ContainerSlotType.CRAFTING_INPUT,
                        List.of(new ItemStackResponseSlot(bedrockGridSlot, bedrockGridSlot, 1,
                                placedNetId, "", 0, "")),
                        new FullContainerName(ContainerSlotType.CRAFTING_INPUT, null))));
        return nextIgnoringTheRecipeBook(client);
    }

    /**
     * The recipe book is encoded byte for byte the way the game encodes it.
     *
     * <p>This is not a reading of the protocol. The expected bytes below were produced by the
     * official 26.2 server's own {@code ClientboundRecipeBookAddPacket.STREAM_CODEC}, run against
     * the hash-pinned jar, encoding one shaped entry: a 1x2 recipe whose first square is oak planks
     * and whose second is oak or birch, making a stick at a crafting table, filed under the
     * miscellaneous crafting tab and carrying its crafting requirements.
     *
     * <p>Every number in it is a fact that had to come from somewhere: the display type of a shaped
     * recipe, the three slot display kinds, the tab, the group written as a varint where zero means
     * none, and the holder set that writes its own size plus one. Matching the game's own output is
     * the only check that says all of them are right at once.
     */
    private void theRecipeBookIsEncodedTheWayTheGameEncodesIt() throws Exception {
        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(2_097_152);
        int oakPlanks = 63;
        int birchPlanks = 65;
        int stick = 974;
        int craftingTable = 360;
        byte[] encoded = encoder.recipeBookAdd(List.of(
                new Java776ClientboundEncoder.RecipeBookEntry(
                        7,
                        true,
                        1,
                        2,
                        List.of(Java776ClientboundEncoder.RecipeSlot.of(oakPlanks),
                                new Java776ClientboundEncoder.RecipeSlot(
                                        new int[] {oakPlanks, birchPlanks})),
                        Java776ClientboundEncoder.RecipeSlot.of(stick),
                        Java776ClientboundEncoder.RecipeSlot.of(craftingTable),
                        Java776ClientboundEncoder.RECIPE_BOOK_CRAFTING_MISC,
                        Java776ClientboundEncoder.NO_GROUP)),
                false);
        String expected = "4a" + "010701010202043f0a02043f044104ce0704e802000301" + "02023f033f41"
                + "0000";
        equal(expected, java.util.HexFormat.of().formatHex(encoded),
                "the recipe book add packet matches what the official server's own codec wrote for"
                        + " the same recipe");

        // Eight booleans: four tabs, each open and filtered. The game's own default is all false,
        // and its codec writes exactly eight zero bytes.
        equal("4c0000000000000000",
                java.util.HexFormat.of().formatHex(encoder.recipeBookSettings()),
                "and the settings packet the client wants before it will draw the book at all");
    }

    /**
     * A click on a recipe book entry is read, and it names this side's own numbering.
     *
     * <p>The bytes are the official server's own encoding of
     * {@code ServerboundPlaceRecipePacket(2, RecipeDisplayId(9), true)}.
     */
    private void aRecipeBookClickIsRead() throws Exception {
        Java776Packets.PlaceRecipe place = (Java776Packets.PlaceRecipe)
                new org.endstone.endlinkjava.protocol.latest.Java776ServerboundDecoder()
                        .decode(org.endstone.endlinkjava.transport.JavaConnectionPhase.PLAY,
                                java.util.HexFormat.of().parseHex("27020901"))
                        .packet();
        equal(2, place.containerId(), "the window the book was open over");
        equal(9, place.recipeDisplayId(), "the entry that was clicked, in this side's numbering");
        check(place.useMaxItems(),
                "and whether the player was holding shift, which lays out as many as will fit");
    }

    /**
     * A recipe book entry laid out fills the grid out of the player's own pack.
     *
     * <p>The one place in the whole inventory translation where the moves are worked out here rather
     * than read off what the client already did: Java's client fills in nothing for a book click and
     * waits to be told. So the plank has to be found, taken out of the slot it is in, and put in the
     * square the shape wants - and the shape's top left corner has to land in the grid's.
     */
    private void aRecipeBookEntryIsLaidOut() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            CraftingDataPacket recipes = new CraftingDataPacket();
            recipes.getShapedData().add(ShapedRecipeData.shaped(
                    "minecraft:stick", 1, 2,
                    List.of(ingredient("minecraft:oak_planks"), ingredient("minecraft:oak_planks")),
                    List.of(bedrockItem("minecraft:stick", 4)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 1443, false,
                    RecipeUnlockingRequirement.INVALID));
            acceptor.transport.get().sendToFrontend(recipes);

            List<ItemData> carried = new java.util.ArrayList<>();
            carried.add(itemWithNetId("minecraft:oak_planks", 8, 500));
            for (int slot = 1; slot < 36; slot++) {
                carried.add(ItemData.AIR);
            }
            InventoryContentPacket content = new InventoryContentPacket();
            content.setContainerId(ContainerId.INVENTORY);
            content.setContents(carried);
            acceptor.transport.get().sendToFrontend(content);
            equal(0x12, nextIgnoringTheRecipeBook(client).readVarInt(),
                    "the window arrives once the backend has said what is in it");

            // Entry zero of the book, in the player's own window, without shift.
            JavaPacketWriter packet = new JavaPacketWriter(16);
            packet.writeVarInt(0x27).writeVarInt(0).writeVarInt(0).writeBoolean(false);
            client.send(packet.toByteArray(), FRAME_BYTES);

            ItemStackRequestPacket first = awaitPacket(
                    acceptor, ItemStackRequestPacket.class, "the lay-out reaches the backend");
            ItemStackRequestAction[] squares = first.getRequests().get(0).getActions();
            equal(2, squares.length,
                    "both squares in one request. A square at a time meant a round trip to the"
                            + " backend for each, which is what made this visibly slower than the"
                            + " same click on a real Java server");
            PlaceAction top = (PlaceAction) squares[0];
            equal(ContainerSlotType.CRAFTING_INPUT,
                    top.getDestination().getContainerName().getContainer(),
                    "a plank goes into the grid");
            equal(BedrockInventory.BEDROCK_CRAFTING_START, top.getDestination().getSlot(),
                    "into the top left square, because a shape smaller than the grid is laid in its"
                            + " corner");
            equal(1, top.getCount(), "one of them, because the click was not a shift-click");
            equal(500, top.getSource().getStackNetworkId(), "out of the stack the backend named");
            PlaceAction below = (PlaceAction) squares[1];
            equal(BedrockInventory.BEDROCK_CRAFTING_START + 2, below.getDestination().getSlot(),
                    "the square below the first, which is where the second row of a 1x2 shape lands"
                            + " in a 2x2 grid");
            equal(500, below.getSource().getStackNetworkId(),
                    "out of the same stack, which the backend has not renumbered yet because it has"
                            + " not answered anything");

            acceptor.transport.get().sendToFrontend(accepted(
                    first.getRequests().get(0).getRequestId(),
                    new ItemStackResponseContainer(ContainerSlotType.HOTBAR,
                            List.of(new ItemStackResponseSlot(0, 0, 6, 502, "", 0, "")),
                            new FullContainerName(ContainerSlotType.HOTBAR, null)),
                    new ItemStackResponseContainer(ContainerSlotType.CRAFTING_INPUT,
                            List.of(new ItemStackResponseSlot(28, 28, 1, 601, "", 0, ""),
                                    new ItemStackResponseSlot(30, 30, 1, 602, "", 0, "")),
                            new FullContainerName(ContainerSlotType.CRAFTING_INPUT, null))));

            // And again. A plan that has run to its end is not a plan in progress, and this is the
            // whole of what made the book work exactly once per session: the first entry laid
            // itself out and every entry after it was answered by silence.
            client.send(packet.toByteArray(), FRAME_BYTES);
            ItemStackRequestPacket again = awaitPacket(acceptor, ItemStackRequestPacket.class,
                    "a second book click is laid out rather than refused as one already in flight");
            PlaceAction cleared = (PlaceAction) again.getRequests().get(0).getActions()[0];
            equal(ContainerSlotType.CRAFTING_INPUT,
                    cleared.getSource().getContainerName().getContainer(),
                    "beginning by taking back what the first lay-out put in the grid, because a"
                            + " square that holds something is a square nothing can go into");
            equal(BedrockInventory.BEDROCK_CRAFTING_START, cleared.getSource().getSlot(),
                    "the top left square first, which is the order they were filled in");
            equal(601, cleared.getSource().getStackNetworkId(),
                    "naming what the backend last called that stack");
        }
    }

    /**
     * The next packet the client is sent that is not the recipe book.
     *
     * <p>The book goes out the moment the backend's recipe list arrives, which is before it has
     * said anything about the inventory - so a test that sends a CraftingDataPacket has the book on
     * the wire ahead of the window it is waiting for. Skipping it here rather than asserting an
     * order keeps those tests about what they are about.
     */
    private static JavaPacketReader nextIgnoringTheRecipeBook(Client client) throws Exception {
        while (true) {
            byte[] frame = client.read(FRAME_BYTES);
            int packetId = new JavaPacketReader(frame).readVarInt();
            if (packetId != 0x4a && packetId != 0x4c) {
                return new JavaPacketReader(frame);
            }
        }
    }

    /**
     * The book lists what can really be made, once, and leaves out what it cannot name.
     *
     * <p>Two things the first live run got wrong, and they had the same cause and different
     * symptoms. A recipe whose ingredient Java has no item for was listed with a <em>shorter</em>
     * requirement list than the recipe really has - and a one-ingredient recipe became a recipe with
     * no requirements at all, which every client reads as craftable. The book filled up with things
     * the player could not make and, when one of them was clicked, nothing could be laid out and
     * nothing happened.
     *
     * <p>The other is that Bedrock's list carries several recipes a Java player would see as one -
     * two ways of making a crafting table among them - and Java draws every entry it is given, so
     * the same block appeared twice with nothing to tell the two apart.
     */
    private void theRecipeBookLeavesOutWhatItCannotName() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            CraftingDataPacket recipes = new CraftingDataPacket();
            recipes.getShapedData().add(ShapedRecipeData.shaped(
                    "minecraft:stick", 1, 2,
                    List.of(ingredient("minecraft:oak_planks"), ingredient("minecraft:oak_planks")),
                    List.of(bedrockItem("minecraft:stick", 4)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 1443, false,
                    RecipeUnlockingRequirement.INVALID));
            // The same thing made the same way, which Bedrock's own list really does carry.
            recipes.getShapedData().add(ShapedRecipeData.shaped(
                    "minecraft:stick_again", 1, 2,
                    List.of(ingredient("minecraft:oak_planks"), ingredient("minecraft:oak_planks")),
                    List.of(bedrockItem("minecraft:stick", 4)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 1444, false,
                    RecipeUnlockingRequirement.INVALID));
            // One ingredient, and it is an item this edition names and Java does not. Listed, it
            // would carry no requirements at all and be drawn as craftable by anyone.
            recipes.getShapelessData().add(ShapelessRecipeData.shapeless(
                    "test:from_a_bedrock_only_item",
                    List.of(ingredient("minecraft:not_a_java_item")),
                    List.of(bedrockItem("minecraft:stone", 1)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 1445,
                    RecipeUnlockingRequirement.INVALID));
            acceptor.transport.get().sendToFrontend(recipes);

            JavaPacketReader settings = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x4c, settings.readVarInt(),
                    "the settings come first, which is what the client wants before it will draw the"
                            + " book at all");

            JavaPacketReader book = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x4a, book.readVarInt(), "and then the entries");
            equal(1, book.readVarInt(),
                    "one of the three: the repeat is not listed again, and the one naming an item"
                            + " Java has none of is not listed at all");
            equal(0, book.readVarInt(),
                    "under the recipe's own place in the backend's list, which is what a click on it"
                            + " names back");
            equal(1, book.readVarInt(), "a shaped recipe");
            equal(1, book.readVarInt(), "one square wide");
            equal(2, book.readVarInt(), "and two high");
            equal(2, book.readVarInt(), "with two squares");
            for (int square = 0; square < 2; square++) {
                equal(4, book.readVarInt(), "each drawn as one item");
                equal(63, book.readVarInt(), "which is oak planks");
            }
            equal(4, book.readVarInt(), "the result is one item");
            equal(974, book.readVarInt(), "which is the stick");
            equal(4, book.readVarInt(), "made at one item");
            equal(360, book.readVarInt(), "which is the crafting table");
            equal(Java776Facts.load().recipeBookGroup(974).getAsInt() + 1, book.readVarInt(),
                    "drawn beside every other recipe Java groups with the stick, written as the"
                            + " group plus one so that group zero and no group differ");
            equal(Java776ClientboundEncoder.RECIPE_BOOK_CRAFTING_MISC, book.readVarInt(),
                    "under the miscellaneous crafting tab");
            equal(1, book.readVarInt(), "carrying its requirements, which is what greys it out");
            equal(2, book.readVarInt(), "one per square that wants something");
        }
    }

    /**
     * A recipe the player has not got the makings of is drawn faintly, and every entry has a tab.
     *
     * <p>Two things a player asked for after the book first worked. Clicking a recipe you cannot
     * make did nothing at all, where Java draws each square faintly and marks what is missing - and
     * the client draws none of that itself, so the ghost is the server's to send. And every entry
     * was filed under the miscellaneous tab, which left the book with one drawer and three empty
     * ones.
     *
     * <p>The ghost's expected bytes are what the official 26.2 server's own
     * {@code ClientboundPlaceGhostRecipePacket.STREAM_CODEC} wrote for the same recipe: the window,
     * and then the very same recipe display a book entry carries.
     */
    private void aRecipeWithNoMakingsIsDrawnAsAGhost() throws Exception {
        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(2_097_152);
        byte[] ghost = encoder.placeGhostRecipe(2,
                new Java776ClientboundEncoder.RecipeBookEntry(
                        7, true, 1, 2,
                        List.of(Java776ClientboundEncoder.RecipeSlot.of(63),
                                new Java776ClientboundEncoder.RecipeSlot(new int[] {63, 65})),
                        Java776ClientboundEncoder.RecipeSlot.of(974),
                        Java776ClientboundEncoder.RecipeSlot.of(360),
                        Java776ClientboundEncoder.RECIPE_BOOK_CRAFTING_MISC,
                        Java776ClientboundEncoder.NO_GROUP));
        equal("3f" + "02" + "01010202043f0a02043f044104ce0704e802",
                java.util.HexFormat.of().formatHex(ghost),
                "the ghost matches what the official server's own codec wrote: the window, and the"
                        + " same recipe display a book entry carries");

        // The tab comes from Java's own recipe for the same item, which is the only statement of it
        // either edition makes - Bedrock's recipe list carries no category at all.
        Java776Facts facts = Java776Facts.load();
        equal(1, facts.recipeBookTab(facts.itemId("minecraft:piston").getAsInt()).getAsInt(),
                "a piston is redstone");
        equal(0, facts.recipeBookTab(facts.itemId("minecraft:oak_stairs").getAsInt()).getAsInt(),
                "stairs are building blocks");
        equal(2, facts.recipeBookTab(facts.itemId("minecraft:wooden_pickaxe").getAsInt()).getAsInt(),
                "a pickaxe is equipment");
        check(facts.recipeBookTab(facts.itemId("minecraft:crafting_table").getAsInt()).isEmpty(),
                "and an uncategorised recipe has no tab of its own, which is the miscellaneous one"
                        + " on both editions");

        // The group is what makes the book behave the way a player expects rather than merely work.
        // Java draws every kind of plank as one icon that cycles; without it the book is hundreds of
        // pages of near-identical entries, and its craftable filter can never show a recipe you
        // cannot make - which only happens to a recipe drawn beside one you can.
        int oakPlanks = facts.itemId("minecraft:oak_planks").getAsInt();
        int birchPlanks = facts.itemId("minecraft:birch_planks").getAsInt();
        equal(facts.recipeBookGroup(oakPlanks).getAsInt(),
                facts.recipeBookGroup(birchPlanks).getAsInt(),
                "every kind of plank is drawn as one entry");
        check(facts.recipeBookGroup(facts.itemId("minecraft:oak_boat").getAsInt()).getAsInt()
                        != facts.recipeBookGroup(oakPlanks).getAsInt(),
                "and a boat is not a plank");
        check(facts.recipeBookGroup(facts.itemId("minecraft:crafting_table").getAsInt()).isEmpty(),
                "while a recipe Java groups with nothing is drawn on its own");
    }

    /**
     * A recipe that asks for less than another already asks for is not a second entry.
     *
     * <p>Bedrock's list carries a general recipe and then narrower copies of it, and a player found
     * the one that shows: the crafting table appeared twice. {@code WorkBench_recipeId} takes any
     * plank and {@code WorkBench_recipeId_from_oak} takes an oak one, so the two are genuinely
     * different recipes and comparing them for equality kept both.
     *
     * <p>The rule is coverage. Where one entry accepts everything another accepts, square for
     * square, the narrower can make nothing the wider cannot and it is the same entry to a player -
     * while a recipe that accepts something the other does not is its own entry and stays.
     */
    private void narrowerRepeatsAreNotListed() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            CraftingDataPacket recipes = new CraftingDataPacket();
            // Any plank, which is what the backend's general crafting table recipe takes.
            recipes.getShapedData().add(ShapedRecipeData.shaped(
                    "minecraft:WorkBench_recipeId", 1, 1,
                    List.of(new ItemDescriptorWithCount(
                            new ItemTagDescriptor("minecraft:planks"), 1)),
                    List.of(bedrockItem("minecraft:crafting_table", 1)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 1, false,
                    RecipeUnlockingRequirement.INVALID));
            // The same thing out of one particular plank, which the tag already accepts.
            recipes.getShapedData().add(ShapedRecipeData.shaped(
                    "minecraft:WorkBench_recipeId_from_oak", 1, 1,
                    List.of(ingredient("minecraft:oak_planks")),
                    List.of(bedrockItem("minecraft:crafting_table", 1)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 2, false,
                    RecipeUnlockingRequirement.INVALID));
            // The same thing out of something the tag does not accept, which is its own entry.
            recipes.getShapedData().add(ShapedRecipeData.shaped(
                    "test:from_stone", 1, 1,
                    List.of(ingredient("minecraft:stone")),
                    List.of(bedrockItem("minecraft:crafting_table", 1)), UUID.randomUUID(),
                    BedrockRecipes.CRAFTING_TABLE, 0, 3, false,
                    RecipeUnlockingRequirement.INVALID));
            acceptor.transport.get().sendToFrontend(recipes);

            equal(0x4c, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the settings come first");
            JavaPacketReader book = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x4a, book.readVarInt(), "and then the entries");
            equal(2, book.readVarInt(),
                    "two of the three: the oak-only crafting table can make nothing the any-plank"
                            + " one cannot, and the stone one asks for something no other entry"
                            + " accepts");
            equal(0, book.readVarInt(),
                    "the general recipe is the one kept, because it is the one listed first");
        }
    }

    /**
     * Every Java name written down for a Bedrock one is really an item, and resolves as intended.
     *
     * <p>The table those names live in is a judgement and cannot be anything else: nothing on the
     * wire and nothing in the pinned server jar says that one edition's name means the other's - the
     * backend sends its own names, the jar knows only Java's, and the pair is the one fact neither
     * carries. So this is what can be checked rather than what one would like to check. A name that
     * is not a Java item at all cannot survive a build, which is the failure that would otherwise
     * show up as a recipe quietly missing from a player's book.
     */
    private void everyRenamedItemIsRealAndResolves() throws Exception {
        Java776Facts facts = Java776Facts.load();
        for (String name : BedrockItemNames.allJavaNames()) {
            check(facts.itemId(name).isPresent(),
                    name + " is written down as a Java item and the catalog has no such item");
        }

        // The 106 recipes this unblocked, one of each kind that blocked them.
        equal("minecraft:terracotta",
                BedrockItemNames.javaIdentifier("minecraft:hardened_clay", 0),
                "a block both editions flattened and then called different things");
        equal("minecraft:slime_block", BedrockItemNames.javaIdentifier("minecraft:slime", 0),
                "and another, which is why the book offered a slime ball nobody could make");
        equal("minecraft:spruce_log", BedrockItemNames.javaIdentifier("minecraft:log", 1),
                "a variant Bedrock keeps in the damage value");
        equal(4, BedrockItemNames.javaIdentifiers("minecraft:log", BedrockItemNames.ANY_DAMAGE)
                        .size(),
                "and all four of them where the recipe takes any, because an entry offering only the"
                        + " first would tell a player carrying spruce they cannot make what they can");
        equal(16, BedrockItemNames.javaIdentifiers("minecraft:bed", BedrockItemNames.ANY_DAMAGE)
                        .size(),
                "which is the same rule the beds already followed");
        equal("minecraft:stick", BedrockItemNames.javaIdentifier("minecraft:stick", 0),
                "while the great majority need no entry at all and cross unchanged");
        check(BedrockItemNames.javaIdentifiers("minecraft:log", 9).isEmpty(),
                "a damage value outside what its item allows names nothing, rather than the first"
                        + " thing in the list");
        equal("minecraft:lodestone_compass",
                BedrockItemNames.javaIdentifier("minecraft:lodestone_compass", 0),
                "and an item Java keeps in a component rather than in a name is left alone: a"
                        + " compass that remembers a place is not a compass");
    }

    /**
     * Moves three planks out of the first hotbar slot into one square of the player's own grid.
     *
     * <p>What the client is sent along the way is left in the socket rather than read: the recipe
     * book arrives on a delay of its own and nothing here should be waiting on it.
     */
    private void fillGridSquare(
            RecordingAcceptor acceptor,
            Client client,
            int javaGridSlot,
            int bedrockGridSlot,
            int heldNetId,
            int remainingCount,
            int remainingNetId,
            int placedNetId
    ) throws Exception {
        client.send(containerClick(0, javaGridSlot, 0, Java776Packets.ContainerClickKind.PICKUP,
                new int[][] {{36, 63, remainingCount}, {javaGridSlot, 63, 3}}, null), FRAME_BYTES);
        ItemStackRequestPacket request = awaitPacket(
                acceptor, ItemStackRequestPacket.class, "the planks reach the backend");
        PlaceAction place = (PlaceAction) request.getRequests().get(0).getActions()[0];
        equal(bedrockGridSlot, place.getDestination().getSlot(), "into the square that was clicked");
        equal(heldNetId, place.getSource().getStackNetworkId(), "out of the stack the backend named");
        acceptor.transport.get().sendToFrontend(accepted(
                request.getRequests().get(0).getRequestId(),
                new ItemStackResponseContainer(ContainerSlotType.HOTBAR,
                        List.of(new ItemStackResponseSlot(0, 0, remainingCount, remainingNetId,
                                "", 0, "")),
                        new FullContainerName(ContainerSlotType.HOTBAR, null)),
                new ItemStackResponseContainer(ContainerSlotType.CRAFTING_INPUT,
                        List.of(new ItemStackResponseSlot(bedrockGridSlot, bedrockGridSlot, 3,
                                placedNetId, "", 0, "")),
                        new FullContainerName(ContainerSlotType.CRAFTING_INPUT, null))));
    }

    /** One Bedrock item with the stack network id a backend would have given it. */
    private static ItemData itemWithNetId(String identifier, int count, int netId) {
        return ItemData.builder()
                .definition(new SimpleItemDefinition(identifier, 1, false))
                .count(count)
                .netId(netId)
                .usingNetId(true)
                .build();
    }
    /**
     * An item Bedrock never flattened is drawn, rather than drawn as nothing.
     *
     * <p>Java has sixteen beds and Bedrock has one, called {@code minecraft:bed}, whose colour is
     * the damage value. A lookup by identifier alone finds no Java item for it and leaves the slot
     * empty, which is what a TNT Run player saw where the green bed that leaves the game should
     * have been: a hotbar slot with nothing in it and no way to leave.
     */
    private void bedrockItemsWithAVariantInTheirDamage() throws Exception {
        BedrockInventory inventory = new BedrockInventory(Java776Facts.load());
        equal(1128,
                inventory.translate(damaged("minecraft:bed", 1, 13)).orElseThrow().itemId(),
                "a Bedrock bed with damage 13 is Java's green bed, which is what TNT Run hands out");
        equal(Java776Facts.load().itemId("minecraft:white_bed").getAsInt(),
                inventory.translate(damaged("minecraft:bed", 1, 0)).orElseThrow().itemId(),
                "and damage 0 is the white one - both editions number the dyes the same way");
        ItemStack strange =
                inventory.translateForDisplay(damaged("minecraft:bed", 1, 99)).orElseThrow();
        check(strange.itemId() != 1128,
                "a damage value outside the sixteen colours is not drawn as whichever bed the"
                        + " arithmetic happened to reach");
        equal(Java776Facts.load().itemId(EndlinkJavaContent.DEFAULT_ITEM).getAsInt(),
                strange.itemId(),
                "it is the placeholder instead, which says what it is rather than guessing");
        check(strange.customName() != null, "and it is named");
        equal(1063,
                inventory.translate(damaged("minecraft:compass", 1, 0)).orElseThrow().itemId(),
                "and every other item is still joined by its name alone");
        check(BedrockInventory.nameOf(damaged("minecraft:bed", 1, 13)).contains("damage=13"),
                "the log names the damage, because the identifier alone cannot be acted on");
    }

    /**
     * The client's chunk centre follows the player, or the terrain it is sent is thrown away.
     *
     * <p>A Java client keeps its world in a square centred on whatever {@code set_chunk_cache_center}
     * last named and <b>silently discards every column that arrives outside it</b>. So a centre left
     * where the player used to be is not a stale optimisation: it is terrain that never appears,
     * however faithfully it was translated. TNT Run's arena is 2,900 blocks from its lobby; the
     * backend sent all 115 of its columns, this side forwarded every one, and the client threw all
     * 115 away.
     */
    private void chunkCentreFollowsThePlayer() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // The player walks two chunks east, which a Java server answers by moving the centre.
            client.send(positionRotation(40.5, 100.0, 0.5, 0F, 0F, true), FRAME_BYTES);
            JavaPacketReader centre = new JavaPacketReader(readUntil(client, 0x5e));
            equal(2, centre.readVarInt(), "the centre follows the player into their new chunk");
            equal(0, centre.readVarInt(), "and stays where they have not moved");
            centre.requireFullyRead();

            // Staying in the same chunk says nothing more: this is one packet per boundary crossed,
            // not one per movement.
            client.send(positionRotation(41.5, 100.0, 0.5, 0F, 0F, true), FRAME_BYTES);
            client.send(positionRotation(-2065.5, 100.0, 2055.5, 0F, 0F, true), FRAME_BYTES);
            JavaPacketReader moved = new JavaPacketReader(readUntil(client, 0x5e));
            equal(-130, moved.readVarInt(), "and a long way away it follows in one step");
            equal(128, moved.readVarInt(), "on both axes");
            moved.requireFullyRead();
        }
    }

    private interface JoinedTest {
        void run(RecordingAcceptor acceptor, Client client) throws Exception;
    }

    private void whileJoined(JoinedTest body) throws Exception {
        whileJoined(true, body);
    }

    private void whileJoined(boolean confirmed, JoinedTest body) throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            if (confirmed) {
                client.send(teleportConfirm(1), FRAME_BYTES);
            }
            body.run(acceptor, client);
        }
    }

    private static void publish(RecordingAcceptor acceptor, int blockX, int blockZ) {
        NetworkChunkPublisherUpdatePacket publisher = new NetworkChunkPublisherUpdatePacket();
        publisher.setPosition(Vector3i.from(blockX, 64, blockZ));
        publisher.setRadius(128);
        acceptor.transport.get().sendToFrontend(publisher);
    }

    private static void offerColumn(RecordingAcceptor acceptor, int chunkX, int chunkZ) {
        LevelChunkPacket column = new LevelChunkPacket();
        column.setChunkX(chunkX);
        column.setChunkZ(chunkZ);
        column.setRequestSubChunks(true);
        column.setData(Unpooled.buffer(0));
        acceptor.transport.get().sendToFrontend(column);
    }

    private static void answerColumn(RecordingAcceptor acceptor, SubChunkRequestPacket request,
            SubChunkRequestResult result) {
        SubChunkPacket reply = new SubChunkPacket();
        reply.setCenterPosition(request.getSubChunkPosition());
        reply.setDimension(request.getDimension());
        for (Vector3i offset : request.getPositionOffsets()) {
            SubChunkData section = new SubChunkData();
            section.setPosition(offset);
            section.setResult(result);
            reply.getSubChunks().add(section);
        }
        acceptor.transport.get().sendToFrontend(reply);
    }

    private static List<byte[]> readFor(Client client, long millis) throws Exception {
        List<byte[]> seen = new java.util.ArrayList<>();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
        while (System.nanoTime() < deadline) {
            if (client.socket.getInputStream().available() > 0) {
                seen.add(client.read(FRAME_BYTES));
            } else {
                Thread.sleep(5);
            }
        }
        return seen;
    }

    private static List<String> centresAndUnloads(List<byte[]> packets) throws Exception {
        List<String> seen = new java.util.ArrayList<>();
        for (byte[] packet : packets) {
            JavaPacketReader reader = new JavaPacketReader(packet);
            int id = reader.readVarInt();
            if (id == 0x5e) {
                seen.add("centre " + reader.readVarInt() + " " + reader.readVarInt());
            } else if (id == 0x25) {
                int z = reader.readInt();
                seen.add("unload " + reader.readInt() + " " + z);
            }
        }
        return seen;
    }

    private void terrainAheadOfATeleportIsKept() throws Exception {
        whileJoined((acceptor, client) -> {
            publish(acceptor, 1600, 1600);
            client.send(positionRotation(17.5, 100.0, 0.5, 0F, 0F, true), FRAME_BYTES);
            offerColumn(acceptor, 100, 100);
            answerColumn(acceptor, awaitColumnRequest(acceptor, 100, 100),
                    SubChunkRequestResult.SUCCESS_ALL_AIR);
            client.send(positionRotation(18.5, 100.0, 0.5, 0F, 0F, true), FRAME_BYTES);
            List<byte[]> before = readFor(client, 700);
            equal(List.of("centre 1 0"), centresAndUnloads(before),
                    "the client keeps the world it is standing in until the teleport");
            equal(0L, columnsIn(before), "and is not sent terrain it would throw away");
            acceptor.transport.get().sendToFrontend(teleportTo(1600.5F, 1600.5F));
            List<byte[]> landed = readFor(client, 700);
            equal(List.of("centre 100 100"), centresAndUnloads(landed), "the teleport moves the centre");
            equal(1L, columnsIn(landed), "and the terrain sent ahead of it follows");
            client.send(teleportConfirm(2), FRAME_BYTES);
            client.send(positionRotation(1618.5, 100.0, 1600.5, 0F, 0F, true), FRAME_BYTES);
            equal(List.of("centre 101 100"), centresAndUnloads(readFor(client, 400)),
                    "after which the centre follows the player again");
        });
    }

    private static long columnsIn(List<byte[]> packets) throws Exception {
        long columns = 0;
        for (byte[] packet : packets) {
            if (new JavaPacketReader(packet).readVarInt() == 0x2d) {
                columns++;
            }
        }
        return columns;
    }

    private static SubChunkRequestPacket awaitColumnRequest(
            RecordingAcceptor acceptor, int chunkX, int chunkZ) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < deadline) {
            if (acceptor.connection.sent.poll(250, TimeUnit.MILLISECONDS)
                            instanceof SubChunkRequestPacket request
                    && request.getSubChunkPosition().equals(Vector3i.from(chunkX, 0, chunkZ))) {
                return request;
            }
        }
        throw new AssertionError("column " + chunkX + " " + chunkZ + " was not asked for");
    }

    private static MovePlayerPacket teleportTo(float x, float z) {
        MovePlayerPacket move = new MovePlayerPacket();
        move.setRuntimeEntityId(42L);
        move.setPosition(Vector3f.from(x, 101.62F, z));
        move.setRotation(Vector3f.ZERO);
        move.setMode(MovePlayerPacket.Mode.TELEPORT);
        return move;
    }

    private void singleBlockSection() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        Java776Facts facts = Java776Facts.load();
        int air = facts.requireBlockStateId("minecraft:air");
        int airId = 1;
        while (mapping.javaState(airId, false) != air) {
            airId++;
        }
        int solidId = 1;
        while (mapping.javaState(solidId, false) != facts.requireBlockStateId("minecraft:stone")) {
            solidId++;
        }
        ByteBuf data = Unpooled.buffer();
        try {
            data.writeByte(9);
            data.writeByte(2);
            data.writeByte(-4);
            data.writeByte(1);
            writeBedrockVarInt(data, solidId);
            data.writeByte(1);
            writeBedrockVarInt(data, airId);
            int[] states = new BedrockChunkReader(mapping, false, facts.blockStates())
                    .read(data, 1, air, false).sections()[0];
            equal(4_096L, java.util.Arrays.stream(states)
                    .filter(state -> state != air).count(),
                    "every block of the section is there");
            equal(facts.requireBlockStateId("minecraft:stone"), states[4_095], "and is the one that was sent");
            equal(0, data.readableBytes(), "with nothing left over");
        } finally {
            data.release();
        }
    }

    private void waterInsideBlocks() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        Java776Facts facts = Java776Facts.load();
        int water = facts.requireBlockStateId("minecraft:water");
        int air = facts.requireBlockStateId("minecraft:air");
        int waterId = -1;
        int airId = -1;
        List<Integer> holders = new java.util.ArrayList<>();
        for (int id = 1; id < 16_000 && (waterId < 0 || airId < 0 || holders.size() < 2); id++) {
            int state = mapping.javaState(id, false);
            if (state == water) {
                waterId = id;
            } else if (state == air) {
                airId = id;
            } else if (state != BedrockBlockMapping.UNMAPPED && holders.size() < 2
                    && facts.blockStates().dry(state) == state && facts.blockStates().waterlogged(state) != state) {
                holders.add(id);
            }
        }
        int first = holders.get(0);
        int second = holders.get(1);
        int[][] steps = {{0, first}, {1, waterId}, {0, second}, {1, airId}, {0, waterId}, {0, airId}};
        int[][] flood = {{0, waterId}, {0, first}, {0, waterId}, {0, airId}};
        int[] wanted = {mapping.javaState(first, false),
                facts.blockStates().waterlogged(mapping.javaState(first, false)),
                facts.blockStates().waterlogged(mapping.javaState(second, false)), mapping.javaState(second, false), water, air};
        whileJoined((acceptor, client) -> {
            offerColumn(acceptor, 0, 0);
            answerColumn(acceptor, awaitColumnRequest(acceptor, 0, 0), SubChunkRequestResult.SUCCESS_ALL_AIR);
            readUntil(client, 0x2d);
            for (int step = 0; step < steps.length; step++) {
                UpdateBlockPacket update = new UpdateBlockPacket();
                update.setBlockPosition(Vector3i.from(5, 70, 5));
                update.setDataLayer(steps[step][0]);
                update.setDefinition(bedrockBlock(steps[step][1]));
                acceptor.transport.get().sendToFrontend(update);
                JavaPacketReader seen = new JavaPacketReader(readUntil(client, 0x08));
                seen.readLong();
                equal(wanted[step], seen.readVarInt(), "the block after step " + step);
            }
            int[] flooded = {water, facts.blockStates().waterlogged(mapping.javaState(flood[1][1], false)), water, air};
            for (int step = 0; step < flood.length; step++) {
                UpdateBlockPacket update = new UpdateBlockPacket();
                update.setBlockPosition(Vector3i.from(7, 70, 7));
                update.setDataLayer(flood[step][0]);
                update.setDefinition(bedrockBlock(flood[step][1]));
                acceptor.transport.get().sendToFrontend(update);
                JavaPacketReader seen = new JavaPacketReader(readUntil(client, 0x08));
                seen.readLong();
                equal(flooded[step], seen.readVarInt(), "a block put into water, step " + step);
            }
        });
    }

    private void placedBanner() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        Java776Facts facts = Java776Facts.load();
        int air = facts.requireBlockStateId("minecraft:air");
        int stone = facts.requireBlockStateId("minecraft:stone");
        int airId = -1;
        int stoneId = -1;
        int bannerId = -1;
        for (int id = 1; id < 16_000; id++) {
            int state = mapping.javaState(id, false);
            airId = state == air ? id : airId;
            stoneId = state == stone ? id : stoneId;
            bannerId = state == 12_927 ? id : bannerId;
        }
        int[] before = {stoneId, airId};
        int banner = bannerId;
        whileJoined((acceptor, client) -> {
            offerColumn(acceptor, 0, 0);
            answerColumn(acceptor, awaitColumnRequest(acceptor, 0, 0), SubChunkRequestResult.SUCCESS_ALL_AIR);
            readUntil(client, 0x2d);
            for (int id : before) {
                UpdateBlockPacket update = new UpdateBlockPacket();
                update.setBlockPosition(Vector3i.from(5, 70, 5));
                update.setDefinition(bedrockBlock(id));
                acceptor.transport.get().sendToFrontend(update);
                readUntil(client, 0x08);
            }
            client.send(stopDestroyBlock(5, 70, 5, 3), FRAME_BYTES);
            awaitEverythingSent(acceptor, client);
            org.cloudburstmc.protocol.bedrock.packet.BlockEntityDataPacket data =
                    new org.cloudburstmc.protocol.bedrock.packet.BlockEntityDataPacket();
            data.setBlockPosition(Vector3i.from(5, 70, 5));
            data.setData(NbtMap.builder().putString("id", "Banner").putInt("Base", 1).build());
            acceptor.transport.get().sendToFrontend(data);
            UpdateBlockPacket placed = new UpdateBlockPacket();
            placed.setBlockPosition(Vector3i.from(5, 70, 5));
            placed.setDefinition(bedrockBlock(banner));
            acceptor.transport.get().sendToFrontend(placed);
            JavaPacketReader seen = new JavaPacketReader(readUntil(client, 0x08));
            seen.readLong();
            equal(13_151, seen.readVarInt(), "the colour that came before the banner itself is kept");
        });
    }

    private void outboundQueue() throws Exception {
        OutboundQueue queue = new OutboundQueue(1_100, 0x23, 0x53, 0x63);
        check(queue.offer(new byte[] {0x01, 7}), "a spawn is taken");
        for (int move = 0; move < 20_000; move++) {
            check(queue.offer(new byte[] {(byte) (move % 2 == 0 ? 0x23 : 0x53), (byte) (move / 2 % 8),
                    (byte) (move >> 8), (byte) move}), "movement never fills the queue");
        }
        check(queue.offer(new byte[] {0x4d, 1, 7}), "a removal is taken");
        List<byte[]> all = new java.util.ArrayList<>();
        for (List<byte[]> part; !(part = queue.take(1, 512)).isEmpty();) {
            all.addAll(part);
        }
        equal((byte) 0x01, all.get(0)[0], "the order is kept");
        equal((byte) 0x4d, all.get(all.size() - 1)[0], "to the end");
        byte[] last = all.get(all.size() - 2);
        equal(19_999, (last[2] & 0xff) << 8 | last[3] & 0xff, "and the newest movement is there");
        check(all.size() < 1_100, "older movement was dropped");

        for (int block = 0; block < 1_100; block++) {
            check(queue.offer(new byte[] {0x08, (byte) (block >> 8), (byte) block}), "everything else is kept");
        }
        check(!queue.offer(new byte[] {0x08, 9, 9}), "until the queue is full");
    }

    private void standIns() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        List<BedrockStandIns.StandIn> all = BedrockStandIns.all();
        for (BedrockStandIns.StandIn standIn : all) {
            check(mapping.hasNetworkId(standIn.hash()), "the palette has the block");
            int state = mapping.javaStateForNetworkId(standIn.hash());
            check(state != BedrockBlockMapping.UNMAPPED, "and it is drawn");
            equal(mapping.javaStateForNetworkId(standIn.relative()), state, "as its relative");
            equal(state, mapping.javaStateForPaletteIndex(mapping.paletteIndex(standIn.hash())),
                    "under either numbering");
        }
    }

    private void locatorBar() {
        BedrockLocatorBar bar = new BedrockLocatorBar();
        UUID handle = UUID.randomUUID();
        UUID body = UUID.randomUUID();
        org.cloudburstmc.protocol.bedrock.data.LocatorBarWaypoint added =
                new org.cloudburstmc.protocol.bedrock.data.LocatorBarWaypoint();
        added.setWorldPosition(new org.cloudburstmc.protocol.bedrock.data.LocatorBarWaypoint.WorldPosition(
                Vector3f.from(-3.5F, 70F, 9.9F), 0));
        added.setColor(new java.awt.Color(0x80112233, true));
        added.setEntityUniqueId(5L);
        List<BedrockLocatorBar.Change> first = bar.apply(located(
                org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket.Action.ADD, handle, added), 1L, 0, id -> null);
        equal(List.of(new BedrockLocatorBar.Change(BedrockLocatorBar.TRACK, handle, 0x112233, -4, 70, 9)), first,
                "a player far away is a point");
        equal(first, bar.snapshot(), "which a late client is told about");
        List<BedrockLocatorBar.Change> near = bar.apply(located(
                org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket.Action.UPDATE, handle,
                new org.cloudburstmc.protocol.bedrock.data.LocatorBarWaypoint()), 1L, 0, id -> body);
        equal(BedrockLocatorBar.UNTRACK, near.get(0).operation(), "one that came near");
        equal(body, near.get(1).id(), "is followed by its body");
        equal(List.of(new BedrockLocatorBar.Change(BedrockLocatorBar.UPDATE, body, 0x112233, 4, 65, -3)),
                bar.follow(1L, 0, id -> new BedrockLocatorBar.Body(body, 4.9, 65, -2.1)), "wherever it walks");
        equal(List.of(), bar.follow(1L, 0, id -> new BedrockLocatorBar.Body(body, 4.2, 65.5, -2.9)),
                "said once per block");
        equal(List.of(), bar.follow(1L, 0, id -> null), "and not at all once it is out of sight");
        equal(0, bar.apply(located(org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket.Action.ADD,
                UUID.randomUUID(), added), 5L, 0, id -> null).size(), "a player is not on their own bar");
        equal(List.of(new BedrockLocatorBar.Change(BedrockLocatorBar.UNTRACK, body, 0, 0, 0, 0)), bar.apply(located(
                org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket.Action.REMOVE, handle, added), 1L, 0, id -> body),
                "and one that leaves is taken off");
    }

    private static org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket located(
            org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket.Action action, UUID handle,
            org.cloudburstmc.protocol.bedrock.data.LocatorBarWaypoint waypoint) {
        org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket packet =
                new org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket();
        packet.getWaypoints().add(new org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket.Payload(
                action, handle, waypoint));
        return packet;
    }

    private void paintings() throws Exception {
        equal("bedrock.commands.setblock.success", BedrockLang.key("commands.setblock.success"), "a reworded key");
        equal("commands.give.success", BedrockLang.key("commands.give.success"), "a shared one");
        String mode = nbtTextOf(BedrockChatText.convert("{\"rawtext\":[{\"translate\":\"gameMode.changed\","
                + "\"with\":[\"%createWorldScreen.gameMode.creative\"]}]}", ""));
        check(mode.contains("createWorldScreen.gameMode.creative") && !mode.contains("%createWorldScreen"),
                "a key inside a rawtext list is translated: " + mode);
        String nested = nbtTextOf(BedrockChatText.convert("{\"rawtext\":[{\"translate\":\"gameMode.changed\",\"with\":"
                + "{\"rawtext\":[{\"text\":\"%createWorldScreen.gameMode.survival\"}]}}]}", ""));
        check(nested.contains("createWorldScreen.gameMode.survival") && !nested.contains("%createWorldScreen"),
                "and one inside a nested rawtext, as the server sends it: " + nested);
        BedrockPaintings.Hung small = BedrockPaintings.hang(10.5, 70.5, 3.03, 0, "Kebab").orElseThrow();
        equal(List.of(10, 70, 3, 3), List.of(small.x(), small.y(), small.z(), small.direction()), "one block, south");
        BedrockPaintings.Hung wide = BedrockPaintings.hang(11.0, 71.0, 3.03, 0, "SkullAndRoses").orElseThrow();
        equal(List.of(10, 70, 3), List.of(wide.x(), wide.y(), wide.z()), "two by two, south");
        BedrockPaintings.Hung north = BedrockPaintings.hang(11.0, 71.0, 3.97, 2, "SkullAndRoses").orElseThrow();
        equal(List.of(11, 70, 3, 2), List.of(north.x(), north.y(), north.z(), north.direction()), "and north");
        check(BedrockPaintings.hang(0, 0, 0, 0, "NoSuchPicture").isEmpty(), "an unknown picture is not drawn");
        check(BedrockPaintings.hang(0, 0, 0, 7, "Kebab").isEmpty(), "nor an unknown wall");
        equal(51, BedrockPaintings.count(), "every variant");
    }

    private void fishingBobbers() throws Exception {
        whileJoined((acceptor, client) -> {
            acceptor.transport.get().sendToFrontend(entityAt("minecraft:pig", 901L, null));
            int pig = spawnedEntity(client)[0];
            acceptor.transport.get().sendToFrontend(entityAt("minecraft:fishing_hook", 902L, 0L));
            int[] own = spawnedEntity(client);
            equal(1, own[1], "the player's own bobber names the player");
            acceptor.transport.get().sendToFrontend(entityAt("minecraft:fishing_hook", 903L, 901L));
            equal(pig, spawnedEntity(client)[1], "another angler's bobber names that angler");

            sendFishSign(acceptor, 902L,
                    org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType.FISH_HOOK_TEASE, 7.5F, 9.5F, null);
            checkFishParticles(client, 7.5, 9.5, "a splash stands where the backend put it");
            sendFishSign(acceptor, 902L,
                    org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType.FISH_HOOK_POSITION, 1.5F, -0.5F, 90F);
            checkFishParticles(client, 5.0, 3.0, "an approaching fish is counted from the bobber");

            EntityEventPacket bite = new EntityEventPacket();
            bite.setType(org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType.FISH_HOOK_TIME);
            bite.setRuntimeEntityId(902L);
            acceptor.transport.get().sendToFrontend(bite);
            readBite(client, own[0], true);
            JavaPacketReader splash = new JavaPacketReader(readUntil(client, 0x75));
            splash.readVarInt();
            equal("minecraft:entity.fishing_bobber.splash", splash.readString(256), "the bite is heard");
            Thread.sleep(1600);
            client.send(teleportConfirm(1), FRAME_BYTES);
            client.send(teleportConfirm(1), FRAME_BYTES);
            readBite(client, own[0], false);
        });
    }

    private void packAnswers() throws Exception {
        UUID pack = UUID.nameUUIDFromBytes("pack".getBytes(StandardCharsets.UTF_8));
        try {
            EndlinkJavaContent.publishShipped("http://127.0.0.1:1/own.zip", "0".repeat(40), true);
            EndlinkJavaContent.publishServed(List.of(new EndlinkJavaContent.ServedPack(
                    pack, "own.zip", "http://127.0.0.1:1/served.zip", "1".repeat(40))));
            whileJoined((acceptor, client) -> {
                client.send(packAnswer(pack, 0), FRAME_BYTES);
                readUntil(client, 0x12);
                client.send(packAnswer(pack, 2), FRAME_BYTES);
                readUntil(client, 0x12);
                client.send(packAnswer(pack, 0), FRAME_BYTES);
                readUntil(client, 0x12);
                client.send(packAnswer(pack, 1), FRAME_BYTES);
                check(new String(readUntil(client, 0x20), StandardCharsets.UTF_8).contains("resource packs"),
                        "the player is told why");
            });
        } finally {
            EndlinkJavaContent.uninstall();
        }
    }

    private void blocksAreDrawnAgainWithThePacks() throws Exception {
        UUID pack = UUID.nameUUIDFromBytes("pack".getBytes(StandardCharsets.UTF_8));
        Path root = Files.createTempDirectory("endlinkjava-packs");
        try {
            Files.createDirectories(root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY));
            Files.writeString(root.resolve(EndlinkJavaContent.MAPPINGS_DIRECTORY).resolve("a.properties"),
                    "block-model.example:machine = example:machine");
            EndlinkJavaContent.install(root);
            EndlinkJavaContent.publishServed(List.of(new EndlinkJavaContent.ServedPack(
                    pack, "own.zip", "http://127.0.0.1:1/served.zip", "1".repeat(40))));
            RecordingAcceptor acceptor = new RecordingAcceptor();
            try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                    Client client = Client.connect(listener.localAddress())) {
                completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
                client.send(new byte[] {0x03}, FRAME_BYTES);
                StartGamePacket start = new StartGamePacket();
                start.setRuntimeEntityId(42L);
                start.setBlockNetworkIdsHashed(true);
                start.setPlayerPosition(Vector3f.from(8.5F, 65.62F, 8.5F));
                start.setRotation(Vector2f.ZERO);
                start.getBlockProperties().add(new BlockPropertyData("example:machine", NbtMap.EMPTY));
                acceptor.transport.get().sendToFrontend(start);
                readJoinSequence(client);
                awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
                PlayStatusPacket spawn = new PlayStatusPacket();
                spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
                acceptor.transport.get().sendToFrontend(spawn);
                awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
                Thread.sleep(50);
                client.send(teleportConfirm(1), FRAME_BYTES);

                LevelChunkPacket column = new LevelChunkPacket();
                column.setSubChunksLength(8);
                column.setData(Unpooled.wrappedBuffer(solidSections(8)));
                acceptor.transport.get().sendToFrontend(column);
                readUntil(client, 0x2d);
                UpdateSubChunkBlocksPacket placed = new UpdateSubChunkBlocksPacket();
                placed.setPosition(Vector3i.ZERO);
                placed.getStandardBlocks().add(new BlockChangeEntry(Vector3i.from(1, 2, 1),
                        bedrockBlock(BedrockBlockHash.of("example:machine", Map.of())), 0, 0,
                        BlockChangeEntry.MessageType.NONE));
                acceptor.transport.get().sendToFrontend(placed);
                int block = new JavaPacketReader(readUntil(client, 0x01)).readVarInt();
                byte[] early = readUntil(client, 0x63);
                equal(block, new JavaPacketReader(early).readVarInt(), "the block's own display");
                check(!new String(early, StandardCharsets.ISO_8859_1).contains("example:machine"),
                        "no model is named before the client has it");

                client.send(packAnswer(pack, 0), FRAME_BYTES);
                byte[] late = readUntil(client, 0x63);
                equal(block, new JavaPacketReader(late).readVarInt(), "the same display is drawn again");
                check(new String(late, StandardCharsets.ISO_8859_1).contains("example:machine"),
                        "with its model once the client has the pack");
            }
        } finally {
            EndlinkJavaContent.uninstall();
        }
    }

    private static byte[] packAnswer(UUID pack, int action) throws Exception {
        JavaPacketWriter answer = new JavaPacketWriter(32);
        answer.writeVarInt(0x31).writeLong(pack.getMostSignificantBits())
                .writeLong(pack.getLeastSignificantBits()).writeVarInt(action);
        return answer.toByteArray();
    }

    private static void sendFishSign(RecordingAcceptor acceptor, long bobber,
            org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType sign, float x, float z, Float angle) {
        EntityEventPacket event = new EntityEventPacket();
        event.setType(sign);
        event.setRuntimeEntityId(bobber);
        acceptor.transport.get().sendToFrontend(event);
        var data = new org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket();
        data.setRuntimeEntityId(bobber);
        data.getMetadata().putType(org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.FISH_X, x);
        data.getMetadata().putType(org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.FISH_Z, z);
        if (angle != null) {
            data.getMetadata().putType(
                    org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.FISH_ANGLE, angle);
        }
        acceptor.transport.get().sendToFrontend(data);
    }

    private static void checkFishParticles(Client client, double x, double z, String detail) throws Exception {
        JavaPacketReader particles = new JavaPacketReader(readUntil(client, 0x2f));
        particles.readBoolean();
        particles.readBoolean();
        equal(x, particles.readDouble(), detail);
        particles.readDouble();
        equal(z, particles.readDouble(), detail);
    }

    private static AddEntityPacket entityAt(String identifier, long id, Long owner) {
        AddEntityPacket entity = new AddEntityPacket();
        entity.setRuntimeEntityId(id);
        entity.setUniqueEntityId(id);
        entity.setIdentifier(identifier);
        entity.setPosition(Vector3f.from(3.5F, 65F, 3.5F));
        entity.setRotation(Vector2f.ZERO);
        entity.setMotion(Vector3f.ZERO);
        if (owner != null) {
            entity.getMetadata().putType(
                    org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.OWNER_EID, owner);
        }
        return entity;
    }

    private static int[] spawnedEntity(Client client) throws Exception {
        JavaPacketReader spawn = new JavaPacketReader(readUntil(client, 0x01));
        int entityId = spawn.readVarInt();
        spawn.readUuid();
        spawn.readVarInt();
        spawn.readDouble();
        spawn.readDouble();
        spawn.readDouble();
        spawn.readByte();
        spawn.readByte();
        spawn.readByte();
        spawn.readByte();
        return new int[] {entityId, spawn.readVarInt()};
    }

    private static void readBite(Client client, int bobber, boolean biting) throws Exception {
        while (true) {
            JavaPacketReader data = new JavaPacketReader(readUntil(client, 0x63));
            if (data.readVarInt() == bobber && data.readByte() == 9) {
                equal(8, data.readVarInt(), "a boolean");
                equal(biting, data.readBoolean(), "whether a fish is on the hook");
                return;
            }
        }
    }

    private static double readOwnAttribute(Client client) throws Exception {
        while (true) {
            JavaPacketReader update = new JavaPacketReader(readUntil(client, 0x83));
            update.readVarInt();
            update.readVarInt();
            if (update.readVarInt() == 1) {
                update.readVarInt();
                return update.readDouble();
            }
        }
    }

    private void locksDialoguesAndToasts() throws Exception {
        whileJoined((acceptor, client) -> {
            var locks = new org.cloudburstmc.protocol.bedrock.packet.UpdateClientInputLocksPacket();
            locks.setLockComponentData(4);
            readFor(client, 300);
            acceptor.transport.get().sendToFrontend(locks);
            equal(0.0, readOwnAttribute(client), "a locked player's speed");
            equal(0.0, readOwnAttribute(client), "a locked player's jump");
            sendBackendStartGame(acceptor, 55L);
            changeDimension(acceptor, 2, 2008.5F, 65.62F, 2008.5F);
            readUntil(client, 0x52);
            equal(Java776Packets.PLAYER_MOVEMENT_SPEED, readOwnAttribute(client),
                    "the next backend never locked the player, so they walk again");
            equal(true, readOwnAttribute(client) > 0.4, "and jump again");
            var npc = new org.cloudburstmc.protocol.bedrock.packet.NpcDialoguePacket();
            npc.setUniqueEntityId(77L);
            npc.setAction(org.cloudburstmc.protocol.bedrock.packet.NpcDialoguePacket.Action.OPEN);
            npc.setNpcName("Guide");
            npc.setDialogue("Hello");
            npc.setSceneName("scene");
            npc.setActionJson("[{\"button_name\":\"\",\"mode\":1},{\"button_name\":\"Go\",\"mode\":0}]");
            acceptor.transport.get().sendToFrontend(npc);
            readUntil(client, 0x8c);
        });
        equal(List.of(new BedrockForms.NpcButton(0, "", 1), new BedrockForms.NpcButton(1, "Go", 0)),
                BedrockForms.readNpcButtons("[{\"button_name\":\"\",\"mode\":1},{\"button_name\":\"Go\",\"mode\":0}]"),
                "an NPC's buttons");
        equal(List.of(), BedrockForms.readNpcButtons("{broken"), "unreadable buttons");
    }

    private void teleportReplacesAnUnconfirmedOne() throws Exception {
        whileJoined(false, (acceptor, client) -> {
            acceptor.transport.get().sendToFrontend(teleportTo(1600.5F, 1600.5F));
            JavaPacketReader centre = new JavaPacketReader(readUntil(client, 0x5e));
            equal(100, centre.readVarInt(), "the second teleport is sent although the first is open");
            client.send(teleportConfirm(1), FRAME_BYTES);
            client.send(teleportConfirm(2), FRAME_BYTES);
            client.send(positionRotation(1618.5, 100.0, 1600.5, 0F, 0F, true), FRAME_BYTES);
            equal(List.of("centre 101 100"), centresAndUnloads(readFor(client, 400)),
                    "and the player goes on from there");
        });
    }

    private void staleMovementDoesNotUndoATeleport() throws Exception {
        whileJoined((acceptor, client) -> {
            acceptor.transport.get().sendToFrontend(teleportTo(1600.5F, 1600.5F));
            JavaPacketReader centre = new JavaPacketReader(readUntil(client, 0x5e));
            equal(100, centre.readVarInt(), "the centre follows the teleport");
            client.send(positionRotation(17.5, 100.0, 0.5, 0F, 0F, true), FRAME_BYTES);
            equal(List.of(), centresAndUnloads(readFor(client, 400)),
                    "a position sent before the client saw the teleport is not where the player is");
            client.send(teleportConfirm(2), FRAME_BYTES);
            client.send(positionRotation(1618.5, 100.0, 1600.5, 0F, 0F, true), FRAME_BYTES);
            equal(List.of("centre 101 100"), centresAndUnloads(readFor(client, 400)),
                    "one sent after confirming it is");
        });
    }

    private void filledBlocksTravelTogether() throws Exception {
        whileJoined((acceptor, client) -> {
            UpdateSubChunkBlocksPacket fill = new UpdateSubChunkBlocksPacket();
            for (int x = -1; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    fill.getStandardBlocks().add(new BlockChangeEntry(
                            Vector3i.from(x, 70, z), bedrockBlock(0), 3, 0L,
                            BlockChangeEntry.MessageType.NONE));
                }
            }
            acceptor.transport.get().sendToFrontend(fill);
            List<byte[]> packets = readFor(client, 500);
            int single = 0;
            List<Integer> sizes = new java.util.ArrayList<>();
            for (byte[] packet : packets) {
                JavaPacketReader reader = new JavaPacketReader(packet);
                int id = reader.readVarInt();
                if (id == 0x08) {
                    single++;
                } else if (id == 0x54) {
                    long section = reader.readLong();
                    equal(4, (int) (section << 44 >> 44), "the section's height");
                    int count = reader.readVarInt();
                    sizes.add((int) (section >> 42) * 1000 + count);
                    int state = BedrockBlockMapping.load().javaState(0, false);
                    for (int index = 0; index < count; index++) {
                        long block = reader.readVarLong();
                        equal(state, (int) (block >>> 12), "each block's state");
                        equal(6, (int) (block & 15), "each block's height in its section");
                    }
                    reader.requireFullyRead();
                }
            }
            equal(0, single, "no block travels alone");
            equal(List.of(-1000 + 16, 256), sizes, "one packet for each section touched");
        });
    }

    private void repeatedColumnIsAskedForAgain() throws Exception {
        whileJoined((acceptor, client) -> {
            offerColumn(acceptor, 1, 0);
            SubChunkRequestPacket first =
                    awaitPacket(acceptor, SubChunkRequestPacket.class, "the first request");
            offerColumn(acceptor, 1, 0);
            Thread.sleep(150);
            answerColumn(acceptor, first, SubChunkRequestResult.SUCCESS_ALL_AIR);
            awaitColumnRequest(acceptor, 1, 0);
        });
    }

    private void missingColumnIsNotAir() throws Exception {
        whileJoined((acceptor, client) -> {
            offerColumn(acceptor, 1, 0);
            answerColumn(acceptor, awaitPacket(acceptor, SubChunkRequestPacket.class, "the request"),
                    SubChunkRequestResult.CHUNK_NOT_FOUND);
            for (byte[] packet : readFor(client, 300)) {
                check(new JavaPacketReader(packet).readVarInt() != 0x2d,
                        "a column the backend does not have is not sent as an empty one");
            }
            awaitColumnRequest(acceptor, 1, 0);
        });
    }

    private void unansweredColumnIsAskedForAgain() throws Exception {
        whileJoined((acceptor, client) -> {
            offerColumn(acceptor, 1, 0);
            awaitPacket(acceptor, SubChunkRequestPacket.class, "the request");
            awaitColumnRequest(acceptor, 1, 0);
        });
    }

    private void viewRadiusFollowsClientCapAndGrant() {
        JavaChunkView view = new JavaChunkView(12, 32);
        equal(12, view.wanted(), "the cap bounds what is asked for");
        check(view.shouldAskAgain(), "a view past the first request's clamp is asked for again");
        check(!view.shouldAskAgain(), "once");
        check(view.grant(6), "a smaller grant changes the view");
        equal(6, view.radius(), "the grant bounds the view");
        equal(12, view.wanted(), "but not what is asked for");
        check(view.request(4), "a smaller request changes the view");
        equal(4, view.radius(), "and forgets the old grant");
        check(!view.request(4), "the same request changes nothing");
        equal(2, new JavaChunkView(8, -1).wanted(), "a nonsense request is bounded");
        equal(9, JavaChunkView.publisherReach(128), "publisher radius is in blocks");
        long near = 0L;
        long far = ((long) -3 << 32) | 1L;
        equal(List.of(far), JavaChunkView.beyond(List.of(near, far), 0, 0, 2),
                "only the columns out of reach");
    }

    private void packedColumnKeepsItsBlocks() {
        int[][] blocks = new int[4][];
        blocks[1] = new int[4096];
        Arrays.fill(blocks[1], 7);
        blocks[2] = new int[4096];
        for (int index = 0; index < 4096; index++) {
            blocks[2][index] = index % 37 * 1000 - 5;
        }
        blocks[3] = new int[4096];
        for (int index = 0; index < 4096; index++) {
            blocks[3][index] = index;
        }
        PackedColumn packed = PackedColumn.of(blocks);
        int[][] unpacked = packed.unpack();
        check(unpacked[0] == null, "an empty section stays empty");
        for (int section = 1; section < 4; section++) {
            check(Arrays.equals(blocks[section], unpacked[section]), "section " + section);
        }
        packed.set(1, 100, 9);
        equal(9, packed.get(1, 100), "a changed block is read back");
        equal(7, packed.get(1, 101), "and its neighbour is untouched");
        equal(0, packed.get(0, 0), "an empty section reads as nothing");
        check(PackedColumn.of(new int[][] {blocks[2]}).bytes() <= 37 * 4 + 4096 / 10 * 8 + 8,
                "a section of 37 kinds packs to six bits a block");
    }

    private void packedColumnChangesInPlace() {
        java.util.Random random = new java.util.Random(7);
        int[][] reference = new int[3][];
        reference[0] = new int[4096];
        reference[1] = new int[4096];
        Arrays.fill(reference[1], 11);
        PackedColumn packed = PackedColumn.of(new int[][] {reference[0].clone(), reference[1].clone(), null});
        int[] widths = {1, 2, 5, 40, 300, 3000};
        for (int width : widths) {
            for (int step = 0; step < 4000; step++) {
                int section = random.nextInt(2);
                int offset = random.nextInt(4096);
                int value = random.nextInt(width) * 17 - 3;
                packed.set(section, offset, value);
                reference[section][offset] = value;
            }
            int[][] now = packed.unpack();
            check(Arrays.equals(reference[0], now[0]), "section 0 after " + width + " kinds");
            check(Arrays.equals(reference[1], now[1]), "section 1 after " + width + " kinds");
            check(now[2] == null, "an empty section stays empty after " + width + " kinds");
        }
        long started = System.nanoTime();
        for (int index = 0; index < 20_000; index++) {
            packed.set(1, index % 4096, index % 3000);
        }
        long millis = (System.nanoTime() - started) / 1_000_000L;
        check(millis < 400, "twenty thousand block changes in packed sections took " + millis + " ms");
    }

    private void unpublishedColumnsAreForgotten() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");

            ChunkRadiusUpdatedPacket granted = new ChunkRadiusUpdatedPacket();
            granted.setRadius(4);
            acceptor.transport.get().sendToFrontend(granted);
            JavaPacketReader radius = new JavaPacketReader(readUntil(client, 0x5f));
            equal(4, radius.readVarInt(), "the client is told the granted radius");

            client.send(clientInformation(0x0e, 6), FRAME_BYTES);
            RequestChunkRadiusPacket asked = awaitPacket(
                    acceptor, RequestChunkRadiusPacket.class, "the new view distance");
            equal(6, asked.getRadius(), "the backend is asked for the client's new distance");
            equal(6, new JavaPacketReader(readUntil(client, 0x5f)).readVarInt(),
                    "and the client is told it");

            deliverAirColumn(acceptor, client, -1, 2);
            NetworkChunkPublisherUpdatePacket publisher = new NetworkChunkPublisherUpdatePacket();
            publisher.setPosition(Vector3i.from(80, 64, 32));
            publisher.setRadius(64);
            acceptor.transport.get().sendToFrontend(publisher);
            JavaPacketReader forgotten = new JavaPacketReader(readUntil(client, 0x25));
            equal(2, forgotten.readInt(), "z comes first");
            equal(-1, forgotten.readInt(), "then x");
            forgotten.requireFullyRead();
        }
    }

    /** Reads packets from the client's stream until one carries the wanted id. */
    private static byte[] readUntil(Client client, int packetId) throws Exception {
        for (int attempt = 0; attempt < 64; attempt++) {
            byte[] packet = client.read(FRAME_BYTES);
            JavaPacketReader reader = new JavaPacketReader(packet);
            if (reader.readVarInt() == packetId) {
                byte[] body = new byte[packet.length - 1];
                System.arraycopy(packet, 1, body, 0, body.length);
                return body;
            }
        }
        throw new AssertionError("no packet 0x" + Integer.toHexString(packetId) + " arrived");
    }

    /** One Bedrock item with a damage value, which is where an unflattened item keeps its variant. */
    private static ItemData damaged(String identifier, int count, int damage) {
        return ItemData.builder()
                .definition(new SimpleItemDefinition(identifier, 1, false))
                .count(count)
                .damage(damage)
                .build();
    }
    /**
     * A block the backend changed reaches the client, or the client puts it back.
     *
     * <p>This is the whole of "I break a block, it drops its item, and then it reappears". A Java
     * client predicts its own breaking and holds that prediction until the sequence is answered -
     * and answering it is not the end: {@code endPredictionsUpTo} then reverts every predicted
     * position to whatever the server has actually sent for it. An acknowledged sequence with no
     * block update behind it therefore puts the block straight back.
     */
    private void backendBlockUpdatesReachTheClient() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // The player finishes breaking a block. The client has already put air there itself and
            // is holding that prediction until this sequence is answered.
            client.send(stopDestroyBlock(12, 70, -3, 7), FRAME_BYTES);
            awaitEverythingSent(acceptor, client);

            UpdateBlockPacket broken = new UpdateBlockPacket();
            broken.setBlockPosition(Vector3i.from(12, 70, -3));
            broken.setDataLayer(0);
            broken.setDefinition(bedrockBlock(0));
            acceptor.transport.get().sendToFrontend(broken);

            JavaPacketReader update = new JavaPacketReader(readUntil(client, 0x08));
            long packed = update.readLong();
            equal(12, (int) (packed >> 38), "the block update names the x the backend named");
            equal(70, (int) (packed << 52 >> 52), "and the y");
            equal(-3, (int) (packed << 26 >> 38), "and the z");
            equal(BedrockBlockMapping.load().javaState(0, false), update.readVarInt(),
                    "and the Java state the pinned mapping gives the backend's own block id, which"
                            + " is a translation rather than the id passed through");
            update.requireFullyRead();

            // And only now the acknowledgement. The order is the whole point: answering a sequence
            // does not confirm the client's prediction, it replaces it with whatever state the
            // server has sent for that position - so an answer sent before the block update puts
            // the broken block back for as long as the backend takes to speak.
            JavaPacketReader acked = new JavaPacketReader(readUntil(client, 0x04));
            equal(7, acked.readVarInt(), "the sequence the client attached to its break");
            acked.requireFullyRead();

            // The second layer is the water a Java block state carries inside itself, so it is never
            // sent as a block of its own.
            UpdateBlockPacket liquid = new UpdateBlockPacket();
            liquid.setBlockPosition(Vector3i.from(12, 71, -3));
            liquid.setDataLayer(1);
            liquid.setDefinition(bedrockBlock(0));
            acceptor.transport.get().sendToFrontend(liquid);

            UpdateSubChunkBlocksPacket several = new UpdateSubChunkBlocksPacket();
            several.setPosition(Vector3i.ZERO);
            several.getStandardBlocks().add(
                    new BlockChangeEntry(Vector3i.from(1, 2, 3), bedrockBlock(0), 0, 0,
                            BlockChangeEntry.MessageType.NONE));
            acceptor.transport.get().sendToFrontend(several);

            JavaPacketReader batched = new JavaPacketReader(readUntil(client, 0x08));
            long batchedPosition = batched.readLong();
            equal(1, (int) (batchedPosition >> 38),
                    "a run of changed blocks arrives too, and the liquid layer between them was"
                            + " dropped rather than drawn over the block it belongs to");
            equal(2, (int) (batchedPosition << 52 >> 52), "at the y it named");
            equal(3, (int) (batchedPosition << 26 >> 38), "and the z");
        }
    }

    /**
     * The hearts, the hunger, and dying - none of which Bedrock sends as anything Java recognises.
     *
     * <p>There is no {@code SetHealthPacket} on this wire: a player's condition is named entries of
     * {@code UpdateAttributesPacket}. And a backend answers a death by waiting - it sends
     * {@code RespawnPacket SERVER_SEARCHING} and holds the player there until the client asks to
     * come back, which is why a Java player who died stayed frozen and alive on their own screen.
     */
    private void healthAndDeathReachTheClient() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            acceptor.transport.get().sendToFrontend(playerAttributes(42L,
                    new AttributeData("minecraft:health", 0F, 20F, 7F),
                    new AttributeData("minecraft:player.hunger", 0F, 20F, 13F),
                    new AttributeData("minecraft:player.saturation", 0F, 20F, 2.5F)));

            JavaPacketReader hurt = new JavaPacketReader(readUntil(client, 0x68));
            equal(7F, hurt.readFloat(), "the hearts follow the backend's own health attribute");
            equal(13, hurt.readVarInt(), "and the hunger bar its hunger");
            equal(2.5F, hurt.readFloat(), "and the saturation behind it");
            hurt.requireFullyRead();

            // The killing blow. The message that names it arrives in its own packet afterwards, so
            // the screen waits for it rather than opening with nothing to say.
            acceptor.transport.get().sendToFrontend(playerAttributes(42L,
                    new AttributeData("minecraft:health", 0F, 20F, 0F)));
            RespawnPacket searching = new RespawnPacket();
            searching.setState(RespawnPacket.State.SERVER_SEARCHING);
            // Where they died, which is not where they will come back. A real backend's first one
            // said (0, 32767, 0): it has not chosen yet and says so.
            searching.setPosition(Vector3f.from(47.8F, 72.6F, -12.8F));
            searching.setRuntimeEntityId(42L);
            acceptor.transport.get().sendToFrontend(searching);
            DeathInfoPacket died = new DeathInfoPacket();
            died.setCauseAttackName("death.attack.mob");
            died.getMessageList().add("_Canonical_1");
            // What killed the player arrives as Bedrock's own translation key with a % in front of
            // it, which a Java client neither strips nor knows: the screen read "was slain by
            // %entity.zombie.name" until this was translated rather than passed through.
            died.getMessageList().add("%entity.zombie.name");
            acceptor.transport.get().sendToFrontend(died);

            JavaPacketReader empty = new JavaPacketReader(readUntil(client, 0x68));
            equal(0F, empty.readFloat(), "the hearts empty");

            // And they stay empty. A backend hands the hearts straight back on the tick it kills the
            // player - its own client is on a death screen and never draws them - and a Java client
            // draws them behind its screen, so "You Died!" was written over ten full hearts.
            acceptor.transport.get().sendToFrontend(playerAttributes(42L,
                    new AttributeData("minecraft:health", 0F, 20F, 20F)));
            JavaPacketReader stillDead = new JavaPacketReader(readUntil(client, 0x68));
            equal(0F, stillDead.readFloat(),
                    "a dead player is drawn dead, whatever the backend says their health is");
            JavaPacketReader killed = new JavaPacketReader(readUntil(client, 0x44));
            equal(1, killed.readVarInt(),
                    "and the death screen names the client's own player, which is the only id it"
                            + " will draw a screen for");
            byte[] component = killed.readRemaining();
            String drawn = new String(component, java.nio.charset.StandardCharsets.ISO_8859_1);
            check(drawn.contains("death.attack.mob"),
                    "carrying the key both editions name that death by, rather than a sentence"
                            + " assembled here in one language");
            check(drawn.contains("entity.minecraft.zombie"),
                    "and what killed them written the way this edition spells it");
            check(!drawn.contains("%entity"),
                    "with the other edition's marker gone, rather than shown to the player");

            // Pressing respawn, in the order a real Bedrock client dying on a real backend was
            // captured using - which is not the order the packet names suggest. The button is a
            // RespawnPacket, and its position is the origin: it is a request rather than a report,
            // and there is nothing yet to report.
            client.send(clientCommand(0), FRAME_BYTES);
            List<BedrockPacket> pressed = drain(acceptor, 400);
            List<RespawnPacket> asked = pressed.stream()
                    .filter(RespawnPacket.class::isInstance)
                    .map(RespawnPacket.class::cast)
                    .toList();
            equal(1, asked.size(), "the button asks the backend once");
            equal(RespawnPacket.State.CLIENT_READY, asked.get(0).getState(),
                    "as CLIENT_READY, which is the request and not the acknowledgment it reads like");
            equal(Vector3f.ZERO, asked.get(0).getPosition(),
                    "at the origin, which is what a real client sends: naming the place they died"
                            + " instead left the backend answering a question it had not been asked,"
                            + " never finishing the respawn, and pinning the client to its corpse");
            check(pressed.stream().noneMatch(sent -> sent instanceof PlayerActionPacket action
                            && action.getAction() == PlayerActionType.RESPAWN),
                    "and the action comes last rather than first - sending it alone left the backend"
                            + " saying nothing at all");

            RespawnPacket ready = new RespawnPacket();
            ready.setState(RespawnPacket.State.SERVER_READY);
            ready.setPosition(Vector3f.from(8.5F, 70F, 8.5F));
            ready.setRuntimeEntityId(42L);
            acceptor.transport.get().sendToFrontend(ready);

            JavaPacketReader respawned = new JavaPacketReader(readUntil(client, 0x52));
            check(respawned.readRemaining().length > 0, "the client is respawned into its world");
            JavaPacketReader restored = new JavaPacketReader(readUntil(client, 0x68));
            equal(20F, restored.readFloat(), "with its hearts back");
            equal(20, restored.readVarInt(), "and its hunger");

            // Everything the backend is told from here, rather than the first of each kind: the
            // acknowledgment and the world request are both answers to the same packet, and reading
            // for one of them throws the other away.
            List<BedrockPacket> after = drain(acceptor, 800);
            List<PlayerActionPacket> took = after.stream()
                    .filter(PlayerActionPacket.class::isInstance)
                    .map(PlayerActionPacket.class::cast)
                    .filter(action -> action.getAction() == PlayerActionType.RESPAWN)
                    .toList();
            equal(1, took.size(), "and the backend's answer is taken once");
            equal(-1, took.get(0).getFace(),
                    "with the face a real client sends, because there is no face and zero is one");
            check(after.stream().noneMatch(sent -> sent instanceof RespawnPacket),
                    "and nothing answers SERVER_READY with a second CLIENT_READY: that is what"
                            + " arriving somewhere is answered with, and coming back from a death is"
                            + " not arriving somewhere");

            // And the world is asked for again. A Java respawn makes the client throw its whole
            // level away, and the backend will not send it again - it believes this client already
            // has those columns, and by its own account it is right. Nobody volunteers them, so the
            // respawn button led to "Loading terrain..." for ever until they were asked for.
            SubChunkRequestPacket wanted = after.stream()
                    .filter(SubChunkRequestPacket.class::isInstance)
                    .map(SubChunkRequestPacket.class::cast)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("the world is never asked for again"));
            equal(0, wanted.getSubChunkPosition().getX(),
                    "starting with the column the player is standing in, which is the one that ends"
                            + " the loading screen");
            equal(0, wanted.getSubChunkPosition().getZ(), "on both axes");
        }
    }

    private void earlyHeartsWaitForJoinGame() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            acceptor.transport.get().sendToFrontend(playerAttributes(0L,
                    new AttributeData("minecraft:health", 0F, 40F, 7F),
                    new AttributeData("minecraft:player.hunger", 0F, 20F, 13F),
                    new AttributeData("minecraft:player.level", 0F, 24791F, 5F)));
            Thread.sleep(200);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            JavaPacketReader hearts = new JavaPacketReader(readUntil(client, 0x68));
            equal(7F, hearts.readFloat(), "the hearts said before the join are delivered after it");
            equal(13, hearts.readVarInt(), "and the hunger with them");
        }
    }

    /** One {@code UpdateAttributesPacket} for the player the tests spawn. */
    private static UpdateAttributesPacket playerAttributes(
            long runtimeEntityId, AttributeData... attributes) {
        UpdateAttributesPacket packet = new UpdateAttributesPacket();
        packet.setRuntimeEntityId(runtimeEntityId);
        packet.getAttributes().addAll(List.of(attributes));
        return packet;
    }

    /** One Bedrock block, addressed the way an unhashed backend addresses its palette. */
    private static BlockDefinition bedrockBlock(int runtimeId) {
        return () -> runtimeId;
    }

    private static void awaitEverythingSent(RecordingAcceptor acceptor, Client client) throws Exception {
        client.send(chatMessage("marker"), FRAME_BYTES);
        awaitPacket(acceptor, TextPacket.class, "the packets sent before the marker");
    }

    /** Java's {@code player_action}: the action first, then the block, the face and the sequence. */
    private static byte[] stopDestroyBlock(int x, int y, int z, int sequence) throws Exception {
        long packed = ((long) x & 0x3FFFFFFL) << 38
                | ((long) z & 0x3FFFFFFL) << 12
                | ((long) y & 0xFFFL);
        JavaPacketWriter packet = new JavaPacketWriter(32);
        packet.writeVarInt(0x29)
                .writeVarInt(Java776Packets.PlayerActionType.STOP_DESTROY_BLOCK.ordinal())
                .writeLong(packed)
                .writeByte(1)
                .writeVarInt(sequence);
        return packet.toByteArray();
    }

    /** Java's {@code client_command}: one action, and zero is the respawn button. */
    private static byte[] clientCommand(int action) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(8);
        packet.writeVarInt(0x0c).writeVarInt(action);
        return packet.toByteArray();
    }
    /**
     * A dropped stack is drawn, and hurting something makes a noise.
     *
     * <p>Two survival complaints with one root each. An item entity carrying no item draws as
     * nothing at all, so a stack could be walked over and picked up and never seen. And
     * <b>Bedrock's client makes a mob's sounds itself</b> - so its server sends none of them, there
     * is nothing to translate into a Java {@code sound}, and a player heard silence however long the
     * sound table was. What crosses is the event, and each client plays its own.
     */
    private void droppedItemsAndHurtEventsReachTheClient() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            AddItemEntityPacket dropped = new AddItemEntityPacket();
            dropped.setRuntimeEntityId(900L);
            dropped.setUniqueEntityId(900L);
            dropped.setPosition(Vector3f.from(4.5F, 65F, 4.5F));
            dropped.setItemInHand(bedrockItem("minecraft:compass", 1));
            acceptor.transport.get().sendToFrontend(dropped);

            JavaPacketReader added = new JavaPacketReader(readUntil(client, 0x01));
            int itemEntityId = added.readVarInt();
            added.readLong();
            added.readLong();
            equal(Java776Facts.load().entityTypeId("minecraft:item").getAsInt(), added.readVarInt(),
                    "a dropped stack is spawned as an item entity");

            JavaPacketReader furnished = new JavaPacketReader(readUntil(client, 0x63));
            equal(itemEntityId, furnished.readVarInt(),
                    "and is then furnished, because an item entity holding nothing draws as nothing"
                            + " at all - which is a stack that can be picked up and never seen");
            equal(8, furnished.readByte() & 0xFF, "at the index ItemEntity keeps its stack in");
            equal(7, furnished.readVarInt(), "with the serializer that reads an item stack");
            equal(1, furnished.readVarInt(), "one of them");
            equal(1063, furnished.readVarInt(), "and it is the compass that was dropped");

            // Hurting the player. Bedrock sends no sound for this; Java's client makes its own once
            // it is told there was damage.
            EntityEventPacket hurt = new EntityEventPacket();
            hurt.setType(org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType.HURT);
            hurt.setRuntimeEntityId(42L);
            acceptor.transport.get().sendToFrontend(hurt);

            JavaPacketReader damaged = new JavaPacketReader(readUntil(client, 0x19));
            equal(1, damaged.readVarInt(), "the damage is about the client's own player");
            equal(Java776Facts.load().catalog()
                            .entryIndex("minecraft:damage_type", "minecraft:generic").getAsInt(),
                    damaged.readVarInt(),
                    "named as generic damage, which is what the other edition's event says and all"
                            + " it says - and is a damage type every entity has a hurt sound for");
        }
    }

    /**
     * A mob that is hit makes its own noise, and the player who is hit does not make theirs twice.
     *
     * <p>Neither edition puts this sound on the wire. Bedrock's client invents a mob's voice from
     * the entity events its server sends; a Java client's handlers for the same two events do ask
     * the entity for its hurt sound, but play it through a path that is silent for everything but
     * the client's own player. So a mob is heard only because this side sends the sound, and the
     * player is heard only because this side does not.
     */
    private void aHurtMobIsHeard() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            AddEntityPacket pig = new AddEntityPacket();
            pig.setRuntimeEntityId(901L);
            pig.setUniqueEntityId(901L);
            pig.setIdentifier("minecraft:pig");
            pig.setPosition(Vector3f.from(3.5F, 65F, 3.5F));
            pig.setRotation(Vector2f.ZERO);
            pig.setMotion(Vector3f.ZERO);
            acceptor.transport.get().sendToFrontend(pig);
            JavaPacketReader drawn = new JavaPacketReader(readUntil(client, 0x01));
            int pigEntityId = drawn.readVarInt();

            EntityEventPacket hurt = new EntityEventPacket();
            hurt.setType(org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType.HURT);
            hurt.setRuntimeEntityId(901L);
            acceptor.transport.get().sendToFrontend(hurt);

            JavaPacketReader sound = new JavaPacketReader(readUntil(client, 0x75));
            equal(0, sound.readVarInt(), "the sound names itself rather than being indexed");
            equal("minecraft:entity.pig.hurt", sound.readString(256),
                    "and it is the pig's own voice, not the player's grunt every mob shared before");
            check(!sound.readBoolean(), "with no fixed range");
            equal(BedrockSounds.NEUTRAL, sound.readVarInt(),
                    "played through the slider a pig belongs to");
            equal(28, sound.readInt(), "at the pig, in eighths of a block");
            equal(520, sound.readInt(), "at its feet, which is where Java anchors it");
            equal(28, sound.readInt(), "and the third axis with them");

            EntityEventPacket died = new EntityEventPacket();
            died.setType(org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType.DEATH);
            died.setRuntimeEntityId(901L);
            acceptor.transport.get().sendToFrontend(died);

            JavaPacketReader dying = new JavaPacketReader(readUntil(client, 0x22));
            equal(pigEntityId, dying.readInt(), "the dying animation is the pig's");
            equal(Java776ClientboundEncoder.ENTITY_EVENT_DEATH, (int) dying.readByte(), "and it is death");
            JavaPacketReader last = new JavaPacketReader(readUntil(client, 0x75));
            equal(0, last.readVarInt(), "a death is named the same way");
            equal("minecraft:entity.pig.death", last.readString(256),
                    "and Bedrock removing the entity is not what a Java client makes a sound from");

            // The player themself. Their own client plays the grunt from the damage event, so a
            // sound sent here would be the same noise twice.
            EntityEventPacket hurtPlayer = new EntityEventPacket();
            hurtPlayer.setType(org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType.HURT);
            hurtPlayer.setRuntimeEntityId(42L);
            acceptor.transport.get().sendToFrontend(hurtPlayer);

            boolean heardTwice = false;
            for (int attempt = 0; attempt < 8; attempt++) {
                byte[] packet = client.read(FRAME_BYTES);
                int id = new JavaPacketReader(packet).readVarInt();
                if (id == 0x75) {
                    heardTwice = true;
                    break;
                }
                if (id == 0x2a) {
                    // The red flash, which is the last thing the damage event produces.
                    break;
                }
            }
            check(!heardTwice, "the player's own grunt is left to their own client");
        }
    }

    /**
     * Picking a stack up, which was the whole of the missing pop.
     *
     * <p>A Java client answers {@code take_item_entity} by flying the stack into whoever took it and
     * playing the pickup sound itself, so the packet is the sound. Nothing was sent before it: the
     * stack simply vanished when the removal behind it arrived.
     */
    private void pickingUpAStackIsAnnounced() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            AddItemEntityPacket dropped = new AddItemEntityPacket();
            dropped.setRuntimeEntityId(902L);
            dropped.setUniqueEntityId(902L);
            dropped.setPosition(Vector3f.from(4.5F, 65F, 4.5F));
            dropped.setItemInHand(bedrockItem("minecraft:compass", 3));
            acceptor.transport.get().sendToFrontend(dropped);
            JavaPacketReader added = new JavaPacketReader(readUntil(client, 0x01));
            int itemEntityId = added.readVarInt();

            TakeItemEntityPacket taken = new TakeItemEntityPacket();
            taken.setItemRuntimeEntityId(902L);
            taken.setRuntimeEntityId(42L);
            acceptor.transport.get().sendToFrontend(taken);

            JavaPacketReader pickup = new JavaPacketReader(readUntil(client, 0x7c));
            equal(itemEntityId, pickup.readVarInt(), "the stack that was taken");
            equal(1, pickup.readVarInt(), "flies to the player, who is entity one to their own client");
            equal(3, pickup.readVarInt(),
                    "and the whole stack goes, which is what the client shrinks it by");
            pickup.requireFullyRead();

            // A stack this side never drew names nothing, and drawing it flying to whoever happens
            // to hold that id would be worse than the silence.
            TakeItemEntityPacket unknown = new TakeItemEntityPacket();
            unknown.setItemRuntimeEntityId(4_242L);
            unknown.setRuntimeEntityId(42L);
            acceptor.transport.get().sendToFrontend(unknown);

            LevelSoundEventPacket click = new LevelSoundEventPacket();
            click.setSound(org.cloudburstmc.protocol.bedrock.data.SoundEvent.BUTTON_CLICK_ON);
            click.setPosition(Vector3f.ZERO);
            click.setIdentifier("");
            acceptor.transport.get().sendToFrontend(click);
            equal(0x75, new JavaPacketReader(client.read(FRAME_BYTES)).readVarInt(),
                    "the next thing the client is told is the sound behind the unknown pickup, so"
                            + " nothing was sent for the pickup itself");
        }
    }

    /** Which voice an entity has, and the four that borrow somebody else's. */
    private void mobVoices() throws Exception {
        equal("minecraft:entity.pig.hurt", JavaEntitySounds.of("minecraft:pig").orElseThrow().hurt(),
                "a mob is named by the rule rather than one line per mob");
        equal("minecraft:entity.pig.death",
                JavaEntitySounds.of("minecraft:pig").orElseThrow().death(), "and so is its last one");
        equal(BedrockSounds.HOSTILE, JavaEntitySounds.of("minecraft:zombie").orElseThrow().source(),
                "a monster is played through the hostile slider");
        equal(BedrockSounds.NEUTRAL, JavaEntitySounds.of("minecraft:cow").orElseThrow().source(),
                "and everything else through the neutral one");
        equal(BedrockSounds.PLAYERS, JavaEntitySounds.of("minecraft:player").orElseThrow().source(),
                "and another player through the player one");

        equal("minecraft:entity.spider.hurt",
                JavaEntitySounds.of("minecraft:cave_spider").orElseThrow().hurt(),
                "a cave spider is a Spider in the client, so it has a spider's voice and no file of"
                        + " its own");
        equal("minecraft:entity.cow.hurt",
                JavaEntitySounds.of("minecraft:mooshroom").orElseThrow().hurt(), "a mooshroom a cow's");
        equal("minecraft:entity.llama.hurt",
                JavaEntitySounds.of("minecraft:trader_llama").orElseThrow().hurt(),
                "a trader llama a llama's");
        equal("minecraft:entity.puffer_fish.hurt",
                JavaEntitySounds.of("minecraft:pufferfish").orElseThrow().hurt(),
                "and a pufferfish is merely spelt differently in the sound registry");
        equal(BedrockSounds.HOSTILE,
                JavaEntitySounds.of("minecraft:cave_spider").orElseThrow().source(),
                "a borrowed voice is still played through the borrower's own slider");

        check(JavaEntitySounds.of("minecraft:pig").orElseThrow().hurt() != null, "a pig has a voice");
        check(JavaEntitySounds.of("minecraft:item").isEmpty(),
                "a dropped stack has none, and a guessed name is a file the client does not have");
        check(JavaEntitySounds.of("minecraft:oak_boat").isEmpty(), "nor has a boat");
        check(JavaEntitySounds.of("minecraft:giant").isEmpty(),
                "and a giant is silent in a vanilla game too");
        check(JavaEntitySounds.of("elsewhere:pig").isEmpty(),
                "nothing outside the vanilla namespace can name a sound the client has");
        check(JavaEntitySounds.of(null).isEmpty(), "and nothing at all names nothing");
        check(JavaEntitySounds.of("minecraft:shulker_bullet").orElseThrow().death() == null,
                "a shulker bullet is destroyed rather than killed, and has no death sound");
    }

    /**
     * Hitting a mob, which nothing did until a survival player tried it.
     *
     * <p>A Java client names what it hit by the id this side handed out when it drew the thing, and
     * the backend knows only its own - so the whole of this is a lookup and one packet, and an id
     * that names nothing drawn has to be dropped rather than guessed at: a hit sent for a runtime id
     * this side invented would land on whatever the backend happens to have there.
     */
    private void hittingAMobReachesTheBackend() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            AddEntityPacket zombie = new AddEntityPacket();
            zombie.setRuntimeEntityId(777L);
            zombie.setUniqueEntityId(777L);
            zombie.setIdentifier("minecraft:zombie");
            zombie.setPosition(Vector3f.from(3.5F, 65F, 3.5F));
            zombie.setRotation(Vector2f.ZERO);
            zombie.setMotion(Vector3f.ZERO);
            acceptor.transport.get().sendToFrontend(zombie);

            JavaPacketReader drawn = new JavaPacketReader(readUntil(client, 0x01));
            int javaEntityId = drawn.readVarInt();

            client.send(attackEntity(javaEntityId), FRAME_BYTES);
            InventoryTransactionPacket hit = awaitPacket(
                    acceptor, InventoryTransactionPacket.class, "the hit reaches the backend");
            equal(InventoryTransactionType.ITEM_USE_ON_ENTITY, hit.getTransactionType(),
                    "a hit is a transaction against the entity");
            equal(BedrockItemActions.ENTITY_ATTACK, hit.getActionType(),
                    "of the kind the capture shows for a left click");
            equal(777L, hit.getRuntimeEntityId(),
                    "naming the backend's own id for the mob, not the one this side handed the"
                            + " client - a hit sent with the wrong one lands on whatever the backend"
                            + " happens to have there");

            // An id that was never drawn is refused rather than translated into some other entity.
            client.send(attackEntity(javaEntityId + 500), FRAME_BYTES);
            client.send(chatMessage("still here"), FRAME_BYTES);
            TextPacket after = awaitPacket(
                    acceptor, TextPacket.class, "the session survives an unknown entity");
            equal("still here", after.getMessage(), "and goes on relaying");
        }
    }

    /** Java's {@code attack}: who was hit, and nothing else. */
    private static byte[] attackEntity(int entityId) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(16);
        packet.writeVarInt(0x01).writeVarInt(entityId);
        return packet.toByteArray();
    }

    /**
     * One input tick per client tick, which is the clock the backend runs the player's physics on.
     *
     * <p>A backend that declares no authoritative movement mode <b>simulates</b> the player from
     * these, so their number is not a detail. This was sent from every movement packet as well as
     * from {@code tick_end}, and a Java client sends both in the same tick - so the backend was
     * handed forty a second where a real client sends twenty, and ran gravity and momentum at twice
     * real time. It disagreed about where the player was roughly once a second, and every
     * disagreement is a hard teleport that also interrupts whatever block was being broken.
     */
    private void oneInputTickPerClientTick() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // One tick of a client walking: a position, a rotation, and the tick_end that ends it.
            // A real client sends all three and reports one input tick.
            client.send(positionRotation(8.5, 64, 9.5, 0, 0, true), FRAME_BYTES);
            client.send(positionRotation(8.5, 64, 10.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the tick is reported");

            // And nothing else from that tick. Give the relay a moment to send anything it was
            // going to send, then look: a second input packet here is the backend being told the
            // player moved twice in one tick, which is what ran its simulation at double speed.
            Thread.sleep(300);
            int extra = 0;
            BedrockPacket seen;
            while ((seen = acceptor.connection.sent.poll()) != null) {
                if (seen instanceof PlayerAuthInputPacket) {
                    extra++;
                }
            }
            equal(0, extra,
                    "two movement packets and one tick_end are one input tick, not three - the"
                            + " backend runs the player's physics on the count of these");
        }
    }

    private void customForms() throws Exception {
        String json = """
                {"type":"custom_form","title":"Auction","submit":"List it","content":[
                {"type":"label","text":"Choose"},
                {"type":"input","text":"Price","placeholder":"100","default":"5"},
                {"type":"toggle","text":"Notify","default":true},
                {"type":"dropdown","text":"Days","options":["1","3","7"],"default":1},
                {"type":"step_slider","text":"Size","steps":["s","m"]},
                {"type":"slider","text":"Amount","min":1,"max":64,"step":1,"default":10},
                {"type":"slider","text":"Same","min":3,"max":3},
                {"type":"dropdown","text":"None","options":[]},
                {"type":"divider"}]}""";
        BedrockForms.CustomForm form = BedrockForms.readCustomForm(json).orElseThrow();
        equal("Auction", form.title(), "title");
        equal("List it", form.submit(), "submit button");
        equal("[null,\"5\",true,1,0,10,3,0,null]", form.answer(Map.of()), "untouched, everything keeps its default");
        equal("[null,\"a \\\"b\\\\\\u000a\",false,2,1,64,3,0,null]", form.answer(Map.of(
                "e1", "a \"b\\\n", "e2", (byte) 0, "e3", "2", "e4", "1", "e5", 64F)), "answers in form order");
        equal("[null,\"5\",true,1,0,64,3,0,null]", form.answer(Map.of(
                "e1", 7, "e3", "99", "e4", "-1", "e5", 1e30F, "e8", "x")), "nothing outside what was offered");
        equal("[null,\"5\",true,1,0,10,3,0,null]", form.answer(Map.of(
                "e3", "\u0663", "e5", Float.NaN)), "nor anything that is not a number");
        equal(BedrockForms.MAX_TEXT_CHARACTERS + 2,
                BedrockForms.readCustomForm("{\"type\":\"custom_form\",\"content\":[{\"type\":\"input\"}]}")
                        .orElseThrow().answer(Map.of("e0", "x".repeat(60_000))).length() - 2,
                "typed text is cut at what the field allows");
        check(BedrockForms.readCustomForm("{\"type\":\"form\",\"buttons\":[]}").isEmpty(), "a menu is not one");
    }

    /**
     * A Bedrock form, read the way the hub really writes one.
     *
     * <p>The first vector is the hub's own server selector, copied off the wire: its labels are
     * {@code rawtext} arrays rather than strings, its buttons are called {@code elements} and each
     * one names its own kind. A parser that only knew the older shape - a {@code buttons} array of
     * plain strings - would read this as a form with no choices in it and draw an empty menu.
     *
     * <p>The rest are the ways a form can be something this must not draw: a dialogue rather than a
     * menu, a form with nothing to choose from, and JSON written by whatever server the player
     * happens to be on.
     */
    private void bedrockFormMenus() throws Exception {
        String selector = "{" + quoted("content") + ":{" + quoted("rawtext") + ":[{"
                + quoted("text") + ":\"\u00a77Choose where you want to play!\"}]},"
                + quoted("elements") + ":[{" + quoted("image") + ":{" + quoted("data")
                + ":\"textures/items/dye_powder_orange\"," + quoted("type") + ":\"path\"},"
                + quoted("text") + ":{" + quoted("rawtext") + ":[{" + quoted("text")
                + ":\"\u00a76\u00a7lTNT Run\\n\u00a7f\u27a5 \u00a76Tap to Join!\"}]},"
                + quoted("type") + ":\"button\"},{" + quoted("text") + ":{" + quoted("rawtext")
                + ":[{" + quoted("text") + ":\"\u00a7c\u00a7lSurvival\"}]},"
                + quoted("type") + ":\"button\"}]," + quoted("title") + ":{" + quoted("rawtext")
                + ":[{" + quoted("text") + ":\"Server Selector\"}]}," + quoted("type")
                + ":\"form\"}";

        BedrockForms.Menu menu = BedrockForms.readMenu(selector).orElseThrow();
        equal("Server Selector", menu.title(),
                "the title is joined out of its rawtext pieces, not read as a string");
        check(menu.content().endsWith("Choose where you want to play!"),
                "and so is the line under it, which is where the form asks its question");
        equal(2, menu.buttons().size(), "both elements marked as buttons are choices");
        check(menu.buttons().get(0).contains("TNT Run"), "the first is the one the hub named first");
        check(menu.buttons().get(1).contains("Survival"), "and the second the second");
        equal(List.of("textures/items/dye_powder_orange", ""), menu.images(), "each with the picture it asks for");
        check(!BedrockForms.isModal(selector), "a list form is answered by index, not by yes or no");

        // A modal is two named buttons and its answer is a boolean, which is why the two kinds
        // cannot be answered the same way.
        String modal = "{" + quoted("type") + ":\"modal\"," + quoted("title") + ":\"Sure?\","
                + quoted("content") + ":\"Really leave?\"," + quoted("button1") + ":\"Yes\","
                + quoted("button2") + ":\"No\"}";
        BedrockForms.Menu confirm = BedrockForms.readMenu(modal).orElseThrow();
        equal(2, confirm.buttons().size(), "a modal has exactly two");
        equal("Yes", confirm.buttons().get(0), "named in order");
        check(BedrockForms.isModal(modal), "and it is answered by which of the two");

        // Everything this must refuse to draw rather than guess at.
        check(BedrockForms.readMenu("{" + quoted("type") + ":\"custom_form\"}").isEmpty(),
                "a dialogue of text fields and sliders is not a menu");
        check(BedrockForms.readMenu("{" + quoted("type") + ":\"form\"," + quoted("elements")
                        + ":[]}").isEmpty(),
                "and neither is a form with nothing to choose from");
        check(BedrockForms.readMenu("not json at all").isEmpty(), "nor is text that is not JSON");
        check(BedrockForms.readMenu("{" + quoted("type") + ":\"form\"").isEmpty(),
                "nor JSON that stops in the middle");
        check(BedrockForms.readMenu(null).isEmpty(), "nor nothing at all");

        // Written by whatever server the player is on, so it is bounded before it is believed.
        StringBuilder deep = new StringBuilder();
        for (int level = 0; level < 128; level++) {
            deep.append("[");
        }
        check(BedrockForms.readMenu(deep.toString()).isEmpty(),
                "a form nested past its bound is refused rather than followed down");
    }

    /** A JSON name, written out here so the vectors read as the JSON they are. */
    private static String quoted(String name) {
        return "\"" + name + "\"";
    }

    /**
     * One {@code container_click}, written the way a real client writes it.
     *
     * <p>The changed slots and the carried stack are not decoration: a Java client runs the menu's
     * own rules locally and puts the <em>result</em> in the packet, and that result is the whole
     * input to the translation. A click with no changed slots is a click that moved nothing.
     *
     * @param changed each entry {@code {slot, itemId, count}}; a count of zero is an emptied slot
     * @param carried {@code {itemId, count}} for what ends up on the cursor, or null for nothing
     */
    private static byte[] containerClick(
            int containerId,
            int slot,
            int button,
            Java776Packets.ContainerClickKind kind,
            int[][] changed,
            int[] carried
    ) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(64);
        packet.writeVarInt(0x12)
                .writeVarInt(containerId)
                .writeVarInt(1)
                .writeShort(slot)
                .writeByte(button)
                .writeVarInt(kind.ordinal())
                .writeVarInt(changed.length);
        for (int[] entry : changed) {
            packet.writeShort(entry[0]);
            writeHashedStack(packet, entry[1], entry[2]);
        }
        writeHashedStack(packet, carried == null ? 0 : carried[0], carried == null ? 0 : carried[1]);
        return packet.toByteArray();
    }

    /** A hashed stack with no components on it, which is every stack these vectors use. */
    private static void writeHashedStack(JavaPacketWriter packet, int itemId, int count)
            throws Exception {
        if (count <= 0) {
            packet.writeBoolean(false);
            return;
        }
        packet.writeBoolean(true).writeVarInt(itemId).writeVarInt(count).writeVarInt(0).writeVarInt(0);
    }

    /** A plain left click that picks one stack up onto the cursor. */
    private static byte[] pickUp(int slot, int itemId, int count) throws Exception {
        return containerClick(0, slot, 0, Java776Packets.ContainerClickKind.PICKUP,
                new int[][] {{slot, itemId, 0}}, new int[] {itemId, count});
    }

    /** Java's {@code player_action}: the action first, then the block it is not about, then a face. */
    private static byte[] dropHeldItem() throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(32);
        packet.writeVarInt(0x29)
                .writeVarInt(Java776Packets.PlayerActionType.DROP_ITEM.ordinal())
                .writeLong(0)
                .writeByte(0)
                .writeVarInt(1);
        return packet.toByteArray();
    }

    private static byte[] setCarriedItem(int slot) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(16);
        packet.writeVarInt(0x35).writeShort(slot);
        return packet.toByteArray();
    }

    /** One Java {@code player_position}, which is how everything the backend decides reaches it. */
    private record Reposition(
            int teleportId,
            double x,
            double y,
            double z,
            double deltaX,
            double deltaY,
            double deltaZ,
            float yaw,
            float pitch,
            int relativeFlags
    ) {
    }

    /**
     * The next reposition, past any chunk centre that moved with the player.
     *
     * <p>A reposition that crosses a chunk boundary is followed by {@code set_chunk_cache_center},
     * because a Java client discards every column that arrives outside the square that names. It is
     * skipped here rather than asserted, and asserted on its own in
     * {@code the client chunk centre follows the player}.
     */
    private static Reposition readReposition(Client client) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(client.read(FRAME_BYTES));
        int packetId = reader.readVarInt();
        while (packetId == 0x5e) {
            reader = new JavaPacketReader(client.read(FRAME_BYTES));
            packetId = reader.readVarInt();
        }
        equal(0x48, packetId, "player position id");
        Reposition reposition = new Reposition(
                reader.readVarInt(),
                reader.readDouble(),
                reader.readDouble(),
                reader.readDouble(),
                reader.readDouble(),
                reader.readDouble(),
                reader.readDouble(),
                reader.readFloat(),
                reader.readFloat(),
                reader.readInt());
        reader.requireFullyRead();
        return reposition;
    }

    /**
     * A correction naming the tick it is answering about.
     *
     * <p>The tick is the whole point of the packet: the backend answers about a tick that is already
     * seconds old, and the disagreement is what it says about <em>that</em> tick against what was
     * reported for it. A correction naming a tick this side no longer remembers cannot be measured
     * at all and is refused rather than measured against now.
     */
    private static CorrectPlayerMovePredictionPacket correction(float x, float y, float z, long tick) {
        return correction(x, y, z, tick, Vector3f.ZERO);
    }

    /** The same, carrying the backend's own velocity for the player, which is what scales the bound. */
    private static CorrectPlayerMovePredictionPacket correction(
            float x, float y, float z, long tick, Vector3f delta) {
        CorrectPlayerMovePredictionPacket packet = new CorrectPlayerMovePredictionPacket();
        packet.setPredictionType(PredictionType.PLAYER);
        packet.setPosition(Vector3f.from(x, y, z));
        packet.setDelta(delta);
        packet.setOnGround(true);
        packet.setTick(tick);
        return packet;
    }

    /**
     * When the backend says how fast it has the player going, that is what the bound is scaled by -
     * and a client claiming to be faster gets a tighter bound rather than a looser one.
     *
     * <p>Measured against Meteor's speed module before this: a claimed 0.90 blocks a tick bought a
     * 4.7-block tolerance, and seventeen corrections in one five-second window were all absorbed by
     * it. The backend went on disagreeing throughout - that is what those seventeen *are* - so
     * nothing was bypassed; what the claim bought was the cheat looking like it worked on the
     * cheat's own screen. Here the client claims a forty-block tick and the backend answers with a
     * velocity of almost nothing, and the correction lands.
     */
    private void theBackendsOwnSpeedScalesTheBound() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            client.send(positionRotation(8.5, 64, 8.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the standing tick");

            // Forty blocks in one tick. Scaled by the client's own claim that would be a bound of
            // five blocks even after the ceiling, and this correction would stand.
            client.send(positionRotation(8.5, 64, -31.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the leaping tick");

            // The backend's own answer: three blocks out, and it has the player barely moving.
            acceptor.transport.get().sendToFrontend(
                    correction(8.5F, 65.62F, -34.5F, 2L, Vector3f.from(0F, -0.0784F, 0F)));
            Reposition pulled = readReposition(client);
            check(Math.abs(pulled.z() + 34.5) < 1e-3,
                    "the backend's own speed sets the bound, so claiming to be fast does not widen it");
        }
    }

    /**
     * A backend that hands over a whole view at once must not produce a request per column at once.
     *
     * <p>The host's direct frontend admits a bounded number of packets in flight towards the backend
     * and closes the connection when that is exceeded, which is exactly how a live session died a
     * few seconds after the player joined.
     */
    private void subChunkRequestBurst() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");

            int columns = 400;
            for (int index = 0; index < columns; index++) {
                LevelChunkPacket chunk = new LevelChunkPacket();
                chunk.setChunkX(index % 20);
                chunk.setChunkZ(index / 20);
                chunk.setRequestSubChunks(true);
                chunk.setData(Unpooled.buffer(0));
                acceptor.transport.get().sendToFrontend(chunk);
            }

            // Nothing answers them, so nothing frees a slot: whatever arrives is the whole of what
            // this will ever have in flight at once.
            int requests = 0;
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1500);
            while (System.nanoTime() < deadline) {
                BedrockPacket packet = acceptor.connection.sent.poll(200, TimeUnit.MILLISECONDS);
                if (packet instanceof SubChunkRequestPacket) {
                    requests++;
                }
            }
            check(requests > 0, "the columns were asked for at all");
            check(requests <= 64, "and never more than the in-flight bound at once, not " + requests);
            check(requests < columns, "so a whole view is not one burst");
        }
    }

    private static <T extends BedrockPacket> T awaitPacket(
            RecordingAcceptor acceptor,
            Class<T> type,
            String detail
    ) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            BedrockPacket packet = acceptor.connection.sent.poll(250, TimeUnit.MILLISECONDS);
            if (type.isInstance(packet)) {
                return type.cast(packet);
            }
        }
        throw new AssertionError("timed out waiting for " + detail);
    }

    /**
     * Everything the backend was sent for a while, rather than the first of one kind.
     *
     * <p>{@link #awaitPacket} answers "did this arrive"; some faults are the opposite question -
     * this exists for "and nothing else did", which is what a handshake answered twice looks like.
     */
    private static List<BedrockPacket> drain(RecordingAcceptor acceptor, long millis)
            throws Exception {
        List<BedrockPacket> seen = new java.util.ArrayList<>();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
        while (System.nanoTime() < deadline) {
            BedrockPacket packet = acceptor.connection.sent.poll(50, TimeUnit.MILLISECONDS);
            if (packet != null) {
                seen.add(packet);
            }
        }
        return seen;
    }

    private static byte[] tickEnd() throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(8);
        packet.writeVarInt(0x0d);
        return packet.toByteArray();
    }

    private static byte[] teleportConfirm(int teleportId) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(16);
        packet.writeVarInt(0x00).writeVarInt(teleportId);
        return packet.toByteArray();
    }

    private static byte[] positionRotation(
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            boolean onGround
    ) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(64);
        packet.writeVarInt(0x1f)
                .writeDouble(x)
                .writeDouble(y)
                .writeDouble(z)
                .writeFloat(yaw)
                .writeFloat(pitch)
                .writeByte(onGround ? 1 : 0);
        return packet.toByteArray();
    }

    private static byte[] chatMessage(String message) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(512);
        packet.writeVarInt(0x09)
                .writeString(message, 256)
                .writeLong(0)
                .writeLong(0)
                .writeBoolean(false)
                .writeVarInt(0)
                .writeBytes(new byte[3])
                .writeByte(0);
        return packet.toByteArray();
    }

    private static SessionVerifier canonicalVerifier() {
        AuthenticatedProfile canonical = new AuthenticatedProfile(
                UUID.fromString("01234567-89ab-cdef-0123-456789abcdef"),
                "Canonical_1",
                List.of()
        );
        return request -> canonical;
    }

    /** Drives one client through login and configuration up to the clientbound Finish Configuration. */
    private static void completeAuthenticatedConfiguration(Client client, int port) throws Exception {
        client.send(handshake(776, port, 2), PRE_AUTH_FRAME_BYTES);
        client.send(loginStart("canonical_1", UUID.randomUUID()), PRE_AUTH_FRAME_BYTES);
        client.completeEncryptionHandshake();

        JavaPacketReader compression = new JavaPacketReader(client.read(PRE_AUTH_FRAME_BYTES));
        equal(3, compression.readVarInt(), "set compression id");
        client.enableCompression(compression.readVarInt());

        JavaPacketReader success = new JavaPacketReader(client.read(FRAME_BYTES));
        equal(2, success.readVarInt(), "login success id");
        client.send(new byte[] {3}, FRAME_BYTES);

        assertBrandMessage(client.read(FRAME_BYTES));
        assertKnownPackOffer(client.read(FRAME_BYTES));
        client.send(clientSettings("en_US"), FRAME_BYTES);
        client.send(selectedCorePack(), FRAME_BYTES);
        assertFeatureOffer(client.read(FRAME_BYTES));
        assertRegistryCatalog(client);
        assertFinishConfiguration(client.read(FRAME_BYTES));
    }

    private static JavaTcpListener listener(RecordingAcceptor acceptor, SessionVerifier verifier)
            throws Exception {
        return listener(acceptor, verifier, Duration.ofSeconds(5), 4, false);
    }

    private static JavaTcpListener listener(
            RecordingAcceptor acceptor,
            SessionVerifier verifier,
            Duration handshakeTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) throws Exception {
        return listener(
                acceptor,
                verifier,
                handshakeTimeout,
                Duration.ofSeconds(5),
                maximumConnectionsPerAddress,
                verifyClientIp
        );
    }

    private static JavaTcpListener listener(
            RecordingAcceptor acceptor,
            SessionVerifier verifier,
            Duration handshakeTimeout,
            Duration loginTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) throws Exception {
        return listener(
                acceptor,
                verifier,
                handshakeTimeout,
                loginTimeout,
                Duration.ofSeconds(5),
                maximumConnectionsPerAddress,
                verifyClientIp
        );
    }

    private static JavaTcpListener listener(
            RecordingAcceptor acceptor,
            SessionVerifier verifier,
            Duration handshakeTimeout,
            Duration loginTimeout,
            Duration configurationTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) throws Exception {
        int port = unusedPort();
        acceptor.port.set(port);
        EndlinkJavaConfig config = testConfig(
                port,
                "Standalone test",
                handshakeTimeout,
                loginTimeout,
                configurationTimeout,
                maximumConnectionsPerAddress,
                verifyClientIp
        );
        KeyPair keyPair = JavaOnlineCrypto.generateRsaKeyPair();
        JavaTcpListener listener = new JavaTcpListener(
                config,
                acceptor,
                keyPair,
                verifier,
                ignored -> { }
        );
        listener.start();
        return listener;
    }

    private static EndlinkJavaConfig testConfig(
            int port,
            String description,
            Duration handshakeTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) {
        return testConfig(
                port,
                description,
                handshakeTimeout,
                Duration.ofSeconds(5),
                maximumConnectionsPerAddress,
                verifyClientIp
        );
    }

    private static EndlinkJavaConfig testConfig(
            int port,
            String description,
            Duration handshakeTimeout,
            Duration loginTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) {
        return testConfig(
                port,
                description,
                handshakeTimeout,
                loginTimeout,
                Duration.ofSeconds(5),
                maximumConnectionsPerAddress,
                verifyClientIp
        );
    }

    private static EndlinkJavaConfig testConfig(
            int port,
            String description,
            Duration handshakeTimeout,
            Duration loginTimeout,
            Duration configurationTimeout,
            int maximumConnectionsPerAddress,
            boolean verifyClientIp
    ) {
        return new EndlinkJavaConfig(
                "127.0.0.1",
                port,
                8,
                maximumConnectionsPerAddress,
                description,
                256,
                handshakeTimeout,
                loginTimeout,
                configurationTimeout,
                verifyClientIp,
                120,
                32,
                12,
                3,
                Duration.ofSeconds(30),
                // Nothing is served in a test: the pack server has its own, and a listener test
                // must not open a second socket it did not ask for.
                0,
                "",
                "",
                false,
                "",
                "",
                false,
                8,
                false,
                "closed"
        );
    }

    private static Socket rawClient(InetSocketAddress address) throws IOException {
        return rawClient(address, 1);
    }

    private static Socket rawClient(InetSocketAddress address, int host) throws IOException {
        Socket socket = new Socket();
        socket.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[] {127, 0, 0, (byte) host}), 0));
        socket.connect(address, 5_000);
        socket.setSoTimeout(3_000);
        socket.setTcpNoDelay(true);
        return socket;
    }

    private static void assertSocketClosed(Socket socket, String detail) throws Exception {
        try {
            equal(-1, socket.getInputStream().read(), detail);
        } catch (SocketTimeoutException exception) {
            throw new AssertionError(detail + "; socket remained open", exception);
        } catch (IOException expected) {
            // A reset is also a valid hard-close outcome when unread hostile input remains queued.
        }
    }

    private static int unusedPort() throws IOException {
        InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
        try (ServerSocket socket = new ServerSocket(0, 1, loopback)) {
            return socket.getLocalPort();
        }
    }

    private static byte[] handshake(int protocol, int port, int intent) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(128);
        packet.writeVarInt(0)
                .writeVarInt(protocol)
                .writeString("localhost", 255)
                .writeShort(port)
                .writeVarInt(intent);
        return packet.toByteArray();
    }

    private static byte[] loginStart(String name, UUID claimedId) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(64);
        packet.writeVarInt(0).writeString(name, 16).writeUuid(claimedId);
        return packet.toByteArray();
    }

    private static byte[] clientSettings(String locale) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(128);
        packet.writeVarInt(0)
                .writeString(locale, 32)
                .writeByte(12)
                .writeVarInt(0)
                .writeBoolean(true)
                .writeByte(0x7f)
                .writeVarInt(1)
                .writeBoolean(false)
                .writeBoolean(true)
                .writeVarInt(2);
        return packet.toByteArray();
    }

    private static byte[] selectedCorePack() throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(128);
        packet.writeVarInt(7)
                .writeVarInt(1)
                .writeString("minecraft", 128)
                .writeString("core", 128)
                .writeString("26.2", 128);
        return packet.toByteArray();
    }

    private static void assertKnownPackOffer(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x0e, reader.readVarInt(), "known-pack offer id");
        equal(1, reader.readVarInt(), "known-pack count");
        equal("minecraft", reader.readString(128), "known-pack namespace");
        equal("core", reader.readString(128), "known-pack id");
        equal("26.2", reader.readString(128), "known-pack version");
        reader.requireFullyRead();
    }

    private static void assertBrandMessage(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x01, reader.readVarInt(), "configuration plugin message id");
        equal(Java776ClientboundEncoder.BRAND_CHANNEL, reader.readString(256), "brand channel");
        JavaPacketReader payload = new JavaPacketReader(reader.readRemaining());
        equal(Java776ClientboundEncoder.BRAND, payload.readString(128), "advertised brand");
        payload.requireFullyRead();
    }

    /** Reads the 27 Registry Data packets and the Tags packet the generated catalog produces. */
    private static void assertRegistryCatalog(Client client) throws Exception {
        int registries = 0;
        while (true) {
            byte[] packet = client.read(FRAME_BYTES);
            JavaPacketReader reader = new JavaPacketReader(packet);
            int packetId = reader.readVarInt();
            if (packetId == 0x0d) {
                // Tags are mandatory in practice: without them a client cannot parse the dimension
                // type, whose infiniburn field is a block tag.
                int taggedRegistries = reader.readVarInt();
                check(taggedRegistries > 0, "at least one tag group is offered");
                boolean sawBlockTags = false;
                for (int group = 0; group < taggedRegistries; group++) {
                    String registryId = reader.readString(256);
                    sawBlockTags |= registryId.equals("minecraft:block");
                    int tagCount = reader.readVarInt();
                    check(tagCount > 0, registryId + " carries at least one tag");
                    for (int tag = 0; tag < tagCount; tag++) {
                        reader.readString(256);
                        int entries = reader.readVarInt();
                        for (int entry = 0; entry < entries; entry++) {
                            check(reader.readVarInt() >= 0, "tag entries are non-negative ids");
                        }
                    }
                }
                check(sawBlockTags, "block tags are offered");
                reader.requireFullyRead();
                break;
            }
            equal(0x07, packetId, "registry data id");
            String registryId = reader.readString(256);
            int entries = reader.readVarInt();
            check(entries > 0, registryId + " carries at least one entry");
            for (int index = 0; index < entries; index++) {
                reader.readString(256);
                check(!reader.readBoolean(), "every entry is sent with data-present=false");
            }
            reader.requireFullyRead();
            registries++;
        }
        equal(27, registries, "every declared dynamic registry is offered");
    }

    /** The facts asserted about one join sequence. */
    private static final class JoinSequence {
        private int entityId;
        private double spawnY;
        private int teleportId;
    }

    /**
     * Reads Join Game through the spawn teleport, asserting the reference-compatible order in
     * PLAY-027. Terrain is not part of this sequence any more: it arrives from the backend.
     */
    private static JoinSequence readJoinSequence(Client client) throws Exception {
        return readJoinSequence(client, Java776Packets.GAME_MODE_SURVIVAL);
    }

    private static JoinSequence readJoinSequence(Client client, int gameMode) throws Exception {
        JoinSequence sequence = new JoinSequence();
        JavaPacketReader join = new JavaPacketReader(client.read(FRAME_BYTES));
        equal(0x31, join.readVarInt(), "join game id");
        sequence.entityId = join.readInt();
        check(!join.readBoolean(), "not hardcore");
        // Every world, not only the one being joined: a hub sends a player to a game by changing
        // dimension, and a Java client refuses to respawn into a world Join Game never declared.
        equal(3, join.readVarInt(), "every world is declared");
        equal("minecraft:overworld", join.readString(256), "the overworld first");
        equal("minecraft:the_nether", join.readString(256), "then the nether");
        equal("minecraft:the_end", join.readString(256), "then the end");
        join.readVarInt();                                    // max players
        join.readVarInt();                                    // view distance
        join.readVarInt();                                    // simulation distance
        join.readBoolean();                                   // reduced debug
        join.readBoolean();                                   // respawn screen
        join.readBoolean();                                   // limited crafting
        join.readVarInt();                                    // dimension type id
        equal("minecraft:overworld", join.readString(256), "spawn world");
        join.readLong();                                      // hashed seed
        equal(gameMode, (int) join.readByte(), "the mode the backend put the player in");
        equal(-1, (int) join.readByte(), "no previous game mode");
        join.readBoolean();                                   // debug
        join.readBoolean();                                   // flat
        check(!join.readBoolean(), "no death location");
        join.readVarInt();                                    // portal cooldown
        join.readVarInt();                                    // sea level
        check(join.readBoolean(), "online mode is always true");
        check(!join.readBoolean(), "secure chat enforcement stays off");
        join.requireFullyRead();

        expectPacketId(client, 0x0a, "difficulty");
        expectPacketId(client, 0x5f, "view distance");
        expectPacketId(client, 0x6f, "simulation distance");
        expectPacketId(client, 0x5e, "view position");

        JavaPacketReader position = new JavaPacketReader(client.read(FRAME_BYTES));
        equal(0x48, position.readVarInt(), "position and look id");
        sequence.teleportId = position.readVarInt();
        position.readDouble();
        sequence.spawnY = position.readDouble();
        position.readDouble();
        for (int index = 0; index < 3; index++) {
            equal(0D, position.readDouble(), "spawn teleport has zero delta");
        }
        position.readFloat();
        position.readFloat();
        equal(0, position.readInt(), "spawn teleport is absolute");
        position.requireFullyRead();

        JavaPacketReader skin = new JavaPacketReader(client.read(FRAME_BYTES));
        equal(0x63, skin.readVarInt(), "the player's own skin layers follow");
        equal(sequence.entityId, skin.readVarInt(), "for the player themselves");
        equal(16, skin.readByte() & 0xFF, "at the index Avatar keeps them in");
        equal(0, skin.readVarInt(), "as a byte");
        equal(0x7f, skin.readByte() & 0xFF, "the layers the client said it shows");
        equal(0xFF, skin.readByte() & 0xFF, "and nothing else");
        skin.requireFullyRead();
        return sequence;
    }

    /** The backend Start Game a direct frontend has to see before it can send Join Game. */
    private static void sendBackendStartGame(RecordingAcceptor acceptor, long runtimeEntityId)
            throws Exception {
        sendBackendStartGame(acceptor, runtimeEntityId, null, 0L);
    }

    /**
     * The same, from a backend that says what mode the player is in and names them by a unique id.
     *
     * <p>Both matter and neither is the runtime id: the mode is what a hub in adventure mode states
     * once and never again, and the unique id is what its abilities packets are addressed to.
     */
    private static void sendBackendStartGame(
            RecordingAcceptor acceptor, long runtimeEntityId, GameType gameType, long uniqueEntityId)
            throws Exception {
        StartGamePacket start = new StartGamePacket();
        start.setUniqueEntityId(uniqueEntityId);
        start.setPlayerGameType(gameType);
        start.setRuntimeEntityId(runtimeEntityId);
        start.setDimensionId(0);
        start.setBlockNetworkIdsHashed(false);
        start.setPlayerPosition(org.cloudburstmc.math.vector.Vector3f.from(8.5F, 65.62F, 8.5F));
        start.setRotation(org.cloudburstmc.math.vector.Vector2f.ZERO);
        acceptor.transport.get().sendToFrontend(start);
    }

    private static void expectPacketId(Client client, int expected, String detail) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(client.read(FRAME_BYTES));
        equal(expected, reader.readVarInt(), detail + " id");
    }

    private static void assertFinishConfiguration(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x03, reader.readVarInt(), "clientbound finish configuration id");
        reader.requireFullyRead();
    }

    private static void assertFeatureOffer(byte[] packet) throws Exception {
        JavaPacketReader reader = new JavaPacketReader(packet);
        equal(0x0c, reader.readVarInt(), "feature offer id");
        equal(1, reader.readVarInt(), "feature count");
        equal(Java776ClientboundEncoder.VANILLA_FEATURE, reader.readString(128), "vanilla feature");
        reader.requireFullyRead();
    }

    /**
     * The visible text of an NBT chat component, styled parts and all.
     *
     * <p>Chat is no longer one flat literal: a message that carries section codes or a speaker's
     * name arrives as a component with an {@code extra} chain, and reading only the root would
     * report the first fragment as the whole message.
     */
    private static String readNbtText(byte[] data) throws Exception {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(data))) {
            // A component with no style and nothing after it is written as a bare string, which is
            // what the game itself writes; anything richer is the compound.
            int root = input.readUnsignedByte();
            if (root == 8) {
                String text = input.readUTF();
                equal(0, input.available(), "NBT trailing bytes");
                return text;
            }
            equal(10, root, "NBT root compound");
            StringBuilder text = new StringBuilder();
            readNbtComponent(input, text);
            equal(0, input.available(), "NBT trailing bytes");
            return text.toString();
        }
    }

    private static void readNbtComponent(DataInputStream input, StringBuilder text) throws Exception {
        while (true) {
            int tag = input.readUnsignedByte();
            if (tag == 0) {
                return;
            }
            String name = input.readUTF();
            switch (tag) {
                case 1 -> input.readUnsignedByte();
                case 8 -> {
                    String value = input.readUTF();
                    if ("text".equals(name) || "translate".equals(name)) {
                        text.append(value);
                    }
                }
                case 9 -> {
                    equal(10, input.readUnsignedByte(), "NBT list of compounds");
                    int count = input.readInt();
                    for (int index = 0; index < count; index++) {
                        readNbtComponent(input, text);
                    }
                }
                default -> throw new AssertionError("unexpected NBT tag " + tag + " for " + name);
            }
        }
    }

    private void ridingAndEntityLinks() throws Exception {
        BedrockEntityLinks links = new BedrockEntityLinks();
        check(links.apply(link(10, 1, EntityLinkData.Type.PASSENGER)).equals(List.of(10L)), "mount");
        links.apply(link(10, 2, EntityLinkData.Type.RIDER));
        check(links.passengers(10).equals(List.of(2L, 1L)), "the rider takes the first seat");
        links.apply(link(10, 2, EntityLinkData.Type.REMOVE));
        check(links.passengers(10).equals(List.of(1L)), "dismount");
        check(links.apply(link(11, 1, EntityLinkData.Type.RIDER)).equals(List.of(10L, 11L)),
                "changing mounts leaves the old one");
        links.remove(11);
        check(links.vehicleOf(1) == BedrockEntityLinks.NO_ENTITY, "a removed mount drops its rider");

        EntityDataMap boat = new EntityDataMap();
        boat.putType(EntityDataTypes.VARIANT, 7);
        check("minecraft:bamboo_raft".equals(BedrockVehicles.javaBoat("minecraft:boat", boat)), "raft");
        check("minecraft:oak_chest_boat".equals(
                BedrockVehicles.javaBoat("minecraft:chest_boat", new EntityDataMap())), "chest boat");
        check(BedrockVehicles.javaBoat("minecraft:pig", boat) == null, "not a boat");
        check(BedrockVehicles.babyIndex("minecraft:piglin") == 17
                && BedrockVehicles.babyIndex("minecraft:cow") == 16
                && BedrockVehicles.babyIndex("minecraft:skeleton") == -1, "baby fields");
        check(!BedrockVehicles.isLiving("minecraft:minecart")
                && !BedrockVehicles.isLiving("minecraft:oak_boat"), "no attributes on vehicles");

        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(2_097_152);
        BedrockEntityTracker entities = new BedrockEntityTracker(1);
        BedrockEntityTracker.Tracked drawn = entities.spawn(
                20, 200, UUID.randomUUID(), 5, 64, 5, 0F, 0F, 0F, 1, "minecraft:oak_boat");
        List<byte[]> written = new java.util.ArrayList<>();
        List<BedrockPacket> toBackend = new java.util.ArrayList<>();
        BedrockRiding riding = new BedrockRiding(new Object(), entities, encoder, 1, () -> 100L,
                () -> true, written::add, toBackend::add, line -> { });
        check(riding.link(List.of(link(200, 100, EntityLinkData.Type.RIDER))), "the player mounted");
        check(written.size() == 1 && Arrays.equals(written.get(0),
                encoder.setPassengers(drawn.entityId(), new int[] {1})), "set_passengers");
        PlayerAuthInputPacket idle = new PlayerAuthInputPacket();
        riding.decorate(idle);
        check(idle.getInputData().isEmpty(), "a passenger predicts no vehicle");
        riding.drive(6, 64, 5, 90F, 0F, false);
        riding.paddle(true, false);
        PlayerAuthInputPacket input = new PlayerAuthInputPacket();
        input.setMotion(org.cloudburstmc.math.vector.Vector2f.ZERO);
        input.setTick(7);
        riding.decorate(input);
        check(input.getPredictedVehicle() == 200
                && input.getInputData().contains(PlayerAuthInputData.IN_CLIENT_PREDICTED_IN_VEHICLE)
                && input.getInputData().contains(PlayerAuthInputData.PADDLE_LEFT)
                && !input.getInputData().contains(PlayerAuthInputData.PADDLE_RIGHT)
                && input.getVehicleRotation().getY() == 180F
                && input.getPosition().equals(Vector3f.from(6, 64.375F, 5)), "the driven boat");
        written.clear();
        CorrectPlayerMovePredictionPacket correction = new CorrectPlayerMovePredictionPacket();
        correction.setPosition(Vector3f.from(8, 64.375F, 5));
        correction.setTick(7);
        correction.setVehicleRotation(org.cloudburstmc.math.vector.Vector2f.from(0, 200));
        riding.correct(correction);
        check(written.size() == 1 && riding.seat()[0] == 8, "a boat with no way on it yet is put there");
        written.clear();
        for (int tick = 8; tick < 10; tick++) {
            riding.drive(8 + (tick - 8) * 0.25, 64, 5, 90F, 0F, false);
            input = new PlayerAuthInputPacket();
            input.setMotion(org.cloudburstmc.math.vector.Vector2f.from(0, 1));
            input.setTick(tick);
            riding.decorate(input);
        }
        correction.setTick(9);
        correction.setPosition(Vector3f.from(9.25F, 64.375F, 5));
        riding.correct(correction);
        check(written.size() == 1 && Arrays.equals(written.get(0),
                encoder.entityMotion(drawn.entityId(), 0.3, 0, 0)) && riding.seat()[0] == 8.25,
                "a moving boat is pushed along rather than put back");
        input = new PlayerAuthInputPacket();
        input.setMotion(org.cloudburstmc.math.vector.Vector2f.from(0, 1));
        input.setTick(10);
        riding.decorate(input);
        check(input.getInputData().contains(PlayerAuthInputData.UP_LEFT) && input.getMotion().getX() > 0,
                "and the backend's boat is steered back to this one's heading");
        drawn.setBackendIdentifier("minecraft:boat");
        riding.space((x, y, z) -> y < 66 || x > 9);
        riding.sneak(true);
        check(((InteractPacket) toBackend.get(0)).getMousePosition().distance(
                Vector3f.from(riding.seat()[0] + 1.3, riding.seat()[1] + 0.01 + 1.62, 5)) < 0.01,
                "under a ceiling the player gets out beside the boat");
        toBackend.clear();
        riding.sneak(false);
        riding.space((x, y, z) -> true);
        riding.sneak(true);
        check(((InteractPacket) toBackend.get(0)).getMousePosition().distance(
                Vector3f.from(riding.seat()[0], riding.seat()[1] + 0.7 + 1.62, 5)) < 0.01,
                "the backend is told where the player's eyes end up");
        riding.drive(8.5, 64, 5, 90F, 0F, false);
        input = new PlayerAuthInputPacket();
        riding.decorate(input);
        check(!input.getInputData().contains(PlayerAuthInputData.IN_CLIENT_PREDICTED_IN_VEHICLE),
                "who is getting out drives no more");
        check(toBackend.size() == 1
                && ((InteractPacket) toBackend.get(0)).getAction() == InteractPacket.Action.LEAVE_VEHICLE,
                "sneaking leaves the boat");
        check(riding.link(List.of(link(200, 100, EntityLinkData.Type.REMOVE))) && !riding.mounted(),
                "dismounted");
        check(riding.takeExit()[1] > 64.5 && riding.takeExit() == null, "on top of the boat, once");
        riding.link(List.of(link(200, 100, EntityLinkData.Type.RIDER)));
        riding.sneak(false);
        riding.sneak(true);
        riding.clear();
        check(riding.takeExit() == null && !riding.mounted(), "a server switch forgets the way out");

        org.endstone.endlinkjava.protocol.latest.Java776Facts facts =
                org.endstone.endlinkjava.protocol.latest.Java776Facts.load();
        for (int variant = 0; variant < 10; variant++) {
            EntityDataMap wood = new EntityDataMap();
            wood.putType(EntityDataTypes.VARIANT, variant);
            for (String kind : List.of("minecraft:boat", "minecraft:chest_boat")) {
                check(facts.entityTypeId(BedrockVehicles.javaBoat(kind, wood)).isPresent(),
                        "boat " + kind + " " + variant);
            }
        }

        Java776ServerboundDecoder decoder = new Java776ServerboundDecoder();
        java.nio.ByteBuffer move = java.nio.ByteBuffer.allocate(34);
        move.put((byte) 0x22).putDouble(1.5).putDouble(64).putDouble(-3)
                .putFloat(90F).putFloat(5F).put((byte) 1);
        check(decoder.decode(JavaConnectionPhase.PLAY, move.array()).packet()
                .equals(new Java776Packets.MoveVehicle(1.5, 64, -3, 90F, 5F, true)), "move_vehicle");
        byte[] paddle = {0x23, 1, 0};
        check(decoder.decode(JavaConnectionPhase.PLAY, paddle).packet()
                .equals(new Java776Packets.PaddleBoat(true, false)), "paddle_boat");
    }

    private static EntityLinkData link(long vehicle, long rider, EntityLinkData.Type type) {
        return new EntityLinkData(vehicle, rider, type, true, false, 0F);
    }

    private void test(String name, ThrowingRunnable operation) throws Exception {
        String only = System.getenv("VEA_ONLY");
        if (only != null && !name.contains(only)) {
            return;
        }
        try {
            operation.run();
            passed++;
        } catch (Throwable failure) {
            throw new AssertionError("Test failed: " + name, failure);
        }
    }

    private static void deleteTree(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static void expectThrows(
            Class<? extends Throwable> expected,
            ThrowingRunnable operation,
            String detail
    ) throws Exception {
        try {
            operation.run();
        } catch (Throwable failure) {
            if (expected.isInstance(failure)) {
                return;
            }
            throw new AssertionError(detail + "; caught " + failure, failure);
        }
        throw new AssertionError(detail + "; expected " + expected.getSimpleName());
    }

    /**
     * A boss bar across its whole life, and the one number the two editions disagree about.
     *
     * <p>Bedrock has eight bar colours where Java has seven - a rebecca purple between purple and
     * white - so its white is 7 where Java's is 6. Both were read out of BDS's own
     * {@code BossBarColor}. Passed through unchanged, a white bar names a colour Java has no entry
     * for and the client cannot decode the packet at all.
     */
    /**
     * Every Bedrock game mode, as the Java mode it has to become.
     *
     * <p>The numbering agrees for the first three and diverges after them: Bedrock's spectator is 6
     * where Java's is 3, and a passed-through 6 is a game mode the client has no entry for. The two
     * deprecated viewer modes sit in the gap, and DEFAULT means the world's own mode, which this
     * side is never told.
     */
    @SuppressWarnings("deprecation")   // the two viewer modes, which are exactly what is under test
    private void gameModesAreNamedRatherThanPassedThrough() throws Exception {
        equal(0, BedrockAbilities.javaGameMode(GameType.SURVIVAL), "survival is survival");
        equal(1, BedrockAbilities.javaGameMode(GameType.CREATIVE), "creative is creative");
        equal(2, BedrockAbilities.javaGameMode(GameType.ADVENTURE), "adventure is adventure");
        equal(3, BedrockAbilities.javaGameMode(GameType.SPECTATOR),
                "Bedrock's sixth mode is Java's third");
        equal(3, BedrockAbilities.javaGameMode(GameType.SURVIVAL_VIEWER),
                "the survival viewer is a spectator");
        equal(3, BedrockAbilities.javaGameMode(GameType.CREATIVE_VIEWER),
                "the creative viewer is a spectator");
        // The Java game's own DEFAULT_MODE is survival, which is the answer of last resort here.
        equal(0, BedrockAbilities.javaGameMode(GameType.DEFAULT),
                "a DEFAULT nothing resolved is survival");
        equal(0, BedrockAbilities.javaGameMode(null), "and so is nothing at all");

        // Every mode this maps to is one the Java packets will accept, which is the property that
        // actually matters: a mode outside 0..3 is a packet the client cannot decode.
        for (GameType type : GameType.values()) {
            int mode = BedrockAbilities.javaGameMode(type);
            check(mode >= 0 && mode <= 3, type + " maps outside Java's four modes");
        }

        // An ordinal a backend could send that this build's enum does not name is survival rather
        // than an exception or a mode the client cannot read.
        equal(GameType.SURVIVAL, BedrockAbilities.gameTypeOf(-1), "a negative mode");
        equal(GameType.SURVIVAL, BedrockAbilities.gameTypeOf(99), "a mode past the end");

        BedrockAbilities abilities = new BedrockAbilities();
        equal(0, abilities.javaGameMode(), "a session starts in survival");
        check(abilities.applyStartGame(GameType.ADVENTURE, GameType.ADVENTURE),
                "Start Game changes the mode");
        equal(2, abilities.javaGameMode(), "the hub's adventure mode is carried, not dropped");
        check(!abilities.applyStartGame(GameType.ADVENTURE, GameType.ADVENTURE),
                "the same mode again changes nothing");
        check(abilities.applyGameType(GameType.SPECTATOR),
                "a game type packet changes the mode");
        equal(3, abilities.javaGameMode(), "and it is the Java number that comes out");
        // The older packet names the mode by its ordinal instead; both reach the same place.
        check(abilities.applyGameType(GameType.CREATIVE.ordinal()), "and so does the older one");
        equal(1, abilities.javaGameMode(), "by ordinal rather than by name");

        // A player whose own mode is DEFAULT is resolved against the world's, which Start Game
        // states in the same breath. survival really does say exactly this pair.
        BedrockAbilities defaulted = new BedrockAbilities();
        defaulted.applyStartGame(GameType.DEFAULT, GameType.SURVIVAL);
        equal(0, defaulted.javaGameMode(), "a DEFAULT player in a survival world is survival");
        check(defaulted.applyStartGame(GameType.DEFAULT, GameType.CREATIVE),
                "the same DEFAULT in a creative world is a different answer");
        equal(1, defaulted.javaGameMode(), "and it is the world's mode that decides it");
        defaulted.applyStartGame(GameType.DEFAULT, GameType.DEFAULT);
        equal(0, defaulted.javaGameMode(), "only a world that resolves nothing falls back");
    }

    /**
     * What the player may do, which is every ability layer merged in order rather than the base one.
     *
     * <p>The spectator case is the one this exists for: the base layer says the player may not fly
     * and the spectator layer above it says they are flying, and reading the base alone gives a
     * spectator walking on the ground.
     */
    private void abilityLayersAreMerged() throws Exception {
        BedrockAbilities abilities = new BedrockAbilities();
        check(!abilities.abilitiesKnown(), "nothing is claimed before a backend says anything");

        UpdateAbilitiesPacket survival = abilitiesPacket(11L, baseLayer(
                Set.of(Ability.FLYING, Ability.MAY_FLY, Ability.INSTABUILD, Ability.INVULNERABLE),
                Set.of(), 0.05f, 0.1f));
        check(abilities.applyAbilities(survival), "the first word from the backend is a change");
        BedrockAbilities.State walking = abilities.state();
        equal(0, walking.flags(), "a survival player may do none of the four");
        equal(0.05f, walking.flyingSpeed(), "and flies at the speed neither edition changed");
        equal(0.1f, walking.walkingSpeed(), "and walks at it too");
        check(!abilities.flying(), "and is not flying");

        // A spectator: the base layer still says no flight, and the layer over it grants it. Merged
        // in order, the layer above wins; the base read on its own would not fly.
        UpdateAbilitiesPacket spectating = abilitiesPacket(11L,
                baseLayer(Set.of(Ability.FLYING, Ability.MAY_FLY, Ability.INVULNERABLE),
                        Set.of(), 0.05f, 0.1f),
                layer(AbilityLayer.Type.SPECTATOR,
                        Set.of(Ability.FLYING, Ability.MAY_FLY, Ability.INVULNERABLE),
                        Set.of(Ability.FLYING, Ability.MAY_FLY, Ability.INVULNERABLE),
                        0.05f, 0.1f));
        check(abilities.applyAbilities(spectating), "the spectator layer changes what is told");
        BedrockAbilities.State flying = abilities.state();
        equal(Java776Packets.ABILITY_INVULNERABLE | Java776Packets.ABILITY_FLYING
                        | Java776Packets.ABILITY_MAY_FLY,
                flying.flags(), "a spectator is flying, may fly, and cannot be hurt");
        check(abilities.flying(), "and is flying now");

        // A layer that says nothing about an ability leaves the layer under it holding it.
        UpdateAbilitiesPacket creative = abilitiesPacket(11L,
                baseLayer(Set.of(Ability.MAY_FLY, Ability.INSTABUILD),
                        Set.of(Ability.MAY_FLY, Ability.INSTABUILD), 0.05f, 0.1f),
                layer(AbilityLayer.Type.COMMANDS, Set.of(Ability.FLYING),
                        Set.of(Ability.FLYING), 0.05f, 0.1f));
        check(abilities.applyAbilities(creative), "the commands layer changes what is told");
        equal(Java776Packets.ABILITY_FLYING | Java776Packets.ABILITY_MAY_FLY
                        | Java776Packets.ABILITY_INSTABUILD,
                abilities.state().flags(),
                "the layer above adds flight without taking the base layer away");

        // The two speeds are read only from a layer that says it decides them, so a layer carrying
        // a zero it never meant does not stop the player dead.
        UpdateAbilitiesPacket fast = abilitiesPacket(11L,
                baseLayer(Set.of(Ability.MAY_FLY, Ability.FLY_SPEED, Ability.WALK_SPEED),
                        Set.of(Ability.MAY_FLY), 0.2f, 0.3f),
                layer(AbilityLayer.Type.COMMANDS, Set.of(Ability.FLYING),
                        Set.of(Ability.FLYING), 0f, 0f));
        check(abilities.applyAbilities(fast), "the speeds change");
        equal(0.2f, abilities.state().flyingSpeed(), "the layer that decided the fly speed is read");
        equal(0.3f, abilities.state().walkingSpeed(), "and so is the one that decided the walk speed");

        // A packet about another player is the caller's to filter, but one with no layers at all
        // decides nothing and must not strip the player of what they have.
        UpdateAbilitiesPacket empty = abilitiesPacket(11L);
        check(!abilities.applyAbilities(empty), "a packet with no layers changes nothing");
        equal(0.2f, abilities.state().flyingSpeed(), "and leaves the speeds where they were");

        // Saying the same thing twice is not a change, which is what stops a backend that repeats
        // itself from being relayed on every repeat.
        check(!abilities.applyAbilities(fast), "the same abilities again are not a change");

        BedrockAbilities visitor = new BedrockAbilities();
        Set<Ability> touch = Set.of(Ability.BUILD, Ability.MINE);
        visitor.applyAbilities(abilitiesPacket(11L, baseLayer(touch, touch, 0.05f, 0.1f)));
        equal(0, visitor.javaGameMode(), "a player who may build is in survival");
        check(visitor.applyAbilities(abilitiesPacket(11L, baseLayer(touch, Set.of(), 0.05f, 0.1f))),
                "losing both building and mining is a change");
        equal(2, visitor.javaGameMode(), "and a Java client is told adventure");
        visitor.applyAbilities(abilitiesPacket(11L, baseLayer(touch, Set.of(Ability.MINE), 0.05f, 0.1f)));
        equal(0, visitor.javaGameMode(), "one of the two is enough to stay in survival");
        visitor.applyAbilities(abilitiesPacket(11L, baseLayer(touch, Set.of(), 0.05f, 0.1f)));
        visitor.applyGameType(GameType.CREATIVE);
        equal(1, visitor.javaGameMode(), "creative stays creative");

        // What a mode allowed does not outlive the mode. This is the live bug: leaving creative for
        // survival, the backend said nothing further, and the instant building it had granted was
        // resent on top of the survival defaults the client had just derived.
        BedrockAbilities modes = new BedrockAbilities();
        modes.applyStartGame(GameType.CREATIVE, GameType.SURVIVAL);
        modes.applyAbilities(abilitiesPacket(11L, baseLayer(
                Set.of(Ability.MAY_FLY, Ability.INSTABUILD, Ability.INVULNERABLE),
                Set.of(Ability.MAY_FLY, Ability.INSTABUILD, Ability.INVULNERABLE), 0.05f, 0.1f)));
        equal(Java776Packets.ABILITY_MAY_FLY | Java776Packets.ABILITY_INSTABUILD
                        | Java776Packets.ABILITY_INVULNERABLE,
                modes.state().flags(), "creative is granted all three");
        check(modes.applyGameType(GameType.SURVIVAL), "and then the mode changes");
        modes.forgetAbilities();
        check(!modes.abilitiesKnown(), "so nothing is claimed for the new mode");
        equal(0, modes.state().flags(), "and the old mode's instant building is not resent");
        equal(0, modes.javaGameMode(), "in survival");

        // What a backend granted belongs to that backend. Arriving at the next one, the player is
        // not still flying because the server they left let them.
        abilities.applyStartGame(GameType.CREATIVE, GameType.SURVIVAL);
        abilities.forgetAbilities();
        check(!abilities.abilitiesKnown(), "the next backend has said nothing yet");
        equal(0, abilities.state().flags(), "and nothing is claimed on its behalf");
        equal(0.05f, abilities.state().flyingSpeed(), "the speeds go back to what both editions start at");
        equal(1, abilities.javaGameMode(),
                "but the mode is not forgotten, because Start Game states it in the same breath");
    }

    /**
     * A game mode change as a 1.26 backend states one: by unique entity id, not by runtime id.
     *
     * <p>The id is written as a signed VarInt on the wire, which is the unique-id convention, and a
     * real one is negative - {@code uniqueEntityId=-493921238969} in the capture this was built
     * from.
     */
    /** Player Input {@code 0x2b}: which keys the client says are held this tick. */
    private static byte[] playerInput(boolean jump, boolean sneak) {
        int flags = (jump ? 0x10 : 0) | (sneak ? 0x20 : 0);
        return new byte[] {0x2b, (byte) flags};
    }

    /** The reason byte of a Change Game State, so its float can be read as the thing under test. */
    private static float skipReason(JavaPacketReader reader) throws Exception {
        equal(Java776Packets.GAME_EVENT_CHANGE_GAME_MODE, reader.readUnsignedByte(),
                "as a change of game mode");
        return reader.readFloat();
    }

    private static UpdatePlayerGameTypePacket updateGameType(GameType type, long uniqueEntityId) {
        UpdatePlayerGameTypePacket packet = new UpdatePlayerGameTypePacket();
        packet.setGameType(type);
        packet.setEntityId(uniqueEntityId);
        packet.setTick(0L);
        return packet;
    }

    private static UpdateAbilitiesPacket abilitiesPacket(long uniqueEntityId, AbilityLayer... layers) {
        UpdateAbilitiesPacket packet = new UpdateAbilitiesPacket();
        packet.setUniqueEntityId(uniqueEntityId);
        packet.setPlayerPermission(PlayerPermission.MEMBER);
        packet.setCommandPermission(CommandPermission.ANY);
        packet.getAbilityLayers().addAll(List.of(layers));
        return packet;
    }

    private static AbilityLayer baseLayer(
            Set<Ability> decided, Set<Ability> values, float flySpeed, float walkSpeed) {
        return layer(AbilityLayer.Type.BASE, decided, values, flySpeed, walkSpeed);
    }

    private static AbilityLayer layer(AbilityLayer.Type type, Set<Ability> decided,
            Set<Ability> values, float flySpeed, float walkSpeed) {
        AbilityLayer built = new AbilityLayer();
        built.setLayerType(type);
        built.getAbilitiesSet().addAll(decided);
        built.getAbilityValues().addAll(values);
        built.setFlySpeed(flySpeed);
        built.setWalkSpeed(walkSpeed);
        return built;
    }

    /**
     * The game mode and flight, from the backend to the client and back again.
     *
     * <p>Four things at once, and the first of them is the one that was silently wrong: the mode
     * Start Game states reaches Join Game, so a backend in adventure mode is joined in adventure
     * mode rather than drawn as survival.
     */
    private void gameModeAndFlightRelay() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L, GameType.ADVENTURE, 77L);
            readJoinSequence(client, Java776Packets.GAME_MODE_ADVENTURE);

            // The backend granting flight, as the layers it grants it in.
            UpdateAbilitiesPacket granted = abilitiesPacket(77L,
                    baseLayer(Set.of(Ability.MAY_FLY, Ability.FLY_SPEED, Ability.WALK_SPEED),
                            Set.of(Ability.MAY_FLY), 0.1f, 0.2f));
            acceptor.transport.get().sendToFrontend(granted);

            JavaPacketReader may = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x40, may.readVarInt(), "player_abilities reaches the client");
            equal(Java776Packets.ABILITY_MAY_FLY, may.readUnsignedByte(), "the player may fly");
            equal(0.1f, may.readFloat(), "at the fly speed the layer decided");
            equal(0.2f, may.readFloat(), "and the walk speed it decided too");
            may.requireFullyRead();

            // A packet about somebody else is not the player's own and changes nothing.
            acceptor.transport.get().sendToFrontend(abilitiesPacket(78L,
                    baseLayer(Set.of(Ability.INSTABUILD), Set.of(Ability.INSTABUILD), 0.05f, 0.1f)));

            // A game mode change for somebody else is not the player's own and changes nothing.
            acceptor.transport.get().sendToFrontend(updateGameType(GameType.SPECTATOR, 78L));

            // The backend putting them in creative, which is what a /gamemode becomes. This is the
            // packet a 1.26 backend really sends - read off the test proxy's own log, where
            // SetPlayerGameTypePacket never appeared once and UpdatePlayerGameTypePacket sat on the
            // untranslated list.
            acceptor.transport.get().sendToFrontend(updateGameType(GameType.CREATIVE, 77L));

            JavaPacketReader event = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x26, event.readVarInt(), "game_event reaches the client");
            equal((float) Java776Packets.GAME_MODE_CREATIVE, skipReason(event),
                    "naming Java's own creative");
            event.requireFullyRead();

            // And nothing behind it. What the last mode allowed does not outlive that mode, so the
            // may-fly granted under adventure is not resent on top of the creative defaults the
            // client has just derived for itself.
            //
            // The backend's own word for the new mode is what refines it, and it arrives next.
            acceptor.transport.get().sendToFrontend(abilitiesPacket(77L,
                    baseLayer(Set.of(Ability.MAY_FLY, Ability.INSTABUILD, Ability.INVULNERABLE,
                                    Ability.FLY_SPEED, Ability.WALK_SPEED),
                            Set.of(Ability.MAY_FLY, Ability.INSTABUILD, Ability.INVULNERABLE),
                            0.1f, 0.2f)));
            JavaPacketReader after = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x40, after.readVarInt(), "the backend's word for the new mode reaches the client");
            equal(Java776Packets.ABILITY_MAY_FLY | Java776Packets.ABILITY_INSTABUILD
                            | Java776Packets.ABILITY_INVULNERABLE,
                    after.readUnsignedByte(), "all three of creative");
            equal(0.1f, after.readFloat(), "at the speeds that layer decided");
            equal(0.2f, after.readFloat(), "both of them");
            after.requireFullyRead();

            // Leaving creative for survival, which is what was broken live. The backend does not
            // necessarily say what the new mode allows - going the other way it said nothing at all
            // - so what the old mode allowed must not be resent on top of the new mode's defaults.
            // Held on to, this is a player shown as survival whose blocks still break in one hit.
            acceptor.transport.get().sendToFrontend(updateGameType(GameType.SURVIVAL, 77L));
            JavaPacketReader down = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x26, down.readVarInt(), "the mode change reaches the client");
            equal((float) Java776Packets.GAME_MODE_SURVIVAL, skipReason(down), "naming survival");
            down.requireFullyRead();
            // Nothing behind this one either, which is the whole of the live bug: creative's
            // instant building must not be handed back on top of the survival defaults the client
            // has just derived. A backend restating the mode has nothing to say either.
            acceptor.transport.get().sendToFrontend(updateGameType(GameType.SURVIVAL, 77L));

            // The older packet means the same thing and is answered the same way.
            SetPlayerGameTypePacket older = new SetPlayerGameTypePacket();
            older.setGamemode(GameType.ADVENTURE.ordinal());
            acceptor.transport.get().sendToFrontend(older);
            JavaPacketReader back = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x26, back.readVarInt(), "the older game type packet reaches the client too");
            equal(Java776Packets.GAME_EVENT_CHANGE_GAME_MODE, back.readUnsignedByte(),
                    "as the same event");
            equal((float) Java776Packets.GAME_MODE_ADVENTURE, back.readFloat(), "naming adventure");
            back.requireFullyRead();

            // A backend that does say the player is flying is relayed as it always was; whether it
            // says so is its own business, and a real one says nothing at all about flight.
            acceptor.transport.get().sendToFrontend(abilitiesPacket(77L,
                    baseLayer(Set.of(Ability.MAY_FLY, Ability.FLYING, Ability.FLY_SPEED,
                                    Ability.WALK_SPEED),
                            Set.of(Ability.MAY_FLY, Ability.FLYING), 0.1f, 0.2f)));
            JavaPacketReader flying = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x40, flying.readVarInt(), "the backend's word reaches the client");
            equal(Java776Packets.ABILITY_MAY_FLY | Java776Packets.ABILITY_FLYING,
                    flying.readUnsignedByte(), "and it is the backend that says they are flying");
        }
    }

    /**
     * Toggling flight, which has to be said twice to two different parts of the backend.
     *
     * <p>The request is the permission and it is answered - the abilities that come back really do
     * carry FLYING. The input is what the backend <em>simulates</em> from, and an input that never
     * says the player started flying is a backend that keeps simulating a fall underneath a client
     * that is flying: the log had the client at y=70.27 and the backend at y=67.03, three blocks
     * below it and standing on the ground, once a second for as long as the player stayed up.
     */
    private void flightTogglesReachTheInput() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L, GameType.CREATIVE, 77L);
            readJoinSequence(client, Java776Packets.GAME_MODE_CREATIVE);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // Two taps of the space bar, with the key still held, which is what a real client is
            // doing at the moment it starts a flight.
            client.send(new byte[] {0x28, 0x02}, FRAME_BYTES);
            client.send(playerInput(true, false), FRAME_BYTES);
            client.send(positionRotation(8.5, 65, 9.5, 0, 0, false), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket rising = awaitPacket(acceptor, PlayerAuthInputPacket.class,
                    "the tick that carries the start of the flight");
            Set<PlayerAuthInputData> flags = rising.getInputData();
            check(flags.contains(PlayerAuthInputData.START_FLYING),
                    "the input the backend simulates from says the player started flying");
            // The rest of what a real client sends on that same tick, read off a capture of one
            // flying through this proxy. WANT_UP is the one whose absence left the backend
            // simulating a fall underneath a client that was flying.
            check(flags.contains(PlayerAuthInputData.WANT_UP), "and that they want to be higher");
            check(flags.contains(PlayerAuthInputData.JUMPING), "with the jump named as a state");
            check(flags.contains(PlayerAuthInputData.JUMP_DOWN), "and as a held key");
            check(flags.contains(PlayerAuthInputData.JUMP_CURRENT_RAW), "and as a raw held key");
            check(flags.contains(PlayerAuthInputData.JUMP_PRESSED_RAW),
                    "and as the raw press that this tick is");

            // And no ability request at all: a real client sent 452 input packets and not one.
            Thread.sleep(200);
            BedrockPacket stray;
            while ((stray = acceptor.connection.sent.poll()) != null) {
                check(!(stray instanceof RequestAbilityPacket),
                        "a real client never asks for the flying ability, so neither does this");
            }

            // The tick after it keeps the key held and drops the two edges, which is exactly what
            // the captured client's next tick did.
            client.send(positionRotation(8.5, 66, 9.5, 0, 0, false), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket held = awaitPacket(acceptor, PlayerAuthInputPacket.class,
                    "the tick after it");
            check(!held.getInputData().contains(PlayerAuthInputData.START_FLYING),
                    "a transition is not restated on every tick after it");
            check(!held.getInputData().contains(PlayerAuthInputData.JUMP_PRESSED_RAW),
                    "and neither is the press");
            check(held.getInputData().contains(PlayerAuthInputData.JUMP_CURRENT_RAW),
                    "but the key is still held");
            check(held.getInputData().contains(PlayerAuthInputData.WANT_UP),
                    "and they still want to be higher");

            // Letting go is its own tick and carries nothing else, the way the capture has it.
            client.send(playerInput(false, false), FRAME_BYTES);
            client.send(positionRotation(8.5, 66, 9.5, 0, 0, false), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket released = awaitPacket(acceptor, PlayerAuthInputPacket.class,
                    "the tick the key is let go on");
            check(released.getInputData().contains(PlayerAuthInputData.JUMP_RELEASED_RAW),
                    "the release is its own raw flag");
            check(!released.getInputData().contains(PlayerAuthInputData.WANT_UP),
                    "and a player who is not holding jump does not want to be higher");

            // Crouching is written the same way, which is symmetry rather than a reading: the
            // captured player never crouched.
            client.send(playerInput(false, true), FRAME_BYTES);
            client.send(positionRotation(8.5, 65, 9.5, 0, 0, false), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket sinking = awaitPacket(acceptor, PlayerAuthInputPacket.class,
                    "the tick the player crouches on");
            check(sinking.getInputData().contains(PlayerAuthInputData.WANT_DOWN),
                    "a crouching player wants to be lower");
            check(sinking.getInputData().contains(PlayerAuthInputData.SNEAK_PRESSED_RAW),
                    "with the raw press");
            check(sinking.getInputData().contains(PlayerAuthInputData.SNEAK_CURRENT_RAW),
                    "and the raw held key");

            // Stopping is the same flag the other way round.
            client.send(new byte[] {0x28, 0x00}, FRAME_BYTES);
            client.send(positionRotation(8.5, 65, 9.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket landing = awaitPacket(acceptor, PlayerAuthInputPacket.class,
                    "the tick that carries the end of the flight");
            check(landing.getInputData().contains(PlayerAuthInputData.STOP_FLYING),
                    "and the input says they stopped");
        }
    }

    /**
     * Letting go of the keys while flying, which the two editions disagree about by ten blocks.
     *
     * <p>Measured on this wire, both clients at full sprint-flight, both letting go: Bedrock decays
     * 0.990 to 0.338 to 0.115, a drag of 0.341 a tick and about half a block of coast; Java decays
     * 1.007 to 0.900 to 0.901, a drag of 0.91 and about ten blocks. The backend simulates the first
     * and the client does the second, so the correction closed a gap it should never have had.
     *
     * <p>The backend cannot help here - every {@code SetEntityMotionPacket} in a whole session was
     * about some other entity - so the client is stopped from this side, and only while it is
     * flying.
     */
    private void lettingGoWhileFlyingStopsTheGlide() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L, GameType.CREATIVE, 77L);
            readJoinSequence(client, Java776Packets.GAME_MODE_CREATIVE);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // Walking forward on the ground and letting go: Java's own friction settles that inside
            // a block, so nothing is sent and the client's movement is left alone.
            client.send(walkingForward(), FRAME_BYTES);
            client.send(positionRotation(8.5, 64, 10.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the walking tick");
            client.send(playerInput(false, false), FRAME_BYTES);
            client.send(positionRotation(8.5, 64, 11.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the tick they let go on");
            // Nothing is asserted by reading here, because a read that finds nothing poisons the
            // stream. What proves it instead is that the very next packet the client is sent is the
            // one the *flight* release produces: had the walking release produced one too, that
            // would be read first and the assertion below would fail on it.

            // Now flying - and not by toggling it. This is a player who arrived already flying,
            // which is what a join or a backend switch produces and what the first version of this
            // missed entirely: the backend says nothing when a flight starts, but it does carry
            // FLYING in the abilities of a player who is already in one.
            acceptor.transport.get().sendToFrontend(abilitiesPacket(77L,
                    baseLayer(Set.of(Ability.MAY_FLY, Ability.FLYING, Ability.INSTABUILD,
                                    Ability.FLY_SPEED, Ability.WALK_SPEED),
                            Set.of(Ability.MAY_FLY, Ability.FLYING, Ability.INSTABUILD),
                            0.05f, 0.1f)));
            JavaPacketReader told = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x40, told.readVarInt(), "the client is told it is flying");
            equal(Java776Packets.ABILITY_FLYING | Java776Packets.ABILITY_MAY_FLY
                            | Java776Packets.ABILITY_INSTABUILD,
                    told.readUnsignedByte(), "with the flight among the bits");

            client.send(walkingForward(), FRAME_BYTES);
            client.send(positionRotation(8.5, 80, 12.5, 0, 0, false), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the flying tick");

            client.send(playerInput(false, false), FRAME_BYTES);
            client.send(positionRotation(8.5, 80, 13.5, 0, 0, false), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            JavaPacketReader stop = new JavaPacketReader(client.read(FRAME_BYTES));
            equal(0x48, stop.readVarInt(),
                    "the flight release is the first thing the client is sent, so the walking one "
                            + "sent nothing");
            stop.readVarInt();                                  // teleport id
            for (int index = 0; index < 3; index++) {
                equal(0D, stop.readDouble(), "the player is not moved");
            }
            for (int index = 0; index < 3; index++) {
                equal(0D, stop.readDouble(), "and their velocity becomes nothing");
            }
            equal(0F, stop.readFloat(), "with the yaw left alone");
            equal(0F, stop.readFloat(), "and the pitch");
            equal(0x1f, stop.readInt(), "every position bit relative and the deltas absolute");
            stop.requireFullyRead();
        }
    }

    /** Player Input {@code 0x2b} with the forward key held. */
    private static byte[] walkingForward() {
        return new byte[] {0x2b, 0x01};
    }

    /**
     * Two engines predicting the same player come apart at a rate proportional to how fast that
     * player is going, so the distance at which a disagreement is worth a hard teleport does too.
     *
     * <p>A fixed bound has to be one speed or the other and was the wrong one at both: sixty-five
     * seconds of deliberately awkward movement obeyed three corrections and two of them were 2.1
     * blocks, a tenth of a block over a two-block bound, while the player was moving at about 0.6
     * blocks a tick. The same 2.6 blocks is a real disagreement for someone standing still and is
     * ordinary for someone at the top of a sprint-jump, and this asserts both.
     */
    private void correctionToleranceScalesWithSpeed() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // Standing still, which on this wire is a velocity of the gravity a grounded client
            // reports and nothing else. Two and a half blocks out is a real disagreement for
            // someone who is not going anywhere.
            client.send(positionRotation(8.5, 64, 8.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the standing tick");
            acceptor.transport.get().sendToFrontend(correction(8.5F, 65.62F, 5.9F, 1L));
            Reposition pulled = readReposition(client);
            check(Math.abs(pulled.z() - 5.9) < 1e-3,
                    "a player who is standing still is pulled back by two and a half blocks");

            // Now moving at the speed of a sprint-jump. Eight ticks of it, because the speed the
            // tolerance is scaled by is the one that last went on the wire.
            double z = 5.9;
            for (int step = 0; step < 8; step++) {
                z -= 0.6;
                client.send(positionRotation(8.5, 64, z, 0, 0, true), FRAME_BYTES);
                client.send(tickEnd(), FRAME_BYTES);
                awaitPacket(acceptor, PlayerAuthInputPacket.class, "a sprint-jumping tick");
            }
            // Past the least time between two corrections, so what follows is left alone for its
            // distance rather than for its timing.
            drain(acceptor, 300);

            // The same two and a half blocks, and now it is what two engines predicting a player
            // moving this fast do in a handful of ticks.
            acceptor.transport.get().sendToFrontend(
                    correction(8.5F, 65.62F, (float) (z - 2.6), 9L));

            // A teleport the backend meant outright is obeyed however small, and reading it is what
            // proves the correction above sent nothing.
            MovePlayerPacket teleport = new MovePlayerPacket();
            teleport.setRuntimeEntityId(42L);
            teleport.setMode(MovePlayerPacket.Mode.TELEPORT);
            teleport.setPosition(Vector3f.from(100.5F, 65.62F, 100.5F));
            teleport.setRotation(Vector3f.from(0F, 90F, 90F));
            acceptor.transport.get().sendToFrontend(teleport);
            Reposition teleported = readReposition(client);
            check(Math.abs(teleported.z() - 100.5) < 1e-3,
                    "the next thing the client is told is the teleport, so the correction was left"
                            + " to stand");
        }
    }

    /**
     * The speed the tolerance is scaled by comes from the client, so it is capped before anything is
     * decided from it.
     *
     * <p>Without the cap the thing being checked would set the size of the check: a client reporting
     * a forty-block leap reports a speed of forty, which would buy it a hundred-and-twenty-block
     * tolerance and with it silence from the very correction that leap should have produced. Each
     * lie would make the next one cheaper. Here the leap is reported and a correction well inside
     * what that speed would have bought is still obeyed.
     */
    private void claimedSpeedCannotWidenTheTolerance() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            client.send(positionRotation(8.5, 64, 8.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the standing tick");

            // Forty blocks in one tick, which is what a client that has stopped simulating itself
            // looks like from here.
            client.send(positionRotation(8.5, 64, -31.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket leap = awaitPacket(
                    acceptor, PlayerAuthInputPacket.class, "the leaping tick");
            check(Math.abs(leap.getDelta().getZ() + 40) < 0.5F,
                    "the leap is reported to the backend as the velocity it claims to be");

            // Nine blocks out, which is outside the five the ceiling allows and far inside the
            // hundred and twenty that forty blocks a tick would have bought uncapped.
            acceptor.transport.get().sendToFrontend(correction(8.5F, 65.62F, -40.5F, 2L));
            Reposition pulled = readReposition(client);
            check(Math.abs(pulled.z() + 40.5) < 1e-3,
                    "a claimed speed does not buy silence from the correction it should have caused");
        }
    }

    /**
     * A launch is left alone until it lands, and "I have not landed" is a bit the client sets.
     *
     * <p>So past the settling time it takes two claims rather than one, and the second is not free:
     * a client that says it is still off the ground but has stopped travelling has ended its launch
     * whatever it says it is standing on. Otherwise never setting that bit would buy four seconds of
     * immunity after every plate stepped on.
     */
    private void claimedFlightDoesNotOutlastALaunch() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            client.send(positionRotation(8.5, 64, 8.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            awaitPacket(acceptor, PlayerAuthInputPacket.class, "the standing tick");

            // A plate throws them, which opens the window.
            SetEntityMotionPacket launch = new SetEntityMotionPacket();
            launch.setRuntimeEntityId(42L);
            launch.setMotion(Vector3f.from(0F, 0.85F, -2.67F));
            acceptor.transport.get().sendToFrontend(launch);
            readReposition(client);

            // Now the client reports that it is airborne and going nowhere, for longer than the
            // settling time.
            for (int step = 0; step < 8; step++) {
                client.send(positionRotation(8.5, 64, 8.5, 0, 0, false), FRAME_BYTES);
                client.send(tickEnd(), FRAME_BYTES);
                awaitPacket(acceptor, PlayerAuthInputPacket.class, "a hovering tick");
            }
            drain(acceptor, 600);

            // The launch is over, so a correction lands the way it would for anyone else.
            acceptor.transport.get().sendToFrontend(correction(8.5F, 65.62F, -20F, 9L));
            Reposition pulled = readReposition(client);
            check(Math.abs(pulled.z() + 20) < 1e-3,
                    "a launch that has carried the player nowhere for a tick is over, whatever the"
                            + " client says it is standing on");
        }
    }

    /** {@code player_command}, which is how a Java client states its own sprint. */
    private static byte[] playerCommand(int action) throws Exception {
        JavaPacketWriter packet = new JavaPacketWriter(16);
        packet.writeVarInt(0x2a).writeVarInt(1).writeVarInt(action).writeVarInt(0);
        return packet.toByteArray();
    }

    /**
     * A Java client's sprint is not its sprint key, and the backend simulates the player from
     * whichever of the two it is told.
     *
     * <p>{@code player_input} carries {@code options.keySprint.isDown()} and nothing else -
     * {@code KeyboardInput.tick} in the pinned 26.2 client is seven {@code isDown()} calls. Sprinting
     * by double-tapping forward holds that key not at all, and holding it while sprinting is
     * impossible sets it for a player who is walking. Either way the backend runs the player at a
     * speed the client is not moving at, and it corrects the difference: over a block a second, all
     * of it in the direction of travel. {@code LocalPlayer.sendIsSprintingIfNeeded} states the real
     * thing in {@code player_command}, and that is what is now read.
     */
    private void statedSprintBeatsTheSprintKey() throws Exception {
        RecordingAcceptor acceptor = new RecordingAcceptor();
        try (JavaTcpListener listener = listener(acceptor, canonicalVerifier());
                Client client = Client.connect(listener.localAddress())) {
            completeAuthenticatedConfiguration(client, listener.localAddress().getPort());
            client.send(new byte[] {0x03}, FRAME_BYTES);
            sendBackendStartGame(acceptor, 42L);
            readJoinSequence(client);
            awaitPacket(acceptor, RequestChunkRadiusPacket.class, "chunk radius request");
            PlayStatusPacket spawn = new PlayStatusPacket();
            spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
            acceptor.transport.get().sendToFrontend(spawn);
            awaitPacket(acceptor, SetLocalPlayerAsInitializedPacket.class, "player initialization");
            Thread.sleep(50);
            client.send(teleportConfirm(1), FRAME_BYTES);

            // Forward with no sprint key held at all, which is what double-tapping forward looks
            // like on the wire, and the client saying it is sprinting.
            client.send(walkingForward(), FRAME_BYTES);
            client.send(playerCommand(1), FRAME_BYTES);
            client.send(positionRotation(8.5, 64, 9.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket running = awaitPacket(
                    acceptor, PlayerAuthInputPacket.class, "the sprinting tick");
            check(running.getInputData().contains(PlayerAuthInputData.SPRINTING),
                    "a player sprinting with no sprint key held is sprinting to the backend");
            check(running.getInputData().contains(PlayerAuthInputData.START_SPRINTING),
                    "and the moment it started is named");

            // The sprint key held by a player who has stopped sprinting - too hungry, sneaking, in a
            // gap too narrow - is the same error the other way round.
            client.send(playerCommand(2), FRAME_BYTES);
            client.send(new byte[] {0x2b, 0x41}, FRAME_BYTES);       // forward and the sprint key
            client.send(positionRotation(8.5, 64, 10.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket walking = awaitPacket(
                    acceptor, PlayerAuthInputPacket.class, "the tick after they stopped");
            check(!walking.getInputData().contains(PlayerAuthInputData.SPRINTING),
                    "a held sprint key is not a sprint the client says it is not doing");
            check(walking.getInputData().contains(PlayerAuthInputData.STOP_SPRINTING),
                    "and the moment it stopped is named");
            check(!walking.getInputData().contains(PlayerAuthInputData.UP)
                            && walking.getMotion().getY() > 0,
                    "without the forward key, which would keep the sprint, while they walk on");

            client.send(playerCommand(6), FRAME_BYTES);
            client.send(positionRotation(8.5, 64, 11.5, 0, 0, true), FRAME_BYTES);
            client.send(tickEnd(), FRAME_BYTES);
            PlayerAuthInputPacket refused = awaitPacket(
                    acceptor, PlayerAuthInputPacket.class, "the tick after a launch without wings");
            check(!refused.getInputData().contains(PlayerAuthInputData.START_GLIDING),
                    "a launch without wings is not passed on");
        }
    }

    private void bossBarsAreTranslated() throws Exception {
        BedrockBossBars bars = new BedrockBossBars();

        BossEventPacket create = new BossEventPacket();
        create.setBossUniqueEntityId(7L);
        create.setAction(BossEventPacket.Action.CREATE);
        create.setTitle("§eTime left");
        create.setHealthPercentage(0.75f);
        create.setColor(4);     // yellow on both editions
        create.setOverlay(2);   // notched into ten on both

        List<BedrockBossBars.Change> added = bars.apply(create);
        equal(1, added.size(), "a create draws one bar");
        BedrockBossBars.BarAdded first = require(BedrockBossBars.BarAdded.class, added.get(0),
                "the change is an addition");
        equal(BedrockBossBars.barIdOf(7L), first.barId(), "the bar keeps one id");
        equal(4, first.colour(), "yellow is yellow on both");
        equal(2, first.overlay(), "and so is a bar notched into ten");
        equal(0.75f, first.progress(), "three quarters full");
        equal("Time left", nbtTextOf(first.name()), "the colour code became style, not characters");

        // An update naming a bar the client has never been shown is dropped rather than invented.
        BossEventPacket stray = new BossEventPacket();
        stray.setBossUniqueEntityId(9L);
        stray.setAction(BossEventPacket.Action.UPDATE_PERCENTAGE);
        stray.setHealthPercentage(0.5f);
        check(bars.apply(stray).isEmpty(), "a nudge at a bar that does not exist says nothing");

        // Bedrock's white, which is one past Java's last colour.
        BossEventPacket white = new BossEventPacket();
        white.setBossUniqueEntityId(7L);
        white.setAction(BossEventPacket.Action.UPDATE_STYLE);
        white.setColor(BedrockBossBars.BEDROCK_COLOUR_WHITE);
        white.setOverlay(0);
        BedrockBossBars.BarStyle style = require(BedrockBossBars.BarStyle.class,
                bars.apply(white).get(0), "the change is a restyle");
        equal(BedrockBossBars.JAVA_COLOUR_WHITE, style.colour(), "Bedrock's white is Java's");
        equal(BedrockBossBars.JAVA_COLOUR_PURPLE,
                BedrockBossBars.javaColour(BedrockBossBars.BEDROCK_COLOUR_REBECCA_PURPLE),
                "the purple Java has no entry for takes the purple beside it");

        // A second create for the same id: Java ignores an addition for a bar it already holds, so
        // the one it holds is taken down first.
        List<BedrockBossBars.Change> again = bars.apply(create);
        equal(2, again.size(), "a bar replaced is a removal and an addition");
        require(BedrockBossBars.BarRemoved.class, again.get(0), "the old bar goes first");

        equal(1, bars.snapshot().size(), "one bar is up");
        List<BedrockBossBars.Change> cleared = bars.clear();
        equal(1, cleared.size(), "leaving the backend takes it down");
        require(BedrockBossBars.BarRemoved.class, cleared.get(0), "by removing it");
        check(bars.snapshot().isEmpty(), "and nothing is left behind");
    }

    /**
     * A backend command list as the tree a Java client is sent.
     *
     * <p>The list below is the shape a real one takes: a command with two overloads, one of them a
     * small enum that is worth drawing as words, and an optional trailing parameter - which is what
     * decides where the tree says the command may be run.
     */
    private void commandsBecomeATree() throws Exception {
        BedrockCommandTree tree = new BedrockCommandTree();
        tree.apply(commandList());

        List<Java776ClientboundEncoder.CommandNode> nodes = tree.nodes();
        equal(Java776ClientboundEncoder.COMMAND_NODE_ROOT, nodes.get(0).kind(), "the root is first");

        java.util.Map<String, Java776ClientboundEncoder.CommandNode> byName =
                new java.util.LinkedHashMap<>();
        for (Java776ClientboundEncoder.CommandNode node : nodes) {
            if (node.name() != null) {
                byName.put(node.name(), node);
            }
        }
        check(byName.containsKey("gamemode"), "the command is a word of its own");
        check(byName.containsKey("gm"), "and so is its alias");
        equal(nodes.indexOf(byName.get("gamemode")), byName.get("gm").redirect(),
                "the alias continues at the command rather than repeating it");

        // The small enum was drawn as words, which is what lists them as the player types.
        for (String mode : List.of("survival", "creative", "adventure")) {
            Java776ClientboundEncoder.CommandNode node = byName.get(mode);
            check(node != null, mode + " is a word of the command");
            equal(Java776ClientboundEncoder.COMMAND_NODE_LITERAL, node.kind(), mode + " is a word");
            check(node.executable(), "the command runs with only a mode after it");
        }

        // The second overload's target is an argument, and a Bedrock target is a Java selector.
        Java776ClientboundEncoder.CommandNode target = byName.get("target");
        check(target != null, "the target is an argument");
        equal(Java776ClientboundEncoder.COMMAND_NODE_ARGUMENT, target.kind(), "an argument node");
        equal(6, target.parser().typeId(), "read as minecraft:entity");

        // An enum too large to draw as words stays an argument, and is completed by asking us.
        Java776ClientboundEncoder.CommandNode item = byName.get("item");
        check(item != null, "the large enum is still an argument");
        equal(Java776ClientboundEncoder.ASK_SERVER, item.suggestions(),
                "and the client asks rather than guessing");

        // Every index in the tree resolves, which is what the encoder refuses a tree without.
        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(UNCOMPRESSED_BYTES);
        byte[] packet = encoder.commands(nodes);
        equal(0x10, new JavaPacketReader(packet).readVarInt(), "commands is packet 16");
    }

    /** Completions come from the list the backend sent, with no round trip to it. */
    private void completionsAreAnswered() throws Exception {
        BedrockCommandTree tree = new BedrockCommandTree();
        tree.apply(commandList());

        // The first word: every command name and alias that begins with what was typed.
        BedrockCommandTree.Completion names = tree.complete("/gam");
        equal(1, names.start(), "the slash is not part of the word");
        equal(3, names.length(), "the three characters typed are replaced");
        equal(List.of("gamemode"), texts(names), "the command matches its own prefix");

        // A word after the command: the values of the parameter at that position, over every
        // overload that reaches it. Both do here, so a mode and an item are equally offerable -
        // which is what the other edition's own client offers for the same list.
        BedrockCommandTree.Completion first = tree.complete("/gamemode ");
        equal(10, first.start(), "the word being completed starts after the space");
        equal(0, first.length(), "and nothing of it is written yet");
        check(texts(first).containsAll(List.of("survival", "creative", "adventure")),
                "every mode is offered");
        check(texts(first).contains("item_0"), "and so is the other overload's first parameter");

        equal(List.of("creative"), texts(tree.complete("/gamemode cr")), "a prefix narrows it");
        equal(List.of("creative"), texts(tree.complete("/gamemode CR")),
                "and it is not case sensitive");

        // An alias reaches the same parameters as the command it stands for.
        equal(List.of("creative"), texts(tree.complete("/gm cr")),
                "an alias completes like the command");

        // A parameter with nothing to offer is still answered, so the client stops waiting.
        BedrockCommandTree.Completion nothing = tree.complete("/gamemode creative ");
        check(nothing.suggestions().isEmpty(), "a selector has no values to offer");
        equal(19, nothing.start(), "and the range still names where the word would go");

        check(tree.complete("hello").suggestions().isEmpty(), "ordinary chat completes nothing");
    }

    /**
     * A command whose values the backend makes up as it runs, which is the whole reason Bedrock has
     * a packet for changing an enum after the command list has been sent.
     *
     * <p>{@code /home <name>} is the shape: the list arrives with no homes in it, a home is set, and
     * the name has to complete from then on without the command list being sent again. The tree is
     * not rebuilt for one - a soft enum is an argument the client asks about rather than a set of
     * words written into the tree - so what is asserted here is the answer, not the tree.
     */
    private void softEnumsFollowTheBackend() throws Exception {
        BedrockCommandTree tree = new BedrockCommandTree();
        tree.apply(homeCommand());

        check(tree.complete("/home ").suggestions().isEmpty(),
                "a player with no homes is offered none");

        tree.applySoftEnum(softEnumUpdate(SoftEnumUpdateType.ADD, "base", "mine"));
        equal(List.of("base", "mine"), texts(tree.complete("/home ")),
                "a home set after the command list arrived still completes");
        equal(List.of("base"), texts(tree.complete("/home ba")), "and a prefix narrows it");

        tree.applySoftEnum(softEnumUpdate(SoftEnumUpdateType.REMOVE, "base"));
        equal(List.of("mine"), texts(tree.complete("/home ")), "a home deleted is offered no more");

        tree.applySoftEnum(softEnumUpdate(SoftEnumUpdateType.REPLACE, "farm"));
        equal(List.of("farm"), texts(tree.complete("/home ")),
                "and a replacement is the whole list, not an addition to it");

        // The tree is unchanged by any of it, which is why none of it is resent.
        List<Java776ClientboundEncoder.CommandNode> nodes = tree.nodes();
        Java776ClientboundEncoder.CommandNode argument = null;
        for (Java776ClientboundEncoder.CommandNode node : nodes) {
            if ("name".equals(node.name())) {
                argument = node;
            }
        }
        check(argument != null, "the name is an argument rather than a set of words");
        equal(Java776ClientboundEncoder.ASK_SERVER, argument.suggestions(),
                "which the client asks about, which is why the tree never goes stale");

        // Leaving the backend forgets the values with the list.
        tree.clear();
        check(tree.complete("/home ").suggestions().isEmpty(), "and a switch forgets them");
    }

    private static UpdateSoftEnumPacket softEnumUpdate(SoftEnumUpdateType type, String... values) {
        UpdateSoftEnumPacket packet = new UpdateSoftEnumPacket();
        packet.setType(type);
        packet.setSoftEnum(new CommandEnumData("homes", enumValues(List.of(values)), true));
        return packet;
    }

    /** {@code /home <name>}, whose one parameter is a soft enum that starts empty. */
    private static AvailableCommandsPacket homeCommand() {
        CommandParamData name = new CommandParamData();
        name.setName("name");
        name.setEnumData(new CommandEnumData("homes", enumValues(List.of()), true));

        CommandData command = new CommandData(
                "home",
                "go home",
                java.util.Set.of(),
                CommandPermission.ANY,
                null,
                List.of(),
                new CommandOverloadData[] {
                        new CommandOverloadData(false, new CommandParamData[] {name})
                });

        AvailableCommandsPacket packet = new AvailableCommandsPacket();
        packet.getCommands().add(command);
        return packet;
    }

    private static List<String> texts(BedrockCommandTree.Completion completion) {
        List<String> texts = new java.util.ArrayList<>();
        for (Java776ClientboundEncoder.CommandSuggestion suggestion : completion.suggestions()) {
            texts.add(suggestion.text());
        }
        return texts;
    }

    /**
     * A backend command list: {@code /gamemode <mode> [target]} and {@code /gamemode <item>}, the
     * second holding an enum far too large to draw as words.
     */
    private static AvailableCommandsPacket commandList() {
        CommandEnumData modeEnum = new CommandEnumData("GameMode",
                enumValues(List.of("survival", "creative", "adventure")), false);
        List<String> itemNames = new java.util.ArrayList<>();
        for (int index = 0; index <= BedrockCommandTree.MAX_INLINE_ENUM_VALUES; index++) {
            itemNames.add("item_" + index);
        }
        CommandEnumData itemEnum = new CommandEnumData("Item", enumValues(itemNames), false);

        CommandParamData mode = new CommandParamData();
        mode.setName("mode");
        mode.setEnumData(modeEnum);

        CommandParamData target = new CommandParamData();
        target.setName("target");
        target.setOptional(true);
        target.setType(CommandParam.TARGET);

        CommandParamData item = new CommandParamData();
        item.setName("item");
        item.setEnumData(itemEnum);

        CommandData command = new CommandData(
                "gamemode",
                "change the game mode",
                java.util.Set.of(),
                CommandPermission.ANY,
                new CommandEnumData("gamemodeAliases", enumValues(List.of("gm")), false),
                List.of(),
                new CommandOverloadData[] {
                        new CommandOverloadData(false, new CommandParamData[] {mode, target}),
                        new CommandOverloadData(false, new CommandParamData[] {item})
                });

        AvailableCommandsPacket packet = new AvailableCommandsPacket();
        packet.getCommands().add(command);
        return packet;
    }

    private static java.util.LinkedHashMap<String, java.util.Set<CommandEnumConstraint>> enumValues(
            List<String> values) {
        java.util.LinkedHashMap<String, java.util.Set<CommandEnumConstraint>> map =
                new java.util.LinkedHashMap<>();
        for (String value : values) {
            map.put(value, java.util.Set.of());
        }
        return map;
    }

    private static void equal(Object expected, Object actual, String detail) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(detail + "; expected=" + expected + " actual=" + actual);
        }
    }

    /** The value as the kind it must be, so a change of the wrong kind fails where it is read. */
    private static <T> T require(Class<T> kind, Object value, String detail) {
        if (!kind.isInstance(value)) {
            throw new AssertionError(detail + "; expected " + kind.getSimpleName()
                    + " actual=" + value);
        }
        return kind.cast(value);
    }

    private static void check(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }

    private void upgradeTranslator() {
        LegacyClientTo2225Translator translator = LegacyClientTo2225Translator.INSTANCE;
        check(translator.translateClientbound(new ClientboundMatchmakingStatePacket(), null) == null,
                "ClientboundMatchmakingStatePacket must be dropped");
        check(translator.translateClientbound(new ClientboundPlayAudioContentPacket(), null) == null,
                "ClientboundPlayAudioContentPacket must be dropped");
        check(translator.translateClientbound(new SetPassengerOfBlockPacket(), null) == null,
                "SetPassengerOfBlockPacket must be dropped clientbound");

        ClientboundUpdateSoundDataPacket sound = new ClientboundUpdateSoundDataPacket();
        sound.setServerSoundHandle(42L);
        StopSoundData stop = new StopSoundData();
        sound.setEvent(stop);
        check(translator.translateClientbound(sound, null) == sound, "sound packet must pass through as itself");
        check(sound.getEvent() == null, "event must be cleared after the split");
        check(sound.getStop() == stop, "stop event must land in the stop field");

        ClientboundUpdateSoundDataPacket volumePacket = new ClientboundUpdateSoundDataPacket();
        SetVolumeSoundData volume = new SetVolumeSoundData(0.5f);
        volumePacket.setEvent(volume);
        translator.translateClientbound(volumePacket, null);
        check(volumePacket.getEvent() == null && volumePacket.getVolume() == volume,
                "volume event must land in the volume field");

        MovePlayerPacket other = new MovePlayerPacket();
        check(translator.translateClientbound(other, null) == other, "other clientbound packets must pass through");
        check(translator.translateServerbound(other, null) == other, "other serverbound packets must pass through");
    }

    private void newerUpgradeTranslator() {
        LegacyClientTo2259Translator translator = LegacyClientTo2259Translator.INSTANCE;
        for (BedrockPacket newer : List.of(
                new org.cloudburstmc.protocol.bedrock.packet.ClientboundDataStorePacket(),
                new org.cloudburstmc.protocol.bedrock.packet.ClientboundOnlineMusicPlaybackResponsePacket(),
                new org.cloudburstmc.protocol.bedrock.packet.ClientboundMusicPlaybackFailurePacket(),
                new org.cloudburstmc.protocol.bedrock.packet.VirtualContainerOpenPacket(),
                new org.cloudburstmc.protocol.bedrock.packet.VirtualContainerClosePacket())) {
            check(translator.translateClientbound(newer, null) == null,
                    newer.getClass().getSimpleName() + " must be dropped");
        }

        org.cloudburstmc.protocol.bedrock.packet.ChatPacket chat =
                new org.cloudburstmc.protocol.bedrock.packet.ChatPacket();
        chat.setSignedChat(new org.cloudburstmc.protocol.bedrock.packet.ChatPacket.SignedChat(
                "", "", "", "raw", "hello", "Alex", ""));
        chat.setFormatting(new org.cloudburstmc.protocol.bedrock.packet.ChatPacket.Formatting(
                "[A] ", null, null, "!"));
        org.cloudburstmc.protocol.bedrock.packet.TextPacket text = require(
                org.cloudburstmc.protocol.bedrock.packet.TextPacket.class,
                translator.translateClientbound(chat, null), "signed chat becomes a text packet");
        equal("[A] Alex", text.getSourceName(), "signed chat author");
        equal("hello!", text.getMessage().toString(), "signed chat message");

        org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket sound =
                new org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket();
        sound.setSound(org.cloudburstmc.protocol.bedrock.data.SoundEvent.CRACK);
        check(translator.translateClientbound(sound, null) == null, "a sound new in 2259 must be dropped");
        sound.setSound(org.cloudburstmc.protocol.bedrock.data.SoundEvent.HIT);
        check(translator.translateClientbound(sound, null) == sound, "an older sound must pass through");

        org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket data =
                new org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket();
        data.getMetadata().putType(
                org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.HEARTBEAT_SOUND_EVENT, 620);
        translator.translateClientbound(data, null);
        equal(615, data.getMetadata().get(
                org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.HEARTBEAT_SOUND_EVENT),
                "no heartbeat is renumbered");

        MovePlayerPacket other = new MovePlayerPacket();
        check(translator.translateClientbound(other, null) == other, "other clientbound packets must pass through");
        check(translator.translateServerbound(other, null) == other, "other serverbound packets must pass through");
        check(translator.translateServerbound(
                new org.cloudburstmc.protocol.bedrock.packet.ServerboundDataStorePacket(), null) == null,
                "ServerboundDataStorePacket must be dropped");
    }

    private void newerBlocks() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        for (BedrockStandIns.StandIn standIn : BedrockStandIns.newer()) {
            check(!mapping.hasNetworkId(standIn.hash()), "the palette lacks the newer block");
            check(mapping.javaStateForNetworkId(standIn.hash()) != BedrockBlockMapping.UNMAPPED,
                    "every newer block resolves, missing " + standIn);
        }
        equal(mapping.javaStateForNetworkId(BedrockBlockHash.of("minecraft:red_nether_brick_slab",
                        Map.of("minecraft:vertical_half", "bottom"))),
                mapping.javaStateForNetworkId(1948266517), "red concrete slab by the id a 1.26.60 server sends");
        for (String corner : List.of("none", "inner_left", "inner_right", "outer_left", "outer_right")) {
            equal(mapping.javaStateForNetworkId(BedrockBlockHash.of("minecraft:diorite_stairs",
                            Map.of("upside_down_bit", (byte) 1, "weirdo_direction", 2))),
                    mapping.javaStateForNetworkId(BedrockBlockHash.of("minecraft:calcite_stairs",
                            Map.of("minecraft:corner", corner, "upside_down_bit", (byte) 1,
                                    "weirdo_direction", 2))), "calcite stairs, corner " + corner);
        }
        equal(mapping.javaStateForNetworkId(BedrockBlockHash.of("minecraft:oxidized_cut_copper_stairs",
                        Map.of("upside_down_bit", (byte) 0, "weirdo_direction", 0))),
                mapping.javaStateForNetworkId(-1989613087), "lime wool stairs once the proxy took their corner off");
        equal("minecraft:red_nether_brick_slab", BedrockStandIns.item("minecraft:red_concrete_slab"),
                "a newer block's item has a relative too");
        check(BedrockStandIns.item("minecraft:stone") == null, "an ordinary item has none");
    }

    private void bedrockLang() throws Exception {
        java.util.Map<String, String> lines = new java.util.HashMap<>();
        BedrockLang.read(java.util.List.of(
                "## comment",
                "commands.give.successRecipient=You have been given %1$s * %2$d\t#",
                "a.percent=100% sure, %s",
                "not a line"), lines);
        check(lines.size() == 2, "only key lines are read");
        check(lines.get("commands.give.successRecipient").equals("You have been given %1$s * %2$s"),
                "numbered arguments keep their place");
        check(lines.get("a.percent").equals("100%% sure, %s"), "a bare percent sign is escaped");
    }

    private void itemFrames() throws Exception {
        List<byte[]> written = new ArrayList<>();
        int[] ids = {10};
        BedrockItemFrames frames = new BedrockItemFrames(BedrockBlockMapping.load(),
                new Java776ClientboundEncoder(1 << 16), 1, 2, () -> ids[0]++, stored -> null,
                () -> true, written::add, message -> {
                });
        Map<String, Object> states = Map.of("facing_direction", 3, "item_frame_map_bit", false,
                "item_frame_photo_bit", false);
        int frame = BedrockBlockHash.of("minecraft:frame", states);
        check(frames.shape(frame, true).facing() == 3, "frame facing from the block state");
        int[][] sections = new int[1][4096];
        sections[0][ColumnNeighbourhood.index(1, 2, 3)] = frame;
        NbtMap tag = NbtMap.builder().putString("id", "ItemFrame").putInt("x", 17).putInt("y", 2)
                .putInt("z", -13).putFloat("ItemRotation", 90F)
                .putCompound("Item", NbtMap.builder().putString("Name", "minecraft:stone").build())
                .build();
        frames.column(1, -1, 0, sections, List.of(tag), true);
        equal(2, written.size(), "spawn and metadata");
        BedrockItemFrames.Hit hit = frames.hit(10).orElseThrow();
        check(hit.at().x() == 17 && hit.at().y() == 2 && hit.at().z() == -13, "frame position");
        check(hit.filled(), "frame holds an item");
        equal(2, BedrockItemFrames.rotation(tag), "rotation step");
        check(!frames.block(17, 2, -13, 0, true), "other block is not a frame");
        equal(3, written.size(), "frame removed");
        check(frames.hit(10).isEmpty(), "frame gone");
    }

    private void pistons() throws Exception {
        BedrockBlockMapping mapping = BedrockBlockMapping.load();
        BedrockPistons mapped = BedrockPistons.from(mapping);
        for (String name : new String[] {"minecraft:piston", "minecraft:sticky_piston"}) {
            for (int facing = 0; facing < 6; facing++) {
                int retracted = mapping.javaStateForNetworkId(
                        BedrockBlockHash.of(name, java.util.Map.of("facing_direction", facing)));
                equal(retracted - 6, mapped.extended(retracted, true), name + " extends, facing " + facing);
                check(mapped.direction(retracted).isPresent(), name + " has a direction");
            }
        }
        BedrockPistons pistons = new BedrockPistons(2263, 2241);
        equal(2257, pistons.extended(2263, true), "extended north piston");
        equal(2263, pistons.extended(2263, false), "retracted piston");
        equal(1, pistons.direction(2261).orElseThrow(), "up is Java direction 1");
        NbtMap expanding = NbtMap.builder().putString("id", "PistonArm").putByte("State", (byte) 1)
                .putList("AttachedBlocks", NbtType.INT, List.of(0, 1, 0)).build();
        BedrockPistons.Motion motion = pistons.change(0, 0, 0, expanding, 2267, 0).orElseThrow();
        check(motion.action() == 0 && motion.direction() == 1, "extend upwards");
        check(pistons.change(0, 0, 0, expanding, 2267, 0).isEmpty(), "one event per change");
        check(pistons.holding(0, 3, 0), "pushed block destination is held");
        check(pistons.due(BedrockPistons.SETTLE_NANOS - 1).isEmpty(), "not due yet");
        equal(4, pistons.due(BedrockPistons.SETTLE_NANOS).size(), "positions to restate");
        check(!pistons.holding(0, 0, 0), "released");
    }

    private void signWrap() throws Exception {
        String[] shortLine = BedrockBlockEntities.wrapSignText("Hello");
        check(shortLine.length == 1 && shortLine[0].equals("Hello"), "a line that fits must stay one line");

        String[] explicit = BedrockBlockEntities.wrapSignText("one\ntwo");
        check(explicit.length == 2 && explicit[0].equals("one") && explicit[1].equals("two"),
                "an explicit newline must stay a hard break");

        String longLine = "You can also buy it if you want to support the server";
        String[] wrapped = BedrockBlockEntities.wrapSignText(longLine);
        check(wrapped.length > 1, "a line past the sign width must wrap");
        StringBuilder rejoined = new StringBuilder();
        for (String line : wrapped) {
            check(line.length() <= 20, "no wrapped line may run past the sign face: " + line);
            if (rejoined.length() > 0) {
                rejoined.append(' ');
            }
            rejoined.append(line);
        }
        check(rejoined.toString().equals(longLine), "wrapping must not lose or add text");

        String coloured = "§cPlease read all the rules in the menu today please";
        String[] colouredWrapped = BedrockBlockEntities.wrapSignText(coloured);
        check(colouredWrapped.length > 1, "a coloured line past the sign width must wrap");
        for (int index = 1; index < colouredWrapped.length; index++) {
            check(colouredWrapped[index].startsWith("§c"),
                    "a wrapped continuation must re-open with the active colour: " + colouredWrapped[index]);
        }

        String reset = "§c§lBold red long enough to wrap onto a second line here §rplain tail of the sign";
        String[] resetWrapped = BedrockBlockEntities.wrapSignText(reset);
        boolean sawReset = false;
        for (String line : resetWrapped) {
            int resetAt = line.indexOf("§r");
            if (resetAt >= 0 && line.substring(resetAt).contains("plain")) {
                sawReset = true;
            }
        }
        check(sawReset, "a §r mid-line must survive the wrap, so the tail after it is plain");

        String[] acrossNewline = BedrockBlockEntities.wrapSignText("§6Premium kit\n+ 2x sell");
        check(acrossNewline.length == 2 && acrossNewline[1].startsWith("§6"),
                "a colour must carry across an explicit newline too: " + acrossNewline[1]);

        String[] column = BedrockBlockEntities.wrapSignText("§6100m money\n1b money\n50b money\n100b money");
        check(column.length == 4, "four explicit lines stay four lines");
        for (int index = 1; index < column.length; index++) {
            check(column[index].startsWith("§6"),
                    "the colour must carry to every line after a newline: " + column[index]);
        }

        String[] resetAcrossNewline = BedrockBlockEntities.wrapSignText("§cRed\n§rPlain");
        check(resetAcrossNewline[1].endsWith("Plain")
                        && resetAcrossNewline[1].substring(0, resetAcrossNewline[1].length() - 5).contains("§r"),
                "§r before a newline must reach the next line so the tail is plain: " + resetAcrossNewline[1]);
    }

    private static void waitUntil(BooleanSupplier condition, Duration timeout, String detail) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        boolean met = condition.getAsBoolean();
        while (!met && System.nanoTime() < deadline) {
            Thread.sleep(10);
            met = condition.getAsBoolean();
        }
        check(met, detail);
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static final class Client implements AutoCloseable {
        private final Socket socket;
        private final JavaPacketStream packets;

        private Client(Socket socket) throws IOException {
            this.socket = socket;
            packets = new JavaPacketStream(socket.getInputStream(), socket.getOutputStream());
        }

        static Client connect(InetSocketAddress address) throws IOException {
            Socket socket = new Socket();
            socket.connect(address, 5_000);
            socket.setSoTimeout(5_000);
            socket.setTcpNoDelay(true);
            return new Client(socket);
        }

        void send(byte[] packet, int maximumFrameBytes) throws IOException {
            packets.writePacket(packet, maximumFrameBytes);
        }

        void writeRaw(byte[] bytes) throws IOException {
            socket.getOutputStream().write(bytes);
            socket.getOutputStream().flush();
        }

        byte[] read(int maximumFrameBytes) throws IOException {
            byte[] packet = packets.readPacket(maximumFrameBytes, UNLIMITED);
            if (packet == null) {
                throw new IOException("server closed before expected packet");
            }
            return packet;
        }

        byte[] readOrNull(int maximumFrameBytes) throws IOException {
            return packets.readPacket(maximumFrameBytes, UNLIMITED);
        }

        void expectClosedWithoutPacket(int maximumFrameBytes, String detail) throws Exception {
            try {
                equal(null, packets.readPacket(maximumFrameBytes, UNLIMITED), detail);
            } catch (SocketTimeoutException exception) {
                throw new AssertionError(detail + "; socket remained open", exception);
            } catch (IOException expected) {
                // A reset still proves that no framed plaintext packet was received.
            }
        }

        String completeKeyExchange(int protocol, String username) throws Exception {
            JavaPacketReader request = new JavaPacketReader(read(PRE_AUTH_FRAME_BYTES));
            equal(1, request.readVarInt(), "key request id");
            long salt = request.readLong();
            equal("server", request.readString(20), "server name");
            KeyFactory keys = KeyFactory.getInstance("XDH");
            PublicKey serverKey = keys.generatePublic(new X509EncodedKeySpec(request.readByteArray(128)));
            check(request.readBoolean(), "server requires authentication");
            request.requireFullyRead();

            java.security.KeyPair own = java.security.KeyPairGenerator.getInstance("X25519").generateKeyPair();
            Class<?> exchange = Class.forName("org.endstone.endlinkjava.auth.JavaKeyExchange");
            var derive = exchange.getDeclaredMethod("derive", int.class, long.class, java.security.KeyPair.class,
                    PublicKey.class, String.class, PublicKey.class, PublicKey.class);
            derive.setAccessible(true);
            Object session = derive.invoke(null, protocol, salt, own, serverKey, username, serverKey, own.getPublic());
            JavaPacketWriter response = new JavaPacketWriter(300);
            response.writeVarInt(1)
                    .writeByteArray(own.getPublic().getEncoded(), 128)
                    .writeBytes((byte[]) reflect(session, "signature"));
            send(response.toByteArray(), PRE_AUTH_FRAME_BYTES);

            JavaPacketReader options = new JavaPacketReader(read(PRE_AUTH_FRAME_BYTES));
            equal(6, options.readVarInt(), "apply options id");
            equal(1, options.readUnsignedByte(), "encryption is applied");
            options.requireFullyRead();
            send(new byte[] {5}, PRE_AUTH_FRAME_BYTES);
            packets.enableEncryption(
                    (javax.crypto.Cipher) reflect(session, "newClientDecryptCipher"),
                    (javax.crypto.Cipher) reflect(session, "newClientEncryptCipher"));
            return (String) reflect(session, "serverDigest");
        }

        private static Object reflect(Object target, String method) throws Exception {
            var found = target.getClass().getDeclaredMethod(method);
            found.setAccessible(true);
            return found.invoke(target);
        }

        void completeEncryptionHandshake() throws Exception {
            JavaPacketReader request = new JavaPacketReader(read(PRE_AUTH_FRAME_BYTES));
            equal(1, request.readVarInt(), "encryption request id");
            equal("", request.readString(20), "empty server id");
            byte[] publicKeyBytes = request.readByteArray(2_048);
            byte[] verifyToken = request.readByteArray(32);
            equal(4, verifyToken.length, "verify-token length");
            check(request.readBoolean(), "server requires authentication");
            request.requireFullyRead();

            PublicKey publicKey = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(publicKeyBytes));
            byte[] secretBytes = new byte[JavaOnlineCrypto.AES_SECRET_BYTES];
            for (int index = 0; index < secretBytes.length; index++) {
                secretBytes[index] = (byte) (index * 11 + 7);
            }
            JavaPacketWriter response = new JavaPacketWriter(300);
            response.writeVarInt(1)
                    .writeByteArray(rsaEncrypt(publicKey, secretBytes), 256)
                    .writeByteArray(rsaEncrypt(publicKey, verifyToken), 256);
            send(response.toByteArray(), PRE_AUTH_FRAME_BYTES);

            SecretKey sharedSecret = new SecretKeySpec(secretBytes, "AES");
            packets.enableEncryption(
                    JavaOnlineCrypto.newDecryptCipher(sharedSecret),
                    JavaOnlineCrypto.newEncryptCipher(sharedSecret)
            );
            Arrays.fill(secretBytes, (byte) 0);
        }

        void enableCompression(int threshold) {
            packets.enableCompression(new JavaCompression(
                    threshold,
                    FRAME_BYTES,
                    UNCOMPRESSED_BYTES,
                    EXPANSION_RATIO
            ));
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }

        private static byte[] rsaEncrypt(PublicKey key, byte[] value) throws Exception {
            Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            return cipher.doFinal(value);
        }
    }

    private static final class RecordingAcceptor implements FrontendAcceptor {
        private final FrontendDescriptor descriptor = new FrontendDescriptor(
                "java",
                EndlinkJavaPlugin.CANONICAL_BEDROCK,
                "_"
        );
        private final AtomicInteger openCalls = new AtomicInteger();
        private final AtomicInteger port = new AtomicInteger();
        private final AtomicReference<FrontendOpenRequest> request = new AtomicReference<>();
        private final CountDownLatch opened = new CountDownLatch(1);
        private final RecordingConnection connection = new RecordingConnection();
        private final AtomicReference<FrontendTransport> transport = new AtomicReference<>();
        private final AtomicReference<Boolean> closed = new AtomicReference<>(false);
        private final AtomicReference<LevelChunkPacket> offered = new AtomicReference<>();

        @Override
        public FrontendDescriptor descriptor() {
            return descriptor;
        }

        @Override
        public FrontendOpenResult open(FrontendOpenRequest openRequest, FrontendTransport transport) {
            openCalls.incrementAndGet();
            request.set(openRequest);
            connection.identity = openRequest.identity();
            connection.address = openRequest.clientAddress();
            this.transport.set(transport);
            LevelChunkPacket packet = new LevelChunkPacket();
            packet.setData(Unpooled.buffer(0));
            offered.set(packet);
            transport.sendToFrontend(packet);
            opened.countDown();
            return new FrontendOpenResult.Accepted(connection);
        }

        @Override
        public void close() {
            closed.set(true);
        }
    }

    private record TestPluginContext(Path dataFolder, List<String> messages) implements PluginContext {
        @Override
        public ProxyConfig proxyConfig() {
            java.util.Properties properties = new java.util.Properties();
            properties.setProperty("maxPlayers", "30");
            return ProxyConfig.from(properties);
        }

        @Override
        public void info(String message) {
            messages.add(message);
        }

        @Override
        public void addProtocolUpgrade(
                CanonicalProtocol older,
                CanonicalProtocol newer,
                PacketTranslator translator
        ) {
            messages.add("protocol-upgrade:" + older.protocolVersion() + "->" + newer.protocolVersion());
        }

        @Override
        public void addTrustedListener(TrustedListenerSpec spec) {
            throw new AssertionError("EndlinkJava must not register a loopback trusted listener");
        }
    }

    private static final class RecordingConnection implements FrontendConnection {
        private final AtomicInteger closeCalls = new AtomicInteger();
        private final java.util.concurrent.BlockingQueue<BedrockPacket> sent =
                new java.util.concurrent.LinkedBlockingQueue<>();
        private volatile AuthenticatedFrontendIdentity identity;
        private volatile InetSocketAddress address;
        private volatile boolean open = true;
        private volatile boolean throwAfterClose;

        @Override
        public String frontendId() {
            return "java";
        }

        @Override
        public AuthenticatedFrontendIdentity identity() {
            return identity;
        }

        @Override
        public InetSocketAddress clientAddress() {
            return address;
        }

        @Override
        public boolean sendToProxy(BedrockPacket packet) {
            sent.add(packet);
            return open;
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public Optional<String> backendName() {
            return Optional.empty();
        }

        @Override
        public void close(CharSequence reason) {
            if (open) {
                open = false;
                closeCalls.incrementAndGet();
                if (throwAfterClose) {
                    throw new IllegalStateException("synthetic Endlink close failure");
                }
            }
        }
    }
}
