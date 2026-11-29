package io.github.superveryfastcar.dynamicleaves.client.sprite;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Arrays;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.neoforged.neoforge.client.ClientHooks;

/**
 * A thinned leaf picture in the block sheet whose smaller versions for far
 * away keep as many leaves as the full-size one. {@link LeafPartsSource}
 * hands every leaf picture with leaves gone to the game as one of these.
 *
 * <p>This came from Seasons, whose own bare trees needed it too; it moved
 * here in 0.8.0, when Seasons left bare trees to Dynamic Leaves
 * (coolcritter22, 2026-11-29). It works as before.</p>
 *
 * <h2>Why</h2>
 * For blocks further away the game draws smaller copies of each texture
 * ("mipmaps"), each made by averaging 2 by 2 pixels of the one before.
 * Leaves are drawn see-through wherever a pixel is less than half opaque.
 * A thinned picture has many single leaf pixels; averaged with their
 * see-through neighbours they drop below half, so at a distance bare and
 * half-bare trees would lose nearly all their remaining leaves, and late
 * autumn would look barer far away than close up.
 *
 * <h2>How</h2>
 * The smaller copies are made here instead: each is the plain average of
 * the one before (colors weighted by opacity, so see-through pixels do not
 * darken them), and then its opacity is raised just enough that the same
 * share of pixels as in the full-size picture stays at least half opaque.
 * This keeps the crown about as dense from afar as from close by.
 */
final class CoverageKeepingContents extends SpriteContents {

    /** The opacity at which the game's leaf drawing stops showing a pixel (just under half). */
    private static final int CUTOFF = 128;

    /**
     * @param name  the picture's name in the block sheet
     * @param image the full-size thinned picture, square
     */
    CoverageKeepingContents(ResourceLocation name, NativeImage image) {
        super(name, new FrameSize(image.getWidth(), image.getHeight()), image, ResourceMetadata.EMPTY);
    }

    @Override
    public void increaseMipLevel(int mipLevel) {
        if (mipLevel + 1 <= byMipLevel.length) {
            return;
        }
        NativeImage[] levels = new NativeImage[mipLevel + 1];
        System.arraycopy(byMipLevel, 0, levels, 0, byMipLevel.length);
        float coverage = coverage(levels[0]);
        // NeoForge's limit for textures of unusual sizes; levels past it
        // stay empty, as in the game's own code.
        int maxLevel = ClientHooks.getMaxMipmapLevel(levels[0].getWidth(), levels[0].getHeight());
        for (int level = byMipLevel.length; level <= mipLevel; level++) {
            NativeImage previous = levels[level - 1];
            NativeImage next = new NativeImage(Math.max(1, previous.getWidth() >> 1), Math.max(1, previous.getHeight() >> 1), false);
            if (level <= maxLevel) {
                halve(previous, next);
                keepCoverage(next, coverage);
            }
            levels[level] = next;
        }
        byMipLevel = levels;
    }

    /** The share of pixels that the game shows (at least half opaque). */
    static float coverage(NativeImage image) {
        int shown = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getPixelRGBA(x, y) >>> 24 >= CUTOFF) {
                    shown++;
                }
            }
        }
        return shown / (float) (image.getWidth() * image.getHeight());
    }

    /**
     * Writes the average of each 2 by 2 block of {@code from} into one pixel
     * of {@code to}. Opacity is the plain average. Colors are averaged in
     * linear light (gamma 2.2) and weighted by opacity, so see-through
     * pixels add nothing to the color.
     */
    private static void halve(NativeImage from, NativeImage to) {
        for (int y = 0; y < to.getHeight(); y++) {
            for (int x = 0; x < to.getWidth(); x++) {
                float alpha = 0.0F;
                float[] channel = new float[3];
                for (int dy = 0; dy < 2; dy++) {
                    for (int dx = 0; dx < 2; dx++) {
                        int pixel = from.getPixelRGBA(Math.min(from.getWidth() - 1, x * 2 + dx),
                                Math.min(from.getHeight() - 1, y * 2 + dy));
                        float a = (pixel >>> 24) / 255.0F;
                        alpha += a;
                        for (int c = 0; c < 3; c++) {
                            channel[c] += a * (float) Math.pow(((pixel >>> (8 * c)) & 0xFF) / 255.0, 2.2);
                        }
                    }
                }
                int out = Math.round(alpha / 4.0F * 255.0F) << 24;
                for (int c = 0; c < 3; c++) {
                    float linear = alpha > 0.0F ? channel[c] / alpha : 0.0F;
                    out |= Math.min(255, Math.round((float) Math.pow(linear, 1.0 / 2.2) * 255.0F)) << (8 * c);
                }
                to.setPixelRGBA(x, y, out);
            }
        }
    }

    /**
     * Raises the opacity of a smaller copy so that the given share of its
     * pixels is at least half opaque: all opacities are multiplied by the
     * factor that lifts the pixel at that rank to exactly half. Opacity is
     * only ever raised, never lowered.
     */
    static void keepCoverage(NativeImage image, float coverage) {
        int width = image.getWidth();
        int count = width * image.getHeight();
        int wanted = Math.round(coverage * count);
        if (wanted == 0) {
            return;
        }
        int[] alphas = new int[count];
        for (int i = 0; i < count; i++) {
            alphas[i] = image.getPixelRGBA(i % width, i / width) >>> 24;
        }
        Arrays.sort(alphas);
        int atRank = alphas[count - wanted];
        if (atRank >= CUTOFF || atRank == 0) {
            return;
        }
        float factor = CUTOFF / (float) atRank;
        for (int i = 0; i < count; i++) {
            int x = i % width;
            int y = i / width;
            int pixel = image.getPixelRGBA(x, y);
            int alpha = Math.min(255, (int) Math.ceil((pixel >>> 24) * factor));
            image.setPixelRGBA(x, y, alpha << 24 | (pixel & 0x00FFFFFF));
        }
    }
}
