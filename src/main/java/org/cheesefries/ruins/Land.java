package org.cheesefries.ruins;

import java.util.random.RandomGenerator;

import static org.cheesefries.ruins.Survey.*;
import static org.cheesefries.ruins.Survey.Piece.*;

/** Land remnants. Positive local Z points into the bank or toward the back of the arc. */
final class Land {
    private Land() {}

    static boolean plan(Kind kind, Site s, Plan p, RandomGenerator r) {
        if (!s.at(0, 0).dry()) return false;
        int start = r.nextInt(4);
        for (int i = 0; i < 4; i++) {
            s.turn((start + i) & 3);
            // Each builder checks the entire required footprint before its first write.
            boolean fits = switch (kind) {
                case FALSE_STAIR -> falseStair(s, p, r);
                case OLD_SHEEPFOLD -> sheepfold(s, p, r);
                case KILN_SCAR -> kiln(s, p, r);
                case BROKEN_RING -> ring(s, p, r);
                default -> false;
            };
            if (fits) return true;
        }
        return false;
    }

    private static boolean falseStair(Site s, Plan p, RandomGenerator r) {
        Cell foot = s.at(0, -1), mid = s.at(0, 0), head = s.at(0, 1);
        if (!(foot.basalt() || mid.basalt() || head.basalt())) return false;
        int y = foot.y();
        if (!foot.dry() || !head.dry() || mid.y() < y || mid.y() > y + 1
                || head.y() < y + 1 || head.y() > y + 2) return false;
        Cell approach = s.at(0, -2), ridge = s.at(0, 2);
        if (!approach.dry() || approach.y() > y || approach.y() < y - 1
                || !ridge.dry() || ridge.y() < y + 1 || ridge.y() > y + 3) return false;

        int side = r.nextBoolean() ? 1 : -1;
        if (!shoulder(s.at(side, 1), y)) side = -side;
        if (!shoulder(s.at(side, 1), y)) return false;

        // Three apparent treads, each the top of a solid one- or two-block column.
        for (int z = -1; z <= 1; z++) {
            for (int h = s.at(0, z).y() + 1; h <= y + z + 2; h++) p.put(0, h, z, BASALT);
        }
        p.put(side, s.at(side, 1).y() + 1, 1, BASALT);
        int z = r.nextBoolean() ? 0 : -1;
        Cell scree = s.at(-side, z);
        if (scree.dry() && scree.y() >= y - 1 && scree.y() <= y) {
            p.put(-side, scree.y() + 1, z, r.nextBoolean() ? TUFF : BASALT);
        }
        return true;
    }

    private static boolean shoulder(Cell c, int y) {
        return c.dry() && c.y() >= y && c.y() <= y + 2;
    }

    private static boolean sheepfold(Site s, Plan p, RandomGenerator r) {
        Cell meadow = s.at(0, 0), boulder = s.at(0, 1);
        int y = meadow.y();
        if (!meadow.soil() || !boulder.rock() || !boulder.dry()
                || boulder.y() <= y || boulder.y() > y + 3) return false;

        // Two short runs with grass between them. Leave the centre and the rock untouched.
        int side = r.nextBoolean() ? 1 : -1;
        for (int x : new int[]{-1, 1}) {
            if (!pasture(s.at(x * 2, -1), y) || !pasture(s.at(x, -2), y)) return false;
        }
        for (int x : new int[]{-side, side}) {
            p.put(x * 2, s.at(x * 2, -1).y() + 1, -1, x == side ? WEATHERED : WORN_SLAB);
            p.put(x, s.at(x, -2).y() + 1, -2, r.nextBoolean() ? SLAB : WORN_SLAB);
        }
        int x = r.nextBoolean() ? 2 * side : 0;
        int z = x == 0 ? -2 : 0;
        Cell end = s.at(x, z);
        if (pasture(end, y) && r.nextInt(3) != 0) p.put(x, end.y() + 1, z, WORN_SLAB);
        return true;
    }

    private static boolean pasture(Cell c, int y) {
        return c.dry() && c.soil() && Math.abs(c.y() - y) <= 1;
    }

    private static boolean kiln(Site s, Plan p, RandomGenerator r) {
        Cell hearth = s.at(0, 0), bank = s.at(0, 1), mouth = s.at(0, -1);
        int y = hearth.y();
        if (!bank.dry() || !bank.clay() || bank.y() != y + 1
                || !mouth.dry() || mouth.y() > y || mouth.y() < y - 1) return false;
        int side = r.nextBoolean() ? 1 : -1;
        if (!kilnCorner(s, side, y)) side = -side;
        if (!kilnCorner(s, side, y)) return false;

        // Blacken the existing inside corner. The opposite cheek has crumbled away.
        p.put(0, y, 0, CHAR);
        p.put(0, y + 1, 1, CHAR);
        p.put(side, y + 1, 1, BRICK);
        p.put(side, y + 1, 0, r.nextBoolean() ? BRICK : BRICK_SLAB);
        Cell toe = s.at(side, -1);
        if (toe.dry() && toe.y() == y && r.nextBoolean()) p.put(side, y + 1, -1, BRICK_SLAB);
        return true;
    }

    private static boolean kilnCorner(Site s, int x, int y) {
        Cell lip = s.at(x, 1), foot = s.at(x, 0);
        return lip.dry() && lip.clay() && lip.y() == y + 1 && foot.dry() && foot.y() == y;
    }

    private static boolean ring(Site s, Plan p, RandomGenerator r) {
        int y = s.at(0, 0).y();
        Cell back = s.at(0, 1), left = s.at(-1, 0), right = s.at(1, 0);
        if (!back.dry() || !back.limestone() || back.y() != y + 1
                || !left.dry() || !right.dry() || Math.min(left.y(), right.y()) != y
                || Math.max(left.y(), right.y()) != y + 1) return false;
        int low = left.y() == y ? -1 : 1;
        Cell bend = s.at(low, 1), far = s.at(-low, 1);
        if (!bend.dry() || !bend.limestone() || bend.y() != y + 1
                || !far.dry() || far.y() != y + 1) return false;

        // Match the host rock all the way down into the fissure. No cut faces.
        p.put(low, y + 1, 0, STONE);
        p.put(low, y + 2, 1, STONE);
        p.put(0, y + 2, 1, STONE);
        if (r.nextBoolean()) p.put(-low, y + 2, 1, STONE);
        p.put(-low, y + 2, 0, STONE);
        return true;
    }
}
