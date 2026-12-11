package io.github.superveryfastcar.dynamicleaves.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.superveryfastcar.dynamicleaves.shape.LeafShade;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Dynamic Leaves' one patch into the game's own drawing of blocks (since
 * 0.9.0, only in a game with a screen): the faces of a smaller box of
 * leaves take the same soft shadows as the faces of a whole leaf block.
 *
 * <h2>Why</h2>
 * For its soft shadows the game looks at the blocks around a face. For a
 * face that lies in the side of its block it looks at the blocks in front
 * of that side. For a face that lies inside its block, even by a pixel, it
 * looks at the blocks beside its own block instead, as if the face lay at
 * the bottom of a hole one block deep: next to a whole leaf block the
 * face of a leaf box turns much darker than the same face of a whole
 * block would. The game makes one exception, for blocks one cannot walk
 * into ({@code isCollisionShapeFullBlock}): their inner faces are shaded
 * like faces in the side of the block. The game's own leaves fall under
 * it. Dynamic Trees' leaves do not, because one can walk into them.
 *
 * <h2>What it does</h2>
 * In {@code calculateShape}, which sorts out where a face lies, the
 * question "can one walk into this block" is also answered with yes for
 * our leaf blocks ({@link LeafShade#shadedLikeWhole}). Nothing else asks
 * through this patch; where one can walk is untouched.
 *
 * <h2>Other renderers, other versions</h2>
 * Sodium draws blocks with its own code and never comes here; it shades a
 * face by how deep it lies in its block, which needs no patch.
 * {@code require = 0}: if the game's code changes, the patch is left out
 * and smaller leaves are shaded darker next to whole ones.
 */
@Mixin(ModelBlockRenderer.class)
public abstract class ModelBlockRendererMixin {

    /**
     * Answers "this block cannot be walked into" for our leaf blocks too,
     * where the game sorts out how a face is shaded.
     *
     * @param state    the block whose face is drawn
     * @param level    the blocks around it
     * @param pos      where it stands
     * @param original the game's own question
     */
    @WrapOperation(method = "calculateShape",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;isCollisionShapeFullBlock("
                            + "Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"),
            require = 0)
    private boolean dynamicleaves$leafBoxesShadeLikeWholeBlocks(BlockState state, BlockGetter level, BlockPos pos,
                                                                Operation<Boolean> original) {
        return original.call(state, level, pos) || LeafShade.shadedLikeWhole(state);
    }
}
