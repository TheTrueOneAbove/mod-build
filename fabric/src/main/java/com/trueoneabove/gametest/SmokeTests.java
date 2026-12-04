package com.trueoneabove.gametest;

import com.trueoneabove.Ench;
import com.trueoneabove.ModContent;
import com.trueoneabove.TrueOneAboveMod;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * Server smoke tests, run by CI with -Dfabric-api.gametest: the mod's dimensions, enchantments, recipes and items
 * all loaded from the 26.2 data.
 */
public class SmokeTests {
    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, path); }

    @GameTest
    public void dimensionsLoad(GameTestHelper h) {
        // the game-test server lays out its own worlds, so parse the dimension files here against the live registries
        var access = h.getLevel().registryAccess();
        var types = access.lookupOrThrow(Registries.DIMENSION_TYPE);
        var ops = access.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var resources = h.getLevel().getServer().getResourceManager();
        for (String dim : new String[]{"jayrsky", "yuyouru"}) {
            h.assertTrue(types.get(ResourceKey.create(Registries.DIMENSION_TYPE, id(dim))).isPresent(), "dimension type " + dim + " missing");
            var res = resources.getResource(id("dimension/" + dim + ".json"));
            h.assertTrue(res.isPresent(), "dimension file " + dim + " missing");
            try (var reader = res.get().openAsReader()) {
                var json = com.google.gson.JsonParser.parseReader(reader);
                var parsed = net.minecraft.world.level.dimension.LevelStem.CODEC.parse(ops, json);
                h.assertTrue(parsed.isSuccess(), "dimension " + dim + ": " + parsed.error().map(Object::toString).orElse(""));
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        }
        h.succeed();
    }

    @GameTest
    public void enchantmentsLoad(GameTestHelper h) {
        var reg = h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (var key : new ResourceKey[]{Ench.FLARIAL_WARD, Ench.ATLAS_WARD, Ench.FLARIAL_EDGE, Ench.ATLAS_EDGE, Ench.FLARIAL_SUNDER, Ench.ATLAS_SUNDER}) {
            @SuppressWarnings("unchecked") var k = (ResourceKey<net.minecraft.world.item.enchantment.Enchantment>) key;
            h.assertTrue(reg.get(k).isPresent(), "enchantment " + k.identifier() + " missing");
        }
        h.succeed();
    }

    @GameTest
    public void recipesLoad(GameTestHelper h) {
        var recipes = h.getLevel().getServer().getRecipeManager();
        for (String r : new String[]{"flarial_sword", "atlas_chestplate", "flatlas_helmet", "teto_ingot_from_smelting", "baguette"}) {
            h.assertTrue(recipes.byKey(ResourceKey.create(Registries.RECIPE, id(r))).isPresent(), "recipe " + r + " missing");
        }
        h.succeed();
    }

    @GameTest
    public void itemsRegistered(GameTestHelper h) {
        h.assertTrue(ModContent.FLARIAL_SWORD.get() != null && ModContent.TETO_GRASS.get() != null, "items missing");
        h.succeed();
    }
}
