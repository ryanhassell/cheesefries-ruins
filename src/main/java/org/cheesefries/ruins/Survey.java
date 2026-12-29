package org.cheesefries.ruins;

import java.util.*;
import java.util.random.RandomGenerator;

/** Local, surface-only description. No generator, neighbor loads, or mutable game state. */
final class Survey {
    enum Kind { DROWNED_STEPS, SILTED_LANDING, SPRING_LIP, OLD_DAM, FALSE_STAIR, OLD_SHEEPFOLD, KILN_SCAR, BROKEN_RING }
    enum Piece { STONE, WEATHERED, SLAB, WORN_SLAB, WALL, BASALT, CALCITE, TUFF, BRICK, BRICK_SLAB,
        CHAR, LOG, BEAM_X, BEAM_Z, MUD, SAPLING, ROOTS, MOSS, PEBBLE }
    record Cell(int y, int depth, String ground, String biome, boolean clear, boolean familyGravel) {
        Cell(int y, int depth, String ground, String biome, boolean clear) {
            this(y, depth, ground, biome, clear, false);
        }
        // Only a surface landing can use family sediment as context. Never offer it as natural fill.
        boolean dry() { return dry(false); }
        boolean wet() { return wet(false); }
        boolean dry(boolean raised) { return clear && depth==0 && (raised || !familyGravel); }
        boolean wet(boolean raised) { return clear && depth>0 && (raised || !familyGravel); }
        boolean bar(boolean raised) { return dry(raised) && (familyGravel || gravel() || ground.equals("sand")); }
        boolean soil() { return switch(ground) {
            case "grass_block","dirt","podzol","coarse_dirt","rooted_dirt","mud","moss_block","mycelium" -> true;
            default -> false;
        }; }
        boolean rock() { return switch(ground) {
            case "stone","andesite","granite","diorite","tuff","calcite","deepslate","dripstone_block","sandstone","red_sandstone",
                    "gneiss","shale","marble","slate","schist","rhyolite","travertine","gabbro","quartzite","dolomite",
                    "mudstone","siltstone","chert","phyllite","mica_schist" -> true;
            default -> basalt() || limestone();
        }; }
        boolean gravel() { return ground.equals("gravel"); }
        boolean clay() { return ground.equals("clay") || ground.equals("mud") || ground.equals("terracotta")
                || ground.endsWith("_terracotta") && !ground.contains("glazed"); }
        boolean basalt() { return ground.equals("basalt") || ground.equals("smooth_basalt") || ground.equals("pahoehoe_basalt") || ground.equals("moss_topped_smooth_basalt"); }
        boolean limestone() { return ground.equals("limestone") || ground.equals("moss_topped_limestone") || ground.equals("blackened_limestone") || ground.equals("calcite") || ground.equals("dripstone_block")
                || ground.equals("dolomite") || ground.equals("travertine"); }
        boolean thermal() { return biome.equals("geothermal_pool") || biome.contains("hot_spring") || ground.contains("travertine"); }
        boolean leafy() { return ground.endsWith("_leaves") || ground.endsWith("_log") || ground.equals("mangrove_roots"); }
        boolean natural() { return soil() || rock() || gravel() || clay() || ground.equals("sand") || ground.equals("red_sand"); }
    }
    interface Ground { Cell sample(int x, int z); }
    static final class Site {
        final int x,z;
        final Ground source;
        int facing;
        Site(Ground source,int x,int z) {this.source=source;this.x=x;this.z=z;}
        void turn(int rotation) { facing=rotation & 3; }
        int wx(int a,int b) { return x+switch(facing){case 0->a;case 1->-b;case 2->-a;default->b;}; }
        int wz(int a,int b) { return z+switch(facing){case 0->b;case 1->a;case 2->-b;default->-a;}; }
        Cell at(int a,int b) { return source.sample(wx(a,b),wz(a,b)); }
    }
    record Part(int x,int y,int z,Piece piece) {}
    static final class Plan {
        final Site site;
        final Kind kind;
        final List<Part> parts=new ArrayList<>();
        Plan(Site site,Kind kind) {this.site=site;this.kind=kind;}
        void put(int x,int y,int z,Piece piece) {
            if((site.facing&1)!=0) {
                if(piece==Piece.BEAM_X) piece=Piece.BEAM_Z;
                else if(piece==Piece.BEAM_Z) piece=Piece.BEAM_X;
            }
            parts.add(new Part(site.wx(x,z),y,site.wz(x,z),piece));
        }
    }

    // Only the selected 1 in 36 chunks pays for terrain sampling. Centers stay inside the owner chunk.
    static SplittableRandom candidate(long seed,int cx,int cz) {
        var r = new SplittableRandom(seed ^ 0x19f463ce7b15L ^ cx*0x4f9939f508L ^ cz*0x1ef1565bd5L);
        return r.nextInt(36)==0?r:null;
    }
    static boolean locate(Ground ground, RandomGenerator random, java.util.function.Predicate<Plan> accept) {
        int offset=random.nextInt(64), stride=random.nextInt(32)*2+1;
        long bars=0;
        for (int n=0;n<64;n++) {
            int i=(offset+n*stride)&63;
            Site site=new Site(ground,4+(i&7),4+(i>>3));
            Cell base=site.at(0,0);
            if(base.familyGravel() && base.dry(true)) bars|=1L<<n;
            if(!base.dry()) continue;
            int start=random.nextInt(8);
            for (int j=0;j<8;j++) {
                Kind k=KINDS[(start+j)&7];
                site.turn(0);
                var plan=new Plan(site,k);
                boolean fits=switch(k) {
                    case DROWNED_STEPS, SILTED_LANDING, SPRING_LIP, OLD_DAM -> Shore.plan(k,site,plan,random);
                    default -> Land.plan(k,site,plan,random);
                };
                if(fits && !plan.parts.isEmpty() && accept.test(plan)) return true;
            }
        }
        // Revisit only previously ineligible centres in the same order. Existing winners and
        // their random draws take precedence, even on a mixed bank.
        for(;bars!=0;bars&=bars-1) {
            int i=(offset+Long.numberOfTrailingZeros(bars)*stride)&63;
            Site site=new Site(ground,4+(i&7),4+(i>>3));
            Plan plan=new Plan(site,Kind.SILTED_LANDING);
            if(Shore.plan(plan.kind,site,plan,random) && accept.test(plan)) return true;
        }
        return false;
    }
    private static final Kind[] KINDS=Kind.values();
}
