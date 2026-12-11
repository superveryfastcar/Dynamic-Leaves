package io.github.superveryfastcar.dynamicleaves.client.model;

import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * The pictures one kind of leaf block is drawn from.
 *
 * @param leaf the leaf texture of the block itself. A leaf spot that is
 *             drawn smaller than a block, and a bud, show it as it is: the
 *             same leaves, only smaller (coolcritter22, 2026-12-10: decay
 *             is shown by size and color, never by thinned pictures).
 * @param bark the bark of the tree these leaves grow on, taken from the
 *             model of its branches, so that a mini branch is of the same
 *             wood as the branch it grows from; null if no bark could be
 *             found (then no mini branches are drawn)
 */
record LeafSprites(TextureAtlasSprite leaf, @Nullable TextureAtlasSprite bark) {
}
