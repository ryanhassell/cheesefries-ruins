package org.cheesefries.ruins;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ColoredFallingBlock;
import org.junit.jupiter.api.Test;

import static org.cheesefries.ruins.Survey.*;
import static org.cheesefries.ruins.Survey.Kind.*;
import static org.cheesefries.ruins.Survey.Piece.*;
import static org.junit.jupiter.api.Assertions.*;

/** Pure bank searches plus registry-key controls. No optional module on the test class path. */
class GravelBarTests {
    private static final Cell BANK = new Cell(64, 0, "granite_gravel", "river", true, true);
    private static final Cell BED = new Cell(63, 1, "shale_gravel", "river", true, true);
    private static final Cell GRAVEL = new Cell(64, 0, "gravel", "river", true);
    private static final Cell SAND = new Cell(64, 0, "sand", "river", true);
    private static final Cell WATER = new Cell(63, 1, "stone", "river", true);
    private static final Cell BLOCKED = new Cell(64, 0, "granite_gravel", "river", false);
    private static final long SEED = 71520037L;

    @Test void requireTheExactProducerPathAndOrdinaryBlockClass() {
        // Worldgen registers each family as a plain ColoredFallingBlock.
        for (String family : List.of("granite", "diorite", "andesite", "basalt", "tuff", "deepslate",
                "calcite", "limestone", "marble", "slate", "shale", "gneiss", "dolerite", "breccia")) {
            String path = family + "_gravel";
            var key = Identifier.fromNamespaceAndPath("realistic_worldgen", path);
            assertTrue(Remnants.familyGravel(key, ColoredFallingBlock.class), path);
            for (var other : List.of("minecraft", "other", "realistic_worldgen_extra"))
                assertFalse(Remnants.familyGravel(Identifier.fromNamespaceAndPath(other, path), ColoredFallingBlock.class));
            for (var type : List.of(BrushableBlock.class, ChestBlock.class, Block.class))
                assertFalse(Remnants.familyGravel(key, type));
        }
        for (var path : List.of("diamond_gravel", "suspicious_gravel", "rich_granite_gravel", "salt_gravel",
                "granite_gravel_ore", "gravel", "granite", "gold_gravel", "black_sand"))
            assertFalse(Remnants.familyGravel(Identifier.fromNamespaceAndPath("realistic_worldgen", path), ColoredFallingBlock.class));
    }

    private static Plan search(Ground g) {
        var found = new ArrayList<Plan>();
        assertEquals(locate(g, candidate(SEED, -20, 20), found::add), !found.isEmpty());
        assertTrue(found.size() <= 1);
        return found.isEmpty() ? null : found.getFirst();
    }

    @Test void surfaceFrameTurnsWithTheBarAndKeepsAllSediment() {
        assertFalse(BANK.dry());
        assertFalse(BANK.natural());
        assertFalse(BANK.gravel());
        assertFalse(BED.wet());
        for (int[] v : new int[][]{{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
            int dx = v[0], dz = v[1];
            Ground g = (x, z) -> (x - 7) * dx + (z - 7) * dz > 0 ? BED : BANK;
            Plan p = search(g);
            assertNotNull(p);
            assertEquals(SILTED_LANDING, p.kind);
            assertTrue(p.parts.size() == 4 || p.parts.size() == 5);
            assertEquals(1, p.parts.stream().filter(a -> a.y() == 66 && a.piece() == LOG).count());
            assertTrue(p.parts.contains(new Part(p.site.x, 65, p.site.z, dx == 0 ? BEAM_X : BEAM_Z)));
            for (Part a : p.parts) {
                assertSame(BANK, g.sample(a.x(), a.z()));
                assertTrue(a.y() == 65 || a.y() == 66);
            }
            assertEquals(p.parts, search(g).parts);
        }
    }

    @Test void mixedEndsRiseTogetherAndOtherSitesCannotUseTheProtectedCentre() {
        Ground mixed = (x, z) -> z > 7 ? WATER : x == 7 ? BANK : x < 7 ? SAND : GRAVEL;
        // Limit the ordinary gravel to the right end of a single possible crossbeam.
        Ground g = (x, z) -> x < 6 || x > 8 ? BLOCKED : mixed.sample(x, z);
        var p = search(g);
        assertNotNull(p);
        assertEquals(SILTED_LANDING, p.kind);
        assertEquals(7, p.site.x);
        assertTrue(p.parts.stream().allMatch(a -> a.y() > 64));
        for (var k : Kind.values()) {
            if (k == SILTED_LANDING) continue;
            var site = new Site(g, 7, 7);
            var trial = new Plan(site, k);
            var rng = new SplittableRandom(73);
            boolean fits = switch (k) {
                case DROWNED_STEPS, OLD_DAM, SPRING_LIP -> Shore.plan(k, site, trial, rng);
                default -> Land.plan(k, site, trial, rng);
            };
            assertFalse(fits, k.name());
            assertTrue(trial.parts.isEmpty());
        }
    }

    @Test void previousWinnersKeepTheirDrawsAndARejectedFrameLeavesNoSecondRoll() {
        for (long seed = 0; seed < 32; seed++) {
            var a = new SplittableRandom(seed);
            var b = new SplittableRandom(seed);
            Ground original = (x, z) -> z > 7 ? WATER : x < 8 ? BLOCKED : GRAVEL;
            Ground combo = (x, z) -> z > 7 ? WATER : x < 8 ? BANK : GRAVEL;
            var before = new ArrayList<Plan>();
            var after = new ArrayList<Plan>();
            assertTrue(locate(original, a, before::add));
            assertTrue(locate(combo, b, after::add));
            assertEquals(before.getFirst().parts, after.getFirst().parts);
            assertTrue(after.getFirst().parts.stream().anyMatch(part -> part.y() == 64));
            assertEquals(a.nextLong(), b.nextLong());
        }
        var seen = new ArrayList<Integer>();
        assertFalse(locate((x, z) -> z > 7 ? BED : BANK, candidate(SEED, -20, 20), p -> {
            seen.add(p.site.x);
            return false;
        }));
        assertEquals(8, seen.size());
        assertEquals(8, seen.stream().distinct().count());
    }

    @Test void finalCentreInOriginalSearchOrderIsStillEligible() {
        var order = candidate(SEED, -20, 20);
        int last = (order.nextInt(64) + 63 * (order.nextInt(32) * 2 + 1)) & 63;
        int cx = 4 + (last & 7), cz = 4 + (last >> 3);
        // Exercise the high bit of the deferred mask, with no other possible centre.
        Plan p = search((x, z) -> {
            assertTrue(x >= 0 && x < 16 && z >= 0 && z < 16);
            if (Math.abs(x - cx) > 1) return BLOCKED;
            if (z == cz + 1) return BED;
            if (z == cz - 1) return GRAVEL;
            if (z == cz) return x == cx ? BANK : SAND;
            return BLOCKED;
        });
        assertNotNull(p);
        assertEquals(cx, p.site.x);
        assertEquals(cz, p.site.z);
        assertEquals(SILTED_LANDING, p.kind);
    }

    @Test void guardsStillRequireADryBarShallowInlandWaterAndARearBank() {
        assertNull(search((x, z) -> z > 7 ? BED : BLOCKED));
        assertNull(search((x, z) -> z > 7 ? WATER : SAND));
        assertNull(search((x, z) -> z > 7 ? new Cell(63, 1, "stone", "ocean", true) : BANK));
        assertNull(search((x, z) -> z > 7 ? new Cell(63, 1, "stone", "hot_springs", true) : BANK));
        assertNull(search((x, z) -> z > 7 ? new Cell(61, 1, "stone", "river", true) : BANK));
        assertNull(search((x, z) -> z == 7 ? BANK : BED));
        assertNull(search((x, z) -> x == 7 && z == 8 ? BED : BANK));
        assertNull(search((x, z) -> z > 7 ? BED : x == 7 ? BANK : BLOCKED));
    }
}
