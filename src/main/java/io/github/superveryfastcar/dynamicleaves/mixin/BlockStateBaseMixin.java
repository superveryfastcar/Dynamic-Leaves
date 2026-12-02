package io.github.superveryfastcar.dynamicleaves.mixin;

import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.superveryfastcar.dynamicleaves.block.BareLeavesBlock;
import io.github.superveryfastcar.dynamicleaves.world.LeafWalker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Dynamic Leaves' two patches into the game's block states (since 0.8.4,
 * both from the 0.7.1 playtest): bare blocks hold nobody up, whatever
 * other mods do to leaves, and the walker hears of every leaf block that
 * is put into the world.
 *
 * <h2>Bare blocks hold nobody up</h2>
 * Bug FP-2: "Sparrow is floating mid air. When hit, starts acting normally
 * again".
 *
 * <h3>Why</h3>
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
 * <h3>What it does</h3>
 * For a bare block, the game's method answers at once with the bare block's
 * own shape (none), before Fowl Play's patch is asked. A bird perched where
 * the leaves go bare falls, and Fowl Play's birds take off once they have
 * fallen more than a block, as from any perch that went away. Every other
 * block goes on as before, leaves included, so birds still perch on leafy
 * crowns.
 *
 * <h3>How it comes before Fowl Play's patch</h3>
 * Fowl Play's patch sits at the start of the method and answers there.
 * This one wraps the whole method (MixinExtras' {@code @WrapMethod}), and
 * MixinExtras puts wrappers around a method only once every mod's other
 * patches are in it. So for a bare block this answer comes before any of
 * them runs, whatever priority or order they have, and a Fowl Play update
 * that changed its own cannot bring the bug back. Between two wrappers of
 * the same method, the one put in last is the outer one, and Mixin puts in
 * the patches of higher priority last: this class has priority 1500, above
 * the 1000 that mods have unless they say otherwise. (Two ways that were
 * tried first: changing what the method returns, at its end, does not do,
 * because Mixin finds the places of all patches before it puts any in, so
 * Fowl Play's early return is not one of them, as seen in the patched
 * class; a patch at the start with a lower priority than Fowl Play's 500
 * works, but only as long as Fowl Play keeps 500.) The game test
 * {@code birdsFallThroughBareBlocks} runs with Fowl Play loaded
 * ({@code -Pdynamicleaves.withFowlPlay=true}, also in the GitHub checks),
 * at the version {@code fowlplay_file} in {@code gradle.properties} names;
 * when the pack takes a newer Fowl Play, that line moves with it and the
 * test shows whether birds still fall.
 *
 * <h3>Cost</h3>
 * The method is asked for every block an entity moves near, many times a
 * tick. For every block but a bare one, this patch costs one type check and
 * the two small objects a wrapper hands on to the method it wraps (a handle
 * on it and the list of its arguments; Fowl Play's patch makes one too).
 *
 * <h2>The walker hears of every new leaf block</h2>
 * Bug DL-7: "a bonemealed acorn (dynamic trees) has invisible leaves in
 * winter. shouldnt have leaves at all!"
 *
 * <h3>Why</h3>
 * Where the leaf calendar wants bare blocks, the walker swaps the leaf
 * blocks it finds at each step of the calendar, and a leaf block that
 * appears beside a bare block is swapped in the next tick
 * ({@link BareLeavesBlock#updateShape}, {@link LeafWalker#noticed}). But
 * a leaf block can appear with no bare block beside it: when a sapling
 * sprouts, Dynamic Trees puts the young tree's first leaf block straight
 * into the world, and so do its commands and some of its tree shapes. Such
 * a leaf block stood until the next step of the calendar, drawn as bare
 * twigs but with the outline of a whole leaf block.
 *
 * <h3>What it does</h3>
 * Whenever a leaf block of Dynamic Trees is put into the world on the
 * server, or changes there (the game calls {@code onPlace} for every block
 * that takes a spot and every change of a block's state, also for the
 * blocks a player's bone meal brings, which NeoForge holds back and places
 * after), the walker is told ({@link LeafWalker#leafPlaced}); if the block
 * is wrong by the leaf calendar, its chunk is looked at first thing in the
 * next tick. The walker leaves out what cannot make a block wrong: a swap
 * within a pair (its own) and a change of a block that keeps its supply
 * number. Nothing else is touched, and for any other block this costs one
 * type check.
 */
@Mixin(value = BlockBehaviour.BlockStateBase.class, priority = 1500)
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
     * Tells the walker of a leaf block of Dynamic Trees (a bare block is one
     * too) that has just been put into the world, or changed, on the server.
     *
     * @param level     the world
     * @param pos       the spot
     * @param oldState  what stood there before (the same block with other
     *                  values when the block only changed)
     * @param moving    whether a piston moved the block there (leaf blocks
     *                  never are)
     * @param info      the patch's callback (unused)
     */
    @Inject(method = "onPlace(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Z)V", at = @At("HEAD"))
    private void dynamicleaves$tellWalker(Level level, BlockPos pos, BlockState oldState, boolean moving, CallbackInfo info) {
        if (getBlock() instanceof DynamicLeavesBlock && level instanceof ServerLevel server) {
            LeafWalker.leafPlaced(server, pos, asState(), oldState);
        }
    }

    /**
     * Answers for a bare block with the bare block's own collision shape
     * (none), before the game's method and every other mod's patch in it
     * are asked; every other block gets their answer.
     *
     * @param level    where the block is, as the method was handed it
     * @param pos      the block's place
     * @param context  who asks, as the method was handed it
     * @param original the game's method with every other patch in it
     * @return the shape that holds entities up
     */
    @WrapMethod(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;")
    private VoxelShape dynamicleaves$bareBlocksHoldNobody(BlockGetter level, BlockPos pos, CollisionContext context,
                                                         Operation<VoxelShape> original) {
        if (getBlock() instanceof BareLeavesBlock bare) {
            return bare.getCollisionShape(asState(), level, pos, context);
        }
        return original.call(level, pos, context);
    }
}
