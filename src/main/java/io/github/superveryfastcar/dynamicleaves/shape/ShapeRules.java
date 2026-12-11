package io.github.superveryfastcar.dynamicleaves.shape;

import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import io.github.superveryfastcar.dynamicleaves.util.PosHash;
import net.minecraft.core.Direction;

/**
 * Decides which pieces a leaf block is drawn from, given its surroundings
 * and the stage of the leaf calendar the block is at. Plain arithmetic on
 * whole numbers: the same inputs always give the same {@link Recipe}.
 *
 * <h2>The rules</h2>
 * These are the rules coolcritter22 set for how a tree loses its leaves
 * and gets them back (2026-12-10 and 2026-12-11):
 * <ol>
 *   <li>A leaf block in <b>full leaf</b> is the game's own: it is drawn by
 *       the model it had before, exactly as in a game without this mod
 *       ({@link Recipe#NONE}). "Regular leaves are good as they are."</li>
 *   <li>A leaf spot shows how many leaves it has by its <b>size</b>, and
 *       by its color, which is the business of the tint. It is drawn with
 *       the plain leaf picture of its kind; nothing is thinned or made
 *       see-through.</li>
 *   <li>Leaves grow <b>strictly outward</b>: of two leaf spots that touch,
 *       the one further out is never the larger. That is the order of the
 *       leaf calendar
 *       ({@link io.github.superveryfastcar.dynamicleaves.season.LeafClock}):
 *       by the supply number of Dynamic Trees and nothing else.</li>
 *   <li>Small leaf spots next to each other <b>connect</b>: each is a leaf
 *       box that reaches the side of its block wherever a neighbor has
 *       something to lean on ({@link Recipe}), so two of them side by side
 *       are one shape, and so are a small one and the whole block it sits
 *       on.</li>
 *   <li>The <b>smallest</b> sizes are for buds: leaves are never drawn
 *       smaller than half a block ({@link ShapeSettings#MIN_LEAVES}).</li>
 * </ol>
 * The size of a spot is the size of its stage ({@link #stageSize}). A spot
 * of 16 pixels is a whole block and is the game's. Any smaller spot with
 * leaves is a leaf box.
 *
 * <p>A leaf box with nothing to lean on would hang in the air; such a
 * spot shows nothing. The order of the calendar sees to it that this does
 * not happen on a tree: a spot never outlasts the one it hangs on.</p>
 *
 * <p>A leaf box is always six faces, as many as the plain cube the game
 * draws for a leaf block. The mini
 * branch of a leaf spot that has lost its leaves ({@link MiniBranch}) is
 * bark, not leaves; what it costs is set by the number of its thinner
 * twigs ({@link ShapeSettings#twigForks}).</p>
 *
 * <h2>Twigs</h2>
 * A spot with a mini branch ({@link #twigSpot}) shows it once it is bare,
 * with a bud on the end of its main twig in the days before the first
 * leaves ({@link ShapeSettings#budSize}). It shows it already under its
 * last leaves of autumn and still under its first of spring, so that the
 * twig does not appear from nowhere: the box of leaves sits at the foot of
 * the twig, against the branch.
 *
 * <h2>Where a mini branch starts</h2>
 * A mini branch grows away from the side its spot hangs on to. Next to
 * wood it starts at the block's side if the wood comes that far, and
 * inside the wood if it does not ({@link Surround#woodReaches}). A spot
 * that only hangs on to another leaf spot (the "more twigs" setting) gets
 * the thinner kind that starts in the middle of that spot, where that
 * spot's own main twig passes ({@link #twigBase}).
 */
public final class ShapeRules {

    /** Keeps the variants of leaf blocks apart from other fixed numbers made from a position. */
    private static final long VARIANT_SALT = 0x466F_6C69_6167_65L;

    private ShapeRules() {
    }

    /**
     * The variant of a position: a number from 0 to 15 that never changes
     * for the position and has no visible pattern from one block to the
     * next. It picks the shape of a mini branch, so that no two
     * neighbors' twigs look alike.
     */
    public static int variant(int x, int y, int z) {
        return PosHash.bits(PosHash.hash(VARIANT_SALT, x, y, z), 4);
    }

    /**
     * Whether a leaf spot has a mini branch: it is drawn when the spot is
     * bare, with buds, and under its last and first leaves.
     *
     * <p>With "more twigs", a spot that touches no wood gets one only if
     * it hangs on to a leaf spot deeper in the crown: its main twig starts
     * in the middle of that spot, and there has to be something there for
     * it to grow from.</p>
     *
     * @param settings the player's choice ({@link ShapeSettings#winterTwigs})
     * @param surround what stands around the block ({@link Surround})
     * @param depth    the block's supply number of Dynamic Trees ({@link Surround#depth})
     */
    public static boolean twigSpot(ShapeSettings settings, int surround, int depth) {
        switch (settings.winterTwigs()) {
            case NEAR:
                return Surround.wood(surround) != null;
            case MORE:
                return Surround.wood(surround) != null
                        || depth >= settings.twigDepth() && Surround.heart(surround) != null;
            case NONE:
            default:
                return false;
        }
    }

    /**
     * Where the mini branch of a leaf spot starts: at the block's side
     * next to wood that comes that far ({@link MiniBranch#FLUSH}), inside
     * the wood next to a branch whose bark lies behind the side
     * ({@link MiniBranch#REACH}), and in the middle of the leaf spot it
     * hangs on to where it touches no wood ({@link MiniBranch#DEEP}).
     *
     * @param surround what stands around the block ({@link Surround})
     */
    public static int twigBase(int surround) {
        if (Surround.wood(surround) == null) {
            return MiniBranch.DEEP;
        }
        return Surround.woodReaches(surround) ? MiniBranch.FLUSH : MiniBranch.REACH;
    }

    /**
     * The recipe of one leaf block.
     *
     * @param settings the player's numbers
     * @param surround what stands around the block ({@link Surround}); at a
     *                 time of the year when leaf blocks may look bare, read
     *                 with their looks in mind
     * @param variant  the position's variant, 0 to 15
     * @param stage    the stage of the leaf calendar the block is at
     * @param twigSpot whether the spot has a mini branch ({@link #twigSpot});
     *                 only looked at in the stages that draw one
     * @return the recipe, or {@link Recipe#NONE} for a whole leaf block,
     *         which the game draws
     */
    public static int recipe(ShapeSettings settings, int surround, int variant, LeafStage stage, boolean twigSpot) {
        int open = Surround.open(surround);
        int recipe = Recipe.withStage(Recipe.start(open, variant), stage);
        if (stage.leafless()) {
            return twigSpot && open != 0 ? leafless(settings, recipe, surround, stage) : recipe;
        }
        int size = stageSize(settings, stage);
        if (size < WHOLE_BLOCK) {
            return box(surround, variant, stage, twigSpot, size);
        }
        // A whole leaf block is drawn by the game, by the model it had before.
        return Recipe.NONE;
    }

    /** The size of a leaf spot that is drawn as a whole block, in pixels. */
    public static final int WHOLE_BLOCK = 16;

    /**
     * The size of a leaf spot at a stage of the leaf calendar, in pixels:
     * {@link #WHOLE_BLOCK} in full leaf, 0 without leaves. In autumn a spot
     * goes from 16 to halfway between 16 and {@link ShapeSettings#fallSize}, to that
     * size, to {@link ShapeSettings#lastSize}, to nothing. In spring it
     * comes back by {@link ShapeSettings#firstSize} and
     * {@link ShapeSettings#halfSize}.
     */
    public static int stageSize(ShapeSettings settings, LeafStage stage) {
        switch (stage) {
            case THIN:
                return (WHOLE_BLOCK + settings.fallSize()) / 2;
            case THINNER:
                return settings.fallSize();
            case LAST:
                return settings.lastSize();
            case BARE:
            case BUDS:
                return 0;
            case FIRST:
                return settings.firstSize();
            case HALF:
                return settings.halfSize();
            case FULL:
            default:
                return WHOLE_BLOCK;
        }
    }

    /**
     * How far a face of a leaf box that does not lie in the side of its
     * block is drawn in from its whole pixel, in pixels: an eighth of a
     * pixel. The faces of a mini branch lie on quarter pixels
     * ({@link MiniBranch}), so a leaf box and the twig inside it never
     * have two faces in the same plane, which would flicker. Nobody can
     * see an eighth of a pixel.
     */
    public static final float DRAWN_BACK = 0.125F;

    /**
     * Where the leaf box of a leaf spot lies in its block (see
     * {@link Recipe}). Along each axis it runs the whole block if it is
     * joined on both sides, its size from the joined side if it is joined
     * on one, and it sits in the middle if it is joined on neither. A
     * face on a joined side lies in the side of the block; every other
     * face lies {@link #DRAWN_BACK} further into the box than its whole
     * pixel.
     *
     * @param size the size of the box in pixels
     * @param free the sides the box is not joined on, one bit per
     *             direction in the order of {@link Direction#ordinal()}
     * @return six numbers in pixels: where the box starts along x, y and
     *         z, then where it ends along x, y and z
     */
    public static float[] boxBounds(int size, int free) {
        float[] bounds = new float[6];
        for (Direction.Axis axis : Direction.Axis.values()) {
            int index = axis.ordinal();
            boolean low = (free & 1 << Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE).ordinal()) == 0;
            boolean high = (free & 1 << Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE).ordinal()) == 0;
            float lo;
            float hi;
            if (low && high) {
                lo = 0.0F;
                hi = WHOLE_BLOCK;
            } else if (low) {
                lo = 0.0F;
                hi = size - DRAWN_BACK;
            } else if (high) {
                lo = WHOLE_BLOCK - size + DRAWN_BACK;
                hi = WHOLE_BLOCK;
            } else {
                // Whole pixels before the eighth, so that the pixels of the picture stay whole.
                lo = (WHOLE_BLOCK - size) / 2 + DRAWN_BACK;
                hi = (WHOLE_BLOCK - size) / 2 + size - DRAWN_BACK;
            }
            bounds[index] = lo;
            bounds[3 + index] = hi;
        }
        return bounds;
    }

    /**
     * A leaf spot that is drawn smaller than a whole block: a leaf box
     * (see {@link Recipe}), joined to every neighbor that has something
     * for leaves to lean on. Under its last and first leaves a spot with a
     * mini branch shows that as well.
     *
     * @param size the size of the box in pixels, under {@link #WHOLE_BLOCK}
     */
    private static int box(int surround, int variant, LeafStage stage, boolean twigSpot, int size) {
        // Covered sides have a leaf block with leaves or a full block; a branch counts as well.
        int joined = ~Surround.open(surround) & Surround.OPEN_MASK | Surround.woodSides(surround);
        if (Surround.loaded(surround)) {
            // What rests on top must not hang in the air.
            joined |= 1 << Direction.UP.ordinal();
        }
        int free = ~joined & Surround.OPEN_MASK;
        if (joined == 0) {
            // Nothing to lean on: nothing to see.
            return Recipe.withStage(Recipe.start(free, 0), stage);
        }
        int recipe = Recipe.box(free, size, stage);
        if (twigSpot && stage.bareBlock()) {
            recipe = Recipe.withTwig(Recipe.withVariant(recipe, variant), Surround.grow(surround), twigBase(surround));
        }
        return recipe;
    }

    /**
     * A spot with a mini branch and no leaves: the mini branch, and in
     * the days before the first leaves a bud on the end of its main twig.
     */
    private static int leafless(ShapeSettings settings, int recipe, int surround, LeafStage stage) {
        int result = Recipe.withTwig(recipe, Surround.grow(surround), twigBase(surround));
        if (stage == LeafStage.BUDS && settings.budSize() != 0) {
            result = Recipe.withBud(result, settings.budSize());
        }
        return result;
    }
}
