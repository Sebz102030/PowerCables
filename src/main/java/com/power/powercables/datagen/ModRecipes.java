package com.power.powercables.datagen;

import com.power.powercables.compat.ae2.Ae2Items;
import com.power.powercables.conduit.ConduitKind;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;
import com.power.powercables.conduit.ConduitTypes;
import com.power.powercables.registry.ModItems;
import com.power.powercables.storage.StorageTier;
import com.power.powercables.tank.TankTier;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

public class ModRecipes extends RecipeProvider {
    public ModRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    private static Item bank(StorageTier tier) {
        return ModItems.STORAGE_BANKS.get(tier).get();
    }

    @Override
    protected void buildRecipes(RecipeOutput out) {
        // Tier 1: iron + redstone, redstone block core
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, bank(StorageTier.TIER_1))
                .pattern("IRI").pattern("RBR").pattern("IRI")
                .define('I', Items.IRON_INGOT).define('R', Items.REDSTONE).define('B', Items.REDSTONE_BLOCK)
                .unlockedBy("has_redstone_block", has(Items.REDSTONE_BLOCK)).save(out);

        upgrade(out, StorageTier.TIER_2, StorageTier.TIER_1, Items.GOLD_INGOT, Items.REDSTONE);
        upgrade(out, StorageTier.TIER_3, StorageTier.TIER_2, Items.DIAMOND, Items.REDSTONE);
        upgrade(out, StorageTier.TIER_4, StorageTier.TIER_3, Items.NETHERITE_INGOT, Items.REDSTONE_BLOCK);
        upgrade(out, StorageTier.TIER_5, StorageTier.TIER_4, Items.NETHER_STAR, Items.REDSTONE_BLOCK);

        // Fluid tanks: tier 1 from iron + glass around a bucket, higher tiers upgrade the previous one
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, tank(TankTier.TIER_1))
                .pattern("IGI").pattern("GBG").pattern("IGI")
                .define('I', Items.IRON_INGOT).define('G', Items.GLASS).define('B', Items.BUCKET)
                .unlockedBy("has_bucket", has(Items.BUCKET)).save(out);
        tankUpgrade(out, TankTier.TIER_2, TankTier.TIER_1, Items.GOLD_INGOT, Items.GLASS);
        tankUpgrade(out, TankTier.TIER_3, TankTier.TIER_2, Items.DIAMOND, Items.GLASS);

        // Power conduits: tier 1 from copper, higher tiers upgrade the previous one
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.conduitItem(ConduitTypes.power(1)).get(), 4)
                .pattern("CCC").pattern("RRR").pattern("CCC")
                .define('C', Items.COPPER_INGOT).define('R', Items.REDSTONE)
                .unlockedBy("has_copper_ingot", has(Items.COPPER_INGOT)).save(out);
        conduitUpgrade(out, ConduitKind.POWER, 2, Items.GOLD_INGOT, Items.REDSTONE);
        conduitUpgrade(out, ConduitKind.POWER, 3, Items.DIAMOND, Items.REDSTONE);
        conduitUpgrade(out, ConduitKind.POWER, 4, Items.NETHERITE_INGOT, Items.REDSTONE);

        // Redstone conduit
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.conduitItem(ConduitTypes.of(ConduitKind.REDSTONE, 1)).get(), 4)
                .pattern("III").pattern("RRR").pattern("III")
                .define('I', Items.IRON_INGOT).define('R', Items.REDSTONE)
                .unlockedBy("has_redstone", has(Items.REDSTONE)).save(out);

        // Fluid conduits
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.conduitItem(ConduitTypes.of(ConduitKind.FLUID, 1)).get(), 4)
                .pattern("III").pattern("GGG").pattern("III")
                .define('I', Items.IRON_INGOT).define('G', Items.GLASS)
                .unlockedBy("has_iron_ingot", has(Items.IRON_INGOT)).save(out);
        conduitUpgrade(out, ConduitKind.FLUID, 2, Items.GOLD_INGOT, Items.GLASS);
        conduitUpgrade(out, ConduitKind.FLUID, 3, Items.DIAMOND, Items.GLASS);

        // Item conduits
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.conduitItem(ConduitTypes.of(ConduitKind.ITEM, 1)).get(), 4)
                .pattern("III").pattern("IHI").pattern("III")
                .define('I', Items.IRON_INGOT).define('H', Items.HOPPER)
                .unlockedBy("has_hopper", has(Items.HOPPER)).save(out);
        conduitUpgrade(out, ConduitKind.ITEM, 2, Items.DIAMOND, Items.REDSTONE);

        // Upgrade and filters
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.SPEED_UPGRADE.get())
                .pattern("GRG").pattern("RQR").pattern("GRG")
                .define('G', Items.GOLD_INGOT).define('R', Items.REDSTONE).define('Q', Items.QUARTZ)
                .unlockedBy("has_quartz", has(Items.QUARTZ)).save(out);
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.BASIC_FILTER.get())
                .pattern("PPP").pattern("PIP").pattern("PPP")
                .define('P', Items.PAPER).define('I', Items.IRON_INGOT)
                .unlockedBy("has_paper", has(Items.PAPER)).save(out);
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.ADVANCED_FILTER.get())
                .requires(ModItems.BASIC_FILTER.get()).requires(Items.GOLD_INGOT).requires(Items.REDSTONE)
                .unlockedBy("has_basic_filter", has(ModItems.BASIC_FILTER.get())).save(out);
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.QUANTUM_FILTER.get())
                .requires(ModItems.ADVANCED_FILTER.get()).requires(Items.DIAMOND).requires(Items.REDSTONE)
                .unlockedBy("has_advanced_filter", has(ModItems.ADVANCED_FILTER.get())).save(out);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.FLUID_FILTER.get())
                .requires(ModItems.BASIC_FILTER.get()).requires(Items.BUCKET)
                .unlockedBy("has_basic_filter", has(ModItems.BASIC_FILTER.get())).save(out);

        buildAe2Recipes(out);

        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.WRENCH.get())
                .pattern("I I").pattern("III").pattern(" S ")
                .define('I', Items.IRON_INGOT).define('S', Items.STICK)
                .unlockedBy("has_iron_ingot", has(Items.IRON_INGOT)).save(out);
    }

    private static Item ae2(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("ae2", path));
    }

    /** Every recipe that needs AE2 carries a mod_loaded condition, so it is skipped cleanly without AE2. */
    private void buildAe2Recipes(RecipeOutput all) {
        RecipeOutput out = all.withConditions(new ModLoadedCondition("ae2"));
        Item fluix = ae2("fluix_crystal");
        Item logic = ae2("logic_processor");

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, Ae2Items.ME_CABLE.get(), 4)
                .pattern("FFF").pattern("RRR").pattern("FFF")
                .define('F', fluix).define('R', Items.REDSTONE)
                .unlockedBy("has_fluix", has(fluix)).save(out);
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, Ae2Items.DENSE_ME_CABLE.get())
                .pattern("CC").pattern("CC")
                .define('C', Ae2Items.ME_CABLE.get())
                .unlockedBy("has_me_cable", has(Ae2Items.ME_CABLE.get())).save(out);
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, Ae2Items.STORAGE_CONDUIT.get())
                .requires(ModItems.conduitItem(ConduitTypes.of(ConduitKind.ITEM, 1)).get()).requires(logic)
                .unlockedBy("has_logic_processor", has(logic)).save(out);
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, Ae2Items.STORAGE_CONNECT_INTERFACE.get())
                .requires(Ae2Items.ME_CABLE.get()).requires(logic).requires(Items.HOPPER)
                .unlockedBy("has_logic_processor", has(logic)).save(out);
        Item acceptor = ae2("energy_acceptor");
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, Ae2Items.ENERGY_PANEL.get())
                .requires(acceptor).requires(logic).requires(Items.REDSTONE)
                .unlockedBy("has_energy_acceptor", has(acceptor)).save(out);
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, Ae2Items.QUANTUM_TUNNEL.get())
                .requires(logic).requires(fluix).requires(Items.ENDER_PEARL)
                .requires(ModItems.conduitItem(ConduitTypes.power(1)).get())
                .unlockedBy("has_logic_processor", has(logic)).save(out);
    }

    /** Tier N conduit = tier N-1 conduit + a catalyst + a filler item (shapeless). */
    private void conduitUpgrade(RecipeOutput out, ConduitKind kind, int tier, ItemLike catalyst, ItemLike filler) {
        Item previous = ModItems.conduitItem(ConduitTypes.of(kind, tier - 1)).get();
        ShapelessRecipeBuilder.shapeless(RecipeCategory.REDSTONE, ModItems.conduitItem(ConduitTypes.of(kind, tier)).get())
                .requires(previous).requires(catalyst).requires(filler)
                .unlockedBy("has_previous_conduit", has(previous)).save(out);
    }

    private static Item tank(TankTier tier) {
        return ModItems.FLUID_TANKS.get(tier).get();
    }

    private void tankUpgrade(RecipeOutput out, TankTier result, TankTier base, ItemLike corner, ItemLike edge) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, tank(result))
                .pattern("CEC").pattern("ETE").pattern("CEC")
                .define('C', corner).define('E', edge).define('T', tank(base))
                .unlockedBy("has_" + base.getSerializedName() + "_tank", has(tank(base))).save(out);
    }

    private void upgrade(RecipeOutput out, StorageTier result, StorageTier base, ItemLike corner, ItemLike edge) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, bank(result))
                .pattern("CEC").pattern("EBE").pattern("CEC")
                .define('C', corner).define('E', edge).define('B', bank(base))
                .unlockedBy("has_" + base.getSerializedName() + "_bank", has(bank(base))).save(out);
    }
}
