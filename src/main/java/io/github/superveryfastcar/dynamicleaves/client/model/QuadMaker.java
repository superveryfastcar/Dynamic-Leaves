package io.github.superveryfastcar.dynamicleaves.client.model;

import io.github.superveryfastcar.dynamicleaves.shape.MiniBranch;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeRules;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.joml.Vector3f;

/**
 * Makes the faces of the pieces a leaf spot with fewer leaves is drawn
 * from: leaf boxes, buds and the boxes of mini branches (see
 * {@link io.github.superveryfastcar.dynamicleaves.shape.Recipe}). A leaf
 * block in full leaf is the game's own and gets nothing from here.
 *
 * <p>All measures are in pixels of a block, 0 to 16 from one side to the
 * other. A face is given by four corners, counter-clockwise as seen from
 * its front; the game only draws a face from its front.</p>
 *
 * <p>The faces made here are kept by the model and handed out again and
 * again, so nothing in this class runs while a chunk is being built, except
 * the first time a piece is needed.</p>
 */
final class QuadMaker {

    /** The six directions, and for each the axis it lies along (0 = x, 1 = y, 2 = z). */
    private static final Direction[] DIRECTIONS = Direction.values();

    /** Where on the bark picture the main twig is shown: the same two columns Dynamic Trees shows on its thinnest branch. */
    private static final int BARK_MIDDLE = 7;

    /** How far apart, across and down the bark picture, the strips of the thinner twigs lie. */
    private static final int BARK_STEP = 4;

    private QuadMaker() {
    }

    /**
     * A bud: a small cube of leaves on the end of a mini branch, in the
     * days before the first leaves of spring. It sits in the middle of the
     * block across the direction the mini branch grows in, and along that
     * direction wherever the caller says: around the end of the main twig.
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
    static BakedQuad[] bud(TextureAtlasSprite sprite, int size, Direction grow, int end, int tint) {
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
     * wherever in the block the cube sits, so that a bud shows the dense
     * heart of the picture and not a few specks from its rim.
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
     * block ({@link io.github.superveryfastcar.dynamicleaves.shape.Recipe}),
     * where {@link ShapeRules#boxBounds} puts it.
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
    static BakedQuad[] leafBox(TextureAtlasSprite sprite, int size, int free, int tint) {
        float[] bounds = ShapeRules.boxBounds(size, free);
        float[] lo = {bounds[0], bounds[1], bounds[2]};
        float[] hi = {bounds[3], bounds[4], bounds[5]};
        BakedQuad[] faces = new BakedQuad[6];
        for (Direction side : DIRECTIONS) {
            // On a joined side the face lies in the side of the block and looks at the neighbor, like that face of
            // a whole leaf block. So it takes the game's soft shadows there, as a whole block's face does: seen
            // through the gaps of the faces in front of it, it is the same dark as the inside of any crown.
            boolean joined = (free & 1 << side.ordinal()) == 0;
            faces[side.ordinal()] = inPlace(sprite, side, lo, hi, tint, joined);
        }
        return faces;
    }

    /**
     * One face of a box of leaves that shows the part of the leaf picture
     * a whole block would show at the same place.
     *
     * <p>A face that is drawn back into its block must take no soft
     * shadows. The game works those out for a face inside a block from
     * the block itself, and a leaf block counts as a full block there:
     * the face would come out much darker than the whole leaf blocks
     * around it. Without them it is as bright as a whole block's face in
     * the open, and it is still darkened by the direction it faces, like
     * every face in the game. A face that lies in the side of its block
     * can take soft shadows as any whole block's face does.</p>
     *
     * @param side      which face of the box
     * @param lo        where the box starts along x, y and z, in pixels
     * @param hi        where it ends
     * @param occlusion whether the face takes soft shadows from its
     *                  neighbors; only for a face in the side of the block
     */
    private static BakedQuad inPlace(TextureAtlasSprite sprite, Direction side, float[] lo, float[] hi, int tint,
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
            // The picture positions the game gives the corners of a whole block's face.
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
        return quad(sprite, corners, u, v, tint, true, occlusion);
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
        Vector3f normal = new Vector3f(corners[1]).sub(corners[0]).cross(new Vector3f(corners[2]).sub(corners[0])).normalize();
        QuadBakingVertexConsumer baker = new QuadBakingVertexConsumer();
        baker.setSprite(sprite);
        baker.setTintIndex(tint);
        baker.setShade(shade);
        baker.setHasAmbientOcclusion(occlusion);
        baker.setDirection(Direction.getNearest(normal.x, normal.y, normal.z));
        for (int i = 0; i < 4; i++) {
            baker.addVertex(corners[i].x, corners[i].y, corners[i].z)
                    .setColor(255, 255, 255, 255)
                    .setUv(sprite.getU(u[i] / 16.0F), sprite.getV(v[i] / 16.0F))
                    .setUv2(0, 0)
                    .setNormal(normal.x, normal.y, normal.z);
        }
        return baker.bakeQuad();
    }
}
