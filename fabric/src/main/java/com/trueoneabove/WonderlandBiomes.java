package com.trueoneabove;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import java.util.List;
import java.util.function.Predicate;

/**
 * Biome changes, made in code:
 *  - Flarial, Atlas and Teto ore in every overworld biome and every wonderland biome.
 *  - YuyoUru's Teto Territory gets living things: sheep, pigs, chickens, rabbits, the usual monsters, and every
 *    wonderland creature that is installed.
 */
public final class WonderlandBiomes {
    private WonderlandBiomes() {}

    private static final Identifier TETO_TERRITORY = Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "teto_territory");

    private static final List<ResourceKey<PlacedFeature>> ORES = List.of(
            ore("flarial_ore_overworld"), ore("atlas_ore_overworld"), ore("teto_ore_overworld"));

    private static ResourceKey<PlacedFeature> ore(String name) {
        return ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name));
    }

    public static void init() {
        Predicate<BiomeSelectionContext> wonderland =
                c -> c.getBiomeKey().identifier().getNamespace().equals(Wonderland.NAMESPACE);
        Predicate<BiomeSelectionContext> oreBiomes = BiomeSelectors.foundInOverworld().or(wonderland);
        BiomeModifications.create(Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "ores"))
                .add(ModificationPhase.ADDITIONS, oreBiomes, (sel, ctx) -> {
                    // never twice: a feature listed twice in one biome breaks world generation
                    for (ResourceKey<PlacedFeature> f : ORES) {
                        if (!sel.hasPlacedFeature(f)) ctx.getGenerationSettings().addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, f);
                    }
                });

        BiomeModifications.create(Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "yuyouru_spawns"))
                .add(ModificationPhase.ADDITIONS, c -> c.getBiomeKey().identifier().equals(TETO_TERRITORY), (sel, ctx) -> {
                    var spawns = ctx.getMobSpawnSettings();
                    spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.SHEEP, 2, 4), 10);
                    spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.PIG, 2, 4), 8);
                    spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.CHICKEN, 2, 4), 8);
                    spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.RABBIT, 2, 3), 6);
                    spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.ZOMBIE, 2, 4), 80);
                    spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.SKELETON, 2, 4), 80);
                    spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.SPIDER, 2, 3), 60);
                    spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.CREEPER, 1, 2), 60);
                    spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityTypes.ENDERMAN, 1, 2), 10);
                    for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
                        if (!WonderlandOptimizer.isWonderland(t) || !t.canSummon()) continue;
                        MobCategory cat = t.getCategory();
                        if (cat == MobCategory.MISC) continue;
                        spawns.addSpawn(cat, new MobSpawnSettings.SpawnerData(t, 1, 2), 12);
                    }
                });
    }
}
