# Cheesefries' Ruins

Small traces of a past landscape for Minecraft Java 26.4.1. A missing stair under the water might be stonework. Another flight of steps might just be basalt.

Install the [Ruins jar](https://github.com/ryanhassell/cheesefries-ruins/releases/latest) alongside Fabric API on a Fabric world host. Use Java 25, Fabric Loader 0.20.1 or later and Fabric API 0.170.0+26.4.1 or later for this Minecraft version. A single-player client is its own world host. On a dedicated server, joining players do not need Ruins. The other Cheesefries mods are optional.

### Changes in 0.1.4

Drowned Steps can shift along a bank to keep a frozen pool sealed. The survey checks the ice on either side of a proposed step so the pool can thaw without spilling. This affects new placements only.

### Changes in 0.1.3

Drowned Steps leave banks alone where a cut would detach vines or glow lichen. Silted Landings avoid placing posts against cacti. All eight sites now check for unstable footing such as loose gravel above a gap. These checks affect new placements only.

### Changes in 0.1.2

Small ruins now skip unstable foundations, including gravel hanging over air and leaves that may decay. This applies to new placements only. The eight sites still use vanilla blocks and work without the other Cheesefries mods.

### Changes in 0.1.1

Drowned Steps can now move to a safer spot along a bank when cutting a slab into the corner of an upper pool would cause a spill. The lower step stays waterlogged. This affects new terrain only.

### What to look for

| Site | Setting | Detail |
| --- | --- | --- |
| Drowned steps | Shallow wooded bank | A waterlogged tread below the surface and one or two worn stones above it |
| Silted landing | Gravel bar | Timber ends and a half-buried beam aligned with the bank |
| Spring lip | Mineral rim of a hot spring | Two low slabs among the deposits |
| Old dam | Soft bank beside a quiet channel | A sapling growing between fallen timbers |
| False stair | Broken basalt slope | Stepped rock with a split crest |
| Old sheepfold | Pasture against a raised outcrop | A low arc interrupted by grass |
| Kiln scar | Exposed clay or terracotta bank | A few bricks and a blackened hollow |
| Broken ring | Limestone or calcite hollow | A short crescent slumped on one side |

The underlying terrain determines what is possible. A plain vanilla Overworld will rarely offer a surface basalt outcrop or a thermal pool with a calcite rim. Cheesefries planetary geology supplies more of these habitats.

### How generation works

On average one chunk in 36 gets a site survey. The survey can reject all of its locations. It accepts at most one small cluster, staying inside the chunk and checking the support and clearance of each piece before writing anything. Chunks with structure starts or references are skipped. Decoration uses a separate random stream and leaves the river channel open.

Only newly generated Overworld terrain gets a survey. No changes are applied when you load existing chunks. There are no new blocks, items, entities, map pins, loot tables or persistent save data. Removing the mod leaves the existing pieces in place. If other terrain mods supplied the rock, keep those mods installed as usual.

### Development

Run `./gradlew build stockGameTest` with JDK 25. The tests cover orientation, terrain checks, placement and waterlogged slabs. Game tests run in a disposable world. Use `gradlew.bat` on Windows.
