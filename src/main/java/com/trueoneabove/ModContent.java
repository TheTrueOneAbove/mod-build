package com.trueoneabove;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Everything this mod registers: the Flarial and Atlas items, the Divine Authority effect, the tab, JayRSky. */
public final class ModContent {
    private ModContent() {}

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, TrueOneAboveMod.MODID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, TrueOneAboveMod.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TrueOneAboveMod.MODID);

    /** Marker effect: while it lasts the holder has TheTrueOneAbove's powers. */
    public static final RegistryObject<MobEffect> AUTHORITY = EFFECTS.register("authority",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xFFD54A) {});

    public static final RegistryObject<Item> FLARIAL = ITEMS.register("flarial", () -> new PowerItem(PowerItem.FLARIAL));
    public static final RegistryObject<Item> ATLAS = ITEMS.register("atlas", () -> new PowerItem(PowerItem.ATLAS));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.trueoneabove"))
            .icon(() -> new ItemStack(ATLAS.get()))
            .displayItems((params, out) -> {
                out.accept(FLARIAL.get());
                out.accept(ATLAS.get());
            })
            .build());

    public static final ResourceLocation JAYRSKY_ID = new ResourceLocation(TrueOneAboveMod.MODID, "jayrsky");
    public static final ResourceKey<Level> JAYRSKY = ResourceKey.create(Registries.DIMENSION, JAYRSKY_ID);

    public static boolean isJayRSky(Level level) { return level != null && level.dimension().location().equals(JAYRSKY_ID); }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        TABS.register(modBus);
    }
}
