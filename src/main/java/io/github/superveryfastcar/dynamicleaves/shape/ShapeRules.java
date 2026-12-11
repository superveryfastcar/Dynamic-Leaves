package io.github.superveryfastcar.dynamicleaves.shape;

import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import io.github.superveryfastcar.dynamicleaves.util.PosHash;
import net.minecraft.core.Direction;

/**
 * Decides which pieces a leaf block is drawn from, given its surroundings,
 * the shape the player chose and the stage of the leaf calendar the block
 * is at. Plain arithmetic on whole numbers: the same inputs always give the
 * same {@link Recipe}.
 *
 * <h2>The rules in leaf</h2>
 * For a leaf block in full leaf that is drawn as a whole block:
 * <ul>
 *   <li>A leaf block with no open side is buried in the crown and shows
 *       nothing, in every shape.</li>
 *   <li><b>Plain</b>: the model the block had before, a plain cube. Leaf
 *       blocks do not hide each other's faces in this shape, as in the
 *       unmodded game.</li>
 *   <li><b>Shell</b>: outer faces on the open sides, and an inner plane
 *       behind each pair of sides of which at least one is open.</li>
 *   <li><b>Bushy</b>: outer faces, one card, one inner plane, and a second
 *       card on a tip of the crown.</li>
 *   <li><b>Tufts</b>: as shell, but the tips of the crown are drawn
 *       smaller ({@link #grownSize}).</li>
 *   <li><b>Mixed</b>: as bushy, but the outermost tips of the crown are
 *       drawn smaller.</li>
 *   <li><b>Fast leaves</b>: outer faces and one inner plane, whatever the
 *       shape, and no smaller tips.</li>
 * </ul>
 *
 * <h2>The limit on faces</h2>
 * The leaves of no leaf block are drawn from more faces than the settings
 * allow ({@link ShapeSettings#maxFaces}). The outer faces of the open sides
 * are always drawn. The other pieces are added one at a time, in the order
 * the rules above name them, and a piece that would go over the limit is
 * left out. With the limit at 6, the number of faces of a plain cube, a
 * block with one or two open sides still gets everything, and a block with
 * three or four open sides gets one card and no plane. A leaf box is
 * always six faces.
 *
 * <p>The mini branch of a leaf spot that has lost its leaves
 * ({@link MiniBranch}) is not leaves and is not counted against this
 * limit. What it costs is set by the number of its thinner twigs
 * ({@link ShapeSettings#twigForks}).</p>
 *
 * <h2>Sizes, and nothing else</h2>
 * These are the rules coolcritter22 set for how a tree loses its leaves
 * and gets them back (2026-12-10):
 * <ol>
 *   <li>A leaf spot shows how many leaves it has by its <b>size</b>, and
 *       by its color, which is the business of the tint. The leaf picture
 *       is always the plain one; nothing is thinned or made see-through.</li>
 *   <li>Leaves grow <b>strictly outward</b>: of two leaf spots that touch,
 *       the one further out is never the larger. The order in which the
 *       spots of a tree change is the leaf calendar's
 *       ({@link io.github.superveryfastcar.dynamicleaves.season.LeafClock}):
 *       by the supply number of Dynamic Trees and nothing else. Here the
 *       rule shows in {@link #grownSize}: a spot on which another one
 *       hangs is never drawn as a small tip.</li>
 *   <li>Small leaf spots next to each other <b>connect</b>: each is a
 *       leaf box that reaches the side of its block wherever a neighbor
 *       has something to lean on ({@link Recipe}), so two of them side by
 *       side are one shape, and so are a small one and the whole block it
 *       sits on.</li>
 * </ol>
 * The size of a spot is the size of its stage ({@link #stageSize}), but
 * never more than the size it has in full leaf ({@link #grownSize}). A
 * spot of 16 pixels is a whole block and is drawn by the rules in leaf.
 * Any smaller spot is a leaf box. This goes for every shape, plain too.
 *
 * <p>A leaf box with nothing to lean on would hang in the air; such a
 * spot shows nothing. The order of the calendar sees to it that this does
 * not happen on a tree: a spot never outlasts the one it hangs on.</p>
 *
 * <h2>Twigs</h2>
 * A spot with a mini branch ({@link #twigSpot}) shows it once it is bare,
 * with a bud on the end of its main twig in the days before the first
 * leaves ({@link ShapeSettings#budSize}). It shows it already under its
 * last leaves of autumn and still under its first of spring, so that the
 * twig does not appear from nowhere: the small box of leaves sits at the
 * foot of the twig, against the branch.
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

    /** The sides whose openness calls for the plane across the x axis: west and east. */
    private static final int X_SIDES = 1 << Direction.WEST.ordinal() | 1 << Direction.EAST.ordinal();

    /** The sides that call for the plane across the y axis: down and up. */
    private static final int Y_SIDES = 1 << Direction.DOWN.ordinal() | 1 << Direction.UP.ordinal();

    /** The sides that call for the plane across the z axis: north and south. */
    private static final int Z_SIDES = 1 << Direction.NORTH.ordinal() | 1 << Direction.SOUTH.ordinal();

    /** The order in which further inner planes are added: the upright ones before the level one. */
    private static final int[] PLANE_ORDER = {Recipe.PLANE_X, Recipe.PLANE_Z, Recipe.PLANE_Y};

    /** Keeps the variants of leaf blocks apart from other fixed numbers made from a position. */
    private static final long VARIANT_SALT = 0x466F_6C69_6167_65L;

    private ShapeRules() {
    }

    /**
     * The variant of a position: a number from 0 to 15 that never changes
     * for the position and has no visible pattern from one block to the
     * next. It turns and shifts the pieces of a leaf block.
     */
    public static int variant(int x, int y, int z) {
        return PosHash.bits(PosHash.hash(VARIANT_SALT, x, y, z), 4);
    }

    /**
     * Whether a leaf spot has a mini branch: it is drawn when the spot is
     * bare, with buds, under its last and first leaves, and through its
     * leaves while most of them are gone in autumn.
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
     * The recipe of one leaf block in full leaf.
     *
     * @param settings the shape and its numbers
     * @param surround what stands around the block ({@link Surround})
     * @param variant  the position's variant, 0 to 15
     * @return the recipe
     */
    public static int recipe(ShapeSettings settings, int surround, int variant) {
        return recipe(settings, surround, variant, LeafStage.FULL, false, 0);
    }

    /**
     * The recipe of one leaf block that leans on no whole leaf block; see
     * {@link #recipe(ShapeSettings, int, int, LeafStage, boolean, int)}.
     */
    public static int recipe(ShapeSettings settings, int surround, int variant, LeafStage stage, boolean twigSpot) {
        return recipe(settings, surround, variant, stage, twigSpot, 0);
    }

    /**
     * The recipe of one leaf block.
     *
     * @param settings the shape and its numbers
     * @param surround what stands around the block ({@link Surround}); at a
     *                 time of the year when leaf blocks may look bare, read
     *                 with their looks in mind
     * @param variant  the position's variant, 0 to 15
     * @param stage    the stage of the leaf calendar the block is at
     * @param twigSpot whether the spot has a mini branch ({@link #twigSpot});
     *                 only looked at in the stages that draw one
     * @param whole    the sides on which a leaf block stands that is drawn
     *                 as a whole block, one bit per direction. Only looked
     *                 at for a spot that is drawn as a leaf box
     *                 ({@link #size} under 16), which draws the faces of
     *                 those neighbors; 0 will do for any other.
     * @return the recipe
     */
    public static int recipe(ShapeSettings settings, int surround, int variant, LeafStage stage, boolean twigSpot,
                             int whole) {
        int open = Surround.open(surround);
        int recipe = Recipe.withStage(Recipe.start(open, variant), stage);
        if (stage.leafless()) {
            return twigSpot && open != 0 ? leafless(settings, recipe, surround, stage) : recipe;
        }
        int size = size(settings, surround, stage);
        if (size < WHOLE_BLOCK) {
            return box(settings, surround, variant, stage, twigSpot, whole, size);
        }
        if (open == 0) {
            return recipe;
        }
        if (settings.shape() == LeafShape.PLAIN || Surround.sheltered(surround)) {
            return recipe | Recipe.FACES_BIT;
        }
        return inLeaf(settings, recipe, open, variant);
    }

    /** The size of a leaf spot that is drawn as a whole block, in pixels. */
    public static final int WHOLE_BLOCK = 16;

    /**
     * The size a leaf spot is drawn at, in pixels: the size of its stage,
     * but never more than its size in full leaf. {@link #WHOLE_BLOCK} for
     * a whole block, 0 for a spot without leaves.
     *
     * @param surround what stands around the block ({@link Surround})
     */
    public static int size(ShapeSettings settings, int surround, LeafStage stage) {
        return Math.min(stageSize(settings, stage), grownSize(settings, Surround.hold(surround)));
    }

    /**
     * The size of a leaf spot at a stage of the leaf calendar, in pixels,
     * if it is a whole block in full leaf. In autumn a spot goes from 16
     * to halfway between 16 and {@link ShapeSettings#fallSize}, to that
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
     * The size of a leaf spot in full leaf, in pixels: {@link #WHOLE_BLOCK}
     * for nearly all, less for the tips of a crown in the shapes that draw
     * them smaller. With "mixed", a block with so many free sides that it
     * counts as an outermost tip ({@link ShapeSettings#clumpSides}) has
     * the size {@link ShapeSettings#clumpSize}. With "tufts" such a block
     * has the size {@link ShapeSettings#tipSize}, and an ordinary tip
     * ({@link ShapeSettings#tipSides}) the size {@link ShapeSettings#tuftSize}.
     *
     * <p>The free sides are counted from blocks alone, not from leaves, so
     * a tip is the same tip all year, and its neighbors can find out about
     * it ({@link Surround#hold(int)}). A block on which a leaf block
     * further out hangs is never a tip: nothing further out may be larger
     * than what it hangs on.</p>
     *
     * @param hold how the block is held in its crown ({@link Surround#hold(int)})
     */
    public static int grownSize(ShapeSettings settings, int hold) {
        if (hold == 0 || settings.fastLeaves()) {
            return WHOLE_BLOCK;
        }
        // The sides on which neither a leaf block nor a full block stands.
        int free = 6 - (hold - 1);
        switch (settings.shape()) {
            case TUFTS:
                if (free >= settings.clumpSides()) {
                    return settings.tipSize();
                }
                return free >= settings.tipSides() ? settings.tuftSize() : WHOLE_BLOCK;
            case MIXED:
                return free >= settings.clumpSides() ? settings.clumpSize() : WHOLE_BLOCK;
            default:
                return WHOLE_BLOCK;
        }
    }

    /**
     * A leaf spot that is drawn smaller than a whole block: a leaf box
     * (see {@link Recipe}), joined to every neighbor that has something
     * for leaves to lean on. Under its last and first leaves a spot with a
     * mini branch shows that as well.
     *
     * @param whole the sides on which a leaf block stands that is drawn as
     *              a whole block
     * @param size  the size of the box in pixels, under {@link #WHOLE_BLOCK}
     */
    private static int box(ShapeSettings settings, int surround, int variant, LeafStage stage, boolean twigSpot,
                           int whole, int size) {
        // Covered sides have a leaf block with leaves or a full block; a branch counts as well.
        int joined = ~Surround.open(surround) & Surround.OPEN_MASK | Surround.woodSides(surround);
        if (Surround.loaded(surround)) {
            // What rests on top must not hang in the air.
            joined |= 1 << Direction.UP.ordinal();
        }
        int free = ~joined & Surround.OPEN_MASK;
        if (joined == 0 || (whole & joined) == Surround.OPEN_MASK) {
            // Nothing to lean on, or buried between whole leaf blocks: nothing to see.
            return Recipe.withStage(Recipe.start(free, 0), stage);
        }
        // In the plain shape a whole leaf block draws all its faces itself.
        int floor = settings.shape() == LeafShape.PLAIN ? 0 : whole;
        int recipe = Recipe.box(free, floor, size, stage);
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
            result = Recipe.withClump(result, settings.budSize(), null);
        }
        return result;
    }

    /** The pieces of a whole block in leaf: the rules of the shapes. */
    private static int inLeaf(ShapeSettings settings, int recipe, int open, int variant) {
        if (settings.fastLeaves()) {
            return shell(recipe, open, variant, settings.maxFaces(), 1);
        }
        switch (settings.shape()) {
            case MIXED:
            case BUSHY:
                return bushy(recipe, open, Integer.bitCount(open), variant, settings);
            case TUFTS:
            case SHELL:
            default:
                return shell(recipe, open, variant, settings.maxFaces(), 3);
        }
    }

    /**
     * Outer faces, and as many of the inner planes behind open sides as
     * are wanted and fit under the limit.
     *
     * @param mostPlanes how many inner planes are wanted at most
     */
    private static int shell(int recipe, int open, int variant, int maxFaces, int mostPlanes) {
        int result = recipe | Recipe.FACES_BIT;
        int room = Math.min(mostPlanes, (maxFaces - Integer.bitCount(open)) / Recipe.FACES_PER_PLANE);
        if (room <= 0) {
            return result;
        }
        // The plane the eye needs most comes first, then the other upright one, then the level one.
        int first = onePlane(open, variant);
        result |= first;
        room--;
        int wanted = allPlanes(open) & ~first;
        for (int plane : PLANE_ORDER) {
            if (room > 0 && (wanted & plane) != 0) {
                result |= plane;
                room--;
            }
        }
        return result;
    }

    /** Outer faces, one card, one inner plane, a second card on a tip: as far as they fit under the limit. */
    private static int bushy(int recipe, int open, int openCount, int variant, ShapeSettings settings) {
        int result = recipe | Recipe.FACES_BIT;
        if ("0".equals(System.getenv("DL_CARDS"))) {
            // Look test (2026-12-10): no cards, and every block with an open side gets its one plane, whatever the budget.
            return openCount == 0 ? result : result | onePlane(open, variant);
        }
        int room = settings.maxFaces() - openCount;
        int cards = 0;
        if (room >= Recipe.FACES_PER_CARD) {
            cards = 1;
            room -= Recipe.FACES_PER_CARD;
        }
        if (room >= Recipe.FACES_PER_PLANE) {
            result |= onePlane(open, variant);
            room -= Recipe.FACES_PER_PLANE;
        }
        if (cards == 1 && openCount >= settings.tipSides() && room >= Recipe.FACES_PER_CARD) {
            cards = 2;
        }
        return Recipe.withCards(result, cards);
    }

    /** An inner plane behind each pair of opposite sides of which at least one is open. */
    static int allPlanes(int open) {
        int planes = 0;
        if ((open & X_SIDES) != 0) {
            planes |= Recipe.PLANE_X;
        }
        if ((open & Y_SIDES) != 0) {
            planes |= Recipe.PLANE_Y;
        }
        if ((open & Z_SIDES) != 0) {
            planes |= Recipe.PLANE_Z;
        }
        return planes;
    }

    /**
     * One inner plane: an upright one if a side wall is open (across x or
     * across z; where both would do, the variant picks), else the level one.
     */
    static int onePlane(int open, int variant) {
        boolean x = (open & X_SIDES) != 0;
        boolean z = (open & Z_SIDES) != 0;
        if (x && z) {
            return (variant & 1) == 0 ? Recipe.PLANE_X : Recipe.PLANE_Z;
        }
        if (x) {
            return Recipe.PLANE_X;
        }
        if (z) {
            return Recipe.PLANE_Z;
        }
        return Recipe.PLANE_Y;
    }
}
