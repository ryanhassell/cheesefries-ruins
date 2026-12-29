package org.cheesefries.ruins;

import java.util.HashSet;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static org.cheesefries.ruins.Survey.*;
import static org.cheesefries.ruins.Survey.Kind.*;
import static org.cheesefries.ruins.Survey.Piece.*;
import static org.junit.jupiter.api.Assertions.*;

class ShoreTests {
    private static final Cell LAKE = new Cell(63, 1, "sand", "river", true);
    private static final Cell FOREST = new Cell(64, 0, "grass_block", "forest", true);
    private static final Cell BAR = new Cell(64, 0, "gravel", "river", true);
    private static final Cell RIM = new Cell(64, 0, "travertine", "plains", true);
    private static final Cell SPRING = new Cell(62, 2, "calcite", "hot_springs", true);
    private static final Cell MUD_BANK = new Cell(64, 0, "mud", "river", true);
    private static final List<Kind> KINDS = List.of(DROWNED_STEPS, SILTED_LANDING, SPRING_LIP, OLD_DAM);

    private static Cell bank(Kind kind) {
        return switch (kind) {
            case DROWNED_STEPS -> FOREST;
            case SILTED_LANDING -> BAR;
            case SPRING_LIP -> RIM;
            case OLD_DAM -> MUD_BANK;
            default -> throw new AssertionError(kind);
        };
    }

    private static Ground shore(Cell land, Cell water) {
        return (x, z) -> z > 0 ? water : land;
    }

    private static List<Part> place(Kind kind, Ground ground, long seed) {
        Plan p = new Plan(new Site(ground, 0, 0), kind);
        assertTrue(Shore.plan(kind, p.site, p, new SplittableRandom(seed)), kind.name());
        return p.parts;
    }

    private static void reject(Kind kind, Ground ground) {
        Plan p = new Plan(new Site(ground, 0, 0), kind);
        assertFalse(Shore.plan(kind, p.site, p, new SplittableRandom(152)), kind.name());
        assertTrue(p.parts.isEmpty(), "Rejected site retained a partial plan");
    }

    @Test void allFacingsFollowWaterAndRotateTimbers() {
        for (int[] normal : new int[][]{{0, 1}, {-1, 0}, {0, -1}, {1, 0}}) {
            int dx = normal[0], dz = normal[1];
            for (Kind kind : KINDS) {
                Cell water = kind == SPRING_LIP ? SPRING : LAKE;
                Ground coast = (x, z) -> x * dx + z * dz > 0 ? water : bank(kind);
                List<Part> parts = place(kind, coast, 847);
                List<Part> wet = parts.stream().filter(a -> coast.sample(a.x(), a.z()).wet()).toList();
                if (kind == DROWNED_STEPS) {
                    assertEquals(List.of(new Part(dx, 64, dz, WORN_SLAB)), wet);
                    assertTrue(parts.stream().anyMatch(a -> a.x() == -dx && a.z() == -dz && a.y() == 65));
                } else {
                    assertTrue(wet.isEmpty(), kind.name());
                }
                if (kind == SILTED_LANDING) {
                    assertTrue(parts.contains(new Part(0, 64, 0, dx == 0 ? BEAM_X : BEAM_Z)));
                    assertEquals(2, parts.stream().filter(a -> a.piece() == LOG && a.y() == 64).count());
                }
                if (kind == OLD_DAM) {
                    assertTrue(parts.contains(new Part(0, 64, 0, MUD)));
                    assertTrue(parts.contains(new Part(0, 65, 0, SAPLING)));
                }
                if (kind == SPRING_LIP) {
                    assertTrue(parts.contains(new Part(0, 65, 0, SLAB)));
                    assertTrue(parts.stream().anyMatch(a -> a.piece() == WORN_SLAB && a.y() == 65));
                }
            }
        }
    }

    @Test void repeatableSmallPlansHaveSeveralSurvivingShapes() {
        for (Kind kind : KINDS) {
            Ground g = shore(bank(kind), kind == SPRING_LIP ? SPRING : LAKE);
            var variants = new HashSet<HashSet<Part>>();
            for (int seed = 0; seed < 64; seed++) {
                List<Part> parts = place(kind, g, seed);
                assertEquals(parts, place(kind, g, seed));
                assertTrue(parts.size() >= 2 && parts.size() <= 5);
                var occupied = new HashSet<List<Integer>>();
                for (Part a : parts) {
                    assertTrue(occupied.add(List.of(a.x(), a.y(), a.z())));
                    assertTrue(Math.abs(a.x()) <= 2 && Math.abs(a.z()) <= 2);
                    int above = a.y() - g.sample(a.x(), a.z()).y();
                    assertTrue(above == 0 || above == 1);
                }
                variants.add(new HashSet<>(parts));
            }
            assertTrue(variants.size() >= 2, kind.name());
        }
    }

    @Test void highWoodedBankKeepsTheBankFaceAndOnlySubmergesTheFoot() {
        Cell upland = new Cell(65, 0, "dirt", "plains", true);
        Cell tree = new Cell(70, 0, "oak_leaves", "plains", false);
        reject(DROWNED_STEPS, shore(upland, LAKE));
        Ground g = (x, z) -> z > 0 ? LAKE : x == 3 && z == -2 ? tree : upland;
        assertEquals(List.of(new Part(0, 64, 1, WORN_SLAB), new Part(0, 65, -1, WORN_SLAB)),
                place(DROWNED_STEPS, g, 42));
    }

    @Test void stepsAvoidSpawnGravelDropOffsAndBlockedApproaches() {
        reject(DROWNED_STEPS, shore(FOREST, new Cell(63, 1, "gravel", "river", true)));
        reject(DROWNED_STEPS, shore(FOREST, new Cell(61, 3, "sand", "river", true)));
        reject(DROWNED_STEPS, (x, z) -> z == 1 ? LAKE : FOREST);
        Cell trunk = new Cell(67, 0, "oak_log", "forest", false);
        reject(DROWNED_STEPS, (x, z) -> z > 0 ? LAKE : z == -1 ? trunk : FOREST);
    }

    @Test void mineralRimsNeedHeatAndTwoAdjacentPoolColumns() {
        Cell calcite = new Cell(64, 0, "calcite", "plains", true);
        Cell magma = new Cell(63, 1, "magma_block", "geothermal_pool", true);
        Ground mixed = (x, z) -> z > 0 ? SPRING : x == 0 ? RIM : calcite;
        assertEquals(2, place(SPRING_LIP, mixed, 2).size());
        assertEquals(2, place(SPRING_LIP, shore(calcite, magma), 2).size());
        reject(SPRING_LIP, shore(RIM, LAKE));
        reject(SPRING_LIP, shore(calcite, LAKE));
        reject(SPRING_LIP, shore(BAR, magma));
        reject(SPRING_LIP, (x, z) -> z > 0 && x == 0 ? SPRING : RIM);
        reject(SPRING_LIP, (x, z) -> z > 0 ? SPRING : x == 0 ? RIM : BAR);
    }

    @Test void landingAndDamRequireTheirOwnDryFootings() {
        reject(SILTED_LANDING, shore(MUD_BANK, LAKE));
        reject(SILTED_LANDING, (x, z) -> z != 0 ? LAKE : BAR);
        reject(SILTED_LANDING, (x, z) -> z > 0 ? LAKE : x == -1 ? FOREST : BAR);
        reject(OLD_DAM, shore(BAR, LAKE));
        reject(OLD_DAM, (x, z) -> z > 0 || x == 1 ? LAKE : MUD_BANK);
        reject(OLD_DAM, (x, z) -> z > 0 ? LAKE : z == -1 ? BAR : MUD_BANK);
    }

    @Test void refuseOceanInletsDrySitesAndCliffs() {
        for (Kind kind : KINDS) {
            Cell b = bank(kind);
            reject(kind, (x, z) -> b);
            reject(kind, shore(b, new Cell(63, 1, "sand", "deep_ocean", true)));
            reject(kind, shore(new Cell(66, 0, b.ground(), b.biome(), true), kind == SPRING_LIP ? SPRING : LAKE));
        }
    }
}
