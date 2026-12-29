package org.cheesefries.ruins;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

import static org.cheesefries.ruins.Survey.*;

/** The standalone server runs this single test synchronously, before fluid or falling-block ticks. */
public final class RemnantsGameTests {
    @GameTest
    public void eightRemnantsAndPlacementGuards(GameTestHelper test) {
        var level = test.getLevel();
        var anchor = test.absolutePos(BlockPos.ZERO);
        var chunk = level.getChunkAt(anchor);
        var center = new BlockPos(chunk.getPos().getMinBlockX() + 8, anchor.getY() + 16,
                chunk.getPos().getMinBlockZ() + 8);
        var pad = new Pad(test, level, chunk, center);
        pad.requireEmptySpace();
        for (Kind kind : Kind.values()) {
            try {
                pad.build(kind);
                if (kind == Kind.KILN_SCAR) pad.checkGuards();
                if (kind == Kind.SILTED_LANDING) pad.checkCactusBank();
                if (kind == Kind.OLD_DAM) {
                    pad.checkDamDrain();
                    pad.clear();
                    pad.build(kind);
                }
                if (kind == Kind.DROWNED_STEPS) {
                    pad.checkBankGrowth();
                    pad.checkBankSupport();
                }
                if (kind == Kind.SPRING_LIP) {
                    test.assertTrue(!pad.place(kind), "Cold calcite pool mistaken for a spring");
                    pad.put(0, -1, 1, Blocks.MAGMA_BLOCK);
                }
                test.assertTrue(pad.place(kind), "Suitable site rejected for " + kind);
                pad.checkResult(kind);
            } finally {
                pad.clear();
            }
        }
        try {
            pad.checkPoolCorner(Blocks.WATER, Blocks.WATER);
            pad.clear();
            pad.checkPoolCorner(Blocks.ICE, Blocks.WATER);
            pad.clear();
            pad.checkPoolCorner(Blocks.ICE, Blocks.ICE);
        } finally {
            pad.clear();
        }
        for (Kind kind : new Kind[]{Kind.FALSE_STAIR, Kind.KILN_SCAR, Kind.BROKEN_RING}) {
            try {
                pad.checkLooseShelf(kind);
            } finally {
                pad.clear();
            }
        }
        test.succeed();
    }

    private record Pad(GameTestHelper test, ServerLevel level, ChunkAccess chunk, BlockPos center) {
        void requireEmptySpace() {
            // Use only empty space above the test roof, wholly inside its already loaded chunk.
            test.assertTrue(center.getY() <= chunk.getMaxY() - 8, "Fixture exceeds build height");
            for (int x = 4; x <= 12; x++) for (int z = 4; z <= 12; z++)
                test.assertTrue(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) < center.getY() - 2,
                        "Fixture needs an empty column at " + x + "," + z);
        }

        void put(int x, int y, int z, Block block) {
            level.setBlock(center.offset(x, y, z), block.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        }

        void clear() {
            for (int y = 4; y >= -2; y--) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
                if (!chunk.getBlockState(center.offset(x, y, z)).isAir()) put(x, y, z, Blocks.AIR);
        }

        void build(Kind kind) {
            Block surface = switch (kind) {
                case SILTED_LANDING -> Blocks.GRAVEL;
                case SPRING_LIP, BROKEN_RING -> Blocks.CALCITE;
                case FALSE_STAIR -> Blocks.BASALT;
                default -> Blocks.DIRT;
            };
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                put(x, -2, z, Blocks.STONE);
                put(x, -1, z, Blocks.DIRT);
                put(x, 0, z, surface);
            }
            switch (kind) {
                case DROWNED_STEPS, SILTED_LANDING, SPRING_LIP, OLD_DAM -> {
                    for (int x = -2; x <= 2; x++) for (int z = 1; z <= 2; z++) put(x, 0, z, Blocks.WATER);
                    if (kind == Kind.DROWNED_STEPS) put(3, 1, -3, Blocks.OAK_LOG);
                }
                case FALSE_STAIR -> {
                    for (int x = -1; x <= 1; x++) for (int z = 1; z <= 2; z++) put(x, 1, z, Blocks.BASALT);
                }
                case OLD_SHEEPFOLD -> put(0, 1, 1, Blocks.STONE);
                case KILN_SCAR -> {
                    for (int x = -1; x <= 1; x++) put(x, 1, 1, Blocks.CLAY);
                }
                case BROKEN_RING -> {
                    for (int x = -1; x <= 1; x++) put(x, 1, 1, Blocks.CALCITE);
                    put(1, 1, 0, Blocks.CALCITE);
                }
            }
        }

        boolean place(Kind kind) {
            return Remnants.tryAt(level, chunk, center.getX(), center.getZ(), kind, 2718L);
        }

        void checkDamDrain() {
            // A side pool one block higher empties into the low end before it reaches the sapling.
            put(1, 0, 0, Blocks.AIR);
            for (int x = 1; x <= 2; x++) {
                put(x, 0, 1, Blocks.STONE);
                put(x, 1, 1, Blocks.STONE);
                put(x, 1, -1, Blocks.STONE);
            }
            put(3, 1, 0, Blocks.STONE);
            for (var source : new Block[]{Blocks.ICE, Blocks.FROSTED_ICE, Blocks.WATER, Blocks.SEAGRASS, Blocks.KELP}) {
                put(2, 1, 0, source);
                test.assertTrue(!place(Kind.OLD_DAM), "Old Dam plugged the drop beside " + source);
                expect(1, 0, 0, Blocks.AIR);
                expect(0, 0, 0, Blocks.DIRT);
                expect(0, 1, 0, Blocks.AIR);
                expect(2, 1, 0, source);
            }
            put(2, 1, 0, Blocks.PACKED_ICE);
            test.assertTrue(place(Kind.OLD_DAM), "Stable dry notch rejected");
            checkResult(Kind.OLD_DAM);
        }

        void checkBankSupport() {
            put(0, 0, -1, Blocks.GRAVEL);
            for (var base : new Block[]{Blocks.SNOW, Blocks.SPRUCE_LEAVES}) {
                put(0, -1, -1, base);
                test.assertTrue(!place(Kind.DROWNED_STEPS), "Upper step on loose gravel over " + base);
                expect(0, 0, 1, Blocks.WATER);
                expect(0, 1, -1, Blocks.AIR);
            }
            // The same gravel over solid snow must carry the ordinary steps below.
            put(0, -1, -1, Blocks.SNOW_BLOCK);
        }

        void checkBankGrowth() {
            put(0, 1, -1, Blocks.STONE);
            var pos = center.offset(1, 1, -1);
            for (var plant : new Block[]{Blocks.VINE, Blocks.GLOW_LICHEN}) {
                var face = plant.defaultBlockState().setValue(BlockStateProperties.WEST, true);
                level.setBlock(pos, face, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
                test.assertTrue(face.canSurvive(level, pos), "Expected an attached " + plant);
                test.assertTrue(!place(Kind.DROWNED_STEPS), "Upper tread would detach " + plant);
                expect(0, 1, -1, Blocks.STONE);
                expect(0, 0, 1, Blocks.WATER);
                expect(1, 1, -1, plant);
            }
            put(1, 1, -1, Blocks.AIR);
            put(0, 1, -1, Blocks.AIR);
        }

        void checkCactusBank() {
            // Either end of the buried beam can carry the raised piling.
            for (int x : new int[]{-1, 1}) {
                put(x, 0, -1, Blocks.SAND);
                put(x, 1, -1, Blocks.CACTUS);
                var cactus = center.offset(x, 1, -1);
                test.assertTrue(chunk.getBlockState(cactus).canSurvive(level, cactus), "Invalid cactus bank");
            }
            test.assertTrue(!place(Kind.SILTED_LANDING), "Landing would break a cactus beside the piling");
            expect(0, 0, 0, Blocks.GRAVEL);
            for (int x : new int[]{-1, 1}) {
                expect(x, 0, 0, Blocks.GRAVEL);
                expect(x, 1, 0, Blocks.AIR);
                expect(x, 1, -1, Blocks.CACTUS);
                // Restore the clear bank for the ordinary landing check.
                put(x, 1, -1, Blocks.AIR);
                put(x, 0, -1, Blocks.GRAVEL);
            }
        }

        void checkPoolCorner(Block west, Block north) {
            // Water one block above the lower shelf. The rim turns at local (7,7),
            // leaving two upper sources against the first proposed dry tread.
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                int rim = x < -1 ? 0 : -1;
                put(x, -1, z, Blocks.STONE);
                put(x, 0, z, z > 0 ? Blocks.WATER : Blocks.STONE);
                if (z <= rim) put(x, 1, z, z < rim ? Blocks.WATER : Blocks.STONE);
            }
            put(-2, 1, -1, west);
            put(-1, 1, -2, north);
            put(0, 1, -4, Blocks.OAK_LOG);
            var terrain = new Remnants.Terrain(chunk);
            var attempts = new java.util.ArrayList<Plan>();
            boolean placed = locate(terrain, candidate(71520037L, -6, -39), plan -> {
                attempts.add(plan);
                return terrain.apply(level, plan);
            });
            test.assertTrue(placed && attempts.size() > 1 && attempts.getFirst().kind == Kind.DROWNED_STEPS
                    && attempts.getFirst().site.x == 7 && attempts.getFirst().site.z == 8,
                    "First pool corner must be rejected before a safe bank is used");
            expect(-1, 1, -1, Blocks.STONE);
            expect(-1, 1, 0, Blocks.AIR);
        }

        void checkLooseShelf(Kind kind) {
            Block rim = kind == Kind.FALSE_STAIR ? Blocks.BASALT
                    : kind == Kind.KILN_SCAR ? Blocks.CLAY : Blocks.CALCITE;
            Block loose = kind == Kind.FALSE_STAIR ? Blocks.GRAVEL
                    : kind == Kind.KILN_SCAR ? Blocks.SAND : Blocks.RED_SAND;
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                boolean high = z > 0 || kind == Kind.BROKEN_RING && z == 0 && x > 0;
                boolean seam = z == 0 && !high;
                put(x, -1, z, seam ? loose : Blocks.STONE);
                put(x, 0, z, seam ? loose : Blocks.STONE);
                if (high) put(x, 1, z, rim);
            }
            // Same survey and same visible surface. Only the buried support changes.
            var terrain = new Remnants.Terrain(chunk);
            test.assertTrue(!locate(terrain, candidate(71520037L, -24, -10), p -> terrain.apply(level, p)),
                    "Unstable shelf accepted for " + kind);
            for (int x = -4; x <= 4; x++) put(x, -2, 0, Blocks.OAK_LEAVES);
            var decaying = new Remnants.Terrain(chunk);
            test.assertTrue(!locate(decaying, candidate(71520037L, -24, -10), p -> decaying.apply(level, p)),
                    "Decaying leaves accepted under " + kind);
            for (int x = -4; x <= 4; x++) put(x, -2, 0, Blocks.STONE);
            var stable = new Remnants.Terrain(chunk);
            test.assertTrue(locate(stable, candidate(71520037L, -24, -10), p -> {
                test.assertTrue(p.kind == kind, "Expected " + kind);
                return stable.apply(level, p);
            }), "Stable shelf rejected for " + kind);
        }

        void checkGuards() {
            var terrain = new Remnants.Terrain(chunk);
            var site = new Site(terrain, 8, 8);
            for (int x : new int[]{-8, 7, 1}) {
                var plan = new Plan(site, Kind.KILN_SCAR);
                plan.put(0, center.getY(), 0, Piece.CHAR);
                // Both boundary columns and an unsupported floating brick must veto the whole plan.
                plan.put(x, center.getY() + 2, 0, Piece.BRICK);
                test.assertTrue(!terrain.apply(level, plan), "Invalid plan accepted at offset " + x);
                expect(0, 0, 0, Blocks.DIRT);
            }
            Remnants.place(level, chunk);
            expect(0, 0, 0, Blocks.DIRT);
        }

        void expect(int x, int y, int z, Block block) {
            var pos = center.offset(x, y, z);
            var state = chunk.getBlockState(pos);
            test.assertTrue(state.is(block), "Expected " + block + " at " + pos + ", found " + state);
        }

        void checkResult(Kind kind) {
            switch (kind) {
                case DROWNED_STEPS -> {
                    expect(0, 0, 1, Blocks.MOSSY_COBBLESTONE_SLAB);
                    test.assertTrue(chunk.getBlockState(center.offset(0, 0, 1)).getValue(BlockStateProperties.WATERLOGGED),
                            "Drowned step must preserve its water");
                    expect(0, -1, 1, Blocks.DIRT);
                }
                case SILTED_LANDING -> {
                    var log = chunk.getBlockState(center);
                    test.assertTrue((log.is(Blocks.DARK_OAK_LOG) || log.is(Blocks.SPRUCE_LOG))
                            && log.getValue(BlockStateProperties.AXIS) == Direction.Axis.X, "Missing buried crossbeam");
                }
                case SPRING_LIP -> {
                    expect(0, 1, 0, Blocks.CUT_SANDSTONE_SLAB);
                    expect(0, 0, 0, Blocks.CALCITE);
                    expect(0, 0, 1, Blocks.WATER);
                }
                case OLD_DAM -> {
                    expect(0, 0, 0, Blocks.MUD);
                    var tree = chunk.getBlockState(center.above());
                    test.assertTrue(tree.is(Blocks.OAK_SAPLING) || tree.is(Blocks.SPRUCE_SAPLING), "Missing new growth");
                }
                case FALSE_STAIR -> {
                    for (int z = -1; z <= 1; z++) expect(0, z + 2, z, Blocks.BASALT);
                }
                case OLD_SHEEPFOLD -> {
                    expect(0, 1, 0, Blocks.AIR);
                    expect(0, 1, 1, Blocks.STONE);
                    var left = chunk.getBlockState(center.offset(-2, 1, -1));
                    var right = chunk.getBlockState(center.offset(2, 1, -1));
                    test.assertTrue(left.is(Blocks.MOSSY_COBBLESTONE) && right.is(Blocks.MOSSY_COBBLESTONE_SLAB)
                            || right.is(Blocks.MOSSY_COBBLESTONE) && left.is(Blocks.MOSSY_COBBLESTONE_SLAB),
                            "Missing low and high ends of the fold");
                }
                case KILN_SCAR -> {
                    expect(0, 0, 0, Blocks.BLACKSTONE);
                    expect(0, 1, 1, Blocks.BLACKSTONE);
                }
                case BROKEN_RING -> {
                    expect(-1, 1, 0, Blocks.CALCITE);
                    expect(0, 2, 1, Blocks.CALCITE);
                    expect(1, 2, 0, Blocks.CALCITE);
                }
            }
        }
    }
}
