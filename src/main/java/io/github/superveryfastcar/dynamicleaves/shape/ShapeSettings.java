package io.github.superveryfastcar.dynamicleaves.shape;

/**
 * The player's numbers for how a tree that loses its leaves or gets them
 * back is drawn. One unchanging value: the settings in use are swapped as
 * a whole when the player changes them, so the threads that build chunks
 * can read them at any time.
 *
 * <p>A leaf block in full leaf is the game's own and is drawn as it always
 * is (coolcritter22, 2026-12-11: "regular leaves are good as they are"),
 * so nothing here is about it. These numbers are about the leaf spots that
 * have fewer leaves, which are drawn smaller ({@link ShapeRules}), and
 * about the small branches of a bare crown ({@link MiniBranch}).</p>
 *
 * <p>Sizes are in pixels of a block (a block is 16 wide).</p>
 *
 * @param winterTwigs on which leaf spots of a bare tree a mini branch is drawn
 * @param twigDepth  with {@link WinterTwigs#MORE}: from which supply number
 *                   of Dynamic Trees (1 at the far edge of a crown, higher
 *                   toward the twig) a leaf spot that touches no branch
 *                   gets a twig as well
 * @param firstSize  the side of the box of first leaves in spring, never
 *                   under {@link #MIN_LEAVES}
 * @param halfSize   the side of the box of half-grown leaves in spring,
 *                   never under {@link #firstSize}
 * @param twigForks  how many thinner twigs leave the main twig of a mini
 *                   branch, 0 to 3. Each costs four faces on every leaf
 *                   spot that has a mini branch.
 * @param budSize    the side of the bud at the end of a mini branch in the
 *                   days before the first leaves; 0 for no buds
 * @param fallSize   the side of the box a leaf block shrinks to in autumn
 *                   when most of its leaves are gone, never under
 *                   {@link #lastSize}
 * @param lastSize   the side of the box of last leaves in autumn, never
 *                   under {@link #MIN_LEAVES}
 */
public record ShapeSettings(WinterTwigs winterTwigs, int twigDepth, int firstSize, int halfSize,
                            int twigForks, int budSize, int fallSize, int lastSize) {

    /**
     * The smallest side of a leaf box: half a block. coolcritter22
     * (2026-12-10): "the super small ones should probably only be reserved
     * for buds". So leaves are never drawn smaller than this, and only a
     * bud is ({@link #MIN_BUD} to {@link #MAX_BUD}).
     */
    public static final int MIN_LEAVES = 8;

    /** The largest side of a leaf box that is set by a number: two pixels short of a whole block. */
    public static final int MAX_LEAVES = 14;

    /** The smallest and largest supply number of Dynamic Trees. */
    public static final int MIN_DEPTH = 1;
    public static final int MAX_DEPTH = 7;

    /**
     * The smallest and largest side of a bud. A bud two pixels wide would
     * have its sides in the planes of the main twig's sides, and the two
     * would flicker; so the smallest is 3.
     */
    public static final int MIN_BUD = 3;
    public static final int MAX_BUD = 8;

    /**
     * The defaults: in winter a mini branch with three thinner twigs on
     * every leaf spot that touches a branch (with "more twigs": also from
     * supply number 3); buds of 4; in spring leaf spots of 8, then 12; in
     * autumn of 14 (halfway between a whole block and the next), then 12,
     * then 8.
     */
    public static final ShapeSettings DEFAULT = new ShapeSettings(WinterTwigs.NEAR, 3, 8, 12, MiniBranch.MAX_FORKS, 4, 12, 8);

    /** Forces every number into its allowed range. */
    public ShapeSettings {
        if (winterTwigs == null) {
            winterTwigs = WinterTwigs.NEAR;
        }
        twigDepth = clamp(twigDepth, MIN_DEPTH, MAX_DEPTH);
        firstSize = clamp(firstSize, MIN_LEAVES, MAX_LEAVES);
        halfSize = clamp(halfSize, firstSize, MAX_LEAVES);
        twigForks = clamp(twigForks, 0, MiniBranch.MAX_FORKS);
        budSize = budSize <= 0 ? 0 : clamp(budSize, MIN_BUD, MAX_BUD);
        lastSize = clamp(lastSize, MIN_LEAVES, MAX_LEAVES);
        fallSize = clamp(fallSize, lastSize, MAX_LEAVES);
    }

    /** The same settings with another number of thinner twigs on a mini branch. */
    public ShapeSettings withTwigForks(int forks) {
        return new ShapeSettings(winterTwigs, twigDepth, firstSize, halfSize, forks, budSize, fallSize, lastSize);
    }

    /** The same settings with another size of bud; 0 for no buds. */
    public ShapeSettings withBudSize(int size) {
        return new ShapeSettings(winterTwigs, twigDepth, firstSize, halfSize, twigForks, size, fallSize, lastSize);
    }

    /** The same settings with other twigs on bare trees. */
    public ShapeSettings withWinterTwigs(WinterTwigs twigs) {
        return new ShapeSettings(twigs, twigDepth, firstSize, halfSize, twigForks, budSize, fallSize, lastSize);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
