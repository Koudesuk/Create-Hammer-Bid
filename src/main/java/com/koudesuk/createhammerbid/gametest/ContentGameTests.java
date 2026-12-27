package com.koudesuk.createhammerbid.gametest;

import static com.koudesuk.createhammerbid.gametest.TestPlayers.EMPTY;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Everything around the code: names, models, textures, recipes, loot, tags, advancements and
 * settings. Most of these tests walk over whatever is registered, so new content is covered as soon
 * as it exists.
 */
@GameTestHolder(CreateHammerBid.MODID)
@PrefixGameTestTemplate(false)
public final class ContentGameTests {
    private static final String NAMESPACE = CreateHammerBid.MODID + ":";
    private static final Pattern PLACEHOLDER = Pattern.compile("%%|%(?:\\d+\\$)?[sd]");

    private ContentGameTests() {}

    // ------------------------------------------------------------------------
    // Texts
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void everythingHasAName(GameTestHelper helper) {
        List<String> keys = new ArrayList<>(List.of("itemGroup." + CreateHammerBid.MODID));
        for (Block block : blocks())
            keys.add(block.getDescriptionId());
        for (Item item : items())
            keys.add(item.getDescriptionId());
        TestPlayers.assertTranslated(helper, keys);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void languagesAreInStep(GameTestHelper helper) {
        JsonObject english = ModResources.translations("en_us");
        JsonObject chinese = ModResources.translations("zh_tw");
        helper.assertValueEqual(difference(english.keySet(), chinese.keySet()), Set.of(), "keys zh_tw lacks");
        helper.assertValueEqual(difference(chinese.keySet(), english.keySet()), Set.of(), "keys en_us lacks");
        for (String key : english.keySet()) {
            helper.assertFalse(chinese.get(key).getAsString().isBlank(), key + " is empty");
            helper.assertValueEqual(placeholders(chinese.get(key)), placeholders(english.get(key)),
                    "placeholders of " + key);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Models and textures
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void everyBlockStateHasAModel(GameTestHelper helper) {
        for (Block block : blocks()) {
            JsonObject definition = ModResources.json(ModResources.asset("blockstates/" + name(block) + ".json"));
            if (definition.has("multipart"))
                continue; // parts without conditions apply to every state
            Set<String> variants = definition.getAsJsonObject("variants").keySet();
            for (BlockState state : block.getStateDefinition().getPossibleStates())
                helper.assertValueEqual(variants.stream().filter(variant -> matches(state, variant)).count(), 1L,
                        "variants for " + state);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void modelsUseExistingFiles(GameTestHelper helper) {
        Set<String> models = new HashSet<>();
        Set<String> textures = new HashSet<>();
        for (Item item : items())
            models.add(NAMESPACE + "item/" + BuiltInRegistries.ITEM.getKey(item).getPath());
        for (String folder : List.of("blockstates", "models"))
            for (Path file : ModResources.files(ModResources.asset(folder), ".json"))
                collectReferences(ModResources.json(file), models, textures);
        assertFilesExist(helper, models, "models/", ".json");
        assertFilesExist(helper, textures, "textures/", ".png");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void draperyHasEveryColour(GameTestHelper helper) {
        for (String size : List.of("small", "medium", "large"))
            for (DyeColor color : DyeColor.values()) {
                String path = "textures/block/drapery/drapery_" + size + "_" + color.getName() + ".png";
                helper.assertTrue(Files.exists(ModResources.asset(path)), "missing " + path);
            }
        helper.succeed();
    }

    /**
     * The screens draw these parts of their textures (ModGuiTextures, which a server cannot load).
     * Redrawing a panel in another size without telling the code would cut it off.
     */
    @GameTest(template = EMPTY)
    public static void screensFitTheirTextures(GameTestHelper helper) throws IOException {
        Map<String, Rectangle> panels = Map.of(
                "auction_display_case", new Rectangle(12, 18, 232, 126),
                "auctioneer_ledger", new Rectangle(12, 13, 232, 152),
                "bidder_paddle", new Rectangle(9, 15, 238, 148));
        for (Map.Entry<String, Rectangle> panel : panels.entrySet()) {
            BufferedImage image = guiTexture(panel.getKey());
            helper.assertValueEqual(List.of(image.getWidth(), image.getHeight()), List.of(256, 256),
                    "size of " + panel.getKey());
            helper.assertValueEqual(visiblePart(image), panel.getValue(), "panel in " + panel.getKey());
        }
        helper.succeed();
    }

    /**
     * The auctioned item is centred in its cell only while the cell's light field is exactly the box
     * the screen uses for it: the dark edge of the frame has to start right outside that box.
     */
    @GameTest(template = EMPTY)
    public static void itemCellsFitTheirItems(GameTestHelper helper) throws IOException {
        Map<String, Rectangle> cells = Map.of(
                "auction_display_case", new Rectangle(12 + 108, 18 + 59, 16, 16),
                "auctioneer_ledger", new Rectangle(12 + 192, 13 + 52, 22, 22),
                "bidder_paddle", new Rectangle(9 + 207, 15 + 40, 16, 16));
        for (Map.Entry<String, Rectangle> cell : cells.entrySet()) {
            BufferedImage image = guiTexture(cell.getKey());
            Rectangle field = cell.getValue();
            int darkestField = Integer.MAX_VALUE;
            int brightestEdge = 0;
            for (int y = field.y - 1; y <= field.y + field.height; y++)
                for (int x = field.x - 1; x <= field.x + field.width; x++) {
                    int brightness = brightness(image.getRGB(x, y));
                    if (field.contains(x, y))
                        darkestField = Math.min(darkestField, brightness);
                    else
                        brightestEdge = Math.max(brightestEdge, brightness);
                }
            helper.assertTrue(brightestEdge < darkestField,
                    "the frame must start right outside the item in " + cell.getKey());
        }
        helper.succeed();
    }

    /** The silver footer leaves the same room above and below the 18 pixels of a button. */
    @GameTest(template = EMPTY)
    public static void footerButtonsAreCentred(GameTestHelper helper) throws IOException {
        Map<String, Point> buttons = Map.of(
                "auction_display_case", new Point(12 + 206, 18 + 100),
                "auctioneer_ledger", new Point(12 + 206, 13 + 126),
                "bidder_paddle", new Point(9 + 206, 15 + 122));
        for (Map.Entry<String, Point> entry : buttons.entrySet()) {
            BufferedImage image = guiTexture(entry.getKey());
            Point button = entry.getValue();
            helper.assertValueEqual(List.of(silverRows(image, button.x, button.y - 1, -1),
                    silverRows(image, button.x, button.y + 18, 1)), List.of(2, 2),
                    "room above and below the buttons of " + entry.getKey());
        }
        helper.succeed();
    }

    /** Ponder skips blocks it does not know, which leaves holes in the scene instead of an error. */
    @GameTest(template = EMPTY)
    public static void ponderScenesUseKnownBlocks(GameTestHelper helper) throws IOException {
        List<Path> scenes = ModResources.files(ModResources.asset("ponder"), ".nbt");
        helper.assertFalse(scenes.isEmpty(), "there must be ponder scenes");
        for (Path scene : scenes)
            try (InputStream stream = Files.newInputStream(scene)) {
                ListTag palette = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap())
                        .getList("palette", Tag.TAG_COMPOUND);
                helper.assertFalse(palette.isEmpty(), scene + " must contain blocks");
                for (int i = 0; i < palette.size(); i++)
                    assertKnownState(helper, palette.getCompound(i), scene);
            }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Recipes, loot and tags
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void everyRecipeWorks(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var registries = helper.getLevel().registryAccess();
        Set<Item> craftable = new HashSet<>();
        for (ResourceLocation id : dataFiles("recipe")) {
            RecipeHolder<?> recipe = manager.byKey(id).orElse(null);
            helper.assertTrue(recipe != null, "recipe " + id + " was not loaded");
            ItemStack result = recipe.value().getResultItem(registries);
            helper.assertFalse(result.isEmpty(), "recipe " + id + " makes nothing");
            craftable.add(result.getItem());
            for (Ingredient ingredient : recipe.value().getIngredients())
                helper.assertTrue(ingredient.isEmpty() || !ingredient.hasNoItems(),
                        "recipe " + id + " needs something that does not exist");
        }
        // These two only come out of an auction.
        Set<Item> earned = Set.of(ModItems.AUCTION_TICKET.get(), ModItems.AUCTION_PACKAGE.get());
        for (Item item : items())
            helper.assertValueEqual(craftable.contains(item), !earned.contains(item), item + " can be crafted");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void blocksDropThemselves(GameTestHelper helper) {
        for (Block block : blocks()) {
            List<ItemStack> drops = drops(helper, block.defaultBlockState());
            if (block.asItem() == Items.AIR)
                helper.assertTrue(drops.isEmpty(), block + " has no item and must drop nothing");
            else
                helper.assertTrue(drops.size() == 1 && ItemStack.matches(drops.getFirst(), new ItemStack(block)),
                        block + " must drop itself but drops " + drops);
        }
        helper.assertTrue(drops(helper, ModBlocks.CONTAINMENT_DOOR.get().defaultBlockState()
                .setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER)).isEmpty(), "a door must not drop twice");
        List<ItemStack> slabs = drops(helper, ModBlocks.BRASS_FRAMED_SLAB.get().defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        helper.assertTrue(slabs.size() == 1 && slabs.getFirst().getCount() == 2,
                "a double slab must drop both slabs but drops " + slabs);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void tagsCoverTheContent(GameTestHelper helper) {
        for (Block block : blocks()) {
            BlockState state = block.defaultBlockState();
            boolean placeable = block.asItem() != Items.AIR;
            boolean casing = name(block).startsWith("brass_framed_");
            helper.assertValueEqual(state.is(BlockTags.MINEABLE_WITH_PICKAXE), placeable, block + " and the pickaxe");
            helper.assertValueEqual(state.is(blockTag("create", "wrench_pickup")),
                    placeable && !(block instanceof DoorBlock), block + " and the wrench");
            helper.assertValueEqual(state.is(blockTag("create", "casing")), casing, block + " as a casing");
            helper.assertValueEqual(state.is(blockTag(CreateHammerBid.MODID, "containment_wall")),
                    name(block).startsWith("containment_"), block + " as part of a chamber");
        }
        // Without this tag the gantry would leave the heads of a curtain behind.
        helper.assertTrue(ModBlocks.DRAPERY_HEAD.get().defaultBlockState()
                .is(blockTag("create", "movable_empty_collider")), "drapery heads must move with their carriage");

        for (Item item : items()) {
            ItemStack stack = new ItemStack(item);
            String name = BuiltInRegistries.ITEM.getKey(item).getPath();
            helper.assertValueEqual(stack.is(itemTag(CreateHammerBid.MODID, "drapery_kits")),
                    name.endsWith("_wide"), name + " as a drapery kit");
            helper.assertValueEqual(stack.is(itemTag(CreateHammerBid.MODID, "specimen_capsules")),
                    name.endsWith("_specimen_capsule"), name + " as a capsule");
            helper.assertValueEqual(stack.is(itemTag("create", "packages")),
                    item == ModItems.AUCTION_PACKAGE.get(), name + " as a package");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Items, advancements and machines
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void creativeTabShowsEverything(GameTestHelper helper) {
        CreativeModeTab tab = CreateHammerBid.MAIN_TAB.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(helper.getLevel().enabledFeatures(), false,
                helper.getLevel().registryAccess()));
        Set<Item> shown = new HashSet<>();
        for (ItemStack stack : tab.getDisplayItems())
            helper.assertTrue(shown.add(stack.getItem()), stack + " is listed twice");
        helper.assertValueEqual(shown, new HashSet<>(items()), "items in the creative tab");
        helper.assertTrue(items().contains(tab.getIconItem().getItem()), "the icon must be one of our items");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void itemsStackAsIntended(GameTestHelper helper) {
        Set<Item> personal = Set.of(ModItems.AUCTIONEER_LEDGER.get(), ModItems.BIDDER_PADDLE.get(),
                ModItems.VAULT_ACCOUNT_CARD.get(), ModItems.AUCTION_TICKET.get(), ModItems.AUCTION_PACKAGE.get());
        for (Item item : items()) {
            ItemStack stack = new ItemStack(item);
            boolean bulky = stack.is(itemTag(CreateHammerBid.MODID, "drapery_kits"))
                    || stack.is(itemTag(CreateHammerBid.MODID, "specimen_capsules"));
            helper.assertValueEqual(stack.getMaxStackSize(), personal.contains(item) ? 1 : bulky ? 16 : 64,
                    "stack size of " + item);
            helper.assertValueEqual(stack.has(DataComponents.FIRE_RESISTANT),
                    item == ModItems.NETHERITE_SPECIMEN_CAPSULE.get(), item + " survives lava");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void advancementsAreComplete(GameTestHelper helper) {
        var advancements = helper.getLevel().getServer().getAdvancements();
        ResourceLocation root = ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "root");
        for (ResourceLocation id : dataFiles("advancement")) {
            AdvancementHolder advancement = advancements.get(id);
            helper.assertTrue(advancement != null, "advancement " + id + " was not loaded");
            DisplayInfo display = advancement.value().display().orElse(null);
            helper.assertTrue(display != null, id + " must be visible");
            List<String> keys = new ArrayList<>(TestPlayers.keysOf(display.getTitle()));
            keys.addAll(TestPlayers.keysOf(display.getDescription()));
            helper.assertValueEqual(keys.size(), 2, "translation keys of " + id);
            TestPlayers.assertTranslated(helper, keys);
            // An advancement whose parent is missing never makes it into the tree.
            helper.assertTrue(advancements.tree().get(id) != null, id + " must be part of the tree");
            helper.assertValueEqual(advancement.value().parent().isEmpty(), id.equals(root), id + " as the root");
        }
        helper.succeed();
    }

    /** What the rest of Create gets to do with our blocks. */
    @GameTest(template = EMPTY)
    public static void machinesConnectToCreate(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        for (Block block : blocks()) {
            if (block.asItem() == Items.AIR)
                continue;
            helper.setBlock(pos, block);
            boolean machine = block == ModBlocks.CONTAINMENT_CHAMBER_CORE.get()
                    || block == ModBlocks.AUCTION_PACKING_STATION.get();
            BlockPos absolute = helper.absolutePos(pos);
            // Above all the Display Case: no hopper may pull an item out of an auction.
            helper.assertValueEqual(helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, absolute,
                    Direction.UP) != null, machine, block + " offers its items to machines");

            ArmInteractionPointType type = ArmInteractionPointType.getPrimaryType(helper.getLevel(), absolute,
                    helper.getBlockState(pos));
            helper.assertValueEqual(type != null, machine, block + " as a target for mechanical arms");
            if (machine)
                helper.assertValueEqual(CreateBuiltInRegistries.ARM_INTERACTION_POINT_TYPE.getKey(type),
                        BuiltInRegistries.BLOCK.getKey(block), "arm target");
        }
        helper.assertValueEqual(BlockStressValues.getImpact(ModBlocks.CONTAINMENT_CHAMBER_CORE.get()),
                Config.CONTAINMENT_STRESS_BASE.get(), "stress impact of the core");
        helper.assertTrue(MovementBehaviour.REGISTRY.get(ModBlocks.DRAPERY_HEAD.get()) != null,
                "drapery heads must notice that they are moved");
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------------

    /** Existing worlds rely on these: a changed default changes their game, a smaller range their file. */
    @GameTest(template = EMPTY)
    public static void settingsKeepTheirLimits(GameTestHelper helper) {
        assertSetting(helper, Config.PACKING_STATION_CAPACITY, 8, 1, 64);
        assertSetting(helper, Config.ANTI_SNIPE_SECONDS, 30, 0, 600);
        assertSetting(helper, Config.MAX_DRAPERY_HEIGHT, 10, 6, 16);
        assertSetting(helper, Config.CONTAINMENT_BASE_PROCESSING_TICKS, 200, 20, 2400);
        assertSetting(helper, Config.CONTAINMENT_DEFAULT_DIFFICULTY, 32, 1, 512);
        assertSetting(helper, Config.CONTAINMENT_MIN_INTERIOR_SIZE, 3, 3, 8);
        assertSetting(helper, Config.CONTAINMENT_MAX_INTERIOR_SIZE, 11, 3, 16);
        assertSetting(helper, Config.CONTAINMENT_MIN_RPM, 16, 1, 256);
        assertSetting(helper, Config.CONTAINMENT_OVERCOMPRESSION_FACTOR, 4, 1.5, 32);
        assertSetting(helper, Config.CONTAINMENT_STRESS_BASE, 4, 0, 256);
        assertSetting(helper, Config.CONTAINMENT_STRESS_PER_BLOCK, 0.05, 0, 8);
        assertDescribed(helper, Config.BROADCAST_AUCTION_START);
        helper.assertTrue(Config.BROADCAST_AUCTION_START.getDefault(), "auctions are announced by default");
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    private static List<Block> blocks() {
        return values(CreateHammerBid.BLOCKS.getEntries());
    }

    private static List<Item> items() {
        return values(CreateHammerBid.ITEMS.getEntries());
    }

    private static <T> List<T> values(Collection<DeferredHolder<T, ? extends T>> entries) {
        List<T> values = new ArrayList<>();
        for (DeferredHolder<T, ? extends T> entry : entries)
            values.add(entry.get());
        return values;
    }

    private static String name(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    /** Ids of the data files in a folder. The server skips broken files with a log line, these tests do not. */
    private static List<ResourceLocation> dataFiles(String type) {
        Path folder = ModResources.data(type);
        List<ResourceLocation> ids = new ArrayList<>();
        for (Path file : ModResources.files(folder, ".json")) {
            String name = folder.relativize(file).toString().replace('\\', '/');
            ids.add(ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID,
                    name.substring(0, name.length() - ".json".length())));
        }
        return ids;
    }

    private static Set<String> difference(Set<String> keys, Set<String> others) {
        Set<String> difference = new TreeSet<>(keys);
        difference.removeAll(others);
        return difference;
    }

    private static int placeholders(JsonElement text) {
        int count = 0;
        Matcher matcher = PLACEHOLDER.matcher(text.getAsString());
        while (matcher.find())
            if (!matcher.group().equals("%%"))
                count++;
        return count;
    }

    /** Whether a variant like "facing=east,open=false" applies to a state. */
    private static boolean matches(BlockState state, String variant) {
        if (variant.isEmpty())
            return true;
        for (String condition : variant.split(",")) {
            String[] parts = condition.split("=");
            Property<?> property = state.getBlock().getStateDefinition().getProperty(parts[0]);
            if (property == null || !valueName(state, property).equals(parts[1]))
                return false;
        }
        return true;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static void assertKnownState(GameTestHelper helper, CompoundTag entry, Path scene) {
        ResourceLocation id = ResourceLocation.parse(entry.getString("Name"));
        helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(id), scene + " uses the unknown block " + id);
        CompoundTag properties = entry.getCompound("Properties");
        for (String name : properties.getAllKeys()) {
            Property<?> property = BuiltInRegistries.BLOCK.get(id).getStateDefinition().getProperty(name);
            helper.assertTrue(property != null && property.getValue(properties.getString(name)).isPresent(),
                    scene + " uses " + id + " with an unknown " + name + "=" + properties.getString(name));
        }
    }

    /** Finds the models and textures of this mod that a blockstate or model file refers to. */
    private static void collectReferences(JsonElement element, Set<String> models, Set<String> textures) {
        if (element.isJsonArray())
            for (JsonElement child : element.getAsJsonArray())
                collectReferences(child, models, textures);
        if (!element.isJsonObject())
            return;
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (entry.getKey().equals("textures"))
                value.getAsJsonObject().asMap().values().forEach(texture -> textures.add(texture.getAsString()));
            else if (value.isJsonPrimitive() && Set.of("model", "parent").contains(entry.getKey()))
                models.add(value.getAsString());
            else
                collectReferences(value, models, textures);
        }
    }

    private static void assertFilesExist(GameTestHelper helper, Set<String> references, String folder,
            String extension) {
        helper.assertFalse(references.isEmpty(), "there must be references to " + folder);
        for (String reference : references)
            if (reference.startsWith(NAMESPACE)) {
                String path = folder + reference.substring(NAMESPACE.length()) + extension;
                helper.assertTrue(Files.exists(ModResources.asset(path)), "missing " + path);
            }
    }

    /** Smallest rectangle around all pixels that are not fully transparent. */
    /** Rows of light silver from {@code y} on, going up (-1) or down (1). */
    private static int silverRows(BufferedImage image, int x, int y, int step) {
        int rows = 0;
        while (brightness(image.getRGB(x, y + rows * step)) > 480)
            rows++;
        return rows;
    }

    private static BufferedImage guiTexture(String name) throws IOException {
        try (InputStream stream = Files.newInputStream(ModResources.asset("textures/gui/" + name + ".png"))) {
            return ImageIO.read(stream);
        }
    }

    private static int brightness(int rgb) {
        return (rgb >> 16 & 0xFF) + (rgb >> 8 & 0xFF) + (rgb & 0xFF);
    }

    private static Rectangle visiblePart(BufferedImage image) {
        Rectangle visible = new Rectangle(-1, -1); // empty, so the first pixel replaces it
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++)
                if (image.getRGB(x, y) >>> 24 != 0)
                    visible = visible.union(new Rectangle(x, y, 1, 1));
        return visible;
    }

    private static List<ItemStack> drops(GameTestHelper helper, BlockState state) {
        return Block.getDrops(state, helper.getLevel(), helper.absolutePos(BlockPos.ZERO), null);
    }

    private static TagKey<Block> blockTag(String namespace, String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static TagKey<Item> itemTag(String namespace, String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static void assertSetting(GameTestHelper helper, ModConfigSpec.ConfigValue<? extends Number> setting,
            double standard, double min, double max) {
        String name = String.join(".", setting.getPath());
        helper.assertValueEqual(setting.getDefault().doubleValue(), standard, "default of " + name);
        for (double allowed : new double[] {min, max})
            helper.assertTrue(setting.getSpec().test(allowed), name + " must accept " + allowed);
        for (double refused : new double[] {min - 1, max + 1})
            helper.assertFalse(setting.getSpec().test(refused), name + " must refuse " + refused);
        assertDescribed(helper, setting);
    }

    /** A comment for the file, and a name and tooltip for the config screen. */
    private static void assertDescribed(GameTestHelper helper, ModConfigSpec.ConfigValue<?> setting) {
        String name = String.join(".", setting.getPath());
        helper.assertFalse(setting.getSpec().getComment().isBlank(), name + " needs a comment");
        String key = CreateHammerBid.MODID + ".configuration." + name;
        TestPlayers.assertTranslated(helper, List.of(key, key + ".tooltip"));
    }
}
