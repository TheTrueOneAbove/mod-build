package com.trueoneabove;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;

/** Everything this mod registers: the Flarial and Atlas items, tools, enchantments, the Divine Authority effect, the tab, JayRSky. */
public final class ModContent {
    private ModContent() {}

    // ---------------------------------------------------------------- registration helpers

    private static ResourceKey<Item> currentItem;

    /** Item properties for the item being registered right now (items need their id up front). */
    public static Item.Properties props() {
        if (currentItem == null) throw new IllegalStateException("props() outside item registration");
        return new Item.Properties().setId(currentItem);
    }

    private static Identifier id(String name) { return Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name); }

    static RegistryObject<Item> item(String name, Supplier<? extends Item> make) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        ResourceKey<Item> prev = currentItem;
        currentItem = key;
        try {
            return new RegistryObject<>(key.identifier(), Registry.register(BuiltInRegistries.ITEM, key, make.get()));
        } finally {
            currentItem = prev;
        }
    }

    static RegistryObject<Item> blockItem(String name, RegistryObject<Block> block) {
        return item(name, () -> new BlockItem(block.get(), props().useBlockDescriptionPrefix()));
    }

    static RegistryObject<Block> block(String name, Block copy, Function<BlockBehaviour.Properties, BlockBehaviour.Properties> tweak,
                                       Function<BlockBehaviour.Properties, Block> make) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
        BlockBehaviour.Properties p = tweak.apply(BlockBehaviour.Properties.ofFullCopy(copy)).setId(key);
        return new RegistryObject<>(key.identifier(), Registry.register(BuiltInRegistries.BLOCK, key, make.apply(p)));
    }

    static RegistryObject<net.minecraft.core.Holder<MobEffect>> effect(String name, MobEffect e) {
        return new RegistryObject<>(id(name), Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id(name), e));
    }

    private static final class Marker extends MobEffect {
        Marker(MobEffectCategory c, int color) { super(c, color); }
    }



    /** Marker effect: while it lasts the holder has TheTrueOneAbove's powers. */
    public static final RegistryObject<net.minecraft.core.Holder<MobEffect>> AUTHORITY = effect("authority", new Marker(MobEffectCategory.BENEFICIAL, 0xFFD54A));

    /** From the mini shards: JayRSky's shelter, no powers. */
    public static final RegistryObject<net.minecraft.core.Holder<MobEffect>> PROTECTION = effect("jayrsky_protection", new Marker(MobEffectCategory.BENEFICIAL, 0x7FA8FF));

    public static final RegistryObject<Item> MINI_FLARIAL_SHARD = item("mini_flarial_shard", () -> new ShardItem(0));
    public static final RegistryObject<Item> MINI_ATLAS_SHARD = item("mini_atlas_shard", () -> new ShardItem(1));

    // ---------------------------------------------------------------- Teto and YuyoUru

    public static final RegistryObject<Block> TETO_ORE = block("teto_ore", Blocks.DIAMOND_ORE, p -> p.mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED), p -> new DropExperienceBlock(UniformInt.of(3, 7), p));
    public static final RegistryObject<Block> TETO_BLOCK = block("teto_block", Blocks.IRON_BLOCK, p -> p.mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED), Block::new);
    public static final RegistryObject<Block> TETO_STONE = block("teto_stone", Blocks.STONE, p -> p.mapColor(net.minecraft.world.level.material.MapColor.CRIMSON_STEM), Block::new);
    public static final RegistryObject<Block> TETO_GRASS = block("teto_grass", Blocks.GRASS_BLOCK, p -> p.mapColor(net.minecraft.world.level.material.MapColor.COLOR_PINK), Block::new);
    public static final RegistryObject<Block> BAGUETTE_BLOCK = block("baguette_block", Blocks.HAY_BLOCK, p -> p.mapColor(net.minecraft.world.level.material.MapColor.SAND), RotatedPillarBlock::new);

    public static final RegistryObject<Item> TETO_ORE_ITEM = blockItem("teto_ore", TETO_ORE);
    public static final RegistryObject<Item> TETO_BLOCK_ITEM = blockItem("teto_block", TETO_BLOCK);
    public static final RegistryObject<Item> TETO_STONE_ITEM = blockItem("teto_stone", TETO_STONE);
    public static final RegistryObject<Item> TETO_GRASS_ITEM = blockItem("teto_grass", TETO_GRASS);
    public static final RegistryObject<Item> BAGUETTE_BLOCK_ITEM = blockItem("baguette_block", BAGUETTE_BLOCK);

    public static final RegistryObject<Item> TETO_INGOT = item("teto_ingot", () -> new Item(props().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> BAGUETTE = item("baguette", () -> new Item(props()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(10).saturationModifier(0.8F).build())));
    public static final RegistryObject<Item> TWIN_DRILL = item("twin_drill", com.trueoneabove.teto.TwinDrillItem::new);

    public static final RegistryObject<Item> TETO_HELMET = item("teto_helmet", () -> new com.trueoneabove.teto.TetoArmorItem(net.minecraft.world.item.equipment.ArmorType.HELMET));
    public static final RegistryObject<Item> TETO_CHESTPLATE = item("teto_chestplate", () -> new com.trueoneabove.teto.TetoArmorItem(net.minecraft.world.item.equipment.ArmorType.CHESTPLATE));
    public static final RegistryObject<Item> TETO_LEGGINGS = item("teto_leggings", () -> new com.trueoneabove.teto.TetoArmorItem(net.minecraft.world.item.equipment.ArmorType.LEGGINGS));
    public static final RegistryObject<Item> TETO_BOOTS = item("teto_boots", () -> new com.trueoneabove.teto.TetoArmorItem(net.minecraft.world.item.equipment.ArmorType.BOOTS));
    public static final RegistryObject<Item> TETO_SWORD = item("teto_sword", com.trueoneabove.teto.TetoTools.Sword::new);
    public static final RegistryObject<Item> TETO_AXE = item("teto_axe", com.trueoneabove.teto.TetoTools.Axe::new);
    public static final RegistryObject<Item> TETO_PICKAXE = item("teto_pickaxe", com.trueoneabove.teto.TetoTools::pickaxe);
    public static final RegistryObject<Item> TETO_SHOVEL = item("teto_shovel", com.trueoneabove.teto.TetoTools::shovel);
    public static final RegistryObject<Item> TETO_HOE = item("teto_hoe", com.trueoneabove.teto.TetoTools::hoe);

    public static final RegistryObject<Item> FLARIAL = item("flarial", () -> new PowerItem(PowerItem.FLARIAL));
    public static final RegistryObject<Item> ATLAS = item("atlas", () -> new PowerItem(PowerItem.ATLAS));

    public static final RegistryObject<Block> FLARIAL_ORE = block("flarial_ore", Blocks.DIAMOND_ORE, p -> p.lightLevel(s -> 5), p -> new DropExperienceBlock(UniformInt.of(4, 8), p));
    public static final RegistryObject<Block> ATLAS_ORE = block("atlas_ore", Blocks.DIAMOND_ORE, p -> p.lightLevel(s -> 5), p -> new DropExperienceBlock(UniformInt.of(4, 8), p));
    public static final RegistryObject<Item> FLARIAL_ORE_ITEM = blockItem("flarial_ore", FLARIAL_ORE);
    public static final RegistryObject<Item> ATLAS_ORE_ITEM = blockItem("atlas_ore", ATLAS_ORE);

    public static final RegistryObject<Item> FLARIAL_HELMET = item("flarial_helmet", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLARIAL, ArmorType.HELMET));
    public static final RegistryObject<Item> FLARIAL_CHESTPLATE = item("flarial_chestplate", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLARIAL, ArmorType.CHESTPLATE));
    public static final RegistryObject<Item> FLARIAL_LEGGINGS = item("flarial_leggings", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLARIAL, ArmorType.LEGGINGS));
    public static final RegistryObject<Item> FLARIAL_BOOTS = item("flarial_boots", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLARIAL, ArmorType.BOOTS));
    public static final RegistryObject<Item> ATLAS_HELMET = item("atlas_helmet", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.ATLAS, ArmorType.HELMET));
    public static final RegistryObject<Item> ATLAS_CHESTPLATE = item("atlas_chestplate", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.ATLAS, ArmorType.CHESTPLATE));
    public static final RegistryObject<Item> ATLAS_LEGGINGS = item("atlas_leggings", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.ATLAS, ArmorType.LEGGINGS));
    public static final RegistryObject<Item> ATLAS_BOOTS = item("atlas_boots", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.ATLAS, ArmorType.BOOTS));
    public static final RegistryObject<Item> FLATLAS_HELMET = item("flatlas_helmet", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLATLAS, ArmorType.HELMET));
    public static final RegistryObject<Item> FLATLAS_CHESTPLATE = item("flatlas_chestplate", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLATLAS, ArmorType.CHESTPLATE));
    public static final RegistryObject<Item> FLATLAS_LEGGINGS = item("flatlas_leggings", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLATLAS, ArmorType.LEGGINGS));
    public static final RegistryObject<Item> FLATLAS_BOOTS = item("flatlas_boots", () -> new JayRSkyArmorItem(JayRSkyGear.Armor.FLATLAS, ArmorType.BOOTS));
    public static final RegistryObject<Item> FLARIAL_SWORD = item("flarial_sword", () -> new JayRSkySword(0));
    public static final RegistryObject<Item> ATLAS_SWORD = item("atlas_sword", () -> new JayRSkySword(1));

    public static final RegistryObject<Item> FLARIAL_PICKAXE = item("flarial_pickaxe", () -> JayRSkyTools.pickaxe(0));
    public static final RegistryObject<Item> FLARIAL_AXE = item("flarial_axe", () -> JayRSkyTools.axe(0));
    public static final RegistryObject<Item> FLARIAL_SHOVEL = item("flarial_shovel", () -> JayRSkyTools.shovel(0));
    public static final RegistryObject<Item> FLARIAL_HOE = item("flarial_hoe", () -> JayRSkyTools.hoe(0));
    public static final RegistryObject<Item> ATLAS_PICKAXE = item("atlas_pickaxe", () -> JayRSkyTools.pickaxe(1));
    public static final RegistryObject<Item> ATLAS_AXE = item("atlas_axe", () -> JayRSkyTools.axe(1));
    public static final RegistryObject<Item> ATLAS_SHOVEL = item("atlas_shovel", () -> JayRSkyTools.shovel(1));
    public static final RegistryObject<Item> ATLAS_HOE = item("atlas_hoe", () -> JayRSkyTools.hoe(1));

                        
    public static final RegistryObject<CreativeModeTab> TAB = new RegistryObject<>(id("main"), Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("main"), net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab.builder()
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
                var ench = params.holders().lookupOrThrow(Registries.ENCHANTMENT);
                for (ResourceKey<Enchantment> e : java.util.List.of(Ench.FLARIAL_WARD, Ench.ATLAS_WARD, Ench.FLARIAL_EDGE,
                        Ench.ATLAS_EDGE, Ench.FLARIAL_SUNDER, Ench.ATLAS_SUNDER)) {
                    ench.get(e).ifPresent(h -> out.accept(EnchantmentHelper.createBook(new EnchantmentInstance(h, 1))));
                }
            })
            .build()));

    public static final Identifier JAYRSKY_ID = Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "jayrsky");
    public static final ResourceKey<Level> JAYRSKY = ResourceKey.create(Registries.DIMENSION, JAYRSKY_ID);

    public static boolean isJayRSky(Level level) { return level != null && level.dimension().identifier().equals(JAYRSKY_ID); }

    /** YuyoUru: a world dedicated to Teto. */
    public static final Identifier YUYOURU_ID = Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "yuyouru");
    public static final ResourceKey<Level> YUYOURU = ResourceKey.create(Registries.DIMENSION, YUYOURU_ID);

    public static boolean isYuyoUru(Level level) { return level != null && level.dimension().identifier().equals(YUYOURU_ID); }

    /** Touching this class registers everything above; also registers the rest of the mod's content. */
    public static void register() {
        Sfx.init();
        Tickets.init();
        com.trueoneabove.teto.TetoFeatures.init();
        WonderlandBiomes.init();
    }
}
