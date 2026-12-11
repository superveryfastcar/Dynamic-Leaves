package io.github.superveryfastcar.dynamicleaves.shape;

import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Whether a leaf block of Dynamic Trees darkens the faces around it like a
 * whole block, for the game's soft shadows (since 0.9.0).
 *
 * <h2>Why</h2>
 * The game shades the corners of a face by the blocks around it: every
 * block says how much it darkens what lies next to it
 * ({@code getShadeBrightness}: 0.2 for a block that fills its place, 1.0
 * for one that lets light by). A leaf block of Dynamic Trees always
 * answers 0.2. That is right while it is drawn as a whole block. In
 * autumn and spring it is drawn as a smaller box of leaves, and then the
 * answer is wrong twice over: the strip of a neighbor's face that shows
 * past the box is darkened as if a whole block stood in front of it (thin
 * dark lines around every small box), and the faces of the box itself,
 * which lie inside their block, are darkened as if they were buried in a
 * whole block.
 *
 * <h2>How</h2>
 * Two things, which together make a leaf box take exactly the soft
 * shadows a whole leaf block would take in its place:
 * <ul>
 * <li>{@code DynamicLeavesBlockMixin} asks {@link #letsLightBy} first:
 * a leaf block that is drawn smaller answers 1.0. Only a game with a
 * screen knows how a leaf block is drawn, so it sets the {@link Rule}
 * when it starts; on a server without a screen there is no rule and
 * Dynamic Trees answers as always (nothing there draws anything).</li>
 * <li>The faces of the box that are drawn back into the block are
 * shaded as if they lay in the side of the block, like the faces of a
 * whole block ({@link #shadedLikeWhole}, asked by
 * {@code ModelBlockRendererMixin} for the game's own drawing and by
 * {@code SodiumLightDataMixin} for Sodium's). Without this the game
 * shades a face inside a block from the blocks beside that block, as if
 * it lay at the bottom of a hole one block deep, and a box next to a
 * whole leaf block comes out much darker than the whole block.</li>
 * </ul>
 *
 * <h2>What stays different</h2>
 * A neighbor's face behind a smaller box (seen through the gaps of the
 * box's leaves) is a little lighter than behind a whole block, since the
 * box no longer counts as a block that fills its place.
 */
public final class LeafShade {

    /** How a game with a screen tells whether a leaf block is drawn smaller than a whole block right now. */
    @FunctionalInterface
    public interface Rule {

        /**
         * @param state the leaf block of Dynamic Trees
         * @param level the blocks around it, as the part of the game that draws sees them
         * @param pos   where it stands
         * @return true if it is drawn as a smaller box of leaves, or without leaves
         */
        boolean drawnSmaller(BlockState state, BlockGetter level, BlockPos pos);
    }

    /** The rule of the game with a screen, or null where nothing is drawn. Set once at start. */
    @Nullable
    private static volatile Rule rule;

    /** Whether a patch into the drawing code has asked {@link #shadedLikeWhole}; only ever set, read by the self test. */
    private static boolean asked;

    /** Whether the leaf model has drawn a leaf spot smaller than a whole block; only ever set. */
    private static boolean smallerDrawn;

    private LeafShade() {
    }

    /**
     * Sets the rule; called once by the game with a screen while it
     * starts. The tests set one of their own for a moment and put back
     * what was there.
     *
     * @param drawnSmaller the rule, or null for none
     * @return the rule that was set before, or null
     */
    @Nullable
    public static Rule setRule(@Nullable Rule drawnSmaller) {
        Rule before = rule;
        rule = drawnSmaller;
        return before;
    }

    /**
     * Whether the faces a block draws inside itself take the game's soft
     * shadows as if they lay in the sides of the block: true for every
     * leaf block of Dynamic Trees and every bare block, since whatever we
     * draw inside them is leaves that stand in for a whole block's. Asked
     * by {@code ModelBlockRendererMixin} for every such face of every
     * block, and by {@code SodiumLightDataMixin} for every block of a
     * chunk, so it only looks at the kind of block.
     */
    public static boolean shadedLikeWhole(BlockState state) {
        // Written once only: many threads come through here.
        if (!asked) {
            asked = true;
        }
        // A bare block is a leaf block of Dynamic Trees too.
        return state.getBlock() instanceof DynamicLeavesBlock;
    }

    /** Notes that a leaf spot was drawn smaller than a whole block; called by the leaf model, once per recipe. */
    public static void smallerDrawn() {
        if (!smallerDrawn) {
            smallerDrawn = true;
        }
    }

    /** Whether a leaf spot was ever drawn smaller than a whole block in this game. */
    public static boolean anySmallerDrawn() {
        return smallerDrawn;
    }

    /**
     * Whether {@link #shadedLikeWhole} was ever asked: only the patches
     * into the drawing code ask it, so "yes" after a landscape with
     * smaller leaves was drawn means that the patch of the renderer in
     * use is in place. For {@code LeafModels.checkShadePatch} and the
     * developer's self test.
     */
    public static boolean patchAsked() {
        return asked;
    }

    /**
     * Whether a leaf block of Dynamic Trees lets light by for the game's
     * soft shadows, because it is not drawn as a whole block right now.
     * Called from the threads that build the landscape, many times per
     * block, so the rule must be quick and safe on any thread.
     *
     * @return false for "answer as Dynamic Trees always does"
     */
    public static boolean letsLightBy(BlockState state, BlockGetter level, BlockPos pos) {
        Rule current = rule;
        return current != null && current.drawnSmaller(state, level, pos);
    }
}
