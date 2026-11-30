package io.github.superveryfastcar.dynamicleaves.shape;

import io.github.superveryfastcar.dynamicleaves.util.PosHash;
import java.util.Arrays;

/**
 * The basic thinning of a leaf picture: in which order its leaf pixels
 * fall ({@link #fallOrder}), and the picture with a share of them gone
 * ({@link #stage}). {@link LeafPictures} builds the pictures of the year on
 * it. Plain arithmetic on pixel arrays, so it can be checked without a
 * running game.
 *
 * <p>This came from Seasons, whose own bare trees were built on it; it moved
 * here in 0.8.0, when Seasons left bare trees to Dynamic Leaves
 * (coolcritter22, 2026-11-29). The arithmetic is unchanged, so the pictures
 * are pixel for pixel the ones of 0.7. Seasons' flat twig pictures did not
 * come along: Dynamic Leaves' twigs are small branches in the tree's own
 * bark.</p>
 *
 * <h2>Which pixels go first</h2>
 * Every leaf pixel gets a fixed place in the order in which the leaves
 * fall. At stage {@code k} of {@code K} the first {@code k/K} of the leaf
 * pixels are gone, so every stage removes the same share and stage
 * {@code K} has no leaves left. The order mixes two kinds of noise:
 * <ul>
 *   <li>a smooth noise over patches about a quarter of the texture wide,
 *       so leaves fall in clumps and gaps open up, as on a real tree;</li>
 *   <li>a noise per pixel, so the edges of the gaps are ragged.</li>
 * </ul>
 * Both are worked out on a 16 by 16 grid laid over the texture, so a
 * texture from a resource pack with more pixels thins in the same blocky
 * way as the game's own 16 by 16 textures.
 *
 * <p>A removed pixel keeps its color and only becomes fully transparent.
 * With the game's "fast" leaves, which ignore transparency, the leaves
 * therefore look the same as always.</p>
 *
 * <p>Pixels are ints in the order the game's images use (alpha in the top
 * byte, then blue, green, red), one row after another.</p>
 */
public final class LeafThinning {

    /** How many patches across the texture the smooth noise has. */
    private static final int PATCHES = 4;

    /** How much of the order comes from the smooth noise; the rest is per pixel. */
    private static final float PATCH_WEIGHT = 0.6F;

    /** Keeps the noise per pixel apart from the smooth noise made from the same seed. */
    private static final long PIXEL_SALT = 0x5DEECE66DL;

    private LeafThinning() {
    }

    /**
     * The order in which the leaf pixels of a texture fall.
     *
     * @param pixels the texture, {@code size} by {@code size}
     * @param size   the texture's width and height in pixels
     * @param seed   makes different textures thin differently
     * @return per pixel a number from 0 (falls first) to just under 1
     *         (falls last), evenly spread over the leaf pixels; NaN for
     *         pixels that are not leaves (already transparent)
     */
    public static float[] fallOrder(int[] pixels, int size, long seed) {
        int count = size * size;
        float[] noise = new float[count];
        int[] leaves = new int[count];
        int leafCount = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int i = y * size + x;
                if (pixels[i] >>> 24 == 0) {
                    continue;
                }
                // Position on the 16 by 16 grid, from 0 to 16.
                float gx = (x + 0.5F) * 16.0F / size;
                float gy = (y + 0.5F) * 16.0F / size;
                noise[i] = PATCH_WEIGHT * patchNoise(gx * PATCHES / 16.0F, gy * PATCHES / 16.0F, seed)
                        + (1.0F - PATCH_WEIGHT) * PosHash.unit(PosHash.hash(seed ^ PIXEL_SALT, (int) gx, (int) gy));
                leaves[leafCount++] = i;
            }
        }
        // Rank the leaf pixels by their noise, so that the order is evenly
        // spread: the first tenth of them falls in the first tenth of the
        // fall, whatever the noise looked like. Ties are broken by position,
        // so the result never depends on the sort.
        int[] sorted = inOrder(noise, leaves, leafCount);
        float[] order = new float[count];
        Arrays.fill(order, Float.NaN);
        for (int rank = 0; rank < leafCount; rank++) {
            order[sorted[rank]] = rank / (float) leafCount;
        }
        return order;
    }

    /**
     * Puts places in the order of the numbers found there: the smallest
     * number first, equal numbers in the order of their places. That is
     * the order a sort by "number, then place" gives, and the result is
     * the same to the last place; but each place and its number are
     * packed into one whole number, and plain whole numbers are sorted,
     * with no boxed numbers and no comparison code. With the textures of
     * large resource packs (512 by 512 pixels and more) that saves seconds
     * at every loading of resources.
     *
     * <p>Public for the tests, which hold it against the sort it
     * replaced.</p>
     *
     * @param values the numbers; those at the listed places must be numbers (not NaN)
     * @param places the places to put in order, each from 0 to below the length of {@code values}
     * @param count  how many of the places, from the first, to put in order
     * @return a new array of {@code count} places, in order
     */
    public static int[] inOrder(float[] values, int[] places, int count) {
        long[] keys = new long[count];
        for (int i = 0; i < count; i++) {
            int place = places[i];
            // The number in the upper half, the place in the lower: places are never negative.
            keys[i] = (long) sortable(values[place]) << 32 | place;
        }
        Arrays.sort(keys);
        int[] sorted = new int[count];
        for (int i = 0; i < count; i++) {
            sorted[i] = (int) keys[i];
        }
        return sorted;
    }

    /**
     * The bits of a number turned so that, compared as whole numbers,
     * they come in the order {@link Float#compare} puts the numbers in
     * (minus zero before zero). For a number of zero or more the bits
     * already are in order; for a negative one all bits but the sign are
     * turned over, so that the larger the amount, the smaller the result.
     */
    private static int sortable(float value) {
        int bits = Float.floatToIntBits(value);
        return bits ^ (bits >> 31 & 0x7FFF_FFFF);
    }

    /**
     * One stage of the thinned texture: the leaf pixels whose turn in the
     * fall order has come are made fully transparent.
     *
     * @param pixels the original texture
     * @param order  the fall order from {@link #fallOrder} (or one made
     *               from it, see {@link LeafPictures#edgeOrder})
     * @param stage  how far the leaves have fallen, 1 to {@code stages}
     * @param stages the number of stages; at the last one no leaves are left
     * @return the new pixels
     */
    public static int[] stage(int[] pixels, float[] order, int stage, int stages) {
        int[] out = pixels.clone();
        float gone = stage / (float) stages;
        for (int i = 0; i < out.length; i++) {
            if (!Float.isNaN(order[i]) && order[i] < gone) {
                // Fallen: fully transparent, color kept (see the class notes).
                out[i] = pixels[i] & 0x00FFFFFF;
            }
        }
        return out;
    }

    /**
     * Smooth noise from 0 to 1 that repeats every {@link #PATCHES} units, so
     * the pattern runs on seamlessly into the next block.
     */
    private static float patchNoise(float u, float v, long seed) {
        int x0 = (int) Math.floor(u);
        int y0 = (int) Math.floor(v);
        float fx = smooth(u - x0);
        float fy = smooth(v - y0);
        float a = corner(x0, y0, seed);
        float b = corner(x0 + 1, y0, seed);
        float c = corner(x0, y0 + 1, seed);
        float d = corner(x0 + 1, y0 + 1, seed);
        float top = a + (b - a) * fx;
        float bottom = c + (d - c) * fx;
        return top + (bottom - top) * fy;
    }

    /** The random value at one corner of the noise's grid, repeating every {@link #PATCHES} corners. */
    private static float corner(int x, int y, long seed) {
        return PosHash.unit(PosHash.hash(seed, Math.floorMod(x, PATCHES), Math.floorMod(y, PATCHES)));
    }

    /** An S-shaped curve from 0 to 1, so the noise has no visible grid lines. */
    private static float smooth(float t) {
        return t * t * (3.0F - 2.0F * t);
    }
}
