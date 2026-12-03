package com.trueoneabove;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Everything this mod registers: the Flarial and Atlas items, tools, enchantments, the Divine Authority effect, the tab, JayRSky. */
public final class ModContent {
    private ModContent() {}

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, TrueOneAboveMod.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, TrueOneAboveMod.MODID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, TrueOneAboveMod.MODID);
    public static final DeferredRegister<Enchantment> ENCHANTMENTS = DeferredRegister.create(ForgeRegistries.ENCHANTMENTS, TrueOneAboveMod.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TrueOneAboveMod.MODID);

    /** Marker effect: while it lasts the holder has TheTrueOneAbove's powers. */
    public static final RegistryObject<MobEffect> AUTHORITY = EFFECTS.register("authority",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xFFD54A) {});

    /** From the mini shards: JayRSky's shelter, no powers. */
    public static final RegistryObject<MobEffect> PROTECTION = EFFECTS.register("jayrsky_protection",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x7FA8FF) {});

    public static final RegistryObject<Item> MINI_FLARIAL_SHARD = ITEMS.register("mini_flarial_shard", () -> new ShardItem(0));
    public static final RegistryObject<Item> MINI_ATLAS_SHARD = ITEMS.register("mini_atlas_shard", () -> new ShardItem(1));

    // ---------------------------------------------------------------- Teto and YuyoUru

    public static final RegistryObject<Block> TETO_ORE = BLOCKS.register("teto_ore", () -> new DropExperienceBlock(
            BlockBehaviour.Properties.copy(Blocks.DIAMOND_ORE).mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED),
            UniformInt.of(3, 7)));
    public static final RegistryObject<Block> TETO_BLOCK = BLOCKS.register("teto_block", () -> new Block(
            BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED)));
    public static final RegistryObject<Block> TETO_STONE = BLOCKS.register("teto_stone", () -> new Block(
            BlockBehaviour.Properties.copy(Blocks.STONE).mapColor(net.minecraft.world.level.material.MapColor.CRIMSON_STEM)));
    public static final RegistryObject<Block> TETO_GRASS = BLOCKS.register("teto_grass", () -> new Block(
            BlockBehaviour.Properties.copy(Blocks.GRASS_BLOCK).mapColor(net.minecraft.world.level.material.MapColor.COLOR_PINK)));
    public static final RegistryObject<Block> BAGUETTE_BLOCK = BLOCKS.register("baguette_block", () -> new RotatedPillarBlock(
            BlockBehaviour.Properties.copy(Blocks.HAY_BLOCK).mapColor(net.minecraft.world.level.material.MapColor.SAND)));

    public static final RegistryObject<Item> TETO_ORE_ITEM = ITEMS.register("teto_ore", () -> new BlockItem(TETO_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> TETO_BLOCK_ITEM = ITEMS.register("teto_block", () -> new BlockItem(TETO_BLOCK.get(), new Item.Properties()));
    public static final RegistryObject<Item> TETO_STONE_ITEM = ITEMS.register("teto_stone", () -> new BlockItem(TETO_STONE.get(), new Item.Properties()));
    public static final RegistryObject<Item> TETO_GRASS_ITEM = ITEMS.register("teto_grass", () -> new BlockItem(TETO_GRASS.get(), new Item.Properties()));
    public static final RegistryObject<Item> BAGUETTE_BLOCK_ITEM = ITEMS.register("baguette_block", () -> new BlockItem(BAGUETTE_BLOCK.get(), new Item.Properties()));

    public static final RegistryObject<Item> TETO_INGOT = ITEMS.register("teto_ingot", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> BAGUETTE = ITEMS.register("baguette", () -> new Item(new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(10).saturationMod(0.8F).build())));
    public static final RegistryObject<Item> TWIN_DRILL = ITEMS.register("twin_drill", com.trueoneabove.teto.TwinDrillItem::new);

    public static final RegistryObject<Item> TETO_HELMET = ITEMS.register("teto_helmet", () -> new com.trueoneabove.teto.TetoArmorItem(ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> TETO_CHESTPLATE = ITEMS.register("teto_chestplate", () -> new com.trueoneabove.teto.TetoArmorItem(ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> TETO_LEGGINGS = ITEMS.register("teto_leggings", () -> new com.trueoneabove.teto.TetoArmorItem(ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> TETO_BOOTS = ITEMS.register("teto_boots", () -> new com.trueoneabove.teto.TetoArmorItem(ArmorItem.Type.BOOTS));
    public static final RegistryObject<Item> TETO_SWORD = ITEMS.register("teto_sword", com.trueoneabove.teto.TetoTools.Sword::new);
    public static final RegistryObject<Item> TETO_AXE = ITEMS.register("teto_axe", com.trueoneabove.teto.TetoTools.Axe::new);
    public static final RegistryObject<Item> TETO_PICKAXE = ITEMS.register("teto_pickaxe", com.trueoneabove.teto.TetoTools::pickaxe);
    public static final RegistryObject<Item> TETO_SHOVEL = ITEMS.register("teto_shovel", com.trueoneabove.teto.TetoTools::shovel);
    public static final RegistryObject<Item> TETO_HOE = ITEMS.register("teto_hoe", com.trueoneabove.teto.TetoTools::hoe);

    public static final RegistryObject<Item> FLARIAL = ITEMS.register("flarial", () -> new PowerItem(PowerItem.FLARIAL));
    public static final RegistryObject<Item> ATLAS = ITEMS.register("atlas", () -> new PowerItem(PowerItem.ATLAS));

    public static final RegistryObject<Block> FLARIAL_ORE = BLOCKS.register("flarial_ore", () -> new DropExperienceBlock(
            BlockBehaviour.Properties.copy(Blocks.DIAMOND_ORE).lightLevel(s -> 5), UniformInt.of(4, 8)));
    public static final RegistryObject<Block> ATLAS_ORE = BLOCKS.register("atlas_ore", () -> new DropExperienceBlock(
            BlockBehaviour.Properties.copy(Blocks.DIAMOND_ORE).lightLevel(s -> 5), UniformInt.of(4, 8)));
    public static final RegistryObject<Item> FLARIAL_ORE_ITEM = ITEMS.register("flarial_ore", () -> new BlockItem(FLARIAL_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> ATLAS_ORE_ITEM = ITEMS.register("atlas_ore", () -> new BlockItem(ATLAS_ORE.get(), new Item.Properties()));

    public static final RegistryObject<Item> FLARIAL_HELMET = ITEMS.register("flarial_helmet", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLARIAL, ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> FLARIAL_CHESTPLATE = ITEMS.register("flarial_chestplate", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLARIAL, ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> FLARIAL_LEGGINGS = ITEMS.register("flarial_leggings", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLARIAL, ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> FLARIAL_BOOTS = ITEMS.register("flarial_boots", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLARIAL, ArmorItem.Type.BOOTS));
    public static final RegistryObject<Item> ATLAS_HELMET = ITEMS.register("atlas_helmet", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.ATLAS, ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> ATLAS_CHESTPLATE = ITEMS.register("atlas_chestplate", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.ATLAS, ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> ATLAS_LEGGINGS = ITEMS.register("atlas_leggings", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.ATLAS, ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> ATLAS_BOOTS = ITEMS.register("atlas_boots", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.ATLAS, ArmorItem.Type.BOOTS));
    public static final RegistryObject<Item> FLATLAS_HELMET = ITEMS.register("flatlas_helmet", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLATLAS, ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> FLATLAS_CHESTPLATE = ITEMS.register("flatlas_chestplate", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLATLAS, ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> FLATLAS_LEGGINGS = ITEMS.register("flatlas_leggings", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLATLAS, ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> FLATLAS_BOOTS = ITEMS.register("flatlas_boots", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLATLAS, ArmorItem.Type.BOOTS));
    public static final RegistryObject<Item> FLARIAL_SWORD = ITEMS.register("flarial_sword", () -> new JayRSkySword(0));
    public static final RegistryObject<Item> ATLAS_SWORD = ITEMS.register("atlas_sword", () -> new JayRSkySword(1));

    public static final RegistryObject<Item> FLARIAL_PICKAXE = ITEMS.register("flarial_pickaxe", () -> JayRSkyTools.pickaxe(0));
    public static final RegistryObject<Item> FLARIAL_AXE = ITEMS.register("flarial_axe", () -> JayRSkyTools.axe(0));
    public static final RegistryObject<Item> FLARIAL_SHOVEL = ITEMS.register("flarial_shovel", () -> JayRSkyTools.shovel(0));
    public static final RegistryObject<Item> FLARIAL_HOE = ITEMS.register("flarial_hoe", () -> JayRSkyTools.hoe(0));
    public static final RegistryObject<Item> ATLAS_PICKAXE = ITEMS.register("atlas_pickaxe", () -> JayRSkyTools.pickaxe(1));
    public static final RegistryObject<Item> ATLAS_AXE = ITEMS.register("atlas_axe", () -> JayRSkyTools.axe(1));
    public static final RegistryObject<Item> ATLAS_SHOVEL = ITEMS.register("atlas_shovel", () -> JayRSkyTools.shovel(1));
    public static final RegistryObject<Item> ATLAS_HOE = ITEMS.register("atlas_hoe", () -> JayRSkyTools.hoe(1));

    public static final RegistryObject<Enchantment> FLARIAL_WARD = ENCHANTMENTS.register("flarial_ward", () -> new JayRSkyEnchant(0, JayRSkyEnchant.WARD));
    public static final RegistryObject<Enchantment> ATLAS_WARD = ENCHANTMENTS.register("atlas_ward", () -> new JayRSkyEnchant(1, JayRSkyEnchant.WARD));
    public static final RegistryObject<Enchantment> FLARIAL_EDGE = ENCHANTMENTS.register("flarial_edge", () -> new JayRSkyEnchant(0, JayRSkyEnchant.EDGE));
    public static final RegistryObject<Enchantment> ATLAS_EDGE = ENCHANTMENTS.register("atlas_edge", () -> new JayRSkyEnchant(1, JayRSkyEnchant.EDGE));
    public static final RegistryObject<Enchantment> FLARIAL_SUNDER = ENCHANTMENTS.register("flarial_sunder", () -> new JayRSkyEnchant(0, JayRSkyEnchant.SUNDER));
    public static final RegistryObject<Enchantment> ATLAS_SUNDER = ENCHANTMENTS.register("atlas_sunder", () -> new JayRSkyEnchant(1, JayRSkyEnchant.SUNDER));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.trueoneabove"))
            .icon(() -> new ItemStack(ATLAS.get()))
            .displayItems((params, out) -> {
                out.accept(FLARIAL.get());
                out.accept(ATLAS.get());
                out.accept(MINI_FLARIAL_SHARD.get());
                out.accept(MINI_ATLAS_SHARD.get());
                out.accept(FLARIAL_ORE_ITEM.get());
                out.accept(ATLAS_ORE_ITEM.get());
                out.accept(FLARIAL_SWORD.get());
                out.accept(ATLAS_SWORD.get());
                out.accept(FLARIAL_PICKAXE.get());
                out.accept(FLARIAL_AXE.get());
                out.accept(FLARIAL_SHOVEL.get());
                out.accept(FLARIAL_HOE.get());
                out.accept(ATLAS_PICKAXE.get());
                out.accept(ATLAS_AXE.get());
                out.accept(ATLAS_SHOVEL.get());
                out.accept(ATLAS_HOE.get());
                out.accept(FLARIAL_HELMET.get());
                out.accept(FLARIAL_CHESTPLATE.get());
                out.accept(FLARIAL_LEGGINGS.get());
                out.accept(FLARIAL_BOOTS.get());
                out.accept(ATLAS_HELMET.get());
                out.accept(ATLAS_CHESTPLATE.get());
                out.accept(ATLAS_LEGGINGS.get());
                out.accept(ATLAS_BOOTS.get());
                out.accept(FLATLAS_HELMET.get());
                out.accept(FLATLAS_CHESTPLATE.get());
                out.accept(FLATLAS_LEGGINGS.get());
                out.accept(FLATLAS_BOOTS.get());
                for (RegistryObject<Item> t : java.util.List.of(TWIN_DRILL, TETO_INGOT, BAGUETTE, TETO_ORE_ITEM,
                        TETO_BLOCK_ITEM, TETO_STONE_ITEM, TETO_GRASS_ITEM, BAGUETTE_BLOCK_ITEM, TETO_SWORD, TETO_AXE,
                        TETO_PICKAXE, TETO_SHOVEL, TETO_HOE, TETO_HELMET, TETO_CHESTPLATE, TETO_LEGGINGS, TETO_BOOTS)) {
                    out.accept(t.get());
                }
                for (RegistryObject<Enchantment> e : java.util.List.of(FLARIAL_WARD, ATLAS_WARD, FLARIAL_EDGE, ATLAS_EDGE, FLARIAL_SUNDER, ATLAS_SUNDER)) {
                    out.accept(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(e.get(), 1)));
                }
            })
            .build());

    public static final ResourceLocation JAYRSKY_ID = new ResourceLocation(TrueOneAboveMod.MODID, "jayrsky");
    public static final ResourceKey<Level> JAYRSKY = ResourceKey.create(Registries.DIMENSION, JAYRSKY_ID);

    public static boolean isJayRSky(Level level) { return level != null && level.dimension().location().equals(JAYRSKY_ID); }

    /** YuyoUru: a world dedicated to Teto. */
    public static final ResourceLocation YUYOURU_ID = new ResourceLocation(TrueOneAboveMod.MODID, "yuyouru");
    public static final ResourceKey<Level> YUYOURU = ResourceKey.create(Registries.DIMENSION, YUYOURU_ID);

    public static boolean isYuyoUru(Level level) { return level != null && level.dimension().location().equals(YUYOURU_ID); }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        ENCHANTMENTS.register(modBus);
        com.trueoneabove.teto.TetoFeatures.FEATURES.register(modBus);
        WonderlandBiomes.SERIALIZERS.register(modBus);
        TABS.register(modBus);
        Sfx.SOUNDS.register(modBus);
    }
}
