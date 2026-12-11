package io.github.superveryfastcar.dynamicleaves.shape;

import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/**
 * Which pieces one leaf spot is drawn from, packed into one whole number.
 * Only a spot that is not in full leaf has a recipe: a leaf block in full
 * leaf is the game's own and is drawn by the model it had before
 * ({@link #NONE}).
 *
 * <h2>The pieces</h2>
 * <ul>
 *   <li><b>A leaf box</b>: the leaves of a spot that has fewer of them,
 *       drawn smaller than a block, in one piece (see "The leaf box"
 *       below).</li>
 *   <li><b>A mini branch</b>: a small branch of boxes in the bark of the
 *       tree ({@link MiniBranch}), growing in one of the six directions
 *       from the side the block hangs on to: a main twig and thinner twigs
 *       that leave it. Drawn on a bare spot, and under the last leaves of
 *       autumn and the first of spring.</li>
 *   <li><b>A bud</b>: a small cube of leaves on the end of the main twig
 *       ({@link MiniBranch#tuftEnd}) in the days before the first leaves
 *       of spring. Buds are the only leaves smaller than half a block.</li>
 * </ul>
 *
 * <h2>The leaf box</h2>
 * A leaf spot shows that it is losing its leaves, or growing them, by its
 * size alone. Such a spot is drawn as one box of leaves with the plain
 * leaf picture of its kind.
 * <ul>
 *   <li>The box is <b>joined</b> to every neighbor that has something for
 *       leaves to lean on: a leaf block that carries leaves, a branch, a
 *       full block. Toward a joined side it reaches the side of the block.
 *       Toward an open side it draws back.</li>
 *   <li>Along each of the three axes: joined on both sides, the box runs
 *       the whole 16 pixels. Joined on one side, it runs its size from
 *       that side. Open on both, it sits in the middle.</li>
 * </ul>
 * So small leaf spots next to each other always meet in one shape, and a
 * crown that loses its leaves draws back toward its branches as one mass.
 * A box always has its six faces; a whole leaf block next to it draws its
 * own faces, as the game always does.
 *
 * <h2>The packing</h2>
 * <ul>
 *   <li>bits 0 to 5: the open sides of the block, one bit per direction in
 *       the order of {@link Direction#ordinal()}; for a leaf box, the sides
 *       it is <em>not</em> joined on;</li>
 *   <li>bits 12 to 15: the side of the leaf box or of the bud in pixels, 0
 *       for none;</li>
 *   <li>bits 16 to 18: the mini branch, as 1 plus the number of the
 *       direction it grows in, or 0 for none;</li>
 *   <li>bits 19 to 21: the number 7 for a recipe with a leaf box
 *       ({@link #boxed}), else 0;</li>
 *   <li>bits 22 to 25: the variant, a number from 0 to 15 that is fixed for
 *       the position and picks the shape of the mini branch, so that
 *       neighbors do not look alike. A box without a mini branch has
 *       variant 0, because nothing in it turns: all such boxes of one size
 *       and one surrounding share their faces;</li>
 *   <li>bits 26 to 28: the stage of the leaf calendar the spot is drawn
 *       at ({@link LeafStage});</li>
 *   <li>bits 29 and 30: where the mini branch starts
 *       ({@link MiniBranch#FLUSH}, {@link MiniBranch#REACH} or
 *       {@link MiniBranch#DEEP}).</li>
 * </ul>
 *
 * <p>How many thinner twigs a mini branch has is not part of the recipe:
 * it is one of the player's numbers ({@link ShapeSettings#twigForks}).
 * That is why the counts below ask for it.</p>
 *
 * <p>Two leaf spots with the same recipe are drawn from the very same
 * faces. The model builds the faces of a recipe once and keeps them.</p>
 *
 * <p>A recipe is never negative. {@link #NONE} stands for "this block is
 * not drawn from a recipe".</p>
 */
public final class Recipe {

    /** The bits of the open sides. */
    public static final int OPEN_MASK = 0x3F;

    private static final int SIZE_SHIFT = 12;
    private static final int TWIG_SHIFT = 16;
    private static final int BOX_SHIFT = 19;
    private static final int VARIANT_SHIFT = 22;
    private static final int STAGE_SHIFT = 26;
    private static final int BASE_SHIFT = 29;

    /** What bits 19 to 21 hold in a recipe with a leaf box. */
    private static final int BOX_MARK = 7;

    /** How many faces a leaf box is drawn from: one on each side. */
    public static final int FACES_PER_BOX = 6;

    /** How many faces a bud is drawn from: a small cube. */
    public static final int FACES_PER_BUD = 6;

    /**
     * Not a recipe: the block is drawn by the model it had before Dynamic
     * Leaves (the game's own leaf block, in full leaf).
     */
    public static final int NONE = -1;

    /** How many variants there are. */
    public static final int VARIANTS = 16;

    private static final Direction[] DIRECTIONS = Direction.values();

    private Recipe() {
    }

    /**
     * The start of a recipe: the open sides and the variant, no pieces yet.
     * A spot drawn from this alone shows nothing.
     *
     * @param open    the open sides, one bit per direction
     * @param variant the position's variant, 0 to 15
     */
    public static int start(int open, int variant) {
        return (open & OPEN_MASK) | (variant & VARIANTS - 1) << VARIANT_SHIFT;
    }

    /** Sets the stage of the leaf calendar on a recipe that has none yet (which means {@link LeafStage#FULL}). */
    public static int withStage(int recipe, LeafStage stage) {
        return recipe | stage.ordinal() << STAGE_SHIFT;
    }

    /** The stage of the leaf calendar the spot is drawn at. */
    public static LeafStage stage(int recipe) {
        return LeafStage.byNumber(recipe >> STAGE_SHIFT & 7);
    }

    /**
     * Adds a bud on the end of the main twig to a recipe with a mini
     * branch and no bud yet.
     *
     * @param size the bud's side in pixels, 1 to 15
     */
    public static int withBud(int recipe, int size) {
        return recipe | (size & 15) << SIZE_SHIFT;
    }

    /**
     * The recipe of a leaf spot that is drawn as a leaf box (see the class
     * notes), without a mini branch.
     *
     * @param free  the sides the box is not joined on, one bit per direction
     * @param size  the size of the box in pixels, 1 to 15
     * @param stage the stage of the leaf calendar the spot is at
     */
    public static int box(int free, int size, LeafStage stage) {
        return (free & OPEN_MASK) | (size & 15) << SIZE_SHIFT | BOX_MARK << BOX_SHIFT | stage.ordinal() << STAGE_SHIFT;
    }

    /** Gives the recipe of a leaf box a variant, for the mini branch that is added to it. */
    public static int withVariant(int recipe, int variant) {
        return recipe & ~(VARIANTS - 1 << VARIANT_SHIFT) | (variant & VARIANTS - 1) << VARIANT_SHIFT;
    }

    /** Whether the recipe is one with a leaf box (see the class notes). */
    public static boolean boxed(int recipe) {
        return recipe >= 0 && (recipe >> BOX_SHIFT & 7) == BOX_MARK;
    }

    /** The size of the leaf box in pixels, or 0 for a recipe without one. */
    public static int boxSize(int recipe) {
        return boxed(recipe) ? recipe >> SIZE_SHIFT & 15 : 0;
    }

    /** The sides of a leaf box that are joined to a neighbor, one bit per direction. */
    public static int boxJoined(int recipe) {
        return ~recipe & OPEN_MASK;
    }

    /** The side of the bud in pixels, or 0 for none. A leaf box is not a bud. */
    public static int bud(int recipe) {
        return boxed(recipe) || twig(recipe) == null ? 0 : recipe >> SIZE_SHIFT & 15;
    }

    /**
     * Adds a mini branch that grows in the given direction and starts at
     * the block's side ({@link MiniBranch#FLUSH}) to a recipe that has
     * none yet.
     */
    public static int withTwig(int recipe, Direction grow) {
        return withTwig(recipe, grow, MiniBranch.FLUSH);
    }

    /**
     * Adds a mini branch to a recipe that has none yet.
     *
     * @param grow the direction it grows in
     * @param base where it starts: {@link MiniBranch#FLUSH},
     *             {@link MiniBranch#REACH} or {@link MiniBranch#DEEP}
     */
    public static int withTwig(int recipe, Direction grow, int base) {
        return recipe | (1 + grow.ordinal()) << TWIG_SHIFT | (base & 3) << BASE_SHIFT;
    }

    /** The open sides of the block, one bit per direction; for a leaf box, the sides it is not joined on. */
    public static int open(int recipe) {
        return recipe & OPEN_MASK;
    }

    /** The direction the mini branch grows in, or null for none. */
    @Nullable
    public static Direction twig(int recipe) {
        int code = recipe >> TWIG_SHIFT & 7;
        return code == 0 || code > DIRECTIONS.length ? null : DIRECTIONS[code - 1];
    }

    /**
     * Where the mini branch starts: {@link MiniBranch#FLUSH},
     * {@link MiniBranch#REACH} or {@link MiniBranch#DEEP}. Means nothing
     * without a mini branch.
     */
    public static int twigBase(int recipe) {
        return recipe >> BASE_SHIFT & 3;
    }

    /**
     * How many faces the mini branch of a recipe is drawn from.
     *
     * @param forks how many thinner twigs the player wants on a mini
     *              branch at most ({@link ShapeSettings#twigForks})
     */
    public static int twigFaces(int recipe, int forks) {
        if (twig(recipe) == null) {
            return 0;
        }
        return MiniBranch.faceCount(twigBase(recipe), forks);
    }

    /** The position's variant, 0 to 15. */
    public static int variant(int recipe) {
        return recipe >> VARIANT_SHIFT & VARIANTS - 1;
    }

    /**
     * How many faces the game has to draw for a recipe.
     *
     * @param forks how many thinner twigs the player wants on a mini
     *              branch at most ({@link ShapeSettings#twigForks})
     */
    public static int quadCount(int recipe, int forks) {
        return leafQuadCount(recipe) + twigFaces(recipe, forks);
    }

    /** How many of the faces of a recipe show leaves: those of the leaf box or of the bud. */
    public static int leafQuadCount(int recipe) {
        if (boxed(recipe)) {
            return FACES_PER_BOX;
        }
        return bud(recipe) != 0 ? FACES_PER_BUD : 0;
    }
}
