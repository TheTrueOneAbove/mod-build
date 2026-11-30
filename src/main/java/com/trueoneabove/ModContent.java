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
                for (RegistryObject<Enchantment> e : java.util.List.of(FLARIAL_WARD, ATLAS_WARD, FLARIAL_EDGE, ATLAS_EDGE, FLARIAL_SUNDER, ATLAS_SUNDER)) {
                    out.accept(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(e.get(), 1)));
                }
            })
            .build());

    public static final ResourceLocation JAYRSKY_ID = new ResourceLocation(TrueOneAboveMod.MODID, "jayrsky");
    public static final ResourceKey<Level> JAYRSKY = ResourceKey.create(Registries.DIMENSION, JAYRSKY_ID);

    public static boolean isJayRSky(Level level) { return level != null && level.dimension().location().equals(JAYRSKY_ID); }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        ENCHANTMENTS.register(modBus);
        TABS.register(modBus);
    }
}
