package io.github.superveryfastcar.dynamicleaves.mixin;

import io.github.superveryfastcar.dynamicleaves.block.BareLeavesBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bare blocks hold nobody up, whatever other mods do to leaves (since
 * 0.8.4; bug FP-2 of the 0.7.1 playtest: "Sparrow is floating mid air. When
 * hit, starts acting normally again").
 *
 * <h2>Why</h2>
 * A bare block is a few twigs that let everything through
 * ({@link BareLeavesBlock#getCollisionShape} is empty). For Dynamic Trees'
 * sake it is still a leaf block to the game: it extends Dynamic Trees' leaf
 * block, which extends the game's {@code LeavesBlock}. Fowl Play patches
 * the game's collision shapes so that birds can stand on top of leaves: for
 * a bird that is not flying, above any {@code LeavesBlock}, it answers with
 * a floor 0.75 blocks high (a full block for ducks and other birds that do
 * not perch), and the block's own answer is never asked. Its birds and the
 * game's chickens and parrots count. So when the walker made a crown bare,
 * a bird perched on it kept standing on nothing that can be seen, until
 * something made it fly.
 *
 * <h2>What it does</h2>
 * For a bare block, the game's method answers at once with the bare block's
 * own shape (none), before Fowl Play's patch is asked. A bird perched where
 * the leaves go bare falls, and Fowl Play's birds take off once they have
 * fallen more than a block, as from any perch that went away. Every other
 * block goes on as before, leaves included, so birds still perch on leafy
 * crowns.
 *
 * <h2>How it comes before Fowl Play's patch</h2>
 * Both patches sit at the start of the method, and the one that answers
 * first wins. Mixin puts such patches in the order it applies them, and it
 * applies the patches of lower priority first: Fowl Play's has 500, this
 * one 400. (Changing what the method returns, at its end, would not do:
 * Mixin finds the places of all patches before it puts any in, so Fowl
 * Play's early return is not one of them; tried and seen in the patched
 * class.) The game test {@code birdsFallThroughBareBlocks} runs with Fowl
 * Play loaded ({@code -Pdynamicleaves.withFowlPlay=true}, also in the
 * GitHub checks), so a Fowl Play that changed its priority would show
 * there.
 *
 * <h2>Cost</h2>
 * The method is asked for every block an entity moves near, many times a
 * tick. For every block but a bare one, this patch costs one type check and
 * the small object Mixin hands to every patch of this kind (Fowl Play's
 * makes one too).
 */
@Mixin(value = BlockBehaviour.BlockStateBase.class, priority = 400)
public abstract class BlockStateBaseMixin {

    /**
     * The block of this state (the game's own method).
     *
     * @return the block
     */
    @Shadow
    public abstract Block getBlock();

    /**
     * This state as a {@link BlockState} (the game's own method).
     *
     * @return this state
     */
    @Shadow
    protected abstract BlockState asState();

    /**
     * Answers for a bare block with the bare block's own collision shape
     * (none), so that no later patch can give it another.
     *
     * @param level   where the block is, as the method was handed it
     * @param pos     the block's place
     * @param context who asks, as the method was handed it
     * @param info    the patch's callback: answered for a bare block, left
     *                alone for every other block
     */
    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void dynamicleaves$bareBlocksHoldNobody(BlockGetter level, BlockPos pos, CollisionContext context,
                                                   CallbackInfoReturnable<VoxelShape> info) {
        if (getBlock() instanceof BareLeavesBlock bare) {
            info.setReturnValue(bare.getCollisionShape(asState(), level, pos, context));
        }
    }
}
