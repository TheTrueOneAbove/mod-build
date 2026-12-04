package com.trueoneabove.teto;

import com.trueoneabove.ModContent;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;

/** YuyoUru's landmarks: Teto's twin drills rising out of the ground, and baguettes lying about. */
public final class TetoFeatures {
    private TetoFeatures() {}

    public static final Feature<NoneFeatureConfiguration> TWIN_DRILL = reg("teto_drill", new TwinDrillFeature());
    public static final Feature<NoneFeatureConfiguration> BAGUETTE = reg("baguette", new BaguetteFeature());

    private static <F extends Feature<?>> F reg(String name, F f) {
        return Registry.register(BuiltInRegistries.FEATURE, Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name), f);
    }

    /** Loads the class, which registers the features. */
    public static void init() {}

    /** One or two spiral drills, point up: red and crimson bands winding round a cone. Stays within 8 blocks. */
    static final class TwinDrillFeature extends Feature<NoneFeatureConfiguration> {
        TwinDrillFeature() { super(NoneFeatureConfiguration.CODEC); }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
            if (!ctx.level().getBlockState(ctx.origin().below()).is(ModContent.TETO_GRASS.get())) return false;
            RandomSource r = ctx.random();
            build(ctx.level(), ctx.origin(), r, 14 + r.nextInt(16), 2.5f + r.nextFloat() * 1.2f, false);
            return true;
        }
    }

    /**
     * Builds one or two spiral drills, point up, rising from {@code o}. With {@code careful}, nothing that holds
     * items, nothing unbreakable and no fluid is overwritten (for drills raised in a live world).
     */
    public static void build(WorldGenLevel level, BlockPos o, RandomSource r, int height, float radius, boolean careful) {
        BlockState red = ModContent.TETO_BLOCK.get().defaultBlockState();
        BlockState dark = ModContent.TETO_STONE.get().defaultBlockState();
        boolean twin = r.nextInt(3) != 0;
        int[] centres = twin ? new int[]{-4, 4} : new int[]{0};
        float twist = (r.nextBoolean() ? 1f : -1f) * (0.10f + 0.05f * r.nextFloat());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int cx : centres) {
            for (int y = -3; y <= height; y++) {
                float rr = y < 0 ? radius : radius * (1f - y / (float) height);
                int ri = Mth.ceil(rr);
                for (int dx = -ri; dx <= ri; dx++) {
                    for (int dz = -ri; dz <= ri; dz++) {
                        float d = Mth.sqrt(dx * dx + dz * dz);
                        if (d > rr + 0.35f) continue;
                        float band = (float) (Math.atan2(dz, dx) / (Math.PI * 2.0) + y * twist);
                        band -= Mth.floor(band);
                        p.set(o.getX() + cx + dx, o.getY() + y, o.getZ() + dz);
                        if (careful) {
                            BlockState cur = level.getBlockState(p);
                            if (cur.hasBlockEntity() || !cur.getFluidState().isEmpty() || cur.getDestroySpeed(level, p) < 0) continue;
                        }
                        level.setBlock(p, band < 0.5f ? red : dark, 2);
                    }
                }
            }
        }
    }

    /** A baguette (sometimes two, crossed) lying on the ground. Stays within 5 blocks. */
    static final class BaguetteFeature extends Feature<NoneFeatureConfiguration> {
        BaguetteFeature() { super(NoneFeatureConfiguration.CODEC); }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
            WorldGenLevel level = ctx.level();
            BlockPos o = ctx.origin();
            RandomSource r = ctx.random();
            if (!level.getBlockState(o.below()).is(ModContent.TETO_GRASS.get())) return false;
            int loaves = r.nextInt(3) == 0 ? 2 : 1;
            Direction.Axis first = r.nextBoolean() ? Direction.Axis.X : Direction.Axis.Z;
            for (int b = 0; b < loaves; b++) {
                // a second loaf lies across the first
                Direction.Axis axis = b == 0 ? first : (first == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
                int len = 5 + r.nextInt(5);
                BlockState loaf = ModContent.BAGUETTE_BLOCK.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
                for (int i = -len / 2; i < len - len / 2; i++) {
                    BlockPos p = axis == Direction.Axis.X ? o.offset(i, b, 0) : o.offset(0, b, i);
                    if (level.getBlockState(p).canBeReplaced()) level.setBlock(p, loaf, 2);
                }
            }
            return true;
        }
    }
}
