package org.cheesefries.ruins;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

public final class IceFootingGameTests {
    @GameTest
    public void landingNeedsStableGround(GameTestHelper test) {
        var level = test.getLevel();
        var anchor = test.absolutePos(BlockPos.ZERO);
        var chunk = level.getChunkAt(anchor);
        check(test, level, chunk, new BlockPos(chunk.getPos().getMinBlockX() + 8, anchor.getY() + 16,
                chunk.getPos().getMinBlockZ() + 8));
        test.succeed();
    }

    static void check(GameTestHelper test, ServerLevel level, ChunkAccess chunk, BlockPos center) {
        int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
        test.assertTrue(center.getY() <= chunk.getMaxY() - 5, "Landing above build limit");
        for (int x = 7; x <= 9; x++) for (int z = 7; z <= 9; z++)
            test.assertTrue(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) < center.getY() - 2,
                    "Landing needs empty space");
        try {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                level.setBlock(center.offset(x, -2, z), Blocks.STONE.defaultBlockState(), flags);
                level.setBlock(center.offset(x, -1, z), Blocks.STONE.defaultBlockState(), flags);
                level.setBlock(center.offset(x, 0, z), (z == 1 ? Blocks.WATER : Blocks.GRAVEL).defaultBlockState(), flags);
            }
            for (var ice : new Block[]{Blocks.ICE, Blocks.BRITTLE_ICE, Blocks.FROSTED_ICE}) {
                level.setBlock(center.below(2), ice.defaultBlockState(), flags);
                for (var support : new Block[]{ice, Blocks.GRAVEL}) {
                    level.setBlock(center.below(), support.defaultBlockState(), flags);
                    test.assertTrue(!Remnants.tryAt(level, chunk, center.getX(), center.getZ(), Survey.Kind.SILTED_LANDING, 2718L),
                            "Landing on unstable " + ice + " under " + support);
                    test.assertTrue(chunk.getBlockState(center).is(Blocks.GRAVEL), "Rejected site was edited");
                }
            }
            level.setBlock(center.below(2), Blocks.PACKED_ICE.defaultBlockState(), flags);
            test.assertTrue(Remnants.tryAt(level, chunk, center.getX(), center.getZ(), Survey.Kind.SILTED_LANDING, 2718L),
                    "Gravel on packed ice should support the beam");
        } finally {
            for (int y = 1; y >= -2; y--) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                level.setBlock(center.offset(x, y, z), Blocks.AIR.defaultBlockState(), flags);
        }
    }
}
