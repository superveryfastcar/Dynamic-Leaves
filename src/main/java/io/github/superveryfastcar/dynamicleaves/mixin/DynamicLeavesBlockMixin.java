package io.github.superveryfastcar.dynamicleaves.mixin;

import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import io.github.superveryfastcar.dynamicleaves.shape.LeafShade;
import io.github.superveryfastcar.dynamicleaves.world.LeafDistanceSync;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Dynamic Leaves' patches into Dynamic Trees' leaf block. The first (since
 * 0.8.1), described here: players' games hear about every change of a
 * shedding leaf block's distance from its branch. The second (since 0.9.0)
 * is about the game's soft shadows and is described at its method,
 * {@code dynamicleaves$smallLeavesLetLightBy}.
 *
 * <h2>Why</h2>
 * The look of a leaf spot in autumn and spring depends on its distance from
 * the branch: the spots farthest out go bare first and leaf last
 * ({@code LeafLook}, and the walker on the server, {@code LeafWalker}). Dynamic
 * Trees keeps that distance in the leaf block itself and works it out anew
 * in {@code DynamicLeavesBlock.updateHydro} whenever a crown changes. It
 * writes the new distance without telling the players, because to Dynamic
 * Trees a leaf looks the same at every distance. So a player's game could
 * keep an old distance for months, and when autumn came draw a leaf the
 * server still keeps as bare already, or one the server has made bare as
 * still leafy (and the same the other way round in spring).
 *
 * <h2>What it does</h2>
 * Right after {@code updateHydro} has written the new distance, the change
 * is passed on to the players who see that chunk
 * ({@link LeafDistanceSync#distanceChanged}): the same call the game uses
 * for every block change it sends, and the one the walker's quiet writes
 * use. The game gathers such changes per section and sends them once per
 * tick, and not at all if nobody sees the chunk. Only leaf kinds that go
 * bare are passed on, never during world generation, and only on the
 * server's own thread.
 *
 * <h2>If Dynamic Trees changes</h2>
 * {@code require = 0}: if a later Dynamic Trees no longer has this call, the
 * patch is left out and everything works as before 0.8.1 (a few leaves may
 * then be drawn one stage off). {@link DynamicLeavesMixinPlugin} says so in
 * the log once at start, for either patch.
 */
@Mixin(DynamicLeavesBlock.class)
public abstract class DynamicLeavesBlockMixin {

    /**
     * Passes the distance Dynamic Trees has just written on to the players.
     *
     * @param level    the world, as Dynamic Trees was handed it
     * @param pos      the leaf block's place
     * @param state    the leaf block as it was before (unused)
     * @param worldgen true while the world is being generated: nothing is
     *                 passed on then
     * @param info     the patch's callback (unused)
     */
    @Inject(method = "updateHydro",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;"
                            + "Lnet/minecraft/world/level/block/state/BlockState;I)Z",
                    shift = At.Shift.AFTER),
            require = 0)
    private void dynamicleaves$tellPlayers(LevelAccessor level, BlockPos pos, BlockState state, boolean worldgen,
                                           CallbackInfoReturnable<Integer> info) {
        LeafDistanceSync.distanceChanged((Block) (Object) this, level, pos, worldgen);
    }

    /**
     * A leaf block that is drawn smaller than a whole block lets light by
     * for the game's soft shadows (since 0.9.0, see {@link LeafShade}):
     * 1.0, as for any block that does not fill its place, instead of
     * Dynamic Trees' 0.2 for every leaf block.
     *
     * <p>Only the drawing of the landscape asks this. On a server without
     * a screen {@link LeafShade} has no rule and nothing changes.
     * {@code require = 0}: without the patch small leaves are drawn with
     * thin dark lines on the blocks around them, as before.</p>
     *
     * @param state the leaf block
     * @param level the blocks around it
     * @param pos   where it stands
     * @param info  the patch's callback: given 1.0 for a smaller leaf
     */
    @Inject(method = "getShadeBrightness", at = @At("HEAD"), cancellable = true, require = 0)
    private void dynamicleaves$smallLeavesLetLightBy(BlockState state, BlockGetter level, BlockPos pos,
                                                     CallbackInfoReturnable<Float> info) {
        if (LeafShade.letsLightBy(state, level, pos)) {
            info.setReturnValue(1.0F);
        }
    }
}
