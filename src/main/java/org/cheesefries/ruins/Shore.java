package org.cheesefries.ruins;

import java.util.random.RandomGenerator;

import static org.cheesefries.ruins.Survey.*;

/** The origin is the last dry block. Local +Z points out over the water. */
final class Shore {
    private Shore() {}

    static boolean plan(Kind kind, Site s, Plan p, RandomGenerator r) {
        Cell bank = s.at(0, 0);
        boolean raised = kind == Kind.SILTED_LANDING && bank.familyGravel();
        if (!bank.dry(raised) || excluded(bank)) return false;
        if (kind != Kind.SPRING_LIP && bank.thermal()) return false;
        if (kind == Kind.SILTED_LANDING && !raised && !bank.gravel()) return false;
        if (kind == Kind.SPRING_LIP && !crust(bank)) return false;
        if (kind == Kind.OLD_DAM && !soft(bank)) return false;

        int first = r.nextInt(4);
        for (int i = 0; i < 4; i++) {
            s.turn((first + i) & 3);
            Cell pool = s.at(0, 1);
            if (!pool.wet(raised) || excluded(pool)) continue;
            if (kind != Kind.SPRING_LIP && pool.thermal()) continue;
            int surface = pool.y() + pool.depth();
            int rise = bank.y() - surface;
            if (rise < 0 || rise > 1) continue;
            int side = r.nextBoolean() ? 1 : -1;
            boolean fits = switch (kind) {
                case DROWNED_STEPS -> steps(s, p, r, side, surface, rise);
                case SILTED_LANDING -> landing(s, p, r, side, bank.y(), raised);
                case SPRING_LIP -> lip(s, p, r, side, bank.y());
                case OLD_DAM -> dam(s, p, r, side, bank.y());
                default -> false;
            };
            if (fits) return true;
        }
        return false;
    }

    private static boolean excluded(Cell c) {
        String b = c.biome();
        return b.contains("ocean") || b.contains("beach") || b.contains("salt_marsh")
                || b.contains("soda_lake") || b.contains("natron_lake") || b.contains("geyser_basin");
    }

    private static boolean wooded(Site s) {
        String b = s.at(0, 0).biome();
        if (b.contains("forest") || b.contains("taiga") || b.contains("woodland")
                || b.contains("grove") || b.contains("jungle")) return true;
        for (int z = -4; z <= 0; z++)
            for (int x = -4; x <= 4; x++)
                if (s.at(x, z).leafy()) return true;
        return false;
    }

    private static boolean steps(Site s, Plan p, RandomGenerator r, int side, int surface, int rise) {
        Cell foot = s.at(0, 1), open = s.at(0, 2), upper = s.at(0, -1);
        if (foot.depth() != 1 || foot.gravel() || !open.wet() || open.y() + open.depth() != surface)
            return false;
        if (!upper.dry() || upper.y() < surface + rise || upper.y() > surface + 1 || !wooded(s))
            return false;

        // The bed remains in place under a waterlogged half step. On high banks
        // the middle tread has gone, leaving the original bank face exposed.
        p.put(0, surface, 1, Piece.WORN_SLAB);
        if (rise == 0 && r.nextInt(4) != 0) {
            p.put(0, surface, 0, Piece.WEATHERED);
            p.put(0, surface + 1, -1, Piece.SLAB);
        } else {
            p.put(0, surface + 1, -1, Piece.WORN_SLAB);
        }
        Cell edge = s.at(side, -1);
        if (edge.dry() && edge.y() == surface && r.nextBoolean())
            p.put(side, surface, -1, Piece.STONE);
        return true;
    }

    private static boolean landing(Site s, Plan p, RandomGenerator r, int side, int y, boolean raised) {
        Cell left = s.at(-1, 0), right = s.at(1, 0), back = s.at(0, -1);
        if (!left.bar(raised) || !right.bar(raised) || left.y() != y || right.y() != y
                || !back.dry(raised) || Math.abs(back.y() - y) > 1)
            return false;
        if (!s.at(1, 1).wet(raised) && !s.at(-1, 1).wet(raised)) return false;

        // Keep the entire frame above a family bar, including any ordinary sand or gravel ends.
        int beam = raised ? y + 1 : y;
        p.put(-side, beam, 0, Piece.LOG);
        p.put(0, beam, 0, Piece.BEAM_X);
        p.put(side, beam, 0, Piece.LOG);
        p.put(side, beam + 1, 0, Piece.LOG);
        Cell end = s.at(-side, -1);
        if (end.bar(raised) && end.y() == y && r.nextBoolean())
            p.put(-side, beam, -1, Piece.BEAM_Z);
        return true;
    }

    private static boolean crust(Cell c) {
        return c.ground().equals("travertine") || c.ground().equals("calcite");
    }

    private static boolean lip(Site s, Plan p, RandomGenerator r, int side, int y) {
        // A cold travertine terrace can have the same rim. Require a hot spring
        // biome or the adapter's magma-backed pool marker on the water itself.
        Cell pool = s.at(0, 1);
        if (!s.at(0, 0).biome().contains("hot_spring") && !pool.biome().contains("hot_spring")
                && !pool.biome().equals("geothermal_pool"))
            return false;
        for (int i = 0; i < 2; i++) {
            int x = i == 0 ? side : -side;
            Cell next = s.at(x, 0), adjacent = s.at(x, 1);
            if (next.dry() && crust(next) && next.y() == y && adjacent.wet()
                    && adjacent.y() + adjacent.depth() == pool.y() + pool.depth()) {
                // Leave the containment wall whole. Only the upper halves
                // of the two coping stones show above the existing crust.
                p.put(0, y + 1, 0, Piece.SLAB);
                p.put(x, y + 1, 0, Piece.WORN_SLAB);
                Cell end = s.at(x * 2, 0);
                if (end.dry() && end.ground().equals("travertine") && end.y() == y && r.nextBoolean())
                    p.put(x * 2, y, 0, Piece.CALCITE);
                return true;
            }
        }
        return false;
    }

    private static boolean soft(Cell c) {
        return c.soil() || c.ground().equals("clay");
    }

    private static boolean dam(Site s, Plan p, RandomGenerator r, int side, int y) {
        Cell back = s.at(0, -1);
        if (!back.dry() || !soft(back) || Math.abs(back.y() - y) > 1) return false;
        for (int x = -1; x <= 1; x += 2) {
            Cell end = s.at(x, 0);
            if (!end.dry() || !(soft(end) || end.gravel()) || Math.abs(end.y() - y) > 1) return false;
        }

        // The surviving snag lies entirely on dry ground. The lower timber
        // is half buried, with new growth rooted between the two ends.
        if (s.at(side, 0).y() > s.at(-side, 0).y()) side = -side;
        p.put(0, y, 0, Piece.MUD);
        p.put(0, y + 1, 0, Piece.SAPLING);
        p.put(side, s.at(side, 0).y() + 1, 0, Piece.BEAM_X);
        p.put(-side, s.at(-side, 0).y(), 0, Piece.BEAM_X);
        Cell snag = s.at(side, -1);
        if (snag.dry() && soft(snag) && snag.y() == y && r.nextBoolean())
            p.put(side, y + 1, -1, Piece.BEAM_Z);
        else
            p.put(0, back.y(), -1, Piece.MUD);
        return true;
    }
}
