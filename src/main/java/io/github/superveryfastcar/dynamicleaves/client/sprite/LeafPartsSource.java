package io.github.superveryfastcar.dynamicleaves.client.sprite;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.shape.CardPicture;
import io.github.superveryfastcar.dynamicleaves.shape.LeafPicture;
import io.github.superveryfastcar.dynamicleaves.shape.LeafPictures;
import io.github.superveryfastcar.dynamicleaves.shape.PictureShares;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.renderer.texture.atlas.sources.LazyLoadedImage;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent;

/**
 * Makes the extra pictures leaves are drawn with, while the game puts its
 * block pictures together into one large sheet (the block atlas).
 *
 * <p>For every leaf texture listed, it makes these pictures out of the
 * texture that is loaded at that moment:</p>
 * <ul>
 *   <li>the leaf pictures of the year ({@link LeafPicture}): the texture
 *       with a third, half and nearly all of its leaves gone for
 *       autumn, and with few and lighter leaves for spring;</li>
 *   <li>the round picture of a leaf card ({@link CardPicture}), in full
 *       leaf and for the first two pictures of autumn.</li>
 * </ul>
 * A resource pack that changes a leaf texture therefore changes all of
 * them with it, and nothing has to be drawn by hand.
 *
 * <p>The thinned pictures are handed to the game as
 * {@link CoverageKeepingContents}, so that their smaller copies for far
 * away keep their few leaves and do not fade to nothing.</p>
 *
 * <p>All pictures of one texture thin in the same order, and putting the
 * texture's pixels in that order is the costly part of making them. So
 * the pictures of a texture share what they are made from
 * ({@link Texture}): the first one that needs the order works it out, and
 * the others take it from there.</p>
 *
 * <h2>How to list a texture</h2>
 * In a file {@code assets/minecraft/atlases/blocks.json} (of this mod, of
 * another mod or of a resource pack; the game joins all of them):
 * <pre>
 * {"sources": [{"type": "dynamicleaves:leaf_parts", "leaves": [
 *     {"texture": "minecraft:block/oak_leaves"}
 * ]}]}
 * </pre>
 * {@code texture} is the leaf texture.
 *
 * <p>Next to {@code leaves}, a source may carry {@code "pictures"}: the
 * numbers the pictures of the year are made by ({@link PictureShares}),
 * for example {@code "pictures": {"thin": 0.25, "young_light": 1.2}}.
 * Numbers that are left out keep the mod's own values.</p>
 *
 * @param leaves   the listed leaf textures
 * @param pictures the numbers the pictures of the year are made by
 */
public record LeafPartsSource(List<Leaves> leaves, PictureShares pictures) implements SpriteSource {

    /** The name of this kind of source in atlas files. */
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(DynamicLeaves.MOD_ID, "leaf_parts");

    /** How many pictures are made from one leaf texture: the leaf pictures of the year and their cards. */
    private static final int PARTS_PER_TEXTURE = partsPerTexture();

    private static int partsPerTexture() {
        int parts = 0;
        for (int number = 0; number < LeafPicture.COUNT; number++) {
            LeafPicture which = LeafPicture.byNumber(number);
            parts += (which.suffix() != null ? 1 : 0) + (which.cardSuffix() != null ? 1 : 0);
        }
        return parts;
    }

    /**
     * One listed leaf texture.
     *
     * @param texture the leaf texture, as models name it ({@code minecraft:block/oak_leaves})
     */
    public record Leaves(ResourceLocation texture) {

        static final Codec<Leaves> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        ResourceLocation.CODEC.fieldOf("texture").forGetter(Leaves::texture))
                .apply(instance, Leaves::new));
    }

    /** How the source is read from an atlas file. */
    public static final MapCodec<LeafPartsSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    Codec.list(Leaves.CODEC).fieldOf("leaves").forGetter(LeafPartsSource::leaves),
                    PictureShares.CODEC.optionalFieldOf("pictures", PictureShares.DEFAULT).forGetter(LeafPartsSource::pictures))
            .apply(instance, LeafPartsSource::new));

    /** This kind of source, as the game knows it. */
    public static final SpriteSourceType TYPE = new SpriteSourceType(CODEC);

    /**
     * The textures listed at the last loading of resources. Filled while
     * the atlas is put together (on a worker thread) and taken by the leaf
     * models right after.
     */
    private static final Set<ResourceLocation> MADE = ConcurrentHashMap.newKeySet();

    /** Tells the game about this kind of source. */
    public static void register(RegisterSpriteSourceTypesEvent event) {
        event.register(ID, TYPE);
    }

    /** The name of the full card picture made for a leaf texture. */
    public static ResourceLocation cardName(ResourceLocation texture) {
        return cardName(texture, LeafPicture.FULL);
    }

    /**
     * The name of one of the leaf pictures of the year made for a leaf
     * texture; for {@link LeafPicture#FULL} the texture's own name.
     */
    public static ResourceLocation leafName(ResourceLocation texture, LeafPicture which) {
        return which.suffix() == null ? texture : texture.withSuffix(which.suffix());
    }

    /**
     * The name of the card picture that goes with one of the leaf pictures
     * of a leaf texture, or null if that picture has no card.
     */
    @Nullable
    public static ResourceLocation cardName(ResourceLocation texture, LeafPicture which) {
        return which.cardSuffix() == null ? null : texture.withSuffix(which.cardSuffix());
    }

    /**
     * Hands over the textures listed at the last loading of resources and
     * forgets them.
     */
    public static Set<ResourceLocation> takeMade() {
        Set<ResourceLocation> made = Set.copyOf(MADE);
        MADE.removeAll(made);
        return made;
    }

    @Override
    public void run(ResourceManager resourceManager, Output output) {
        for (Leaves entry : leaves) {
            ResourceLocation texture = entry.texture();
            ResourceLocation file = TEXTURE_ID_CONVERTER.idToFile(texture);
            Optional<Resource> resource = resourceManager.getResource(file);
            if (resource.isEmpty()) {
                // Leaves of a mod that is not installed: nothing to do.
                DynamicLeaves.LOGGER.debug("Dynamic Leaves: no texture {} to make leaf pictures from", file);
                continue;
            }
            // All pictures made from this texture read the same opened file and share its fall orders.
            Texture shared = new Texture(texture, new LazyLoadedImage(file, resource.get(), 1), pictures);
            for (int number = 0; number < LeafPicture.COUNT; number++) {
                LeafPicture which = LeafPicture.byNumber(number);
                if (which.suffix() != null) {
                    ResourceLocation name = leafName(texture, which);
                    output.add(name, new Part(shared, name, which, false));
                }
                ResourceLocation card = cardName(texture, which);
                if (card != null) {
                    output.add(card, new Part(shared, card, which, true));
                }
            }
            MADE.add(texture);
        }
    }

    @Override
    public SpriteSourceType type() {
        return TYPE;
    }

    /**
     * What all pictures made from one leaf texture share, each worked out
     * once, by the first picture that needs it: the texture's pixels, the
     * order in which the leaves of its leaf pictures fall, and its full
     * card with the order of the card pictures. The game makes the
     * pictures on several threads at once; a picture that needs something
     * another one is working out waits for it, since it would only work
     * out the same.
     *
     * <p>Each picture lets go when it is done or not wanted
     * ({@link #release}); the last one closes the texture's file and lets
     * go of the arrays, so that nothing is kept for the many textures of a
     * large resource pack once the block atlas is put together.</p>
     */
    private static final class Texture {

        private final ResourceLocation id;
        private final LazyLoadedImage image;
        private final PictureShares shares;
        /** The same outline and the same thinning every time for one texture, different ones per texture. */
        private final long seed;
        private final AtomicInteger partsLeft = new AtomicInteger(PARTS_PER_TEXTURE);

        private boolean read;
        private int size;
        @Nullable
        private int[] pixels;
        @Nullable
        private float[] fall;
        @Nullable
        private float[] leafOrder;
        @Nullable
        private int[] card;
        @Nullable
        private float[] cardOrder;

        /**
         * @param id     the leaf texture
         * @param image  its file, opened on first use and closed by the last {@link #release}
         * @param shares the numbers the pictures are made by
         */
        Texture(ResourceLocation id, LazyLoadedImage image, PictureShares shares) {
            this.id = id;
            this.image = image;
            this.shares = shares;
            this.seed = id.toString().hashCode();
        }

        /** The texture's pixels, row after row, or null if it is not square (an animated texture, say). */
        @Nullable
        synchronized int[] pixels() throws IOException {
            if (!read) {
                NativeImage source = image.get();
                int width = source.getWidth();
                if (source.getHeight() == width) {
                    int[] values = new int[width * width];
                    for (int y = 0; y < width; y++) {
                        for (int x = 0; x < width; x++) {
                            values[y * width + x] = source.getPixelRGBA(x, y);
                        }
                    }
                    pixels = values;
                    size = width;
                }
                read = true;
            }
            return pixels;
        }

        /** The texture's width and height; only once {@link #pixels} gave pixels. */
        synchronized int size() {
            return size;
        }

        /** The order in which the texture's own leaves fall ({@link LeafPictures#fallOrder}); only once {@link #pixels} gave pixels. */
        private synchronized float[] fall() throws IOException {
            if (fall == null) {
                fall = LeafPictures.fallOrder(pixels(), size, seed);
            }
            return fall;
        }

        /** The order of the leaf pictures ({@link LeafPictures#leafOrder}); only once {@link #pixels} gave pixels. */
        synchronized float[] leafOrder() throws IOException {
            if (leafOrder == null) {
                leafOrder = LeafPictures.edgeOrder(fall(), size, shares.edge(), shares.heart());
            }
            return leafOrder;
        }

        /** The full card ({@link CardPicture#make}); only once {@link #pixels} gave pixels. Not to be changed. */
        synchronized int[] card() throws IOException {
            if (card == null) {
                card = CardPicture.make(pixels(), size, seed);
            }
            return card;
        }

        /** The order of the card pictures ({@link LeafPictures#cardOrder}); only once {@link #pixels} gave pixels. */
        synchronized float[] cardOrder() throws IOException {
            if (cardOrder == null) {
                cardOrder = LeafPictures.cardOrder(card(), fall(), size, shares);
            }
            return cardOrder;
        }

        /** One picture is done with the texture, or will not be made. The last one closes the file and lets go of everything. */
        void release() {
            if (partsLeft.decrementAndGet() == 0) {
                image.release();
                synchronized (this) {
                    pixels = null;
                    fall = null;
                    leafOrder = null;
                    card = null;
                    cardOrder = null;
                }
            }
        }
    }

    /**
     * Makes one picture when the game asks for it.
     *
     * @param texture what the pictures of its leaf texture share
     * @param name    the picture's name
     * @param which   which of the leaf pictures of the year
     * @param card    true for the round card picture, false for the leaf picture
     */
    private record Part(Texture texture, ResourceLocation name, LeafPicture which, boolean card) implements SpriteSupplier {

        @Override
        @Nullable
        public SpriteContents apply(SpriteResourceLoader loader) {
            try {
                int[] pixels = texture.pixels();
                if (pixels == null) {
                    // One warning per texture is enough: the full card is always among the parts.
                    if (card && which == LeafPicture.FULL) {
                        DynamicLeaves.LOGGER.warn("Dynamic Leaves: {} is animated or not square, its leaves get no cards "
                                + "and no pictures of their own for autumn and spring", texture.id);
                    }
                    return null;
                }
                int size = texture.size();
                int[] made;
                if (!card) {
                    made = LeafPictures.leaf(which, pixels, texture.leafOrder(), texture.shares);
                } else if (which == LeafPicture.FULL) {
                    made = texture.card().clone();
                } else {
                    made = LeafPictures.card(which, texture.card(), texture.cardOrder(), texture.shares);
                }
                int madeSize = card ? 2 * size : size;
                NativeImage picture = new NativeImage(madeSize, madeSize, false);
                for (int y = 0; y < madeSize; y++) {
                    for (int x = 0; x < madeSize; x++) {
                        picture.setPixelRGBA(x, y, made[y * madeSize + x]);
                    }
                }
                if (which == LeafPicture.FULL) {
                    return new SpriteContents(name, new FrameSize(madeSize, madeSize), picture, ResourceMetadata.EMPTY);
                }
                // Few scattered leaves: the smaller copies for far away must keep them.
                return new CoverageKeepingContents(name, picture);
            } catch (IOException | RuntimeException e) {
                DynamicLeaves.LOGGER.error("Dynamic Leaves: could not make the leaf picture {} from {}", name, texture.id, e);
                return null;
            } finally {
                texture.release();
            }
        }

        @Override
        public void discard() {
            texture.release();
        }
    }
}
