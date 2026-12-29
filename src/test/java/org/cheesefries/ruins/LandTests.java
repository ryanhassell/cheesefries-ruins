package org.cheesefries.ruins;

import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static org.cheesefries.ruins.Survey.*;
import static org.cheesefries.ruins.Survey.Kind.*;
import static org.cheesefries.ruins.Survey.Piece.*;
import static org.junit.jupiter.api.Assertions.*;

class LandTests {
    private static Cell dry(int y, String ground) {
        return new Cell(y, 0, ground, "plains", true);
    }

    private static Ground slope(int rise, String rock) {
        return (x, z) -> dry(70 + (z < 0 ? 0 : z == 0 ? rise - 1 : rise), rock);
    }

    private static final Ground MEADOW = (x, z) -> x == 0 && z == 1
            ? dry(72, "granite") : dry(x < 0 ? 69 : 70, "grass_block");
    private static final Ground BANK = (x, z) -> dry(z >= 1 ? 71 : 70, "clay");
    private static final Ground HOLLOW = (x, z) -> dry(z > 0 || z == 0 && x > 0 ? 71 : 70, "limestone");

    @Test void basaltTreadsAreWholeColumnsEvenOnAGentleSlope() {
        for (int rise = 1; rise <= 2; rise++) {
            Plan p = plan(FALSE_STAIR, slope(rise, "smooth_basalt"), 0, 45);
            for (int z = -1; z <= 1; z++) assertTrue(p.parts.contains(new Part(0, 72 + z, z, BASALT)));
            assertTrue(p.parts.stream().allMatch(a -> a.piece() == BASALT || a.piece() == TUFF));
            assertTrue(p.parts.stream().anyMatch(a -> a.x() != 0 && a.z() == 1));
        }
        reject(FALSE_STAIR, slope(2, "granite"));
        reject(FALSE_STAIR, slope(4, "basalt"));
        reject(FALSE_STAIR, (x, z) -> dry(70, "basalt"));
    }

    @Test void foldFollowsTheMeadowAndLeavesTheBoulderAndInteriorAlone() {
        Plan p = plan(OLD_SHEEPFOLD, MEADOW, 0, 14);
        assertTrue(p.parts.stream().allMatch(a -> Math.abs(a.x()) == 2 || a.z() == -2));
        assertTrue(p.parts.stream().allMatch(a -> a.y() == MEADOW.sample(a.x(), a.z()).y() + 1));
        reject(OLD_SHEEPFOLD, (x, z) -> dry(70, "grass_block"));
        reject(OLD_SHEEPFOLD, (x, z) -> x == 2 ? dry(61, "grass_block") : MEADOW.sample(x, z));
        reject(OLD_SHEEPFOLD, (x, z) -> x == 0 && z == 1
                ? new Cell(76, 0, "oak_leaves", "forest", false) : MEADOW.sample(x, z));
    }

    @Test void kilnStainsTheBankAndLeavesOneCheek() {
        Ground eroded = (x, z) -> x < 0 ? dry(67, "clay") : BANK.sample(x, z);
        Plan p = plan(KILN_SCAR, eroded, 0, 121);
        assertTrue(p.parts.contains(new Part(0, 70, 0, CHAR)));
        assertTrue(p.parts.contains(new Part(0, 71, 1, CHAR)));
        assertTrue(p.parts.contains(new Part(1, 71, 1, BRICK)));
        assertTrue(p.parts.stream().noneMatch(a -> a.x() < 0));
        reject(KILN_SCAR, (x, z) -> dry(70, "clay"));
        reject(KILN_SCAR, (x, z) -> dry(z > 0 ? 71 : 70, "sandstone"));
        reject(KILN_SCAR, (x, z) -> z < 0 ? new Cell(69, 1, "clay", "river", true) : BANK.sample(x, z));
    }

    @Test void limestoneFollowsAnExistingFissure() {
        Plan p = plan(BROKEN_RING, HOLLOW, 0, 22);
        assertTrue(p.parts.contains(new Part(-1, 71, 0, STONE)));
        assertTrue(p.parts.contains(new Part(1, 72, 0, STONE)));
        assertTrue(p.parts.stream().allMatch(a -> a.piece() == STONE && (a.x() != 0 || a.z() != 0)));
        reject(BROKEN_RING, (x, z) -> dry(70, "limestone"));
        reject(BROKEN_RING, (x, z) -> dry(HOLLOW.sample(x, z).y(), "andesite"));
        reject(BROKEN_RING, (x, z) -> x == 0 && z == 0 ? dry(60, "limestone") : HOLLOW.sample(x, z));
    }

    @Test void plansRotateVaryAndRepeatBySeed() {
        checkTurns(FALSE_STAIR, slope(2, "basalt"));
        checkTurns(OLD_SHEEPFOLD, MEADOW);
        checkTurns(KILN_SCAR, BANK);
        checkTurns(BROKEN_RING, HOLLOW);
    }

    private static void checkTurns(Kind kind, Ground local) {
        for (int turn = 0; turn < 4; turn++) {
            Ground rotated = switch (turn) {
                case 0 -> local;
                case 1 -> (x, z) -> local.sample(z, -x);
                case 2 -> (x, z) -> local.sample(-x, -z);
                default -> (x, z) -> local.sample(-z, x);
            };
            Set<Set<Part>> shapes = new HashSet<>();
            for (int seed = 0; seed < 24; seed++) {
                Plan p = plan(kind, rotated, turn, seed);
                assertEquals(p.parts, plan(kind, rotated, turn, seed).parts);
                shapes.add(Set.copyOf(p.parts));
            }
            assertTrue(shapes.size() > 1, kind.name());
        }
    }

    private static Plan plan(Kind kind, Ground ground, int turn, int seed) {
        Site site = new Site(ground, 0, 0);
        Plan plan = new Plan(site, kind);
        assertTrue(Land.plan(kind, site, plan, new SplittableRandom(seed)), kind.name());
        assertEquals(turn, site.facing, kind.name());
        assertTrue(plan.parts.size() >= 4 && plan.parts.size() <= (kind == FALSE_STAIR ? 7 : 5));
        record Pos(int x, int y, int z) {}
        Set<Pos> occupied = new HashSet<>();
        for (Part a : plan.parts) {
            assertTrue(Math.abs(a.x()) <= 2 && Math.abs(a.z()) <= 2);
            Cell c = ground.sample(a.x(), a.z());
            assertTrue(c.dry());
            assertTrue(occupied.add(new Pos(a.x(), a.y(), a.z())), "duplicate placement");
            assertTrue(a.y() == c.y() || a.y() == c.y() + 1
                    || occupied.contains(new Pos(a.x(), a.y() - 1, a.z())), "unsupported placement");
        }
        return plan;
    }

    private static void reject(Kind kind, Ground ground) {
        Site site = new Site(ground, 0, 0);
        Plan plan = new Plan(site, kind);
        assertFalse(Land.plan(kind, site, plan, new SplittableRandom(7)), kind.name());
        assertTrue(plan.parts.isEmpty(), "rejected site retained writes");
    }
}
