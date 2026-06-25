package com.koudesuk.createhammerbid.data;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.google.common.hash.Hashing;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.koudesuk.createhammerbid.CreateHammerBid;

import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;

public class ModDataProvider implements DataProvider {
    private static final int MAX_DISPLAY_CASE_SIZE = 3;
    private static final float BLOCK_SIZE = 16.0F;
    private static final float EPSILON = 0.0001F;
    // Blockbench templates use tiny overhangs such as -0.01/16.01 for glass panes.
    // Those are render overhangs, not structural size, so snap near-grid extents back to block units.
    private static final float MODEL_SIZE_SNAP_EPSILON = 0.25F;
    // Tolerance for deciding whether a clipped face still sits on the template element's original surface.
    // Blockbench panes/lids overhang the block grid by a fraction of a pixel (e.g. -0.01 / 16.01) so that a
    // single block does not z-fight with its neighbours. After per-block clipping those overhangs land exactly
    // on the block boundary, a fraction away from the original plane. This tolerance keeps such outer faces while
    // still discarding genuine internal clip-cuts (which are always at least a full block, i.e. BLOCK_SIZE, away).
    private static final float SURFACE_EPSILON = 0.5F;
    private static final Path TEMPLATE_ROOT = Path.of("src", "main", "resources", "assets",
            CreateHammerBid.MODID, "display_case_templates");
    private static final Path BUILT_TEMPLATE_ROOT = Path.of("build", "resources", "main", "assets",
            CreateHammerBid.MODID, "display_case_templates");
    private static final Path ITEM_TEMPLATE_ROOT = Path.of("src", "main", "resources", "assets",
            CreateHammerBid.MODID, "item_model_templates");
    private static final Path BUILT_ITEM_TEMPLATE_ROOT = Path.of("build", "resources", "main", "assets",
            CreateHammerBid.MODID, "item_model_templates");

    /** Items whose models come from hand-made Blockbench templates in item_model_templates/. */
    private static final String[] TEMPLATED_ITEMS = {
            "auctioneer_ledger", "bidder_paddle", "vault_account_card", "auction_ticket"
    };

    private static final String[] DRAPERY_INTERNAL_BLOCKS = {
            "auction_drapery_controller", "auction_drapery_part", "auction_drapery_head"
    };
    private static final GeneratedDraperyKitItem[] DRAPERY_KIT_ITEMS = {
            new GeneratedDraperyKitItem("auction_drapery_4_wide", "auction_drapery_kit_4"),
            new GeneratedDraperyKitItem("auction_drapery_6_wide", "auction_drapery_kit_6"),
            new GeneratedDraperyKitItem("auction_drapery_8_wide", "auction_drapery_kit_8"),
            new GeneratedDraperyKitItem("auction_drapery_10_wide", "auction_drapery_kit_10"),
            new GeneratedDraperyKitItem("auction_drapery_12_wide", "auction_drapery_kit_12"),
            new GeneratedDraperyKitItem("auction_drapery_14_wide", "auction_drapery_kit_14")
    };

    /** Simple cube blocks with matching block item and drop-self loot. Add future same-shape blocks here. */
    private static final GeneratedCubeBlock[] GENERATED_CUBE_BLOCKS = {
            new GeneratedCubeBlock("brass_framed_wood", "brass_framed_wood"),
            new GeneratedCubeBlock("brass_framed_planks", "brass_framed_planks"),
            new GeneratedCubeBlock("brass_framed_trim", "brass_framed_trim_side", "brass_framed_trim_top", null),
            new GeneratedCubeBlock("brass_framed_pillar", "brass_framed_pillar_side", "brass_framed_pillar_top", null),
            new GeneratedCubeBlock("brass_framed_glass", "brass_framed_glass", null, "minecraft:translucent", true)
    };

    private static final GeneratedStairBlock[] GENERATED_STAIR_BLOCKS = {
            new GeneratedStairBlock("brass_framed_stairs", "brass_framed_stairs")
    };

    private static final GeneratedSlabBlock[] GENERATED_SLAB_BLOCKS = {
            new GeneratedSlabBlock("brass_framed_slab", "brass_framed_slab")
    };

    private static final String[] PICKAXE_MINEABLE_BLOCKS = {
            "auction_display_case", "auction_packing_station",
            "brass_framed_wood", "brass_framed_planks", "brass_framed_trim", "brass_framed_pillar",
            "brass_framed_glass", "brass_framed_stairs", "brass_framed_slab"
    };
    private static final String[] AXE_MINEABLE_BLOCKS = {
            "brass_framed_wood", "brass_framed_planks", "brass_framed_trim", "brass_framed_pillar",
            "brass_framed_stairs", "brass_framed_slab"
    };
    private static final String[] WRENCH_PICKUP_BLOCKS = {
            "auction_display_case", "auction_packing_station",
            "brass_framed_wood", "brass_framed_planks", "brass_framed_trim", "brass_framed_pillar",
            "brass_framed_glass", "brass_framed_stairs", "brass_framed_slab"
    };
    /** Empty-collision blocks that contraptions must still pick up (Create leaves them behind otherwise). */
    private static final String[] MOVABLE_EMPTY_COLLIDER_BLOCKS = {
            "auction_drapery_head"
    };
    private static final String[] CREATE_CASING_BLOCKS = {
            "brass_framed_wood", "brass_framed_planks", "brass_framed_trim", "brass_framed_pillar",
            "brass_framed_glass", "brass_framed_stairs", "brass_framed_slab"
    };
    private static final String[] UNSTRIPPED_LOG_ITEMS = {
            "minecraft:oak_log", "minecraft:oak_wood",
            "minecraft:spruce_log", "minecraft:spruce_wood",
            "minecraft:birch_log", "minecraft:birch_wood",
            "minecraft:jungle_log", "minecraft:jungle_wood",
            "minecraft:acacia_log", "minecraft:acacia_wood",
            "minecraft:dark_oak_log", "minecraft:dark_oak_wood",
            "minecraft:mangrove_log", "minecraft:mangrove_wood",
            "minecraft:cherry_log", "minecraft:cherry_wood",
            "minecraft:crimson_stem", "minecraft:crimson_hyphae",
            "minecraft:warped_stem", "minecraft:warped_hyphae"
    };

    private final PackOutput output;
    private final boolean includeClient;
    private final boolean includeServer;

    public ModDataProvider(PackOutput output, boolean includeClient, boolean includeServer) {
        this.output = output;
        this.includeClient = includeClient;
        this.includeServer = includeServer;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cachedOutput) {
        List<CompletableFuture<?>> futures = new ArrayList<>();

        if (includeClient) {
            DisplayCaseTemplate small = loadTemplate("display_case_small");
            DisplayCaseTemplate medium = loadTemplate("display_case_medium");
            DisplayCaseTemplate large = loadTemplate("display_case_large");

            futures.add(saveResource(cachedOutput, "blockstates/auction_display_case.json", createAuctionDisplayCaseBlockState()));
            futures.add(saveResource(cachedOutput, "models/block/auction_display_case.json",
                    createDisplayCaseModel(small, 1, 0, 0, 0)));
            futures.add(saveResource(cachedOutput, "models/block/auction_display_case_small.json",
                    createDisplayCaseModel(small, 1, 0, 0, 0)));
            futures.add(saveResource(cachedOutput, "models/block/auction_display_case_empty.json",
                    createEmptyDisplayCaseModel()));
            futures.add(saveResource(cachedOutput, "models/item/auction_display_case.json", createAuctionDisplayCaseItemModel()));

            // Generate sliced models for size = 2 (medium)
            for (int x = 0; x < 2; x++) {
                for (int y = 0; y < 2; y++) {
                    for (int z = 0; z < 2; z++) {
                        futures.add(saveResource(cachedOutput, "models/block/auction_display_case_medium_" + x + "_" + y + "_" + z + ".json",
                                createDisplayCaseModel(medium, 2, x, y, z)));
                    }
                }
            }

            // Generate sliced models for size = 3 (large)
            for (int x = 0; x < 3; x++) {
                for (int y = 0; y < 3; y++) {
                    for (int z = 0; z < 3; z++) {
                        futures.add(saveResource(cachedOutput, "models/block/auction_display_case_large_" + x + "_" + y + "_" + z + ".json",
                                createDisplayCaseModel(large, 3, x, y, z)));
                    }
                }
            }

            // Item models from hand-made Blockbench templates (textures namespaced to item/)
            for (String name : TEMPLATED_ITEMS) {
                futures.add(saveResource(cachedOutput, "models/item/" + name + ".json",
                        createItemModelFromTemplate(name)));
            }

            // Auction Package: Create's cardboard_12x10 geometry with our golden texture, so the
            // box renders identically to a Create package (including the package_transforms
            // parent used by belts/frogports) while staying visually distinct.
            futures.add(saveResource(cachedOutput, "models/item/auction_package.json",
                    JsonParser.parseString(AUCTION_PACKAGE_ITEM_MODEL)));

            futures.add(saveResource(cachedOutput, "blockstates/auction_packing_station.json",
                    JsonParser.parseString(AUCTION_PACKING_STATION_BLOCKSTATE)));
            futures.add(saveResource(cachedOutput, "models/block/auction_packing_station.json",
                    JsonParser.parseString(AUCTION_PACKING_STATION_BLOCK_MODEL)));
            futures.add(saveResource(cachedOutput, "models/item/auction_packing_station.json",
                    JsonParser.parseString(AUCTION_PACKING_STATION_ITEM_MODEL)));

            for (GeneratedCubeBlock block : GENERATED_CUBE_BLOCKS)
                addGeneratedCubeBlockResources(futures, cachedOutput, block);
            for (GeneratedStairBlock block : GENERATED_STAIR_BLOCKS)
                addGeneratedStairBlockResources(futures, cachedOutput, block);
            for (GeneratedSlabBlock block : GENERATED_SLAB_BLOCKS)
                addGeneratedSlabBlockResources(futures, cachedOutput, block);

            addDraperyResources(futures, cachedOutput);

            futures.add(savePonderStructure(cachedOutput, "auction_basics", createAuctionBasicsStructure()));
            futures.add(savePonderStructure(cachedOutput, "vault_card", createVaultCardStructure()));
            futures.add(savePonderStructure(cachedOutput, "auction_package", ponderStructure()));
            futures.add(savePonderStructure(cachedOutput, "drapery", createDraperyStructure()));
        }

        if (includeServer) {
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "loot_table/blocks/auction_display_case.json", AUCTION_DISPLAY_CASE_LOOT_TABLE));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "loot_table/blocks/auction_packing_station.json", AUCTION_PACKING_STATION_LOOT_TABLE));
            for (GeneratedCubeBlock block : GENERATED_CUBE_BLOCKS)
                futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "loot_table/blocks/" + block.name() + ".json",
                        createDropSelfLootTable(block.name())));
            for (GeneratedStairBlock block : GENERATED_STAIR_BLOCKS)
                futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "loot_table/blocks/" + block.name() + ".json",
                        createDropSelfLootTable(block.name())));
            for (GeneratedSlabBlock block : GENERATED_SLAB_BLOCKS)
                futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "loot_table/blocks/" + block.name() + ".json",
                        createDropSelfLootTable(block.name())));
            for (String block : DRAPERY_INTERNAL_BLOCKS)
                futures.add(saveData(cachedOutput, CreateHammerBid.MODID,
                        "loot_table/blocks/" + block + ".json", EMPTY_BLOCK_LOOT_TABLE));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/auction_packing_station.json", AUCTION_PACKING_STATION_RECIPE));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/item_application/brass_framed_wood_from_logs.json",
                    createItemApplicationRecipe(tagIngredient(CreateHammerBid.MODID + ":unstripped_logs"),
                            tagIngredient("c:ingots/brass"), modItemId("brass_framed_wood"), 1)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/item_application/brass_framed_glass.json",
                    createItemApplicationRecipe(tagIngredient("c:glass_blocks"),
                            tagIngredient("c:ingots/brass"), modItemId("brass_framed_glass"), 1)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/cutting/brass_framed_trim.json",
                    createCuttingRecipe(itemIngredient(modItemId("brass_framed_wood")), modItemId("brass_framed_trim"), 4, 50)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/cutting/brass_framed_pillar.json",
                    createCuttingRecipe(itemIngredient(modItemId("brass_framed_wood")), modItemId("brass_framed_pillar"), 4, 50)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/cutting/brass_framed_stairs.json",
                    createCuttingRecipe(itemIngredient(modItemId("brass_framed_planks")), modItemId("brass_framed_stairs"), 1, 50)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/cutting/brass_framed_slab.json",
                    createCuttingRecipe(itemIngredient(modItemId("brass_framed_planks")), modItemId("brass_framed_slab"), 2, 50)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/brass_framed_planks.json",
                    createShapelessCraftingRecipe(modItemId("brass_framed_planks"), 4,
                            itemIngredient(modItemId("brass_framed_wood")))));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/brass_framed_trim.json",
                    createShapedCraftingRecipe(new String[] { "WW" }, "W",
                            itemIngredient(modItemId("brass_framed_wood")), modItemId("brass_framed_trim"), 4)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/brass_framed_pillar.json",
                    createShapedCraftingRecipe(new String[] { "W", "W" }, "W",
                            itemIngredient(modItemId("brass_framed_wood")), modItemId("brass_framed_pillar"), 4)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/brass_framed_stairs.json",
                    createShapedCraftingRecipe(new String[] { "P  ", "PP ", "PPP" }, "P",
                            itemIngredient(modItemId("brass_framed_planks")), modItemId("brass_framed_stairs"), 4)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/brass_framed_slab.json",
                    createShapedCraftingRecipe(new String[] { "PPP" }, "P",
                            itemIngredient(modItemId("brass_framed_planks")), modItemId("brass_framed_slab"), 6)));
            futures.add(saveData(cachedOutput, "minecraft", "tags/block/mineable/pickaxe.json", createTag(PICKAXE_MINEABLE_BLOCKS)));
            futures.add(saveData(cachedOutput, "minecraft", "tags/block/mineable/axe.json", createTag(AXE_MINEABLE_BLOCKS)));
            futures.add(saveData(cachedOutput, "create", "tags/block/wrench_pickup.json", createTag(WRENCH_PICKUP_BLOCKS)));
            futures.add(saveData(cachedOutput, "create", "tags/block/casing.json", createTag(CREATE_CASING_BLOCKS)));
            futures.add(saveData(cachedOutput, "create", "tags/item/casing.json", createTag(CREATE_CASING_BLOCKS)));
            // The pull head has an empty collision shape, so Create's contraption assembly treats it as
            // "movement not necessary" and leaves it behind when a Gantry Carriage assembles. Tagging it
            // movable_empty_collider (the same channel Create uses for cobwebs/vines) lets the carriage
            // carry it, which is what the open/close animation tracking relies on.
            futures.add(saveData(cachedOutput, "create", "tags/block/movable_empty_collider.json",
                    createTag(MOVABLE_EMPTY_COLLIDER_BLOCKS)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "tags/item/unstripped_logs.json", createRawTag(UNSTRIPPED_LOG_ITEMS)));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/auction_display_case.json", AUCTION_DISPLAY_CASE_RECIPE));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/auctioneer_ledger.json", AUCTIONEER_LEDGER_RECIPE));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/bidder_paddle.json", BIDDER_PADDLE_RECIPE));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/vault_account_card.json", VAULT_ACCOUNT_CARD_RECIPE));
            // Auction tickets are deliberately not craftable; settlements are their only source.
            // Auction packages are not craftable either - they only come out of a Packing Station.
            futures.add(saveData(cachedOutput, "create", "tags/item/packages.json", AUCTION_PACKAGE_PACKAGES_TAG));
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "tags/item/drapery_kits.json",
                    createTag(DRAPERY_KIT_NAMES)));
            addDraperyRecipes(futures, cachedOutput);

            addAdvancements(futures, cachedOutput);
        }

        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
    }

    @Override
    public String getName() {
        return "Create: Hammer & Bid data";
    }

    /**
     * Ponder scene structure: a 5x5 brass casing base plate with the display case at (2,1,2) and
     * the packing station attached at (3,1,2). Built as a vanilla structure-template tag so
     * runData owns the .nbt just like every other generated asset.
     */
    private static CompoundTag createAuctionBasicsStructure() {
        return ponderStructure(
                blockEntry(2, 1, 2, 1),
                blockEntry(3, 1, 2, 2));
    }

    /** 5x5 brass casing base plate with a single Item Vault at (2,1,2). */
    private static CompoundTag createVaultCardStructure() {
        return ponderStructure(blockEntry(2, 1, 2, 3));
    }

    /**
     * Drapery scene: a 7x7 brass casing floor, a two-halved Gantry Shaft rail carrying two
     * downward Gantry Carriages, and a closed 4-wide x 3-tall white Drapery hanging beneath them.
     * The curtain is just the controller block carrying baked block-entity data - its renderer
     * draws the cloth in the block's local space, so no part/head blocks are needed and (being a
     * client world) the controller never self-destructs over the missing rectangle.
     */
    private static CompoundTag createDraperyStructure() {
        CompoundTag root = new CompoundTag();
        root.put("size", intList(7, 6, 7));
        root.put("entities", new ListTag());

        ListTag palette = new ListTag();
        palette.add(paletteEntry("create:brass_casing"));                                          // 0
        palette.add(paletteEntryWithProps("create:gantry_shaft", "facing", "west"));               // 1
        palette.add(paletteEntryWithProps("create:gantry_shaft", "facing", "east"));               // 2
        palette.add(paletteEntryWithProps("create:gantry_carriage", "facing", "down"));            // 3
        palette.add(paletteEntryWithProps("create_hammer_bid:auction_drapery_controller",
                "facing", "south"));                                                               // 4
        root.put("palette", palette);

        ListTag blocks = new ListTag();
        // 7x7 brass casing floor.
        for (int x = 0; x < 7; x++)
            for (int z = 0; z < 7; z++)
                blocks.add(blockEntry(x, 0, z, 0));
        // Gantry rail at y=5, z=3: the two halves run outward in opposite directions from the centre.
        for (int x = 0; x <= 2; x++)
            blocks.add(blockEntry(x, 5, 3, 1));
        for (int x = 3; x <= 5; x++)
            blocks.add(blockEntry(x, 5, 3, 2));
        // Two downward carriages at y=4, z=3 (each needs the shaft directly above it to survive).
        blocks.add(blockEntry(2, 4, 3, 3));
        blocks.add(blockEntry(3, 4, 3, 3));
        // Controller at the curtain's bottom-left corner; the renderer spreads the cloth east (x 1->5)
        // and up (y 1->4), placing it directly under the two carriages.
        blocks.add(blockEntryWithNbt(1, 1, 3, 4, draperyControllerNbt(4, 3, 0)));
        root.put("blocks", blocks);

        root.putInt("DataVersion", 3955); // 1.21.1
        return root;
    }

    private static CompoundTag draperyControllerNbt(int width, int height, int colorId) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", CreateHammerBid.MODID + ":auction_drapery_controller");
        nbt.putInt("Width", width);
        nbt.putInt("Height", height);
        nbt.putInt("Color", colorId);
        nbt.putBoolean("Initialized", true);
        return nbt;
    }

    /** 5x2x5 structure with a brass casing floor (palette 0) plus the given y=1 blocks. */
    private static CompoundTag ponderStructure(CompoundTag... features) {
        CompoundTag root = new CompoundTag();
        root.put("size", intList(5, 2, 5));
        root.put("entities", new ListTag());

        ListTag palette = new ListTag();
        palette.add(paletteEntry("create:brass_casing"));
        palette.add(paletteEntry("create_hammer_bid:auction_display_case"));
        palette.add(paletteEntry("create_hammer_bid:auction_packing_station"));
        palette.add(paletteEntry("create:item_vault"));
        root.put("palette", palette);

        ListTag blocks = new ListTag();
        for (int x = 0; x < 5; x++)
            for (int z = 0; z < 5; z++)
                blocks.add(blockEntry(x, 0, z, 0));
        for (CompoundTag feature : features)
            blocks.add(feature);
        root.put("blocks", blocks);

        root.putInt("DataVersion", 3955); // 1.21.1
        return root;
    }

    private static CompoundTag paletteEntry(String blockId) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", blockId);
        return tag;
    }

    /** Palette entry carrying blockstate properties as key/value string pairs. Unspecified properties
     * fall back to the block's defaults when the structure is loaded. */
    private static CompoundTag paletteEntryWithProps(String blockId, String... properties) {
        CompoundTag tag = paletteEntry(blockId);
        CompoundTag props = new CompoundTag();
        for (int i = 0; i + 1 < properties.length; i += 2)
            props.putString(properties[i], properties[i + 1]);
        tag.put("Properties", props);
        return tag;
    }

    private static CompoundTag blockEntry(int x, int y, int z, int state) {
        CompoundTag tag = new CompoundTag();
        tag.put("pos", intList(x, y, z));
        tag.putInt("state", state);
        return tag;
    }

    /** Block entry carrying baked block-entity data (the "nbt" compound includes the BE "id"). */
    private static CompoundTag blockEntryWithNbt(int x, int y, int z, int state, CompoundTag nbt) {
        CompoundTag tag = blockEntry(x, y, z, state);
        tag.put("nbt", nbt);
        return tag;
    }

    private static ListTag intList(int... values) {
        ListTag list = new ListTag();
        for (int value : values)
            list.add(IntTag.valueOf(value));
        return list;
    }

    private CompletableFuture<?> savePonderStructure(CachedOutput cachedOutput, String name, CompoundTag structure) {
        Path outputPath = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK)
                .resolve(CreateHammerBid.MODID)
                .resolve("ponder")
                .resolve(name + ".nbt");
        return CompletableFuture.runAsync(() -> {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                NbtIo.writeCompressed(structure, bytes);
                byte[] data = bytes.toByteArray();
                cachedOutput.writeIfNeeded(outputPath, data, Hashing.sha1().hashBytes(data));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private CompletableFuture<?> saveResource(CachedOutput cachedOutput, String path, JsonElement json) {
        Path outputPath = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK)
                .resolve(CreateHammerBid.MODID)
                .resolve(path);
        return DataProvider.saveStable(cachedOutput, json, outputPath);
    }

    private CompletableFuture<?> saveData(CachedOutput cachedOutput, String namespace, String path, String json) {
        Path outputPath = output.getOutputFolder(PackOutput.Target.DATA_PACK)
                .resolve(namespace)
                .resolve(path);
        return DataProvider.saveStable(cachedOutput, JsonParser.parseString(json), outputPath);
    }

    private CompletableFuture<?> saveDataJson(CachedOutput cachedOutput, String namespace, String path, JsonElement json) {
        Path outputPath = output.getOutputFolder(PackOutput.Target.DATA_PACK)
                .resolve(namespace)
                .resolve(path);
        return DataProvider.saveStable(cachedOutput, json, outputPath);
    }

    // ------------------------------------------------------------------------
    // Advancements (separate tab, icon = Auction Display Case, background = Brass-Framed Wood)
    // ------------------------------------------------------------------------

    // Dedicated seamless GUI background (the borderless interior tile of the connected-texture sheet),
    // because the advancement screen just tiles one image - it can't use in-world connected textures.
    private static final String ADVANCEMENT_BACKGROUND = CreateHammerBid.MODID + ":textures/gui/advancements/brass_framed_wood.png";

    /** Brass-framed decorative blocks required together for the "Framed!" collect-them-all goal. */
    private static final String[] FRAMED_VARIANTS = {
            "brass_framed_planks", "brass_framed_trim", "brass_framed_pillar",
            "brass_framed_glass", "brass_framed_stairs", "brass_framed_slab"
    };

    /** Every Drapery Kit width, used for both the item tag and the "Material World" collect-all goal. */
    private static final String[] DRAPERY_KIT_NAMES = {
            "auction_drapery_4_wide", "auction_drapery_6_wide", "auction_drapery_8_wide",
            "auction_drapery_10_wide", "auction_drapery_12_wide", "auction_drapery_14_wide"
    };

    private void addAdvancements(List<CompletableFuture<?>> futures, CachedOutput cachedOutput) {
        // --- root + building / material branch ---
        adv(futures, cachedOutput, "root", null, modItemId("auction_display_case"), "task", true,
                single(inventoryItem(modItemId("auction_display_case"))));
        adv(futures, cachedOutput, "brass_tacks", "root", modItemId("brass_framed_wood"), "task", false,
                single(inventoryItem(modItemId("brass_framed_wood"))));
        adv(futures, cachedOutput, "plank_you", "brass_tacks", modItemId("brass_framed_planks"), "task", false,
                single(inventoryItem(modItemId("brass_framed_planks"))));
        adv(futures, cachedOutput, "glass_houses", "brass_tacks", modItemId("brass_framed_glass"), "task", false,
                single(inventoryItem(modItemId("brass_framed_glass"))));
        adv(futures, cachedOutput, "framed", "plank_you", modItemId("brass_framed_trim"), "goal", false,
                allItems(FRAMED_VARIANTS));
        adv(futures, cachedOutput, "stairway", "plank_you", modItemId("brass_framed_stairs"), "task", false,
                single(inventoryItem(modItemId("brass_framed_stairs"))));

        // --- seller branch ---
        adv(futures, cachedOutput, "fine_print", "root", modItemId("auctioneer_ledger"), "task", false,
                single(inventoryItem(modItemId("auctioneer_ledger"))));
        adv(futures, cachedOutput, "vaulting_ambition", "fine_print", modItemId("vault_account_card"), "task", false,
                single(inventoryItem(modItemId("vault_account_card"))));
        adv(futures, cachedOutput, "auctioneer_debut", "fine_print", modItemId("auction_display_case"), "task", false,
                single(simpleTrigger(CreateHammerBid.MODID + ":started_auction")));
        adv(futures, cachedOutput, "sold", "auctioneer_debut", modItemId("auction_packing_station"), "goal", false,
                single(simpleTrigger(CreateHammerBid.MODID + ":sold_item")));
        adv(futures, cachedOutput, "cha_ching", "sold", "minecraft:gold_ingot", "challenge", false,
                single(valueTrigger(CreateHammerBid.MODID + ":sold_item", 256)));

        // --- bidder branch ---
        adv(futures, cachedOutput, "paddlin", "root", modItemId("bidder_paddle"), "task", false,
                single(inventoryItem(modItemId("bidder_paddle"))));
        adv(futures, cachedOutput, "going_once", "paddlin", modItemId("bidder_paddle"), "task", false,
                single(simpleTrigger(CreateHammerBid.MODID + ":placed_bid")));
        adv(futures, cachedOutput, "winner_winner", "going_once", modItemId("auction_ticket"), "goal", false,
                single(simpleTrigger(CreateHammerBid.MODID + ":won_auction")));
        adv(futures, cachedOutput, "golden_ticket", "winner_winner", modItemId("auction_ticket"), "task", false,
                single(inventoryItem(modItemId("auction_ticket"))));
        adv(futures, cachedOutput, "sniped", "going_once", modItemId("bidder_paddle"), "task", false,
                single(simpleTrigger(CreateHammerBid.MODID + ":outbid")));
        adv(futures, cachedOutput, "special_delivery", "winner_winner", modItemId("auction_package"), "task", false,
                single(inventoryItem(modItemId("auction_package"))));
        adv(futures, cachedOutput, "big_spender", "winner_winner", "minecraft:diamond", "challenge", false,
                single(valueTrigger(CreateHammerBid.MODID + ":won_auction", 1024)));

        // --- drapery branch ---
        adv(futures, cachedOutput, "drape_expectations", "root", modItemId("auction_drapery_4_wide"), "task", false,
                single(inventoryItem("#" + CreateHammerBid.MODID + ":drapery_kits")));
        adv(futures, cachedOutput, "setting_the_stage", "drape_expectations", modItemId("auction_drapery_8_wide"),
                "task", false, single(simpleTrigger(CreateHammerBid.MODID + ":placed_drapery")));
        adv(futures, cachedOutput, "dye_another_day", "setting_the_stage", "minecraft:cyan_dye", "task", false,
                single(simpleTrigger(CreateHammerBid.MODID + ":dyed_drapery")));
        adv(futures, cachedOutput, "material_world", "drape_expectations", modItemId("auction_drapery_14_wide"),
                "goal", false, allItems(DRAPERY_KIT_NAMES));
    }

    private void adv(List<CompletableFuture<?>> futures, CachedOutput cachedOutput, String name, String parent,
            String iconId, String frame, boolean background, java.util.LinkedHashMap<String, JsonObject> criteria) {
        futures.add(saveDataJson(cachedOutput, CreateHammerBid.MODID, "advancement/" + name + ".json",
                buildAdvancement(parent, iconId, frame, name, background, criteria)));
    }

    private static JsonObject buildAdvancement(String parent, String iconId, String frame, String name,
            boolean background, java.util.LinkedHashMap<String, JsonObject> criteria) {
        JsonObject root = new JsonObject();
        if (parent != null)
            root.addProperty("parent", CreateHammerBid.MODID + ":" + parent);

        JsonObject display = new JsonObject();
        JsonObject icon = new JsonObject();
        icon.addProperty("count", 1);
        icon.addProperty("id", iconId);
        display.add("icon", icon);
        display.add("title", translate("advancement." + CreateHammerBid.MODID + "." + name));
        display.add("description", translate("advancement." + CreateHammerBid.MODID + "." + name + ".desc"));
        if (background)
            display.addProperty("background", ADVANCEMENT_BACKGROUND);
        if (!"task".equals(frame))
            display.addProperty("frame", frame);
        display.addProperty("show_toast", true);
        display.addProperty("announce_to_chat", true);
        root.add("display", display);

        JsonObject criteriaJson = new JsonObject();
        JsonArray requirements = new JsonArray();
        for (var entry : criteria.entrySet()) {
            criteriaJson.add(entry.getKey(), entry.getValue());
            JsonArray group = new JsonArray();
            group.add(entry.getKey());
            requirements.add(group);
        }
        root.add("criteria", criteriaJson);
        root.add("requirements", requirements);
        return root;
    }

    private static JsonObject translate(String key) {
        JsonObject component = new JsonObject();
        component.addProperty("translate", key);
        return component;
    }

    private static java.util.LinkedHashMap<String, JsonObject> single(JsonObject criterion) {
        java.util.LinkedHashMap<String, JsonObject> map = new java.util.LinkedHashMap<>();
        map.put("0", criterion);
        return map;
    }

    /** One inventory_changed criterion per item, all required together (AND). */
    private static java.util.LinkedHashMap<String, JsonObject> allItems(String[] blockNames) {
        java.util.LinkedHashMap<String, JsonObject> map = new java.util.LinkedHashMap<>();
        for (String blockName : blockNames)
            map.put(blockName, inventoryItem(modItemId(blockName)));
        return map;
    }

    private static JsonObject inventoryItem(String itemId) {
        JsonObject criterion = new JsonObject();
        criterion.addProperty("trigger", "minecraft:inventory_changed");
        JsonObject conditions = new JsonObject();
        JsonArray items = new JsonArray();
        JsonObject predicate = new JsonObject();
        predicate.addProperty("items", itemId);
        items.add(predicate);
        conditions.add("items", items);
        criterion.add("conditions", conditions);
        return criterion;
    }

    private static JsonObject simpleTrigger(String triggerId) {
        JsonObject criterion = new JsonObject();
        criterion.addProperty("trigger", triggerId);
        return criterion;
    }

    private static JsonObject valueTrigger(String triggerId, long minAmount) {
        JsonObject criterion = new JsonObject();
        criterion.addProperty("trigger", triggerId);
        JsonObject conditions = new JsonObject();
        conditions.addProperty("min_amount", minAmount);
        criterion.add("conditions", conditions);
        return criterion;
    }

    private void addGeneratedCubeBlockResources(List<CompletableFuture<?>> futures, CachedOutput cachedOutput,
            GeneratedCubeBlock block) {
        futures.add(saveResource(cachedOutput, "blockstates/" + block.name() + ".json",
                createSimpleBlockState(block.name())));
        futures.add(saveResource(cachedOutput, "models/block/" + block.name() + ".json",
                createCubeBlockModel(block)));
        futures.add(saveResource(cachedOutput, "models/item/" + block.name() + ".json",
                createBlockItemModel(block.name())));
    }

    private void addDraperyResources(List<CompletableFuture<?>> futures, CachedOutput cachedOutput) {
        futures.add(saveResource(cachedOutput, "models/block/auction_drapery_invisible.json",
                JsonParser.parseString(DRAPERY_INVISIBLE_MODEL)));
        for (String block : DRAPERY_INTERNAL_BLOCKS) {
            futures.add(saveResource(cachedOutput, "blockstates/" + block + ".json",
                    JsonParser.parseString(DRAPERY_BLOCKSTATE)));
        }
        for (GeneratedDraperyKitItem item : DRAPERY_KIT_ITEMS) {
            futures.add(saveResource(cachedOutput, "models/item/" + item.id() + ".json",
                    createItemModelFromTemplate(item.template())));
        }
        futures.add(saveResource(cachedOutput, "models/item/drapery_fabric.json",
                createGeneratedItemModel("drapery_fabric")));
    }

    private void addDraperyRecipes(List<CompletableFuture<?>> futures, CachedOutput cachedOutput) {
        // Drapery Fabric: two wool of any colour, in any arrangement.
        futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/drapery_fabric.json",
                createShapelessCraftingRecipe(modItemId("drapery_fabric"), 1,
                        tagIngredient("minecraft:wool"), tagIngredient("minecraft:wool"))));

        // 4-wide kit: the base recipe woven from raw materials.
        futures.add(saveData(cachedOutput, CreateHammerBid.MODID, "recipe/auction_drapery_4_wide.json",
                createShapedRecipe(new String[] { "TBT", "WEW", "FWF" },
                        recipeKeys(
                                "T", itemIngredient("minecraft:string"),
                                "B", itemIngredient("create:brass_sheet"),
                                "W", tagIngredient("minecraft:wool"),
                                "E", itemIngredient("create:electron_tube"),
                                "F", itemIngredient(modItemId("drapery_fabric"))),
                        modItemId("auction_drapery_4_wide"), 1)));

        // Every wider kit wraps the previous width in a ring of eight Drapery Fabric.
        for (int width : new int[] { 6, 8, 10, 12, 14 }) {
            futures.add(saveData(cachedOutput, CreateHammerBid.MODID,
                    "recipe/auction_drapery_" + width + "_wide.json",
                    createShapedRecipe(new String[] { "FFF", "FCF", "FFF" },
                            recipeKeys(
                                    "F", itemIngredient(modItemId("drapery_fabric")),
                                    "C", itemIngredient(modItemId("auction_drapery_" + (width - 2) + "_wide"))),
                            modItemId("auction_drapery_" + width + "_wide"), 1)));
        }
    }

    private static JsonObject createGeneratedItemModel(String name) {
        JsonObject root = new JsonObject();
        root.addProperty("parent", "minecraft:item/generated");
        JsonObject textures = new JsonObject();
        textures.addProperty("layer0", CreateHammerBid.MODID + ":item/" + name);
        root.add("textures", textures);
        return root;
    }

    private void addGeneratedStairBlockResources(List<CompletableFuture<?>> futures, CachedOutput cachedOutput,
            GeneratedStairBlock block) {
        futures.add(saveResource(cachedOutput, "blockstates/" + block.name() + ".json",
                createStairBlockState(block.name())));
        futures.add(saveResource(cachedOutput, "models/block/" + block.name() + ".json",
                createStairBlockModel(block, "minecraft:block/stairs")));
        futures.add(saveResource(cachedOutput, "models/block/" + block.name() + "_inner.json",
                createStairBlockModel(block, "minecraft:block/inner_stairs")));
        futures.add(saveResource(cachedOutput, "models/block/" + block.name() + "_outer.json",
                createStairBlockModel(block, "minecraft:block/outer_stairs")));
        futures.add(saveResource(cachedOutput, "models/item/" + block.name() + ".json",
                createBlockItemModel(block.name())));
    }

    private void addGeneratedSlabBlockResources(List<CompletableFuture<?>> futures, CachedOutput cachedOutput,
            GeneratedSlabBlock block) {
        futures.add(saveResource(cachedOutput, "blockstates/" + block.name() + ".json",
                createSlabBlockState(block.name())));
        futures.add(saveResource(cachedOutput, "models/block/" + block.name() + ".json",
                createSlabBlockModel(block, "minecraft:block/slab")));
        futures.add(saveResource(cachedOutput, "models/block/" + block.name() + "_top.json",
                createSlabBlockModel(block, "minecraft:block/slab_top")));
        futures.add(saveResource(cachedOutput, "models/block/" + block.name() + "_double.json",
                createSlabDoubleBlockModel(block)));
        futures.add(saveResource(cachedOutput, "models/item/" + block.name() + ".json",
                createBlockItemModel(block.name())));
    }

    private static JsonObject createSimpleBlockState(String name) {
        JsonObject root = new JsonObject();
        JsonObject variants = new JsonObject();
        JsonObject variant = new JsonObject();
        variant.addProperty("model", CreateHammerBid.MODID + ":block/" + name);
        variants.add("", variant);
        root.add("variants", variants);
        return root;
    }

    private static JsonObject createSlabBlockState(String name) {
        JsonObject root = new JsonObject();
        JsonObject variants = new JsonObject();

        JsonObject bottom = new JsonObject();
        bottom.addProperty("model", CreateHammerBid.MODID + ":block/" + name);
        variants.add("type=bottom", bottom);

        JsonObject top = new JsonObject();
        top.addProperty("model", CreateHammerBid.MODID + ":block/" + name + "_top");
        variants.add("type=top", top);

        JsonObject doubleSlab = new JsonObject();
        doubleSlab.addProperty("model", CreateHammerBid.MODID + ":block/" + name + "_double");
        variants.add("type=double", doubleSlab);

        root.add("variants", variants);
        return root;
    }

    private static JsonObject createStairBlockState(String name) {
        JsonObject root = new JsonObject();
        JsonObject variants = new JsonObject();

        String[] facings = { "east", "north", "south", "west" };
        String[] halves = { "bottom", "top" };
        String[] shapes = { "inner_left", "inner_right", "outer_left", "outer_right", "straight" };

        for (String facing : facings) {
            for (String half : halves) {
                for (String shape : shapes) {
                    int x = half.equals("top") ? 180 : 0;
                    int y = stairYRotation(facing, half, shape);
                    String model = CreateHammerBid.MODID + ":block/" + name + stairModelSuffix(shape);
                    JsonObject variant = createBlockStateVariant(model, x, y);
                    variants.add("facing=" + facing + ",half=" + half + ",shape=" + shape, variant);
                }
            }
        }

        root.add("variants", variants);
        return root;
    }

    private static int stairYRotation(String facing, String half, String shape) {
        int straight = switch (facing) {
            case "north" -> 270;
            case "south" -> 90;
            case "west" -> 180;
            default -> 0;
        };
        if (shape.equals("straight"))
            return straight;
        if (half.equals("bottom") && (shape.endsWith("_left")))
            return normalizeRotation(straight - 90);
        if (half.equals("top") && (shape.endsWith("_right")))
            return normalizeRotation(straight + 90);
        return straight;
    }

    private static int normalizeRotation(int degrees) {
        return (degrees % 360 + 360) % 360;
    }

    private static String stairModelSuffix(String shape) {
        if (shape.startsWith("inner"))
            return "_inner";
        if (shape.startsWith("outer"))
            return "_outer";
        return "";
    }

    private static JsonObject createBlockStateVariant(String model, int x, int y) {
        JsonObject variant = new JsonObject();
        variant.addProperty("model", model);
        if (x != 0)
            variant.addProperty("x", x);
        if (y != 0)
            variant.addProperty("y", y);
        if (x != 0 || y != 0)
            variant.addProperty("uvlock", true);
        return variant;
    }

    private static JsonObject createCubeBlockModel(GeneratedCubeBlock block) {
        if (block.endTexture() != null)
            return createCubeColumnBlockModel(block);
        return createCubeAllBlockModel(block);
    }

    private static JsonObject createCubeAllBlockModel(GeneratedCubeBlock block) {
        if (block.doubleSided())
            return createDoubleSidedCubeAllBlockModel(block);

        JsonObject root = new JsonObject();
        JsonObject textures = new JsonObject();
        root.addProperty("parent", "minecraft:block/cube_all");
        if (block.renderType() != null)
            root.addProperty("render_type", block.renderType());
        textures.addProperty("all", CreateHammerBid.MODID + ":block/" + block.sideTexture());
        root.add("textures", textures);
        return root;
    }

    private static JsonObject createDoubleSidedCubeAllBlockModel(GeneratedCubeBlock block) {
        JsonObject root = new JsonObject();
        JsonObject textures = new JsonObject();
        JsonArray elements = new JsonArray();

        root.addProperty("parent", "minecraft:block/block");
        root.addProperty("ambientocclusion", false);
        if (block.renderType() != null)
            root.addProperty("render_type", block.renderType());
        textures.addProperty("particle", CreateHammerBid.MODID + ":block/" + block.sideTexture());
        textures.addProperty("all", CreateHammerBid.MODID + ":block/" + block.sideTexture());
        root.add("textures", textures);

        JsonObject outerFaces = new JsonObject();
        addBlockFace(outerFaces, "down", "down");
        addBlockFace(outerFaces, "up", "up");
        addBlockFace(outerFaces, "north", "north");
        addBlockFace(outerFaces, "south", "south");
        addBlockFace(outerFaces, "west", "west");
        addBlockFace(outerFaces, "east", "east");
        elements.add(blockElement(array(0, 0, 0), array(16, 16, 16), outerFaces));

        addSingleFaceElement(elements, array(0, 0, 0), array(16, 0, 16), "up", "down");
        addSingleFaceElement(elements, array(0, 16, 0), array(16, 16, 16), "down", "up");
        addSingleFaceElement(elements, array(0, 0, 0), array(16, 16, 0), "south", "north");
        addSingleFaceElement(elements, array(0, 0, 16), array(16, 16, 16), "north", "south");
        addSingleFaceElement(elements, array(0, 0, 0), array(0, 16, 16), "east", "west");
        addSingleFaceElement(elements, array(16, 0, 0), array(16, 16, 16), "west", "east");

        root.add("elements", elements);
        return root;
    }

    private static void addSingleFaceElement(JsonArray elements, JsonArray from, JsonArray to, String faceDirection,
            String cullDirection) {
        JsonObject faces = new JsonObject();
        addBlockFace(faces, faceDirection, cullDirection);
        elements.add(blockElement(from, to, faces));
    }

    private static JsonObject blockElement(JsonArray from, JsonArray to, JsonObject faces) {
        JsonObject element = new JsonObject();
        element.add("from", from);
        element.add("to", to);
        element.add("faces", faces);
        return element;
    }

    private static void addBlockFace(JsonObject faces, String faceDirection, String cullDirection) {
        JsonObject face = new JsonObject();
        face.add("uv", array(0, 0, 16, 16));
        face.addProperty("texture", "#all");
        face.addProperty("cullface", cullDirection);
        faces.add(faceDirection, face);
    }

    private static JsonObject createCubeColumnBlockModel(GeneratedCubeBlock block) {
        JsonObject root = new JsonObject();
        JsonObject textures = new JsonObject();
        root.addProperty("parent", "minecraft:block/cube_column");
        if (block.renderType() != null)
            root.addProperty("render_type", block.renderType());
        textures.addProperty("side", CreateHammerBid.MODID + ":block/" + block.sideTexture());
        textures.addProperty("end", CreateHammerBid.MODID + ":block/" + block.endTexture());
        root.add("textures", textures);
        return root;
    }

    private static JsonObject createStairBlockModel(GeneratedStairBlock block, String parent) {
        JsonObject root = new JsonObject();
        JsonObject textures = new JsonObject();
        root.addProperty("parent", parent);
        textures.addProperty("bottom", CreateHammerBid.MODID + ":block/" + block.texture());
        textures.addProperty("top", CreateHammerBid.MODID + ":block/" + block.texture());
        textures.addProperty("side", CreateHammerBid.MODID + ":block/" + block.texture());
        root.add("textures", textures);
        return root;
    }

    private static JsonObject createSlabBlockModel(GeneratedSlabBlock block, String parent) {
        JsonObject root = new JsonObject();
        JsonObject textures = new JsonObject();
        root.addProperty("parent", parent);
        textures.addProperty("bottom", CreateHammerBid.MODID + ":block/" + block.texture());
        textures.addProperty("top", CreateHammerBid.MODID + ":block/" + block.texture());
        textures.addProperty("side", CreateHammerBid.MODID + ":block/" + block.texture());
        root.add("textures", textures);
        return root;
    }

    private static JsonObject createSlabDoubleBlockModel(GeneratedSlabBlock block) {
        JsonObject root = new JsonObject();
        JsonObject textures = new JsonObject();
        root.addProperty("parent", "minecraft:block/cube_all");
        textures.addProperty("all", CreateHammerBid.MODID + ":block/" + block.texture());
        root.add("textures", textures);
        return root;
    }

    private static JsonObject createBlockItemModel(String blockName) {
        JsonObject root = new JsonObject();
        root.addProperty("parent", CreateHammerBid.MODID + ":block/" + blockName);
        return root;
    }

    private static String createDropSelfLootTable(String blockName) {
        return """
                {
                  "type": "minecraft:block",
                  "pools": [
                    {
                      "rolls": 1,
                      "entries": [
                        {
                          "type": "minecraft:item",
                          "name": "%s:%s"
                        }
                      ],
                      "conditions": [
                        {
                          "condition": "minecraft:survives_explosion"
                        }
                      ]
                    }
                  ]
                }
                """.formatted(CreateHammerBid.MODID, blockName);
    }

    private static String createTag(String... entries) {
        JsonObject root = new JsonObject();
        JsonArray values = new JsonArray();
        for (String entry : entries)
            values.add(CreateHammerBid.MODID + ":" + entry);
        root.addProperty("replace", false);
        root.add("values", values);
        return root.toString();
    }

    private static String createRawTag(String... entries) {
        JsonObject root = new JsonObject();
        JsonArray values = new JsonArray();
        for (String entry : entries)
            values.add(entry);
        root.addProperty("replace", false);
        root.add("values", values);
        return root.toString();
    }

    private static String createItemApplicationRecipe(JsonObject baseIngredient, JsonObject appliedIngredient,
            String output, int count) {
        JsonObject root = new JsonObject();
        JsonArray ingredients = new JsonArray();
        JsonArray results = new JsonArray();

        root.addProperty("type", "create:item_application");
        ingredients.add(baseIngredient);
        ingredients.add(appliedIngredient);
        root.add("ingredients", ingredients);
        results.add(recipeResult(output, count));
        root.add("results", results);
        return root.toString();
    }

    private static String createCuttingRecipe(JsonObject ingredient, String output, int count, int processingTime) {
        JsonObject root = new JsonObject();
        JsonArray ingredients = new JsonArray();
        JsonArray results = new JsonArray();

        root.addProperty("type", "create:cutting");
        ingredients.add(ingredient);
        root.add("ingredients", ingredients);
        root.addProperty("processing_time", processingTime);
        results.add(recipeResult(output, count));
        root.add("results", results);
        return root.toString();
    }

    private static String createShapelessCraftingRecipe(String output, int count, JsonObject... ingredients) {
        JsonObject root = new JsonObject();
        JsonArray ingredientArray = new JsonArray();

        root.addProperty("type", "minecraft:crafting_shapeless");
        root.addProperty("category", "building");
        for (JsonObject ingredient : ingredients)
            ingredientArray.add(ingredient);
        root.add("ingredients", ingredientArray);
        root.add("result", recipeResult(output, count));
        return root.toString();
    }

    private static String createShapedCraftingRecipe(String[] pattern, String key, JsonObject ingredient,
            String output, int count) {
        JsonObject root = new JsonObject();
        JsonObject keys = new JsonObject();
        JsonArray patternArray = new JsonArray();

        root.addProperty("type", "minecraft:crafting_shaped");
        root.addProperty("category", "building");
        for (String row : pattern)
            patternArray.add(row);
        root.add("pattern", patternArray);
        keys.add(key, ingredient);
        root.add("key", keys);
        root.add("result", recipeResult(output, count));
        return root.toString();
    }

    /** Shaped recipe with several distinct keys (the single-key helper above can't express those). */
    private static String createShapedRecipe(String[] pattern, JsonObject keys, String output, int count) {
        JsonObject root = new JsonObject();
        JsonArray patternArray = new JsonArray();

        root.addProperty("type", "minecraft:crafting_shaped");
        root.addProperty("category", "building");
        for (String row : pattern)
            patternArray.add(row);
        root.add("pattern", patternArray);
        root.add("key", keys);
        root.add("result", recipeResult(output, count));
        return root.toString();
    }

    /** Builds a shaped recipe key map from alternating symbol/ingredient arguments. */
    private static JsonObject recipeKeys(Object... symbolIngredientPairs) {
        JsonObject keys = new JsonObject();
        for (int i = 0; i + 1 < symbolIngredientPairs.length; i += 2)
            keys.add((String) symbolIngredientPairs[i], (JsonObject) symbolIngredientPairs[i + 1]);
        return keys;
    }

    private static JsonObject itemIngredient(String item) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("item", item);
        return ingredient;
    }

    private static JsonObject tagIngredient(String tag) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("tag", tag);
        return ingredient;
    }

    private static JsonObject recipeResult(String item, int count) {
        JsonObject result = new JsonObject();
        if (count != 1)
            result.addProperty("count", count);
        result.addProperty("id", item);
        return result;
    }

    private static String modItemId(String name) {
        return CreateHammerBid.MODID + ":" + name;
    }

    private static DisplayCaseTemplate loadTemplate(String name) {
        Path path = findTemplatePath(name + ".json");
        try {
            // Template face UVs are already exported by Blockbench in vanilla 0-16 space (the model's
            // "texture_size" is informational only and has been baked into the UVs), so they are used as-is.
            JsonObject model = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            return new DisplayCaseTemplate(model, findModelSize(model, name));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read display case model template: " + path, e);
        }
    }

    private static Path findTemplatePath(String fileName) {
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path[] roots = {
                TEMPLATE_ROOT,
                BUILT_TEMPLATE_ROOT,
                workingDirectory.resolve(TEMPLATE_ROOT),
                workingDirectory.resolve(BUILT_TEMPLATE_ROOT),
                workingDirectory.resolve("..").resolve(TEMPLATE_ROOT).normalize(),
                workingDirectory.resolve("..").resolve(BUILT_TEMPLATE_ROOT).normalize()
        };

        for (Path root : roots) {
            Path path = root.resolve(fileName);
            if (Files.isRegularFile(path))
                return path;
        }

        return workingDirectory.resolve("..").resolve(TEMPLATE_ROOT).normalize().resolve(fileName);
    }

    private static float findModelSize(JsonObject model, String name) {
        float max = 0;
        for (JsonElement element : model.getAsJsonArray("elements")) {
            JsonObject object = element.getAsJsonObject();
            max = Math.max(max, maxCoordinate(object.getAsJsonArray("from")));
            max = Math.max(max, maxCoordinate(object.getAsJsonArray("to")));
        }
        if (max <= 0)
            throw new IllegalArgumentException("Display case model template has no positive size: " + name);
        float snapped = Math.round(max / BLOCK_SIZE) * BLOCK_SIZE;
        return Math.abs(snapped - max) <= MODEL_SIZE_SNAP_EPSILON ? snapped : max;
    }

    private static float maxCoordinate(JsonArray array) {
        return Math.max(array.get(0).getAsFloat(), Math.max(array.get(1).getAsFloat(), array.get(2).getAsFloat()));
    }

    private static JsonObject createAuctionDisplayCaseBlockState() {
        JsonObject root = new JsonObject();
        JsonObject variants = new JsonObject();

        for (int size = 1; size <= MAX_DISPLAY_CASE_SIZE; size++) {
            for (int x = 0; x < MAX_DISPLAY_CASE_SIZE; x++) {
                for (int y = 0; y < MAX_DISPLAY_CASE_SIZE; y++) {
                    for (int z = 0; z < MAX_DISPLAY_CASE_SIZE; z++) {
                        JsonObject variant = new JsonObject();
                        variant.addProperty("model", CreateHammerBid.MODID + ":block/" + modelNameForState(size, x, y, z));
                        variants.add("size=" + size + ",part_x=" + x + ",part_y=" + y + ",part_z=" + z, variant);
                    }
                }
            }
        }

        root.add("variants", variants);
        return root;
    }

    private static String modelNameForState(int size, int x, int y, int z) {
        if (size == 1)
            return x == 0 && y == 0 && z == 0 ? "auction_display_case_small" : "auction_display_case_empty";
        if (size == 2)
            return x < 2 && y < 2 && z < 2 ? "auction_display_case_medium_" + x + "_" + y + "_" + z : "auction_display_case_empty";
        if (size == 3)
            return x < 3 && y < 3 && z < 3 ? "auction_display_case_large_" + x + "_" + y + "_" + z : "auction_display_case_empty";
        return "auction_display_case_empty";
    }

    private static JsonObject createAuctionDisplayCaseItemModel() {
        JsonObject root = new JsonObject();
        root.addProperty("parent", CreateHammerBid.MODID + ":block/auction_display_case_small");
        return root;
    }

    /**
     * Converts a hand-made Blockbench item model template into a final item model: keeps elements
     * and display transforms, namespaces the texture references to {@code <modid>:item/...} and
     * drops Blockbench metadata.
     */
    private static JsonObject createItemModelFromTemplate(String name) {
        Path path = findItemTemplatePath(name + ".json");
        JsonObject source;
        try {
            source = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read item model template: " + path, e);
        }

        JsonObject root = new JsonObject();
        root.add("textures", namespaceItemTextures(source.getAsJsonObject("textures")));
        if (source.has("elements"))
            root.add("elements", source.get("elements").deepCopy());
        if (source.has("display"))
            root.add("display", source.get("display").deepCopy());
        return root;
    }

    private static Path findItemTemplatePath(String fileName) {
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path[] roots = {
                ITEM_TEMPLATE_ROOT,
                BUILT_ITEM_TEMPLATE_ROOT,
                workingDirectory.resolve(ITEM_TEMPLATE_ROOT),
                workingDirectory.resolve(BUILT_ITEM_TEMPLATE_ROOT),
                workingDirectory.resolve("..").resolve(ITEM_TEMPLATE_ROOT).normalize(),
                workingDirectory.resolve("..").resolve(BUILT_ITEM_TEMPLATE_ROOT).normalize()
        };

        for (Path root : roots) {
            Path path = root.resolve(fileName);
            if (Files.isRegularFile(path))
                return path;
        }

        return workingDirectory.resolve("..").resolve(ITEM_TEMPLATE_ROOT).normalize().resolve(fileName);
    }

    private static JsonObject namespaceItemTextures(JsonObject sourceTextures) {
        JsonObject textures = new JsonObject();
        for (String key : sourceTextures.keySet()) {
            String texture = sourceTextures.get(key).getAsString();
            if (!texture.contains(":") && !texture.startsWith("#")) {
                if (texture.startsWith("items/"))
                    texture = texture.substring("items/".length());
                else if (texture.startsWith("item/"))
                    texture = texture.substring("item/".length());
                texture = CreateHammerBid.MODID + ":item/" + texture;
            }
            textures.addProperty(key, texture);
        }
        return textures;
    }

    private static JsonObject createDisplayCaseModel(DisplayCaseTemplate template, int size, int partX, int partY, int partZ) {
        JsonObject source = template.model();
        JsonObject root = new JsonObject();
        root.addProperty("parent", "minecraft:block/block");
        root.addProperty("ambientocclusion", false);
        root.addProperty("render_type", "minecraft:translucent");
        root.add("textures", namespaceTextures(source.getAsJsonObject("textures")));
        if (source.has("display"))
            root.add("display", source.get("display").deepCopy());

        JsonArray elements = new JsonArray();
        float scale = size * BLOCK_SIZE / template.modelSize();
        float[] clipFrom = { partX * BLOCK_SIZE, partY * BLOCK_SIZE, partZ * BLOCK_SIZE };
        float[] clipTo = { (partX + 1) * BLOCK_SIZE, (partY + 1) * BLOCK_SIZE, (partZ + 1) * BLOCK_SIZE };

        for (JsonElement element : source.getAsJsonArray("elements")) {
            addClippedElement(elements, element.getAsJsonObject(), scale, clipFrom, clipTo);
        }

        root.add("elements", elements);
        return root;
    }

    private static JsonObject createEmptyDisplayCaseModel() {
        JsonObject root = new JsonObject();
        root.addProperty("parent", "minecraft:block/block");
        root.addProperty("ambientocclusion", false);
        root.addProperty("render_type", "minecraft:translucent");
        root.add("textures", emptyDisplayCaseTextures());
        root.add("elements", new JsonArray());
        return root;
    }

    private static JsonObject emptyDisplayCaseTextures() {
        JsonObject textures = new JsonObject();
        textures.addProperty("particle", CreateHammerBid.MODID + ":block/display_case_small_base_bottom");
        return textures;
    }

    private static JsonObject createWholeDisplayCaseModel(DisplayCaseTemplate template) {
        JsonObject source = template.model();
        JsonObject root = new JsonObject();
        root.addProperty("parent", "minecraft:block/block");
        root.addProperty("ambientocclusion", false);
        root.addProperty("render_type", "minecraft:translucent");
        root.add("textures", namespaceTextures(source.getAsJsonObject("textures")));
        if (source.has("display"))
            root.add("display", source.get("display").deepCopy());

        JsonArray elements = new JsonArray();
        for (JsonElement element : source.getAsJsonArray("elements"))
            elements.add(copyWholeElement(element.getAsJsonObject()));

        root.add("elements", elements);
        return root;
    }

    private static JsonObject copyWholeElement(JsonObject source) {
        rejectNonZeroRotation(source);

        JsonObject element = new JsonObject();
        if (source.has("name"))
            element.add("name", source.get("name").deepCopy());
        element.add("from", source.getAsJsonArray("from").deepCopy());
        element.add("to", source.getAsJsonArray("to").deepCopy());
        element.add("faces", source.getAsJsonObject("faces").deepCopy());
        if (source.has("rotation"))
            element.add("rotation", source.getAsJsonObject("rotation").deepCopy());

        return element;
    }

    private static JsonObject namespaceTextures(JsonObject sourceTextures) {
        JsonObject textures = new JsonObject();
        for (String key : sourceTextures.keySet()) {
            String texture = sourceTextures.get(key).getAsString();
            if (!texture.contains(":") && !texture.startsWith("#"))
                texture = CreateHammerBid.MODID + ":block/" + texture;
            textures.addProperty(key, texture);
        }
        return textures;
    }

    private static void addClippedElement(JsonArray elements, JsonObject source, float scale, float[] clipFrom, float[] clipTo) {
        rejectNonZeroRotation(source);

        float[] from = scaledArray(source.getAsJsonArray("from"), scale);
        float[] to = scaledArray(source.getAsJsonArray("to"), scale);
        float[] originalFrom = new float[3];
        float[] originalTo = new float[3];
        float[] clippedFrom = new float[3];
        float[] clippedTo = new float[3];

        if (!clipElement(from, to, clipFrom, clipTo, originalFrom, originalTo, clippedFrom, clippedTo))
            return;

        JsonObject faces = new JsonObject();
        JsonObject sourceFaces = source.getAsJsonObject("faces");
        for (String direction : sourceFaces.keySet()) {
            FaceMapping mapping = FaceMapping.forDirection(direction);
            if (!isOriginalFacePlane(mapping, originalFrom, originalTo, clippedFrom, clippedTo))
                continue;

            JsonObject face = sourceFaces.getAsJsonObject(direction).deepCopy();
            face.add("uv", clippedUv(face.getAsJsonArray("uv"), mapping, originalFrom, originalTo, clippedFrom, clippedTo));
            if (isLocalBlockBoundary(mapping, clippedFrom, clippedTo, clipFrom, clipTo))
                face.addProperty("cullface", direction);
            faces.add(direction, face);
        }

        if (faces.entrySet().isEmpty())
            return;

        JsonObject element = new JsonObject();
        element.add("from", array(
                clippedFrom[0] - clipFrom[0],
                clippedFrom[1] - clipFrom[1],
                clippedFrom[2] - clipFrom[2]));
        element.add("to", array(
                clippedTo[0] - clipFrom[0],
                clippedTo[1] - clipFrom[1],
                clippedTo[2] - clipFrom[2]));
        element.add("faces", faces);
        elements.add(element);
    }

    private static boolean clipElement(float[] from, float[] to, float[] clipFrom, float[] clipTo,
            float[] originalFrom, float[] originalTo, float[] clippedFrom, float[] clippedTo) {
        for (int axis = 0; axis < 3; axis++) {
            originalFrom[axis] = Math.min(from[axis], to[axis]);
            originalTo[axis] = Math.max(from[axis], to[axis]);

            if (originalTo[axis] - originalFrom[axis] < EPSILON) {
                float plane = (from[axis] + to[axis]) * 0.5F;
                if (plane < clipFrom[axis] - EPSILON || plane > clipTo[axis] + EPSILON)
                    return false;
                float clippedPlane = clamp(plane, clipFrom[axis], clipTo[axis]);
                clippedFrom[axis] = clippedPlane;
                clippedTo[axis] = clippedPlane;
                continue;
            }

            clippedFrom[axis] = Math.max(originalFrom[axis], clipFrom[axis]);
            clippedTo[axis] = Math.min(originalTo[axis], clipTo[axis]);
            if (clippedFrom[axis] > clippedTo[axis] - EPSILON)
                return false;
        }

        return true;
    }

    private static void rejectNonZeroRotation(JsonObject source) {
        if (!source.has("rotation"))
            return;
        JsonObject rotation = source.getAsJsonObject("rotation");
        if (Math.abs(rotation.get("angle").getAsFloat()) > EPSILON)
            throw new IllegalArgumentException("Display case model part slicing does not support rotated elements.");
    }

    private static boolean isOriginalFacePlane(FaceMapping mapping, float[] from, float[] to, float[] clippedFrom, float[] clippedTo) {
        float originalPlane = mapping.negative() ? from[mapping.normalAxis()] : to[mapping.normalAxis()];
        float clippedPlane = mapping.negative() ? clippedFrom[mapping.normalAxis()] : clippedTo[mapping.normalAxis()];
        return Math.abs(originalPlane - clippedPlane) < SURFACE_EPSILON;
    }

    private static boolean isLocalBlockBoundary(FaceMapping mapping, float[] clippedFrom, float[] clippedTo, float[] clipFrom, float[] clipTo) {
        float clippedPlane = mapping.negative() ? clippedFrom[mapping.normalAxis()] : clippedTo[mapping.normalAxis()];
        float blockPlane = mapping.negative() ? clipFrom[mapping.normalAxis()] : clipTo[mapping.normalAxis()];
        return Math.abs(clippedPlane - blockPlane) < EPSILON;
    }

    private static JsonArray clippedUv(JsonArray uv, FaceMapping mapping, float[] from, float[] to, float[] clippedFrom, float[] clippedTo) {
        float u0 = uv.get(0).getAsFloat();
        float v0 = uv.get(1).getAsFloat();
        float u1 = uv.get(2).getAsFloat();
        float v1 = uv.get(3).getAsFloat();

        float sourceU0 = from[mapping.uAxis()];
        float sourceU1 = to[mapping.uAxis()];
        float sourceV0 = from[mapping.vAxis()];
        float sourceV1 = to[mapping.vAxis()];
        float clippedU0 = clippedFrom[mapping.uAxis()];
        float clippedU1 = clippedTo[mapping.uAxis()];
        float clippedV0 = clippedFrom[mapping.vAxis()];
        float clippedV1 = clippedTo[mapping.vAxis()];

        float rU0 = ratio(clippedU0, sourceU0, sourceU1);
        float rU1 = ratio(clippedU1, sourceU0, sourceU1);
        float rV0 = ratio(clippedV0, sourceV0, sourceV1);
        float rV1 = ratio(clippedV1, sourceV0, sourceV1);

        float outU0, outU1;
        if (mapping.uReversed()) {
            outU0 = lerp(u0, u1, 1.0F - rU1);
            outU1 = lerp(u0, u1, 1.0F - rU0);
        } else {
            outU0 = lerp(u0, u1, rU0);
            outU1 = lerp(u0, u1, rU1);
        }

        float outV0, outV1;
        if (mapping.vReversed()) {
            outV0 = lerp(v0, v1, 1.0F - rV1);
            outV1 = lerp(v0, v1, 1.0F - rV0);
        } else {
            outV0 = lerp(v0, v1, rV0);
            outV1 = lerp(v0, v1, rV1);
        }

        return array(outU0, outV0, outU1, outV1);
    }

    private static float ratio(float value, float min, float max) {
        if (Math.abs(max - min) < EPSILON)
            return 0;
        return (value - min) / (max - min);
    }

    private static float lerp(float min, float max, float value) {
        return min + (max - min) * value;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float[] scaledArray(JsonArray array, float scale) {
        return new float[] {
                array.get(0).getAsFloat() * scale,
                array.get(1).getAsFloat() * scale,
                array.get(2).getAsFloat() * scale
        };
    }

    private static JsonArray array(float... values) {
        JsonArray array = new JsonArray();
        for (float value : values)
            array.add(value);
        return array;
    }

    private record DisplayCaseTemplate(JsonObject model, float modelSize) {}

    private record GeneratedCubeBlock(String name, String sideTexture, String endTexture, String renderType,
            boolean doubleSided) {
        private GeneratedCubeBlock(String name, String texture) {
            this(name, texture, null, null, false);
        }

        private GeneratedCubeBlock(String name, String sideTexture, String endTexture, String renderType) {
            this(name, sideTexture, endTexture, renderType, false);
        }
    }

    private record GeneratedStairBlock(String name, String texture) {}

    private record GeneratedSlabBlock(String name, String texture) {}

    private record GeneratedDraperyKitItem(String id, String template) {}

    private record FaceMapping(int normalAxis, boolean negative, int uAxis, int vAxis, boolean uReversed, boolean vReversed) {
        private static FaceMapping forDirection(String direction) {
            return switch (direction) {
                case "down" -> new FaceMapping(1, true, 0, 2, false, true);
                case "up" -> new FaceMapping(1, false, 0, 2, false, false);
                case "north" -> new FaceMapping(2, true, 0, 1, true, true);
                case "south" -> new FaceMapping(2, false, 0, 1, false, true);
                case "west" -> new FaceMapping(0, true, 2, 1, false, true);
                case "east" -> new FaceMapping(0, false, 2, 1, true, true);
                default -> throw new IllegalArgumentException("Unknown face direction: " + direction);
            };
        }
    }

    private static final String AUCTION_DISPLAY_CASE_LOOT_TABLE = """
            {
              "type": "minecraft:block",
              "pools": [
                {
                  "rolls": 1,
                  "entries": [
                    {
                      "type": "minecraft:item",
                      "name": "create_hammer_bid:auction_display_case"
                    }
                  ],
                  "conditions": [
                    {
                      "condition": "minecraft:survives_explosion"
                    }
                  ]
                }
              ]
            }
            """;

    private static final String DRAPERY_BLOCKSTATE = """
            {
              "multipart": [
                { "apply": { "model": "create_hammer_bid:block/auction_drapery_invisible" } }
              ]
            }
            """;

    private static final String DRAPERY_INVISIBLE_MODEL = """
            {
              "textures": {
                "particle": "minecraft:block/white_wool"
              }
            }
            """;

    private static final String EMPTY_BLOCK_LOOT_TABLE = """
            {
              "type": "minecraft:block",
              "pools": []
            }
            """;

    private static final String AUCTION_DISPLAY_CASE_RECIPE = """
            {
              "type": "minecraft:crafting_shaped",
              "category": "misc",
              "key": {
                "B": {
                  "item": "create:brass_sheet"
                },
                "G": {
                  "tag": "c:glass_blocks"
                },
                "P": {
                  "item": "create:precision_mechanism"
                },
                "S": {
                  "tag": "minecraft:wooden_slabs"
                },
                "E": {
                  "item": "create:electron_tube"
                }
              },
              "pattern": [
                "BGB",
                "GPG",
                "SES"
              ],
              "result": {
                "count": 2,
                "id": "create_hammer_bid:auction_display_case"
              }
            }
            """;

    private static final String AUCTIONEER_LEDGER_RECIPE = """
            {
              "type": "minecraft:crafting_shapeless",
              "category": "misc",
              "ingredients": [
                {
                  "item": "minecraft:book"
                },
                {
                  "item": "create:brass_sheet"
                },
                {
                  "item": "create:golden_sheet"
                }
              ],
              "result": {
                "count": 1,
                "id": "create_hammer_bid:auctioneer_ledger"
              }
            }
            """;

    private static final String BIDDER_PADDLE_RECIPE = """
            {
              "type": "minecraft:crafting_shaped",
              "category": "misc",
              "key": {
                "B": {
                  "item": "create:brass_sheet"
                },
                "S": {
                  "item": "minecraft:stick"
                }
              },
              "pattern": [
                "B",
                "S"
              ],
              "result": {
                "count": 1,
                "id": "create_hammer_bid:bidder_paddle"
              }
            }
            """;

    private static final String AUCTION_PACKING_STATION_BLOCKSTATE = """
            {
              "variants": {
                "": { "model": "create_hammer_bid:block/auction_packing_station" }
              }
            }
            """;

    private static final String AUCTION_PACKING_STATION_BLOCK_MODEL = """
            {
              "parent": "minecraft:block/cube_bottom_top",
              "textures": {
                "top": "create_hammer_bid:block/auction_packing_station_top",
                "side": "create_hammer_bid:block/auction_packing_station_side",
                "bottom": "create_hammer_bid:block/auction_packing_station_bottom"
              }
            }
            """;

    private static final String AUCTION_PACKING_STATION_ITEM_MODEL = """
            {
              "parent": "create_hammer_bid:block/auction_packing_station"
            }
            """;

    private static final String AUCTION_PACKING_STATION_LOOT_TABLE = """
            {
              "type": "minecraft:block",
              "pools": [
                {
                  "rolls": 1,
                  "entries": [
                    {
                      "type": "minecraft:item",
                      "name": "create_hammer_bid:auction_packing_station"
                    }
                  ],
                  "conditions": [
                    {
                      "condition": "minecraft:survives_explosion"
                    }
                  ]
                }
              ]
            }
            """;

    private static final String AUCTION_PACKING_STATION_RECIPE = """
            {
              "type": "minecraft:crafting_shaped",
              "category": "misc",
              "key": {
                "C": {
                  "item": "create:cardboard"
                },
                "S": {
                  "item": "create:brass_sheet"
                },
                "B": {
                  "item": "create:brass_casing"
                }
              },
              "pattern": [
                "CCC",
                "SBS"
              ],
              "result": {
                "count": 1,
                "id": "create_hammer_bid:auction_packing_station"
              }
            }
            """;

    /**
     * Geometry copied from create:models/item/package/cardboard_12x10.json (Create is MIT
     * licensed) with the textures swapped for our golden recolour.
     */
    private static final String AUCTION_PACKAGE_ITEM_MODEL = """
            {
              "parent": "create:item/package_transforms",
              "textures": {
                "0": "create_hammer_bid:item/package/auction",
                "particle": "create_hammer_bid:item/package/auction_particle"
              },
              "elements": [
                {
                  "name": "box",
                  "from": [2, 0, 2],
                  "to": [14, 10, 14],
                  "rotation": {"angle": 0, "axis": "y", "origin": [8, 5, 8]},
                  "faces": {
                    "north": {"uv": [3, 5.25, 6, 7.75], "texture": "#0"},
                    "east": {"uv": [3, 0.25, 6, 2.75], "texture": "#0"},
                    "south": {"uv": [6, 5.25, 3, 7.75], "texture": "#0"},
                    "west": {"uv": [3, 2.75, 6, 5.25], "texture": "#0"},
                    "up": {"uv": [3, 7.75, 6, 10.75], "rotation": 180, "texture": "#0"},
                    "down": {"uv": [3, 10.75, 6, 13.75], "rotation": 270, "texture": "#0"}
                  }
                }
              ]
            }
            """;

    private static final String AUCTION_PACKAGE_PACKAGES_TAG = """
            {
              "replace": false,
              "values": [
                "create_hammer_bid:auction_package"
              ]
            }
            """;

    private static final String VAULT_ACCOUNT_CARD_RECIPE = """
            {
              "type": "minecraft:crafting_shapeless",
              "category": "misc",
              "ingredients": [
                {
                  "item": "minecraft:paper"
                },
                {
                  "item": "create:brass_sheet"
                },
                {
                  "item": "create:electron_tube"
                }
              ],
              "result": {
                "count": 1,
                "id": "create_hammer_bid:vault_account_card"
              }
            }
            """;
}
