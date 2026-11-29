package io.github.superveryfastcar.dynamicleaves.season;

/**
 * When one kind of tree sheds its leaves.
 *
 * <p>The spots of a tree always go in the same order: in autumn the far
 * edge of the crown first, so that the last leaves hang on at the twigs;
 * in spring the twigs first. (Up to 0.7 a kind could be set to lose the
 * leaves at its twigs first, {@code inside_out}; no kind used it, and it
 * was taken out in 0.8.0.)</p>
 *
 * @param startDay how many days after the first trees this kind starts, in
 *                 autumn with the fall of its leaves and in spring with its
 *                 buds; 0 for the earliest kind. May have a fraction.
 */
public record LeafSchedule(double startDay) {

    /** The latest start a kind may have, in days. */
    public static final double MAX_START_DAY = 60.0;

    /** Forces the start into its allowed range; a start that is not a number becomes 0. */
    public LeafSchedule {
        startDay = Double.isNaN(startDay) ? 0.0 : Math.max(0.0, Math.min(MAX_START_DAY, startDay));
    }
}
