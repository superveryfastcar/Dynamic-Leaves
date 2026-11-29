package io.github.superveryfastcar.dynamicleaves.season;

/**
 * Where one place stands in its leaf year at one step: in full leaf, bare,
 * or in one of the two windows in which leaves fall or come back, and how
 * far into that window. {@link LeafYear#momentAt} works it out;
 * {@link LeafClock#stage} turns it into what one leaf spot shows.
 *
 * <p>Times are in the units of {@link LeafClock}: {@link LeafClock#UNIT}
 * to a step of the leaf calendar.</p>
 *
 * @param phase  which part of its year the place is in
 * @param into   how many units ago the current window opened (0 outside a window)
 * @param window how many units the current window lasts (0 outside a window)
 */
public record LeafMoment(Phase phase, long into, long window) {

    /** The moment of a place in full leaf: summer, or wherever the leaves stay. */
    public static final LeafMoment FULL = new LeafMoment(Phase.FULL, 0, 0);

    /** The moment of a place whose trees are bare: winter. */
    public static final LeafMoment BARE = new LeafMoment(Phase.BARE, 0, 0);

    /** Which part of its year a place is in. */
    public enum Phase {
        /** The window at the start of the local spring: leaves come back. */
        RETURN,
        /** Between the two windows: every spot in full leaf. */
        FULL,
        /** The window at the end of the local autumn: leaves fall. */
        FALL,
        /** The local winter: every spot of a tree that sheds is bare. */
        BARE
    }

    /** Whether every spot of the place is in full leaf. */
    public boolean full() {
        return phase == Phase.FULL;
    }

    /** Whether every spot of a tree that sheds is bare. */
    public boolean bare() {
        return phase == Phase.BARE;
    }

    /** Whether leaves are falling: the place is in its autumn window. */
    public boolean falling() {
        return phase == Phase.FALL;
    }

    /** Whether the place is in one of its two windows, where what a spot shows moves on from step to step. */
    public boolean changing() {
        return phase == Phase.FALL || phase == Phase.RETURN;
    }
}
