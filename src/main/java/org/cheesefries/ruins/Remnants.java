package org.cheesefries.ruins;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import static org.cheesefries.ruins.Survey.*;

/** Runs once during feature generation. All reads of terrain and writes stay in this chunk. */
public final class Remnants {
    private Remnants() {}

    public static void place(WorldGenLevel world,ChunkAccess chunk) {
        if(world.getLevel().dimension()!=Level.OVERWORLD || chunk.isUpgrading()
                || !chunk.getPersistedStatus().isBefore(ChunkStatus.FEATURES)) return;
        var pos=chunk.getPos();
        var rand=candidate(world.getSeed(),pos.x(),pos.z());
        if(rand==null || chunk.getAllReferences().values().stream().anyMatch(v->!v.isEmpty())
                || chunk.getAllStarts().values().stream().anyMatch(start->!start.getPieces().isEmpty())) return;
        var terrain=new Terrain(chunk);
        locate(terrain,rand,p->terrain.apply(world,p));
    }

    static boolean tryAt(WorldGenLevel world,ChunkAccess chunk,int x,int z,Kind k,long seed) {
        Terrain t=new Terrain(chunk);
        int a=x-t.ox,b=z-t.oz;
        if(a<4||a>11||b<4||b>11)return false;
        Site s=new Site(t,a,b);
        Plan p=new Plan(s,k);
        var r=new SplittableRandom(seed);
        boolean fits=switch(k) {
            case DROWNED_STEPS, SILTED_LANDING, SPRING_LIP, OLD_DAM -> Shore.plan(k,s,p,r);
            default -> Land.plan(k,s,p,r);
        };
        return fits && t.apply(world,p);
    }

    private static String id(Identifier key) {
        return switch(key.getNamespace()) {
            case "minecraft","realistic_worldgen" -> key.getPath();
            default -> "";
        };
    }
    // Worldgen's ordinary falling sediment only. Neither the pannable tag nor a
    // name suffix identifies a safe bank (diamond gravel, for example, is brushable).
    static boolean familyGravel(Identifier key, Class<? extends Block> type) {
        return type==ColoredFallingBlock.class && key.getNamespace().equals("realistic_worldgen")
                && switch(key.getPath()) {
            case "granite_gravel","diorite_gravel","andesite_gravel","basalt_gravel","tuff_gravel",
                    "deepslate_gravel","calcite_gravel","limestone_gravel","marble_gravel","slate_gravel",
                    "shale_gravel","gneiss_gravel","dolerite_gravel","breccia_gravel" -> true;
            default -> false;
        };
    }
    private static final Cell SKIP=new Cell(0,0,"","",false);
    static final class Terrain implements Ground {
        final ChunkAccess chunk;
        final int ox,oz;
        final Cell[] cache=new Cell[256];
        Terrain(ChunkAccess chunk) {
            this.chunk=chunk;
            ox=chunk.getPos().getMinBlockX();
            oz=chunk.getPos().getMinBlockZ();
        }
        BlockPos pos(int x,int y,int z) {return new BlockPos(ox+x,y,oz+z);}
        public Cell sample(int x,int z) {
            if(x<0||x>15||z<0||z>15)return SKIP;
            int i=x+z*16;
            if(cache[i]==null)cache[i]=read(x,z);
            return cache[i];
        }
        private Cell read(int x,int z) {
            // TERRAIN primes the final heightmaps. Decoration updates those maps,
            // while the WG copy still describes the bank before pools and rims.
            int y=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z);
            if(y<chunk.getMinY()+2||y>chunk.getMaxY()-5)return SKIP;
            BlockPos base=pos(x,y,z);
            BlockState state=chunk.getBlockState(base);
            var blockKey=BuiltInRegistries.BLOCK.getKey(state.getBlock());
            String name=id(blockKey);
            int depth=0;
            BlockState cover=chunk.getBlockState(base.above());
            while(cover.is(Blocks.WATER) && cover.getFluidState().isSource()){
                if(++depth>3)return SKIP;
                cover=chunk.getBlockState(base.above(depth+1));
            }
            String biome=chunk.getBiome(base.getX(),y,base.getZ())
                    .unwrapKey().map(key->key.identifier().getPath()).orElse("");
            if(depth>0 && state.is(Blocks.MAGMA_BLOCK))biome="geothermal_pool";
            var c=new Cell(y,depth,name,biome,true);
            boolean allowed=c.natural() || (depth>0 && (state.is(Blocks.MAGMA_BLOCK)||name.equals("cinnabar")));
            if(cover.isAir() && !state.hasBlockEntity() && state.getFluidState().isEmpty()) {
                if(allowed)return c;
                if(familyGravel(blockKey,state.getBlock().getClass()))return new Cell(y,depth,name,biome,true,true);
            }
            return new Cell(y,depth,name,biome,false);
        }
        private BlockState material(Plan p,Part part) {
            Site s=p.site;
            Cell c=s.at(0,0);
            boolean cold=c.biome().contains("taiga")||c.biome().contains("snow")||c.biome().contains("grove");
            Block log=cold?Blocks.SPRUCE_LOG:Blocks.DARK_OAK_LOG;
            if(p.kind==Kind.BROKEN_RING && part.piece()==Piece.STONE) {
                int x=s.wx(0,1),z=s.wz(0,1);
                return chunk.getBlockState(pos(x,sample(x,z).y(),z));
            }
            boolean pale=p.kind==Kind.SPRING_LIP;
            boolean sandy=c.ground().endsWith("sand")||c.ground().equals("sandstone");
            Block block=switch(part.piece()){
                case STONE -> sandy ? Blocks.SANDSTONE : Blocks.ANDESITE;
                case WEATHERED -> sandy ? Blocks.CUT_SANDSTONE : Blocks.MOSSY_COBBLESTONE;
                case SLAB -> pale||sandy ? Blocks.CUT_SANDSTONE_SLAB : Blocks.ANDESITE_SLAB;
                case WORN_SLAB -> pale||sandy ? Blocks.SANDSTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB;
                case BASALT -> Blocks.BASALT;
                case BRICK -> Blocks.BRICKS;
                case BRICK_SLAB -> Blocks.BRICK_SLAB;
                case TUFF -> Blocks.TUFF;
                case CHAR -> Blocks.BLACKSTONE;
                case SAPLING -> cold?Blocks.SPRUCE_SAPLING:Blocks.OAK_SAPLING;
                case MUD -> Blocks.MUD;
                case CALCITE -> Blocks.CALCITE;
                case LOG,BEAM_X,BEAM_Z -> log;
                case MOSS -> Blocks.MOSS_BLOCK;
                case WALL -> Blocks.MOSSY_COBBLESTONE_WALL;
                case ROOTS -> Blocks.MANGROVE_ROOTS;
                case PEBBLE -> Blocks.STONE_BUTTON;
            };
            BlockState result=block.defaultBlockState();
            if(part.piece()==Piece.BEAM_X||part.piece()==Piece.BEAM_Z)
                result=result.setValue(BlockStateProperties.AXIS,part.piece()==Piece.BEAM_X?Direction.Axis.X:Direction.Axis.Z);
            return result;
        }
        // Loose sediment has a sturdy top even over a void. Follow the stack to
        // the first block that can stop it, using the same test as its gravity tick.
        private boolean unstableBase(BlockPos pos,BlockState state,boolean raised) {
            while(state.getBlock() instanceof FallingBlock) {
                if(pos.getY()<=chunk.getMinY())return true;
                pos=pos.below();
                state=chunk.getBlockState(pos);
                if(FallingBlock.isFree(state))return true;
                if(raised && (state.hasBlockEntity() || !state.getFluidState().isEmpty()
                        || !state.isFaceSturdy(chunk,pos,Direction.UP)))return true;
                // Gravel can rest on leaves until their decay tick removes the support.
                if(state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)
                        && state.getValue(LeavesBlock.DISTANCE)==LeavesBlock.DECAY_DISTANCE)return true;
            }
            // Thaw or a crack spreading from nearby brittle ice can remove this footing.
            // Packed and blue ice are stable blocks outside the IceBlock family.
            return state.getBlock() instanceof IceBlock;
        }
        boolean apply(WorldGenLevel world,Plan plan) {
            if(plan.parts.size()<2||plan.parts.size()>12)return false;
            boolean raised=plan.kind==Kind.SILTED_LANDING && plan.site.at(0,0).familyGravel();
            var edits=new LinkedHashMap<BlockPos,BlockState>();
            plan.parts.sort(Comparator.comparingInt(Part::y));
            for(Part part:plan.parts) {
                int x=part.x(),z=part.z(),y=part.y();
                if(x<1||x>14||z<1||z>14)return false;
                var c=sample(x,z);
                if(raised) {
                    // Air only, across the whole frame. Never excavate a mixed bar or enter its water.
                    if(!c.bar(true) || y<=c.y() || y>c.y()+2)return false;
                } else if(!c.clear()||!c.natural()||y<c.y()||y>c.y()+3)return false;
                var at=pos(x,y,z);
                var old=chunk.getBlockState(at);
                var target=material(plan,part);
                if(old.hasBlockEntity() || !world.ensureCanWrite(at))return false;
                if(c.wet()) {
                    if(plan.kind!=Kind.DROWNED_STEPS || c.gravel() || c.depth()!=1 || !old.is(Blocks.WATER)
                            || !target.hasProperty(BlockStateProperties.WATERLOGGED))return false;
                    target=target.setValue(BlockStateProperties.WATERLOGGED,true);
                } else if(y>c.y() && !old.isAir())return false;
                // A piling beside a cactus would break it on the next neighbor update.
                if(!old.isSolid() && target.isSolid()) {
                    for(Direction d:Direction.Plane.HORIZONTAL)
                        if(chunk.getBlockState(at.relative(d)).is(Blocks.CACTUS))return false;
                }
                // A log filling the lower end can plug a drop and divert upper water across the sapling.
                if(plan.kind==Kind.OLD_DAM && old.isAir() && y==plan.site.at(0,0).y()) {
                    var above=at.above();
                    for(Direction d:Direction.Plane.HORIZONTAL) {
                        var from=above.relative(d);
                        var high=chunk.getBlockState(from);
                        if(high.getBlock() instanceof IceBlock ice && ice.meltsInto().is(Blocks.WATER))return false;
                        if(high.getFluidState().is(FluidTags.WATER)
                                && !Block.isFaceFull(high.getCollisionShape(chunk,from),d.getOpposite()))return false;
                    }
                }
                // Two adjacent sources can waterlog a slab cut into a higher pool's rim
                // and spill onto the dry tread. Leave the seal intact and try the next site.
                if(plan.kind==Kind.DROWNED_STEPS && y==c.y() && target.getBlock() instanceof SlabBlock) {
                    int sources=0;
                    for(Direction d:Direction.Plane.HORIZONTAL) {
                        var neighbor=chunk.getBlockState(at.relative(d));
                        // Decoration can freeze the upper pool before this survey. Ordinary ice thaws to a source.
                        if((neighbor.is(Blocks.ICE) || neighbor.getFluidState().isSourceOfType(Fluids.WATER))
                                && ++sources==2)return false;
                        // A bottom slab loses the vertical face a vine or lichen grows on.
                        if((neighbor.is(Blocks.VINE) || neighbor.is(Blocks.GLOW_LICHEN))
                                && MultifaceBlock.hasFace(neighbor,d.getOpposite()))return false;
                    }
                }
                var below=at.below();
                var under=edits.getOrDefault(below,chunk.getBlockState(below));
                if(!under.isFaceSturdy(chunk,below,Direction.UP)
                        && !(under.is(Blocks.MUD)&&part.piece()==Piece.SAPLING))return false;
                if(unstableBase(below,under,raised))return false;
                if(edits.put(at,target)!=null)return false;
            }
            for(var entry:edits.entrySet())world.setBlock(entry.getKey(),entry.getValue(),Block.UPDATE_CLIENTS);
            return true;
        }
    }
}
