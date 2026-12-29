package org.cheesefries.ruins.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import org.cheesefries.ruins.Remnants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkStatusTasks.class)
abstract class Decorate {
    @WrapOperation(method="generateFeatures", at=@At(value="INVOKE",
        target="Lnet/minecraft/world/level/chunk/ChunkGenerator;applyBiomeDecoration(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V"))
    private static void ruins$afterDecoration(ChunkGenerator generator, WorldGenLevel level, ChunkAccess chunk,
                                               StructureManager structures, Operation<Void> original) {
        original.call(generator,level,chunk,structures);
        Remnants.place(level,chunk);
    }
}
