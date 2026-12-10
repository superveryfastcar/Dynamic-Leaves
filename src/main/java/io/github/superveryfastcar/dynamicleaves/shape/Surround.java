package io.github.superveryfastcar.dynamicleaves.shape;

import com.dtteam.dynamictrees.block.branch.BranchBlock;
import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import com.dtteam.dynamictrees.tree.TreeHelper;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What stands around a leaf block: which of its six sides are open, where
 * the nearest wood is, where the heart of its leaf cluster lies, and
 * whether something rests on top of it.
 *
 * <p>The answer is packed into one whole number, so that reading it for
 * every leaf block of a chunk makes no garbage:</p>
 * <ul>
 *   <li>bits 0 to 5: the open sides, one bit per direction in the order of
 *       {@link Direction#ordinal()} (down, up, north, south, west, east);</li>
 *   <li>bits 6 to 8: the side on which a branch touches the block, as 1 plus
 *       the direction's number, or 0 for none;</li>
 *   <li>bits 9 to 11: the side toward the heart of the leaf cluster (a leaf
 *       block that sits deeper in the crown), packed the same way;</li>
 *   <li>bit 12: something that is not a leaf and not a full block rests on
 *       top, for example a layer of snow;</li>
 *   <li>bit 13: the block is sheltered: each of its six neighbors is a
 *       leaf block or a full, solid block, so it sits inside its crown
 *       whatever the season;</li>
 *   <li>bit 14: the branch that touches the block has wood right at the
 *       block's side ({@link #woodReaches});</li>
 *   <li>bit 15: the leaf block toward the heart has no leaves to speak of
 *       at the moment ({@link #heartBare});</li>
 *   <li>bits 16 to 21: the sides on which a branch touches the block, one
 *       bit per direction ({@link #woodSides});</li>
 *   <li>bits 22 to 27: the sides on which a leaf block in full leaf stands,
 *       one bit per direction ({@link #fullLeafSides});</li>
 *   <li>bits 28 to 30: how the block is held in its crown, whatever the
 *       season ({@link #hold}).</li>
 * </ul>
 *
 * <h2>Open and covered</h2>
 * A side is covered when the neighbor there is a leaf block that carries
 * leaves or a full, solid block. A whole leaf block draws no face toward
 * a covered side. Every other side is open.
 *
 * <p>While leaves fall or come back, a neighboring leaf block may carry
 * fewer leaves or none. The caller then passes a {@link LeafCover} that
 * knows the neighbor's look, and a side toward a leaf block without leaves
 * counts as open.</p>
 *
 * <p>A neighbor that carries leaves may still be drawn smaller than a
 * whole block: one that is losing its leaves or growing them, and a tip of
 * the crown ({@link #hold}). Such a neighbor does not hide the whole side.
 * That is settled from its side: a leaf spot drawn smaller than a block
 * also draws the faces of the whole leaf blocks it leans on
 * ({@link Recipe}), so a whole block never has to ask how large its
 * neighbors are.</p>
 *
 * <h2>Deeper in the crown</h2>
 * Dynamic Trees keeps for every leaf block how well it is supplied from
 * the twig (it calls this hydration and stores it in the block's
 * {@code distance} number): high next to the twig, 1 at the edge of the
 * crown. A neighbor with a higher number therefore lies toward the inside.
 */
public final class Surround {

    /** The bits of the open sides. */
    public static final int OPEN_MASK = 0x3F;

    private static final int WOOD_SHIFT = 6;
    private static final int HEART_SHIFT = 9;
    private static final int LOADED_BIT = 1 << 12;
    private static final int SHELTERED_BIT = 1 << 13;
    private static final int REACHES_BIT = 1 << 14;
    private static final int HEART_BARE_BIT = 1 << 15;
    private static final int WOOD_SIDES_SHIFT = 16;
    private static final int FULL_LEAF_SHIFT = 22;
    private static final int HOLD_SHIFT = 28;

    /** A neighboring leaf block hides what lies behind it: it is in full leaf or nearly so. */
    public static final int COVERS = 2;

    /** A neighboring leaf block has a good part of its leaves, but can be seen through. */
    public static final int LEAVES = 1;

    /** A neighboring leaf block has no leaves to speak of: none, buds, or a last or first few. */
    public static final int NOTHING = 0;

    /** The radius, in pixels, from which a branch of Dynamic Trees fills its whole block. */
    private static final int FULL_RADIUS = 8;

    private static final Direction[] DIRECTIONS = Direction.values();

    /**
     * Says how much of a neighboring leaf block is there at the moment.
     * Asked once per leaf block next to the one that is being read.
     */
    @FunctionalInterface
    public interface LeafCover {

        /**
         * @param state the neighboring leaf block
         * @param x     its position
         * @param y     its position
         * @param z     its position
         * @return {@link #COVERS} if it is in full leaf, {@link #LEAVES}
         *         if it carries fewer leaves, and {@link #NOTHING} if it
         *         has none
         */
        int leaves(BlockState state, int x, int y, int z);
    }

    /** For the tests: no neighboring leaf block carries leaves, so every side toward one is open. */
    public static final LeafCover NO_LEAF_COVERS = (state, x, y, z) -> NOTHING;

    private Surround() {
    }

    /**
     * Looks at the six neighbors of a leaf block.
     *
     * @param level the blocks around (a chunk being built, or a world)
     * @param pos   the leaf block
     * @param state the leaf block's state
     * @return the packed surroundings, see the class notes
     */
    public static int read(BlockGetter level, BlockPos pos, BlockState state) {
        return read(level, pos, state, new BlockPos.MutableBlockPos());
    }

    /**
     * Looks at the six neighbors of a leaf block, using a position holder
     * the caller keeps. A caller that reads many leaf blocks in a row (the
     * leaf model, once per leaf block of a chunk) passes the same holder
     * every time, so reading makes no garbage at all.
     *
     * @param level the blocks around (a chunk being built, or a world)
     * @param pos   the leaf block
     * @param state the leaf block's state
     * @param near  a position holder to work with; what it held is lost
     * @return the packed surroundings, see the class notes
     */
    public static int read(BlockGetter level, BlockPos pos, BlockState state, BlockPos.MutableBlockPos near) {
        return read(level, pos, state, near, null);
    }

    /**
     * Looks at the six neighbors of a leaf block at a time of the year
     * when leaf blocks may show few leaves or none.
     *
     * @param level the blocks around (a chunk being built, or a world)
     * @param pos   the leaf block
     * @param state the leaf block's state
     * @param near  a position holder to work with; what it held is lost
     * @param cover says for each neighboring leaf block how much of it is
     *              there; null if all leaf blocks are in full leaf
     * @return the packed surroundings, see the class notes
     */
    public static int read(BlockGetter level, BlockPos pos, BlockState state, BlockPos.MutableBlockPos near,
                           @Nullable LeafCover cover) {
        int ownDepth = depth(state);
        int deepest = ownDepth;
        int open = 0;
        int wood = 0;
        int woodSides = 0;
        int fullLeaf = 0;
        int heart = 0;
        // For hold(): how many sides a leaf block or a full block stands on, and whether the block can be a tip at all.
        int held = 0;
        boolean tip = true;
        boolean loaded = false;
        boolean sheltered = true;
        boolean reaches = false;
        boolean heartBare = false;
        for (Direction direction : DIRECTIONS) {
            near.setWithOffset(pos, direction);
            BlockState other = level.getBlockState(near);
            boolean covered;
            if (other.getBlock() instanceof LeavesBlock) {
                int there = cover == null ? COVERS : cover.leaves(other, near.getX(), near.getY(), near.getZ());
                covered = there != NOTHING;
                if (there == COVERS) {
                    fullLeaf |= 1 << direction.ordinal();
                }
                held++;
                int depth = depth(other);
                if (depth < ownDepth) {
                    // A leaf block further out hangs on to this one.
                    tip = false;
                }
                if (depth > deepest) {
                    deepest = depth;
                    heart = 1 + direction.ordinal();
                    heartBare = there == NOTHING;
                }
            } else {
                covered = other.isSolidRender(level, near);
                sheltered &= covered;
                if (covered) {
                    held++;
                } else if (TreeHelper.isBranch(other)) {
                    woodSides |= 1 << direction.ordinal();
                    if (wood == 0) {
                        wood = 1 + direction.ordinal();
                        reaches = reaches(level, pos, state, other, direction);
                    }
                }
                if (direction == Direction.UP && !covered && !other.isAir()) {
                    loaded = true;
                }
            }
            if (!covered) {
                open |= 1 << direction.ordinal();
            }
        }
        int hold = tip && !loaded && (held != 0 || woodSides != 0) ? 1 + held : 0;
        return open | wood << WOOD_SHIFT | heart << HEART_SHIFT | (loaded ? LOADED_BIT : 0) | (sheltered ? SHELTERED_BIT : 0)
                | (reaches ? REACHES_BIT : 0) | (heartBare ? HEART_BARE_BIT : 0)
                | woodSides << WOOD_SIDES_SHIFT | fullLeaf << FULL_LEAF_SHIFT | hold << HOLD_SHIFT;
    }

    /**
     * How a leaf block is held in its crown, whatever the season: the
     * answer {@link #read} packs for the block itself ({@link #hold(int)}),
     * worked out for a neighbor of the block that is being read. A leaf
     * spot that is drawn smaller than a block asks this about each whole
     * neighbor it leans on, to learn whether that neighbor is drawn as a
     * whole block or as a small tip like itself.
     *
     * <p>Only blocks are looked at, not their leaves: a leaf block counts
     * the same in summer and in winter. So a tip of the crown is the same
     * tip all year, and the answer for a block is the same whoever asks.</p>
     *
     * @param level the blocks around
     * @param pos   the leaf block asked about
     * @param state its state
     * @param near  a position holder to work with; what it held is lost.
     *              It must not be the object passed as {@code pos}.
     * @return 0 if the block is never drawn smaller than a whole block
     *         while in full leaf; else 1 plus the number of its sides on
     *         which a leaf block or a full block stands
     */
    public static int hold(BlockGetter level, BlockPos pos, BlockState state, BlockPos.MutableBlockPos near) {
        int ownDepth = depth(state);
        int held = 0;
        boolean wood = false;
        for (Direction direction : DIRECTIONS) {
            near.setWithOffset(pos, direction);
            BlockState other = level.getBlockState(near);
            if (other.getBlock() instanceof LeavesBlock) {
                if (depth(other) < ownDepth) {
                    return 0;
                }
                held++;
            } else if (other.isSolidRender(level, near)) {
                held++;
            } else if (direction == Direction.UP && !other.isAir()) {
                // Something rests on top (see loaded).
                return 0;
            } else if (TreeHelper.isBranch(other)) {
                wood = true;
            }
        }
        return held != 0 || wood ? 1 + held : 0;
    }

    /**
     * Whether a branch next to a leaf block has wood right at the side
     * the two share.
     *
     * <p>A branch of Dynamic Trees is a stick through the middle of its
     * block, so its bark usually lies some pixels behind the block's side.
     * Two kinds of branch do come all the way: one so thick that it fills
     * its block, and a thin one that Dynamic Trees joins to its leaves
     * with a stub. Dynamic Trees decides about the stub by asking the leaf
     * block which radius it wants to be joined with; the same question is
     * asked here, so the answer is the one the branch is drawn by.</p>
     *
     * @param level     the blocks around
     * @param pos       the leaf block
     * @param state     the leaf block's state
     * @param branch    the branch next to it
     * @param direction the side of the leaf block the branch is on
     */
    private static boolean reaches(BlockGetter level, BlockPos pos, BlockState state, BlockState branch, Direction direction) {
        BranchBlock wood = TreeHelper.getBranch(branch);
        if (wood == null) {
            return false;
        }
        int radius = wood.getRadius(branch);
        if (radius >= FULL_RADIUS) {
            return true;
        }
        return state.getBlock() instanceof DynamicLeavesBlock leaves
                && leaves.getRadiusForConnection(state, level, pos, wood, direction.getOpposite(), radius) > 0;
    }

    /**
     * Packs surroundings by hand. For tests.
     *
     * @param open   the open sides, one bit per direction
     * @param wood   the side a branch touches, or null
     * @param heart  the side toward the inside of the crown, or null
     * @param loaded whether something rests on top
     */
    public static int of(int open, @Nullable Direction wood, @Nullable Direction heart, boolean loaded) {
        return (open & OPEN_MASK)
                | (wood == null ? 0 : 1 + wood.ordinal()) << WOOD_SHIFT
                | (heart == null ? 0 : 1 + heart.ordinal()) << HEART_SHIFT
                | (loaded ? LOADED_BIT : 0);
    }

    /**
     * The same surroundings, with the branch that touches the block
     * marked as having wood right at the block's side or not
     * ({@link #woodReaches}). For tests.
     */
    public static int woodReaches(int surround, boolean reaches) {
        return reaches ? surround | REACHES_BIT : surround & ~REACHES_BIT;
    }

    /**
     * The same surroundings, with the leaf block toward the heart marked
     * as having leaves or none to speak of ({@link #heartBare}). For tests.
     */
    public static int heartBare(int surround, boolean bare) {
        return bare ? surround | HEART_BARE_BIT : surround & ~HEART_BARE_BIT;
    }

    /**
     * The same surroundings, marked as sheltered: every neighbor is a leaf
     * block or a full block. For tests.
     */
    public static int sheltered(int surround, boolean sheltered) {
        return sheltered ? surround | SHELTERED_BIT : surround & ~SHELTERED_BIT;
    }

    /**
     * Whether the block sits inside its crown: each of its six neighbors
     * is a leaf block or a full, solid block. In full leaf such a block is
     * buried and shows nothing. While leaves fall or come back it can be
     * seen through its neighbors, but only from afar and in part, so it is
     * drawn from fewer pieces.
     */
    public static boolean sheltered(int surround) {
        return (surround & SHELTERED_BIT) != 0;
    }

    /** The open sides, one bit per direction. */
    public static int open(int surround) {
        return surround & OPEN_MASK;
    }

    /** How many of the six sides are open. */
    public static int openCount(int surround) {
        return Integer.bitCount(surround & OPEN_MASK);
    }

    /** Whether the side in a direction is open. */
    public static boolean isOpen(int surround, Direction direction) {
        return (surround & 1 << direction.ordinal()) != 0;
    }

    /** The side on which a branch touches the block, or null. */
    @Nullable
    public static Direction wood(int surround) {
        int code = surround >> WOOD_SHIFT & 7;
        return code == 0 ? null : DIRECTIONS[code - 1];
    }

    /**
     * Whether the branch that touches the block ({@link #wood}) has wood
     * right at the side the two share: a thin branch that Dynamic Trees
     * joins to its leaves with a stub, or one so thick that it fills its
     * block. False for a thicker branch, whose bark lies behind the side,
     * and when no branch touches the block.
     *
     * <p>A mini branch that grows from the branch starts at the side in
     * the first case and has to reach back into the wood in the second
     * ({@link MiniBranch}).</p>
     */
    public static boolean woodReaches(int surround) {
        return (surround & REACHES_BIT) != 0;
    }

    /** The side toward the inside of the crown, or null if no neighbor lies deeper. */
    @Nullable
    public static Direction heart(int surround) {
        int code = surround >> HEART_SHIFT & 7;
        return code == 0 ? null : DIRECTIONS[code - 1];
    }

    /**
     * Whether the leaf block toward the heart has no leaves to speak of at
     * the moment: none, buds, or only a last or first few. A small clump
     * of last or first leaves that would sit against it would hang in the
     * air, so it is not drawn.
     */
    public static boolean heartBare(int surround) {
        return (surround & HEART_BARE_BIT) != 0;
    }

    /**
     * Whether the side this block hangs on to ({@link #support}) is a leaf
     * block that has no leaves to speak of at the moment. Never true for a
     * block that hangs on to wood.
     */
    public static boolean supportBare(int surround) {
        return (surround >> WOOD_SHIFT & 7) == 0 && (surround >> HEART_SHIFT & 7) != 0 && (surround & HEART_BARE_BIT) != 0;
    }

    /** The sides on which a branch of the tree touches the block, one bit per direction. */
    public static int woodSides(int surround) {
        return surround >> WOOD_SIDES_SHIFT & OPEN_MASK;
    }

    /**
     * The sides on which a leaf block in full leaf stands, one bit per
     * direction. Such a neighbor is drawn as a whole block unless it is a
     * small tip of the crown ({@link #hold(BlockGetter, BlockPos, BlockState, BlockPos.MutableBlockPos)}).
     */
    public static int fullLeafSides(int surround) {
        return surround >> FULL_LEAF_SHIFT & OPEN_MASK;
    }

    /**
     * How the block is held in its crown, whatever the season. The shapes
     * that draw the tips of a crown smaller ({@link ShapeRules#grownSize})
     * go by this number.
     *
     * <p>0: the block is never drawn smaller than a whole block while in
     * full leaf. That is so when a leaf block further out hangs on to it
     * (one with a lower supply number of Dynamic Trees, {@link #depth}):
     * a leaf block must never be smaller than one further out. It is also
     * so when something rests on top (a layer of snow), and when the block
     * touches nothing at all.</p>
     *
     * <p>Otherwise 1 plus the number of its sides on which a leaf block
     * (with or without leaves) or a full, solid block stands: 1 for a
     * block that only touches a branch, 7 for one that is buried.</p>
     */
    public static int hold(int surround) {
        return surround >> HOLD_SHIFT & 7;
    }

    /** The same surroundings with another answer to {@link #hold(int)}. For tests. */
    public static int withHold(int surround, int hold) {
        return surround & ~(7 << HOLD_SHIFT) | (hold & 7) << HOLD_SHIFT;
    }

    /** The same surroundings with other {@link #woodSides}. For tests. */
    public static int withWoodSides(int surround, int sides) {
        return surround & ~(OPEN_MASK << WOOD_SIDES_SHIFT) | (sides & OPEN_MASK) << WOOD_SIDES_SHIFT;
    }

    /** Whether something that is not a leaf rests on top (a layer of snow, say). */
    public static boolean loaded(int surround) {
        return (surround & LOADED_BIT) != 0;
    }

    /** The order in which covered sides are tried as a support: below first, above last. */
    private static final Direction[] SUPPORT_ORDER = {
            Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP};

    /**
     * The side on which this leaf block hangs on to its tree: the side a
     * branch touches, or else the side toward the heart of the leaf
     * cluster, or else any covered side (the one below first). Null for a
     * leaf block that touches nothing at all.
     *
     * <p>A leaf block that is drawn smaller than a full block is moved
     * against this side, so that it sits on its branch and does not hang
     * in the air.</p>
     */
    @Nullable
    public static Direction support(int surround) {
        Direction side = wood(surround);
        if (side == null) {
            side = heart(surround);
        }
        if (side == null) {
            for (Direction candidate : SUPPORT_ORDER) {
                if ((surround & 1 << candidate.ordinal()) == 0) {
                    return candidate;
                }
            }
        }
        return side;
    }

    /**
     * The direction a twig in this block grows in: away from the side the
     * block hangs on to ({@link #support}), or upward if there is none.
     */
    public static Direction grow(int surround) {
        Direction from = support(surround);
        return from == null ? Direction.UP : from.getOpposite();
    }

    /**
     * How deep in the crown a leaf block sits: the supply number Dynamic
     * Trees keeps in the block's {@code distance}, 1 at the far edge of
     * the crown and higher toward the twig; 1 for blocks without one.
     */
    public static int depth(BlockState state) {
        return state.hasProperty(LeavesBlock.DISTANCE) ? state.getValue(LeavesBlock.DISTANCE) : 1;
    }
}
