package com.koudesuk.createhammerbid.gametest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllSoundEvents;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * The online players of one test. No client sits behind them, but they click and send packets
 * through the same server code as real ones, and everything the server tells them can be read back.
 * Closing logs everybody out, so a failed test leaves nothing behind for the others.
 */
class TestPlayers implements AutoCloseable {
    /** Air-only structures written by ModDataProvider; stripped from the released jar like this package. */
    static final String EMPTY = "gametest/empty"; // 5x4x5
    static final String LARGE = "gametest/large"; // 18x14x9

    /** Slot of the held item. Items given to a player fill the inventory from slot 0 and stay out of it. */
    static final int HAND_SLOT = 8;
    /** Common multiple of all intervals at which our items check themselves in an inventory. */
    private static final int ITEM_CHECK_INTERVAL = 200;

    final GameTestHelper helper;
    final ServerLevel level;
    final MinecraftServer server;
    final AuctionManager manager;
    private final Map<ServerPlayer, EmbeddedChannel> online = new LinkedHashMap<>();

    TestPlayers(GameTestHelper helper) {
        this.helper = helper;
        this.level = helper.getLevel();
        this.server = level.getServer();
        this.manager = AuctionManager.get(server);
    }

    // ------------------------------------------------------------------------
    // Joining and leaving
    // ------------------------------------------------------------------------

    ServerPlayer join(String name) {
        return join(new GameProfile(UUID.randomUUID(), name));
    }

    ServerPlayer joinWithDiamonds(String name, int amount) {
        ServerPlayer player = join(name);
        player.getInventory().add(new ItemStack(Items.DIAMOND, amount));
        return player;
    }

    /** The same account logging back in; the server restores the inventory it saved. */
    ServerPlayer rejoin(ServerPlayer left) {
        return join(left.getGameProfile());
    }

    private ServerPlayer join(GameProfile profile) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        // A subclass on purpose: NeoForge only accepts a plain ServerPlayer after a real login.
        ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation()) {};
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        online.put(player, channel);
        // The test server defaults to creative, where a full inventory swallows items.
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = HAND_SLOT;
        moveTo(player, 4.5, 1, 4.5);
        return player;
    }

    Set<ServerPlayer> players() {
        return Set.copyOf(online.keySet());
    }

    /** Coordinates relative to the test structure. */
    void moveTo(ServerPlayer player, double x, double y, double z) {
        player.moveTo(helper.absoluteVec(new Vec3(x, y, z)));
    }

    void leave(ServerPlayer player) {
        online.remove(player);
        server.getPlayerList().remove(player);
    }

    @Override
    public void close() {
        for (ServerPlayer player : players())
            leave(player);
    }

    /** For tests that span ticks: closes this as soon as the test passed, failed or timed out. */
    void closeWhenDone() {
        helper.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo test) {}

            @Override
            public void testPassed(GameTestInfo test, GameTestRunner runner) {
                close();
            }

            @Override
            public void testFailed(GameTestInfo test, GameTestRunner runner) {
                close();
            }

            @Override
            public void testAddedForRerun(GameTestInfo oldTest, GameTestInfo newTest, GameTestRunner runner) {}
        });
    }

    // ------------------------------------------------------------------------
    // What a client does
    // ------------------------------------------------------------------------

    /** Right-clicks the top of a block. The stack stays in the player's hand afterwards. */
    InteractionResult click(ServerPlayer player, ItemStack held, BlockPos pos) {
        return click(player, held, pos, Direction.UP, false);
    }

    InteractionResult sneakClick(ServerPlayer player, ItemStack held, BlockPos pos) {
        return click(player, held, pos, Direction.UP, true);
    }

    InteractionResult click(ServerPlayer player, ItemStack held, BlockPos pos, Direction face, boolean sneaking) {
        BlockPos target = helper.absolutePos(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setShiftKeyDown(sneaking);
        InteractionResult result = player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(target).relative(face, 0.5), face, target, false));
        player.setShiftKeyDown(false);
        return result;
    }

    /** Right-clicks into the air. */
    InteractionResult use(ServerPlayer player, ItemStack held, boolean sneaking) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setShiftKeyDown(sneaking);
        InteractionResult result = player.gameMode.useItem(player, level, held, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        return result;
    }

    /** Runs the periodic checks of an item, as if {@code player} had been carrying it for a while. */
    void carry(ServerPlayer player, ItemStack stack) {
        stack.inventoryTick(level, player, Math.floorMod(-level.getGameTime(), ITEM_CHECK_INTERVAL), false);
    }

    /** Sends a packet to the server: encoded, decoded, looked up in the registry and handled. */
    <T extends CustomPacketPayload> void send(ServerPlayer player, StreamCodec<RegistryFriendlyByteBuf, T> codec,
            T payload) {
        player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(transmit(codec, payload)));
    }

    /** What arrives on the other side of the network. */
    <T> T transmit(StreamCodec<? super RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(),
                ConnectionType.NEOFORGE);
        codec.encode(buffer, value);
        T received = codec.decode(buffer);
        helper.assertValueEqual(buffer.readableBytes(), 0, "bytes nobody read of " + value);
        return received;
    }

    /** A stack must come back unchanged from a save file and from the network. */
    void assertSurvives(ItemStack stack) {
        Tag saved = stack.save(level.registryAccess());
        ItemStack loaded = ItemStack.parse(level.registryAccess(), saved).orElseThrow();
        helper.assertValueEqual(loaded.save(level.registryAccess()), saved, "stack read from a save file");
        ItemStack received = transmit(ItemStack.STREAM_CODEC, stack);
        helper.assertValueEqual(received.save(level.registryAccess()), saved, "stack received by a client");
    }

    // ------------------------------------------------------------------------
    // What a client gets to see
    // ------------------------------------------------------------------------

    /** Every packet of this type since the last call of {@link #told} or {@link #assertTold}. */
    <T> List<T> received(ServerPlayer player, Class<T> packetType) {
        EmbeddedChannel channel = online.get(player);
        channel.flushOutbound();
        return channel.outboundMessages().stream().filter(packetType::isInstance).map(packetType::cast).toList();
    }

    /**
     * Translation keys of all messages since the last call, without the mod id: "message.no_auction".
     * A message without a translation fails the test.
     */
    List<String> told(ServerPlayer player) {
        List<String> keys = new ArrayList<>();
        for (ClientboundSystemChatPacket packet : received(player, ClientboundSystemChatPacket.class))
            keys.addAll(keysOf(packet.content()));
        online.get(player).outboundMessages().clear();
        return shorten(keys);
    }

    void assertTold(ServerPlayer player, String... keys) {
        List<String> told = told(player);
        for (String key : keys)
            helper.assertTrue(told.contains(key),
                    player.getGameProfile().getName() + " should read " + key + " but got " + told);
    }

    /** A refusal: the reason to read, and the sound that tells of it behind an open screen. */
    void assertDenied(ServerPlayer player, String reason) {
        helper.assertTrue(heardDeny(player),
                player.getGameProfile().getName() + " should hear that something failed: " + reason);
        assertTold(player, reason);
    }

    /** Whether the deny sound arrived since the last look at the messages. */
    boolean heardDeny(ServerPlayer player) {
        return received(player, ClientboundSoundPacket.class).stream()
                .anyMatch(packet -> packet.getSound().value() == AllSoundEvents.DENY.getMainEvent());
    }

    /** Translation keys of the lines an item adds to its tooltip, without the mod id. */
    List<String> tooltip(ItemStack stack) {
        List<Component> lines = new ArrayList<>();
        stack.getItem().appendHoverText(stack, Item.TooltipContext.of(level), lines, TooltipFlag.NORMAL);
        List<String> keys = new ArrayList<>();
        for (Component line : lines)
            keys.addAll(keysOf(line));
        return shorten(keys);
    }

    private List<String> shorten(List<String> keys) {
        assertTranslated(helper, keys);
        return keys.stream().map(key -> key.replace("." + CreateHammerBid.MODID, "")).toList();
    }

    /** Full translation keys used anywhere in a text, arguments included. */
    static List<String> keysOf(Component text) {
        List<String> keys = new ArrayList<>();
        if (text.getContents() instanceof TranslatableContents contents) {
            keys.add(contents.getKey());
            for (Object argument : contents.getArgs())
                if (argument instanceof Component nested)
                    keys.addAll(keysOf(nested));
        }
        for (Component sibling : text.getSiblings())
            keys.addAll(keysOf(sibling));
        return keys;
    }

    /** Last part of the translation key of a text. */
    static String keyOf(Component text) {
        String key = text.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
        return key.substring(key.lastIndexOf('.') + 1);
    }

    /** Fails on keys of this mod that a player would see raw. */
    static void assertTranslated(GameTestHelper helper, Iterable<String> keys) {
        for (String key : keys)
            if (key.contains(CreateHammerBid.MODID))
                for (String language : List.of("en_us", "zh_tw"))
                    helper.assertTrue(ModResources.translations(language).has(key), language + " lacks " + key);
    }

    boolean hasAdvancement(ServerPlayer player, String name) {
        AdvancementHolder advancement = server.getAdvancements()
                .get(ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, name));
        helper.assertTrue(advancement != null, "missing advancement " + name);
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    // ------------------------------------------------------------------------
    // Counting and settings
    // ------------------------------------------------------------------------

    static int diamonds(ServerPlayer player) {
        return count(player, new ItemStack(Items.DIAMOND));
    }

    /** Items identical to {@code like}, components included. */
    static int count(ServerPlayer player, ItemStack like) {
        int total = 0;
        for (ItemStack stack : player.getInventory().items)
            if (ItemStack.isSameItemSameComponents(stack, like))
                total += stack.getCount();
        return total;
    }

    /** Items of the same type as {@code like}, whatever their components. */
    static int countItem(ServerPlayer player, ItemStack like) {
        int total = 0;
        for (ItemStack stack : player.getInventory().items)
            if (ItemStack.isSameItem(stack, like))
                total += stack.getCount();
        return total;
    }

    static int count(IItemHandler handler, ItemStack like) {
        int total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++)
            if (ItemStack.isSameItemSameComponents(handler.getStackInSlot(slot), like))
                total += handler.getStackInSlot(slot).getCount();
        return total;
    }

    /**
     * Runs {@code test} with another setting. It must finish within the call: all tests share one
     * config, so a setting that outlives the tick would leak into the others.
     */
    static <T> void withConfig(ModConfigSpec.ConfigValue<T> setting, T value, Runnable test) {
        T original = setting.get();
        setting.set(value);
        try {
            test.run();
        } finally {
            setting.set(original);
        }
    }
}
