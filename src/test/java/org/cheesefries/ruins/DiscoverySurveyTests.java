package org.cheesefries.ruins;

import com.mojang.serialization.Lifecycle;
import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static net.minecraft.world.level.block.Blocks.*;
import static org.cheesefries.ruins.Survey.*;
import static org.cheesefries.ruins.Survey.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

/** Conditional reach on repeated synthetic landscapes, never a census of natural terrain. */
class DiscoverySurveyTests {
    private static MappedRegistry<Biome> biomes;
    private static PalettedContainerFactory factory;

    @BeforeAll static void bootstrap() throws java.io.IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla))) {
            var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            for (var tags : TagLoader.loadTagsForExistingRegistries(resources, registries)) tags.apply();
        }
        biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        net.minecraft.data.registries.VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.BIOME)
                .listElements().forEach(h -> biomes.register(h.key(), h.value(), RegistrationInfo.BUILT_IN));
        biomes.freeze();
        factory = PalettedContainerFactory.create(biomes);
    }

    // Every chunk gets the same whole bank or ledge, with no preferred centre or requested kind.
    private record Landscape(ResourceKey<Biome> biome, Block floor, Block back, boolean pool, boolean corner) {
        ProtoChunk build(ChunkPos pos) {
            var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, LevelHeightAccessor.create(48, 32), factory, null);
            var holder = biomes.getOrThrow(biome);
            chunk.fillBiomes((x, y, z) -> holder);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                boolean far = z > 7 || (corner && x > 8);
                var p = new BlockPos(pos.getMinBlockX() + x, 64, pos.getMinBlockZ() + z);
                chunk.setBlockState(p.below(2), STONE.defaultBlockState(), 0);
                chunk.setBlockState(p.below(), (far && pool ? back : STONE).defaultBlockState(), 0);
                chunk.setBlockState(p, (far && pool ? WATER : floor).defaultBlockState(), 0);
                if (far && !pool) chunk.setBlockState(p.above(), back.defaultBlockState(), 0);
            }
            chunk.setPersistedStatus(ChunkStatus.TERRAIN);
            Heightmap.primeHeightmaps(chunk, ChunkStatus.TERRAIN.heightmapsAfter());
            Heightmap.copyHeightmap(chunk, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.OCEAN_FLOOR_WG);
            return chunk;
        }
    }

    @Test void afterDecorationUsesRaisedRimAndExcavatedPool() {
        var pos = new ChunkPos(-3, 2);
        var chunk = new Landscape(Biomes.PLAINS, CALCITE, CALCITE, false, false).build(pos);
        // Match buildTerrain. Decoration updates the final maps, leaving the WG copy behind.
        var floor = Heightmap.Types.OCEAN_FLOOR;
        var snapshot = Heightmap.Types.OCEAN_FLOOR_WG;

        for (int x = 6; x <= 8; x++) {
            var rim = new BlockPos(pos.getMinBlockX() + x, 65, pos.getMinBlockZ() + 7);
            var pool = rim.south();
            chunk.setBlockState(rim, CALCITE.defaultBlockState(), 0);
            chunk.setBlockState(pool, AIR.defaultBlockState(), 0);
            chunk.setBlockState(pool.below(), WATER.defaultBlockState(), 0);
            chunk.setBlockState(pool.below(2), MAGMA_BLOCK.defaultBlockState(), 0);
        }
        assertEquals(64, chunk.getHeight(snapshot, 7, 7));
        assertEquals(65, chunk.getHeight(snapshot, 7, 8));
        assertEquals(65, chunk.getHeight(floor, 7, 7));
        assertEquals(63, chunk.getHeight(floor, 7, 8));
        var terrain = new Remnants.Terrain(chunk);
        assertEquals(new Cell(65, 0, "calcite", "plains", true), terrain.sample(7, 7));
        assertEquals(new Cell(63, 1, "magma_block", "geothermal_pool", true), terrain.sample(7, 8));
        var site = new Site(terrain, 7, 7);
        var lip = new Plan(site, SPRING_LIP);
        assertTrue(Shore.plan(SPRING_LIP, site, lip, new SplittableRandom(7)));
        assertEquals(2, lip.parts.size());
        assertTrue(lip.parts.stream().allMatch(part -> part.y() == 66 && part.z() == 7));
    }

    private static Landscape bank(ResourceKey<Biome> biome, Block rim, Block bed) {
        return new Landscape(biome, rim, bed, true, false);
    }

    private static Landscape ledge(Block floor, Block upper) {
        return new Landscape(Biomes.PLAINS, floor, upper, false, false);
    }

    private record Result(Kind kind, Map<BlockPos, BlockState> local) {
        // Keep block state, orientation and elevation. Ignore horizontal translation and insertion order.
        Map<BlockPos, BlockState> shape() {
            int x = local.keySet().stream().mapToInt(BlockPos::getX).min().orElseThrow();
            int z = local.keySet().stream().mapToInt(BlockPos::getZ).min().orElseThrow();
            var shape = new HashMap<BlockPos, BlockState>();
            local.forEach((p, state) -> shape.put(p.offset(-x, 0, -z), state));
            return shape;
        }
    }

    private static Result survey(long seed, ChunkPos pos, Landscape landscape) {
        var rng = Objects.requireNonNull(candidate(seed, pos.x(), pos.z()));
        var chunk = landscape.build(pos);
        var terrain = new Remnants.Terrain(chunk);
        assertEquals(64, terrain.sample(7, 7).y(), () -> terrain.sample(7, 7).toString());
        if (landscape.pool) assertEquals(1, terrain.sample(7, 8).depth(), () -> terrain.sample(7, 8).toString());
        var writes = new HashMap<BlockPos, BlockState>();
        // Only the write boundary is simulated. Any request for another chunk fails the fixture.
        var world = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "ensureCanWrite":
                            return ChunkPos.pack((BlockPos) args[0]) == pos.pack();
                        case "setBlock":
                            var at = (BlockPos) args[0];
                            var local = at.offset(-pos.getMinBlockX(), 0, -pos.getMinBlockZ());
                            assertTrue(local.getX() >= 1 && local.getX() <= 14 && local.getZ() >= 1 && local.getZ() <= 14);
                            var state = (BlockState) args[1];
                            assertNull(writes.put(local, state));
                            chunk.setBlockState(at, state, (int) args[2]);
                            assertEquals(state, chunk.getBlockState(at));
                            return true;
                        default: throw new AssertionError(method);
                    }
                });
        var results = new ArrayList<Result>();
        boolean placed = locate(terrain, rng, plan -> {
            if (!terrain.apply(world, plan)) {
                assertTrue(writes.isEmpty());
                return false;
            }
            assertEquals(plan.parts.size(), writes.size());
            results.add(new Result(plan.kind, Map.copyOf(writes)));
            return true;
        });
        assertEquals(placed ? 1 : 0, results.size());
        return placed ? results.getFirst() : null;
    }

    private static final long[] SEEDS = {71520037L, 847L, -42L};

    @Test void searchFindsEveryLandscapeWithoutStampingTheSameLayout() {
        var fixtures = Map.of(
                DROWNED_STEPS, bank(Biomes.FOREST, SAND, STONE),
                SILTED_LANDING, bank(Biomes.RIVER, GRAVEL, STONE),
                SPRING_LIP, bank(Biomes.PLAINS, CALCITE, MAGMA_BLOCK),
                OLD_DAM, bank(Biomes.SWAMP, DIRT, STONE),
                FALSE_STAIR, ledge(BASALT, BASALT),
                OLD_SHEEPFOLD, ledge(GRASS_BLOCK, STONE),
                KILN_SCAR, ledge(STONE, TERRACOTTA),
                BROKEN_RING, new Landscape(Biomes.PLAINS, CALCITE, CALCITE, false, true));
        for (long seed : SEEDS) {
            List<ChunkPos> selected = new ArrayList<>();
            for (int z = -24; z < 24; z++) for (int x = -24; x < 24; x++)
                if (candidate(seed, x, z) != null) selected.add(new ChunkPos(x, z));
            assertTrue(selected.size() >= 32 && selected.size() <= 100, "Expected sparse candidate stream");
            // Probe fresh streams separately. Never advance the generator used by locate.
            var streams = new HashMap<Long, ChunkPos>();
            for (var pos : selected) {
                var first = candidate(seed, pos.x(), pos.z()).nextLong();
                var previous = streams.putIfAbsent(first, pos);
                if (previous != null)
                    System.out.printf("Repeated draw seed=%d chunks=%s/%s%n", seed, previous, pos);
            }
            assertTrue(streams.size() * 2 > selected.size(), "Widespread candidate stream reuse");
            for (Kind kind : Kind.values()) {
                var shapes = new HashMap<Map<BlockPos, BlockState>, Integer>();
                var exact = new HashSet<Result>();
                var seen = new HashMap<ChunkPos, Result>();
                int pairs = 0, copies = 0;
                for (var pos : selected) {
                    var result = survey(seed, pos, fixtures.get(kind));
                    assertNotNull(result, kind + " " + pos);
                    assertEquals(kind, result.kind);
                    shapes.merge(result.shape(), 1, Integer::sum);
                    exact.add(result);
                    for (var neighbor : List.of(new ChunkPos(pos.x() - 1, pos.z()), new ChunkPos(pos.x(), pos.z() - 1))) {
                        if (!seen.containsKey(neighbor)) continue;
                        pairs++;
                        if (result.equals(seen.get(neighbor))) {
                            copies++;
                            System.out.printf("Adjacent copy seed=%d kind=%s chunks=%s/%s%n", seed, kind, neighbor, pos);
                        }
                    }
                    seen.put(pos, result);
                }
                int peak = Collections.max(shapes.values());
                System.out.printf(Locale.ROOT, "%d %s selected=%d layouts=%d shapes=%d peak=%d adjacentCopies=%d/%d%n",
                        seed, kind, selected.size(), exact.size(), shapes.size(), peak, copies, pairs);
                // Two handed slab pairs are all a calcite spring offers. A fissure fixes the ring's location.
                assertTrue(shapes.size() >= 2 && peak * 10 < selected.size() * 9, "Dominant stamp " + kind);
                assertTrue(exact.size() >= (kind == BROKEN_RING ? 2 : 8), "Repeated chunk offset " + kind);
            }
        }
    }

    @Test void competingBanksCanProduceBothKindsAndCloseLookalikesStayEmpty() {
        var shared = bank(Biomes.FOREST, GRASS_BLOCK, STONE);
        var wins = new EnumMap<Kind, Integer>(Kind.class);
        for (int z = -24; z < 24; z++) for (int x = -24; x < 24; x++) {
            if (candidate(SEEDS[0], x, z) == null) continue;
            var result = survey(SEEDS[0], new ChunkPos(x, z), shared);
            assertNotNull(result);
            wins.merge(result.kind, 1, Integer::sum);
        }
        System.out.println("Wooded grass bank " + wins);
        assertEquals(Set.of(DROWNED_STEPS, OLD_DAM), wins.keySet());
        for (var unsuitable : List.of(
                bank(Biomes.PLAINS, SAND, STONE), bank(Biomes.RIVER, SAND, STONE),
                bank(Biomes.PLAINS, CALCITE, STONE), bank(Biomes.BEACH, DIRT, STONE),
                ledge(STONE, STONE), ledge(GRASS_BLOCK, SAND), ledge(STONE, RED_SANDSTONE),
                new Landscape(Biomes.PLAINS, STONE, STONE, false, true))) {
            assertNull(survey(SEEDS[0], new ChunkPos(-20, 20), unsuitable), unsuitable.toString());
        }
    }
}
