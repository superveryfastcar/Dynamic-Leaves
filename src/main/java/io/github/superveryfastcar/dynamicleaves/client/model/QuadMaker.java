package io.github.superveryfastcar.dynamicleaves.client.model;

import io.github.superveryfastcar.dynamicleaves.shape.MiniBranch;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.joml.Vector3f;

/**
 * Makes the faces of the pieces a leaf block is drawn from: outer faces,
 * inner planes, cards, clumps, leaf boxes and the boxes of mini branches (see
 * {@link io.github.superveryfastcar.dynamicleaves.shape.Recipe}).
 *
 * <p>All measures are in pixels of a block, 0 to 16 from one side to the
 * other. A face is given by four corners, counter-clockwise as seen from
 * its front; the game only draws a face from its front, so every piece that
 * is seen from both sides is made of two faces back to back.</p>
 *
 * <p>The faces made here are kept by the model and handed out again and
 * again, so nothing in this class runs while a chunk is being built, except
 * the first time a piece is needed.</p>
 */
final class QuadMaker {

    /** The corners of a whole picture (bottom left, bottom right, top right, top left): across and down, in 16ths. */
    private static final float[] PICTURE_U = {0, 16, 16, 0};
    private static final float[] PICTURE_V = {16, 16, 0, 0};

    /** The six directions, and for each the axis it lies along (0 = x, 1 = y, 2 = z). */
    private static final Direction[] DIRECTIONS = Direction.values();

    /** Where on the bark picture the main twig is shown: the same two columns Dynamic Trees shows on its thinnest branch. */
    private static final int BARK_MIDDLE = 7;

    /** How far apart, across and down the bark picture, the strips of the thinner twigs lie. */
    private static final int BARK_STEP = 4;

    // LOOK TEST KNOBS (2026-12-10, not for a release): read once from the environment so that
    // one build can take pictures of several ways to light and lay the leaf pictures.
    /** Whether the outer faces of whole blocks are turned per block (the old way) or all lie the same way. */
    static final boolean DEV_TURN = !"0".equals(System.getenv("DL_TURN"));
    /** How bright the pieces inside a leaf block are drawn, 0 to 1, or below 0 for the game's own soft shadows. */
    static final float DEV_INNER = knob("DL_INNER", -1.0F);
    /** How bright a floor is drawn: the face of a whole block under a leaf box. */
    static final float DEV_FLOOR = knob("DL_FLOOR", 1.0F);
    /** Whether a leaf box gets planes through its middle, like a whole block. */
    static final boolean DEV_BOX_PLANES = "1".equals(System.getenv("DL_BOXPLANES"));

    /** Whether whole blocks carry their slanted leaf cards. */
    static final boolean DEV_CARDS = !"0".equals(System.getenv("DL_CARDS"));

    /** Whether the planes inside a leaf block show the filled picture, which nothing can be seen through. */
    static final boolean DEV_BACK = "1".equals(System.getenv("DL_BACK"));

    /** Whether a leaf box's faces on its joined sides take the game's soft shadows, like a whole leaf block's. */
    static final boolean DEV_BOX_AO = "1".equals(System.getenv("DL_BOXAO"));

    private static float knob(String name, float standard) {
        String value = System.getenv(name);
        return value == null || value.isEmpty() ? standard : Float.parseFloat(value);
    }

    private QuadMaker() {
    }

    /**
     * One outer face of the block's cube.
     *
     * @param sprite the leaf texture
     * @param side   which side of the cube
     * @param turn   by how many quarter turns the picture is turned, so
     *               that neighboring faces do not repeat each other
     * @param tint   the tint number of the leaf block's own faces
     */
    static BakedQuad face(TextureAtlasSprite sprite, Direction side, int turn, int tint) {
        Vector3f[] corners = switch (side) {
            case DOWN -> new Vector3f[] {at(0, 0, 0), at(16, 0, 0), at(16, 0, 16), at(0, 0, 16)};
            case UP -> new Vector3f[] {at(0, 16, 16), at(16, 16, 16), at(16, 16, 0), at(0, 16, 0)};
            case NORTH -> new Vector3f[] {at(16, 0, 0), at(0, 0, 0), at(0, 16, 0), at(16, 16, 0)};
            case SOUTH -> new Vector3f[] {at(0, 0, 16), at(16, 0, 16), at(16, 16, 16), at(0, 16, 16)};
            case WEST -> new Vector3f[] {at(0, 0, 0), at(0, 0, 16), at(0, 16, 16), at(0, 16, 0)};
            case EAST -> new Vector3f[] {at(16, 0, 16), at(16, 0, 0), at(16, 16, 0), at(16, 16, 16)};
        };
        if (!DEV_TURN) {
            turn = 0;
        }
        float[] u = new float[4];
        float[] v = new float[4];
        for (int i = 0; i < 4; i++) {
            u[i] = PICTURE_U[i + turn & 3];
            v[i] = PICTURE_V[i + turn & 3];
        }
        return quad(sprite, corners, u, v, tint, true, true);
    }

    /**
     * An inner plane through the middle of the block, seen from both sides.
     *
     * @param sprite the leaf texture
     * @param axis   the axis the plane lies across: 0 = x (it faces west
     *               and east), 1 = y, 2 = z
     * @param turn   by how many quarter turns the picture is turned
     * @param tint   the tint number of the leaf block's own faces
     * @return two faces, back to back
     */
    static BakedQuad[] plane(TextureAtlasSprite sprite, int axis, int turn, int tint) {
        Vector3f[] corners = switch (axis) {
            case 0 -> new Vector3f[] {at(8, 0, 16), at(8, 0, 0), at(8, 16, 0), at(8, 16, 16)};
            case 1 -> new Vector3f[] {at(0, 8, 16), at(16, 8, 16), at(16, 8, 0), at(0, 8, 0)};
            default -> new Vector3f[] {at(0, 0, 8), at(16, 0, 8), at(16, 16, 8), at(0, 16, 8)};
        };
        float[] u = new float[4];
        float[] v = new float[4];
        float[] backU = new float[4];
        float[] backV = new float[4];
        for (int i = 0; i < 4; i++) {
            u[i] = PICTURE_U[i + turn & 3];
            v[i] = PICTURE_V[i + turn & 3];
            backU[i] = PICTURE_U[3 - i + turn & 3];
            backV[i] = PICTURE_V[3 - i + turn & 3];
        }
        boolean own = DEV_INNER >= 0.0F;
        float bright = own ? DEV_INNER : 1.0F;
        return new BakedQuad[] {
                quad(sprite, corners, u, v, tint, true, !own, bright),
                quad(sprite, new Vector3f[] {corners[3], corners[2], corners[1], corners[0]}, backU, backV, tint, true, !own, bright)};
    }

    /**
     * A leaf card: an upright plane with a round leaf picture that stands
     * at a slant and reaches out past the block, seen from both sides.
     *
     * <p>The card is turned 22.5 degrees off the block's sides, plus a
     * quarter of a quarter turn per variant, and the second card of a
     * block stands across the first. It is never at 45 degrees, where the
     * cards of diagonal neighbors would lie in the same plane and flicker.
     * It also sits a pixel or so off the middle, a different way per
     * variant.</p>
     *
     * @param sprite  the card picture, twice as wide and tall as a leaf texture
     * @param variant the position's variant, 0 to 15
     * @param index   0 for the first card of a block, 1 for the second
     * @param width   how wide the card is, in pixels
     * @param height  how tall the card is, in pixels
     * @param tint    the tint number of the leaf block's own faces
     * @return two faces, back to back
     */
    static BakedQuad[] card(TextureAtlasSprite sprite, int variant, int index, int width, int height, int tint) {
        double angle = Math.toRadians(22.5 + 45.0 * (variant & 3) + 90.0 * index);
        float halfX = (float) Math.cos(angle) * width / 2.0F;
        float halfZ = (float) Math.sin(angle) * width / 2.0F;
        float middleX = 8.0F + ((variant >> 2 & 1) * 2 - 1) * (index == 0 ? 1.0F : -1.5F);
        float middleZ = 8.0F + ((variant >> 3 & 1) * 2 - 1) * (index == 0 ? 1.5F : -1.0F);
        float middleY = 8.0F + index;
        float low = middleY - height / 2.0F;
        float high = middleY + height / 2.0F;
        // The card shows the middle part of its picture at the same size as
        // the leaves on the block's faces: 32 pixels of picture would fill a
        // card 32 wide. Positions in the picture are in 16ths of it.
        float left = (32 - width) / 4.0F;
        float top = (32 - height) / 4.0F;
        Vector3f a = at(middleX - halfX, low, middleZ - halfZ);
        Vector3f b = at(middleX + halfX, low, middleZ + halfZ);
        Vector3f c = at(middleX + halfX, high, middleZ + halfZ);
        Vector3f d = at(middleX - halfX, high, middleZ - halfZ);
        return twoSided(sprite, a, b, c, d, left, 16.0F - left, 16.0F - top, top, tint, false, true);
    }

    /**
     * A clump: a small cube of leaves. It sits against one side of the
     * block (its anchor), in the middle of that side, or in the middle of
     * the block if it has no anchor. Each of its faces shows the middle
     * of the leaf picture ({@link #cube}).
     *
     * @param sprite the leaf texture
     * @param size   the side of the cube in pixels
     * @param anchor the side of the block the cube sits against, or null
     * @param tint   the tint number of the leaf block's own faces
     * @return six faces, in the order of {@link Direction#ordinal()}, so
     *         that the caller can leave out one that cannot be seen
     */
    static BakedQuad[] clump(TextureAtlasSprite sprite, int size, @Nullable Direction anchor, int tint) {
        // The cube's extent along x, y and z.
        float[] lo = {8.0F - size / 2.0F, 8.0F - size / 2.0F, 8.0F - size / 2.0F};
        float[] hi = {8.0F + size / 2.0F, 8.0F + size / 2.0F, 8.0F + size / 2.0F};
        if (anchor != null) {
            int axis = anchor.getAxis().ordinal();
            if (anchor.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
                hi[axis] = 16.0F;
                lo[axis] = 16.0F - size;
            } else {
                lo[axis] = 0.0F;
                hi[axis] = size;
            }
        }
        return cube(sprite, lo, hi, tint);
    }

    /**
     * A tuft: a small cube of leaves on a mini branch. It sits in the
     * middle of the block across the direction the mini branch grows in,
     * and along that direction wherever the caller says: around the end of
     * the main twig.
     *
     * @param sprite the leaf texture
     * @param size   the side of the cube in pixels
     * @param grow   the direction the mini branch grows in
     * @param end    how far the cube's far face lies from the side of the
     *               block the mini branch grows from, in pixels
     *               ({@link MiniBranch#tuftEnd})
     * @param tint   the tint number of the leaf block's own faces
     * @return six faces, in the order of {@link Direction#ordinal()}
     */
    static BakedQuad[] tuft(TextureAtlasSprite sprite, int size, Direction grow, int end, int tint) {
        float[] lo = {8.0F - size / 2.0F, 8.0F - size / 2.0F, 8.0F - size / 2.0F};
        float[] hi = {8.0F + size / 2.0F, 8.0F + size / 2.0F, 8.0F + size / 2.0F};
        int axis = grow.getAxis().ordinal();
        if (grow.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
            lo[axis] = end - size;
            hi[axis] = end;
        } else {
            lo[axis] = 16.0F - end;
            hi[axis] = 16.0F - end + size;
        }
        return cube(sprite, lo, hi, tint);
    }

    /**
     * A cube of leaves inside the block. Each of its faces shows the
     * middle of the leaf picture, as much of it as the face is large,
     * wherever in the block the cube sits. The leaves of a picture go
     * from the outside in while they fall, so the middle is where its
     * last leaves are: a small cube stays a tuft of leaves and does not
     * end as a few specks from the picture's rim.
     *
     * @param lo where the cube starts along x, y and z, in pixels
     * @param hi where it ends
     * @return six faces, in the order of {@link Direction#ordinal()}
     */
    private static BakedQuad[] cube(TextureAtlasSprite sprite, float[] lo, float[] hi, int tint) {
        float x0 = lo[0];
        float x1 = hi[0];
        float y0 = lo[1];
        float y1 = hi[1];
        float z0 = lo[2];
        float z1 = hi[2];
        // Picture positions: across by x (or z on the west and east faces), down by height (or z on top and bottom),
        // each measured from the middle of the picture.
        float u0 = 8.0F - (x1 - x0) / 2.0F;
        float u1 = 8.0F + (x1 - x0) / 2.0F;
        float v0 = 8.0F - (y1 - y0) / 2.0F;
        float v1 = 8.0F + (y1 - y0) / 2.0F;
        float w0 = 8.0F - (z1 - z0) / 2.0F;
        float w1 = 8.0F + (z1 - z0) / 2.0F;
        float[] acrossX = {u0, u1, u1, u0};
        float[] acrossZ = {w0, w1, w1, w0};
        float[] downY = {v1, v1, v0, v0};
        float[] downZ = {w1, w1, w0, w0};
        BakedQuad[] faces = new BakedQuad[6];
        faces[Direction.DOWN.ordinal()] = quad(sprite, new Vector3f[] {at(x0, y0, z0), at(x1, y0, z0), at(x1, y0, z1), at(x0, y0, z1)},
                acrossX, new float[] {w0, w0, w1, w1}, tint, true, true);
        faces[Direction.UP.ordinal()] = quad(sprite, new Vector3f[] {at(x0, y1, z1), at(x1, y1, z1), at(x1, y1, z0), at(x0, y1, z0)},
                acrossX, downZ, tint, true, true);
        faces[Direction.NORTH.ordinal()] = quad(sprite, new Vector3f[] {at(x1, y0, z0), at(x0, y0, z0), at(x0, y1, z0), at(x1, y1, z0)},
                acrossX, downY, tint, true, true);
        faces[Direction.SOUTH.ordinal()] = quad(sprite, new Vector3f[] {at(x0, y0, z1), at(x1, y0, z1), at(x1, y1, z1), at(x0, y1, z1)},
                acrossX, downY, tint, true, true);
        faces[Direction.WEST.ordinal()] = quad(sprite, new Vector3f[] {at(x0, y0, z0), at(x0, y0, z1), at(x0, y1, z1), at(x0, y1, z0)},
                acrossZ, downY, tint, true, true);
        faces[Direction.EAST.ordinal()] = quad(sprite, new Vector3f[] {at(x1, y0, z1), at(x1, y0, z0), at(x1, y1, z0), at(x1, y1, z1)},
                acrossZ, downY, tint, true, true);
        return faces;
    }

    /**
     * A leaf box: the leaves of a spot that is drawn smaller than a whole
     * block ({@link io.github.superveryfastcar.dynamicleaves.shape.Recipe}).
     * Along each axis it runs the whole block if it is joined on both
     * sides, its size from the joined side if it is joined on one, and it
     * sits in the middle if it is joined on neither.
     *
     * <p>Each face shows the part of the leaf picture that a whole block
     * would show at the same place. So the faces of boxes that meet, and
     * of a box and the whole block next to it, carry on from one to the
     * other without a seam.</p>
     *
     * @param sprite the leaf texture
     * @param size   the size of the box in pixels
     * @param free   the sides the box is not joined on, one bit per
     *               direction in the order of {@link Direction#ordinal()}
     * @param tint   the tint number of the leaf block's own faces
     * @return six faces, in the order of {@link Direction#ordinal()}
     */
    static BakedQuad[] leafBox(TextureAtlasSprite sprite, TextureAtlasSprite inside, int size, int free, int tint) {
        float[] lo = new float[3];
        float[] hi = new float[3];
        for (Direction.Axis axis : Direction.Axis.values()) {
            int index = axis.ordinal();
            boolean low = (free & 1 << Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE).ordinal()) == 0;
            boolean high = (free & 1 << Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE).ordinal()) == 0;
            if (low && high) {
                lo[index] = 0.0F;
                hi[index] = 16.0F;
            } else if (low) {
                lo[index] = 0.0F;
                hi[index] = size;
            } else if (high) {
                lo[index] = 16.0F - size;
                hi[index] = 16.0F;
            } else {
                // Whole pixels, so that the pixels of the picture stay whole.
                lo[index] = (16 - size) / 2;
                hi[index] = lo[index] + size;
            }
        }
        java.util.List<BakedQuad> faces = new java.util.ArrayList<>(12);
        for (Direction side : DIRECTIONS) {
            // A face on a joined side lies in the side of the block and looks at the neighbor: with the look test
            // knob DL_BOXAO it takes the game's soft shadows there, exactly like that face of a whole leaf block.
            boolean joined = (free & 1 << side.ordinal()) == 0;
            faces.add(inPlace(sprite, side, lo, hi, tint, 1.0F, DEV_BOX_AO && joined));
        }
        if (DEV_BOX_PLANES) {
            // Like a whole block: a plane through the middle of the box across every axis on which it is thick enough.
            float inner = DEV_INNER >= 0.0F ? DEV_INNER : 1.0F;
            for (Direction.Axis axis : Direction.Axis.values()) {
                int index = axis.ordinal();
                if (hi[index] - lo[index] < 8.0F) {
                    continue;
                }
                float middle = (float) Math.floor((lo[index] + hi[index]) / 2.0F);
                float[] upTo = hi.clone();
                upTo[index] = middle;
                float[] from = lo.clone();
                from[index] = middle;
                faces.add(inPlace(inside, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE), lo, upTo, tint, inner));
                faces.add(inPlace(inside, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE), from, hi, tint, inner));
            }
        }
        return faces.toArray(new BakedQuad[0]);
    }

    /**
     * A floor: the face of a whole leaf block, drawn by the leaf box that
     * leans on it. It lies in the side of the box's block and looks into
     * that block, where the neighbor's own outer face would be.
     *
     * @param sprite the leaf texture
     * @param side   the side of the box's block the whole leaf block stands on
     * @param tint   the tint number of the leaf block's own faces
     */
    static BakedQuad floor(TextureAtlasSprite sprite, Direction side, int tint) {
        float[] lo = {0.0F, 0.0F, 0.0F};
        float[] hi = {16.0F, 16.0F, 16.0F};
        // Flat in the side of the block: a box with no depth, of which the face that looks back in is taken.
        int axis = side.getAxis().ordinal();
        float plane = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 16.0F : 0.0F;
        lo[axis] = plane;
        hi[axis] = plane;
        return inPlace(sprite, side.getOpposite(), lo, hi, tint, DEV_FLOOR);
    }

    /**
     * One face of a box of leaves that shows the part of the leaf picture
     * a whole block would show at the same place.
     *
     * <p>The face takes no soft shadows. The game works those out for a
     * face inside a block from the block itself, and a leaf block counts
     * as a full block there: every face of a small leaf spot would come
     * out much darker than the whole leaf blocks around it. Without them
     * it is as bright as a whole block's face in the open.</p>
     *
     * @param side which face of the box
     * @param lo   where the box starts along x, y and z, in pixels
     * @param hi   where it ends
     */
    private static BakedQuad inPlace(TextureAtlasSprite sprite, Direction side, float[] lo, float[] hi, int tint, float bright) {
        return inPlace(sprite, side, lo, hi, tint, bright, false);
    }

    /** As above; {@code occlusion} says whether the face takes the game's soft shadows. */
    private static BakedQuad inPlace(TextureAtlasSprite sprite, Direction side, float[] lo, float[] hi, int tint, float bright,
                                     boolean occlusion) {
        float[][] points = corners(side, lo, hi);
        Vector3f[] corners = new Vector3f[4];
        float[] u = new float[4];
        float[] v = new float[4];
        for (int i = 0; i < 4; i++) {
            float x = points[i][0];
            float y = points[i][1];
            float z = points[i][2];
            corners[i] = at(x, y, z);
            // The same picture positions face() gives the corners of a whole block's face, unturned.
            switch (side) {
                case DOWN -> {
                    u[i] = x;
                    v[i] = 16.0F - z;
                }
                case UP -> {
                    u[i] = x;
                    v[i] = z;
                }
                case NORTH -> {
                    u[i] = 16.0F - x;
                    v[i] = 16.0F - y;
                }
                case SOUTH -> {
                    u[i] = x;
                    v[i] = 16.0F - y;
                }
                case WEST -> {
                    u[i] = z;
                    v[i] = 16.0F - y;
                }
                case EAST -> {
                    u[i] = 16.0F - z;
                    v[i] = 16.0F - y;
                }
            }
        }
        return quad(sprite, corners, u, v, tint, true, occlusion, bright);
    }

    /**
     * One box of a mini branch ({@link MiniBranch}), in the bark of the
     * tree. The box is given in the mini branch's own frame, in which it
     * grows upward from the bottom face of the block; here it is turned so
     * that it grows in the given direction.
     *
     * <p>Bark is not tinted with the leaf color. Its faces are darkened by
     * the direction they face and take soft shadows, as the branches of
     * Dynamic Trees do, so that the two read as one piece of wood.</p>
     *
     * <h3>Which pixels of the bark</h3>
     * The grain of a bark picture runs from top to bottom. A box shows a
     * strip of it as wide as the box, with the grain along its long side,
     * one pixel of picture per pixel of the block. The main twig shows the
     * two columns in the middle of the picture, as the thinnest branch of
     * Dynamic Trees does. The thinner twigs each show another strip, so
     * that they do not all look the same. A twig longer than the picture
     * (one that starts inside the wood) shows the whole picture, a little
     * stretched.
     *
     * @param bark the bark picture of the tree
     * @param box  the box
     * @param grow the direction the mini branch grows in
     * @return the faces of the box that are drawn ({@link MiniBranch.Box#faces})
     */
    static BakedQuad[] box(TextureAtlasSprite bark, MiniBranch.Box box, Direction grow) {
        float[] lo = {box.x0(), box.y0(), box.z0()};
        float[] hi = {box.x1(), box.y1(), box.z1()};
        int along = box.along();
        float length = hi[along] - lo[along];
        float stretch = length > 16.0F ? 16.0F / length : 1.0F;
        // The strip: its left edge across the picture, and where it starts down the picture.
        float left = BARK_MIDDLE + BARK_STEP * box.strip() & 15;
        float top = box.strip() == 0 ? 0.0F : Math.min(BARK_STEP * box.strip(), 16.0F - length);
        // The far end of a twig shows a small square of bark, as the end of a branch of Dynamic Trees does.
        float endTop = box.strip() == 0 ? BARK_MIDDLE : top;
        BakedQuad[] quads = new BakedQuad[Integer.bitCount(box.faces())];
        int made = 0;
        for (Direction side : DIRECTIONS) {
            if (!box.has(side)) {
                continue;
            }
            float[][] points = corners(side, lo, hi);
            int across = side.getAxis().ordinal();
            Vector3f[] corners = new Vector3f[4];
            float[] u = new float[4];
            float[] v = new float[4];
            for (int i = 0; i < 4; i++) {
                float[] point = points[i];
                if (across != along) {
                    // A long side: the grain runs along the box, the strip's width lies across it.
                    int wide = 3 - across - along;
                    u[i] = left + point[wide] - lo[wide];
                    v[i] = top + (point[along] - lo[along]) * stretch;
                } else {
                    // An end.
                    int first = (along + 1) % 3;
                    int second = (along + 2) % 3;
                    u[i] = left + point[first] - lo[first];
                    v[i] = endTop + point[second] - lo[second];
                }
                corners[i] = turned(grow, point[0], point[1], point[2]);
            }
            quads[made++] = quad(bark, corners, u, v, -1, true, true);
        }
        return quads;
    }

    /**
     * The four corners of one face of a box, counter-clockwise as seen
     * from outside the box.
     *
     * @param side which face
     * @param lo   where the box starts along x, y and z
     * @param hi   where it ends
     * @return four points, each as x, y and z
     */
    private static float[][] corners(Direction side, float[] lo, float[] hi) {
        float x0 = lo[0];
        float x1 = hi[0];
        float y0 = lo[1];
        float y1 = hi[1];
        float z0 = lo[2];
        float z1 = hi[2];
        return switch (side) {
            case DOWN -> new float[][] {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}};
            case UP -> new float[][] {{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}};
            case NORTH -> new float[][] {{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}};
            case SOUTH -> new float[][] {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
            case WEST -> new float[][] {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}};
            case EAST -> new float[][] {{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}};
        };
    }

    // ------------------------------------------------------------------
    // Building blocks
    // ------------------------------------------------------------------

    /** A point given in pixels of a block. */
    private static Vector3f at(float x, float y, float z) {
        return new Vector3f(x / 16.0F, y / 16.0F, z / 16.0F);
    }

    /**
     * A point of a shape that grows upward from the block's bottom face,
     * turned so that the shape grows in the given direction instead.
     */
    private static Vector3f turned(Direction grow, float x, float y, float z) {
        return switch (grow) {
            case DOWN -> at(x, 16 - y, 16 - z);
            case SOUTH -> at(x, 16 - z, y);
            case NORTH -> at(x, z, 16 - y);
            case EAST -> at(y, 16 - x, z);
            case WEST -> at(16 - y, x, z);
            case UP -> at(x, y, z);
        };
    }

    /**
     * A flat piece seen from both sides. The corners go bottom left, bottom
     * right, top right, top left as seen from the front. {@code left} and
     * {@code right} are the picture's edges across, {@code bottom} and
     * {@code top} its edges down, in 16ths of the picture.
     */
    private static BakedQuad[] twoSided(TextureAtlasSprite sprite, Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                                        float left, float right, float bottom, float top, int tint, boolean shade, boolean occlusion) {
        return new BakedQuad[] {
                quad(sprite, new Vector3f[] {a, b, c, d}, new float[] {left, right, right, left},
                        new float[] {bottom, bottom, top, top}, tint, shade, occlusion),
                quad(sprite, new Vector3f[] {d, c, b, a}, new float[] {left, right, right, left},
                        new float[] {top, top, bottom, bottom}, tint, shade, occlusion)};
    }

    /**
     * One face.
     *
     * @param sprite    the picture
     * @param corners   four corners, counter-clockwise as seen from the front
     * @param u         each corner's place across the picture, in 16ths
     * @param v         each corner's place down the picture, in 16ths
     * @param tint      the tint number, or -1 for a picture shown as it is
     * @param shade     whether the face is darkened by the direction it faces
     * @param occlusion whether the face takes soft shadows from its neighbors
     */
    private static BakedQuad quad(TextureAtlasSprite sprite, Vector3f[] corners, float[] u, float[] v,
                                  int tint, boolean shade, boolean occlusion) {
        return quad(sprite, corners, u, v, tint, shade, occlusion, 1.0F);
    }

    /** One face, drawn at a share of its brightness (look test, see the knobs at the top). */
    private static BakedQuad quad(TextureAtlasSprite sprite, Vector3f[] corners, float[] u, float[] v,
                                  int tint, boolean shade, boolean occlusion, float bright) {
        Vector3f normal = new Vector3f(corners[1]).sub(corners[0]).cross(new Vector3f(corners[2]).sub(corners[0])).normalize();
        Direction facing = Direction.getNearest(normal.x, normal.y, normal.z);
        if (!occlusion && shade) {
            // The darkening by direction goes into the face's own color, with the game's numbers, and the game is
            // told to add none: the same picture as the game's own darkening (checked 2026-12-11, pixel for pixel),
            // but it does not depend on how a drawing mod treats faces without soft shadows.
            bright *= switch (facing) {
                case DOWN -> 0.5F;
                case UP -> 1.0F;
                case NORTH, SOUTH -> 0.8F;
                case WEST, EAST -> 0.6F;
            };
            shade = false;
        }
        int level = Math.round(255.0F * Math.max(0.0F, Math.min(1.0F, bright)));
        QuadBakingVertexConsumer baker = new QuadBakingVertexConsumer();
        baker.setSprite(sprite);
        baker.setTintIndex(tint);
        baker.setShade(shade);
        baker.setHasAmbientOcclusion(occlusion);
        baker.setDirection(facing);
        for (int i = 0; i < 4; i++) {
            baker.addVertex(corners[i].x, corners[i].y, corners[i].z)
                    .setColor(level, level, level, 255)
                    .setUv(sprite.getU(u[i] / 16.0F), sprite.getV(v[i] / 16.0F))
                    .setUv2(0, 0)
                    .setNormal(normal.x, normal.y, normal.z);
        }
        return baker.bakeQuad();
    }
}
