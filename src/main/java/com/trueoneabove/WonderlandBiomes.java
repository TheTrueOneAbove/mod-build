package com.trueoneabove;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Biome changes that depend on what's installed, so they're made in code rather than in JSON (a JSON spawn list
 * naming a wonderland.jar creature would break the world when wonderland.jar isn't there).
 *  - YuyoUru's Teto Territory gets living things: sheep, pigs, chickens, rabbits, the usual monsters, and every
 *    creature of wonderland.jar.
 *  - Every wonderland.jar biome gets Flarial, Atlas and Teto ore.
 */
public final class WonderlandBiomes {
    private WonderlandBiomes() {}

    public static final DeferredRegister<Codec<? extends BiomeModifier>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, TrueOneAboveMod.MODID);

    public static final RegistryObject<Codec<YuyoUruSpawns>> YUYOURU_SPAWNS =
            SERIALIZERS.register("yuyouru_spawns", () -> Codec.unit(new YuyoUruSpawns()));

    public static final RegistryObject<Codec<WonderlandOres>> WONDERLAND_ORES = SERIALIZERS.register("wonderland_ores",
            () -> RecordCodecBuilder.create(b -> b.group(
                    PlacedFeature.LIST_CODEC.fieldOf("features").forGetter(WonderlandOres::features)
            ).apply(b, WonderlandOres::new)));

    private static final ResourceLocation TETO_TERRITORY = new ResourceLocation(TrueOneAboveMod.MODID, "teto_territory");

    private static boolean is(Holder<Biome> biome, ResourceLocation id) {
        return biome.unwrapKey().map(k -> k.location().equals(id)).orElse(false);
    }

    private static boolean wonderland(Holder<Biome> biome) {
        return biome.unwrapKey().map(k -> k.location().getNamespace().equals(Wonderland.NAMESPACE)).orElse(false);
    }

    public record YuyoUruSpawns() implements BiomeModifier {
        @Override
        public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase != Phase.ADD || !is(biome, TETO_TERRITORY)) return;
            var spawns = builder.getMobSpawnSettings();
            spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(EntityType.SHEEP, 10, 2, 4));
            spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(EntityType.PIG, 8, 2, 4));
            spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(EntityType.CHICKEN, 8, 2, 4));
            spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(EntityType.RABBIT, 6, 2, 3));
            spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(EntityType.ZOMBIE, 80, 2, 4));
            spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(EntityType.SKELETON, 80, 2, 4));
            spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(EntityType.SPIDER, 60, 2, 3));
            spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(EntityType.CREEPER, 60, 1, 2));
            spawns.addSpawn(MobCategory.MONSTER, new MobSpawnSettings.SpawnerData(EntityType.ENDERMAN, 10, 1, 2));
            for (EntityType<?> t : ForgeRegistries.ENTITY_TYPES) {
                if (!WonderlandOptimizer.isWonderland(t) || !t.canSummon()) continue;
                MobCategory cat = t.getCategory();
                if (cat == MobCategory.MISC) continue;
                spawns.addSpawn(cat, new MobSpawnSettings.SpawnerData(t, 12, 1, 2));
            }
        }

        @Override public Codec<? extends BiomeModifier> codec() { return YUYOURU_SPAWNS.get(); }
    }

    public record WonderlandOres(HolderSet<PlacedFeature> features) implements BiomeModifier {
        @Override
        public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            // last phase, and never twice: a feature listed twice in one biome breaks world generation
            if (phase != Phase.AFTER_EVERYTHING || !wonderland(biome)) return;
            var gen = builder.getGenerationSettings();
            var present = gen.getFeatures(GenerationStep.Decoration.UNDERGROUND_ORES);
            for (Holder<PlacedFeature> f : features) {
                if (!present.contains(f)) gen.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, f);
            }
        }

        @Override public Codec<? extends BiomeModifier> codec() { return WONDERLAND_ORES.get(); }
    }
}
