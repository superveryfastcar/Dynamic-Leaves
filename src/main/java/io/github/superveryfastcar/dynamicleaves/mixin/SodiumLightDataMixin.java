package io.github.superveryfastcar.dynamicleaves.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.superveryfastcar.dynamicleaves.shape.LeafShade;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The same patch as {@link ModelBlockRendererMixin}, for a game that
 * draws with Sodium (since 0.9.0, only in a game with a screen): the faces
 * of a smaller box of leaves take the same soft shadows as the faces of a
 * whole leaf block.
 *
 * <h2>Why</h2>
 * Sodium shades a face that lies inside its block by how deep it lies: a
 * mix of "as in the side of the block" and "as at the bottom of a hole one
 * block deep". A box of leaves half a block in size came out clearly
 * darker next to whole leaf blocks than a whole block would. Like the
 * game, Sodium makes an exception for blocks one cannot walk into: it
 * notes that per block when it gathers the light of a chunk
 * ({@code LightDataAccess.compute}, the "full cube" note), and shades
 * their inner faces like faces in the side of the block. Here that note is
 * also set for our leaf blocks ({@link LeafShade#shadedLikeWhole}). Sodium
 * uses the note for nothing but the light of faces.
 *
 * <h2>If Sodium is missing or changes</h2>
 * {@code @Pseudo}: without Sodium the patch does not exist.
 * {@code require = 0}: if a later Sodium gathers its light elsewhere, the
 * patch is left out and Sodium shades the boxes by depth again (a little
 * darker than whole blocks, nothing worse). Written against Sodium 0.8.13
 * for the game 1.21.1.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.model.light.data.LightDataAccess")
public abstract class SodiumLightDataMixin {

    /**
     * Notes "cannot be walked into" for our leaf blocks too, in Sodium's
     * light notes of a block.
     *
     * @param state    the block Sodium gathers the light of
     * @param level    the blocks around it
     * @param pos      where it stands
     * @param original the game's own question
     */
    @WrapOperation(method = "compute",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;isCollisionShapeFullBlock("
                            + "Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"),
            require = 0)
    private boolean dynamicleaves$leafBoxesShadeLikeWholeBlocks(BlockState state, BlockGetter level, BlockPos pos,
                                                                Operation<Boolean> original) {
        return original.call(state, level, pos) || LeafShade.shadedLikeWhole(state);
    }
}
