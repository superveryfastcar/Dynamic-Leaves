package io.github.superveryfastcar.dynamicleaves.client.model;

import io.github.superveryfastcar.dynamicleaves.block.BareLeavesBlock;
import io.github.superveryfastcar.dynamicleaves.client.ClientLeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.shape.LeafLook;
import io.github.superveryfastcar.dynamicleaves.shape.LeafShade;
import io.github.superveryfastcar.dynamicleaves.shape.MiniBranch;
import io.github.superveryfastcar.dynamicleaves.shape.Recipe;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeRules;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeSettings;
import io.github.superveryfastcar.dynamicleaves.shape.Surround;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * Draws one kind of Dynamic Trees leaves at the stage of the leaf
 * calendar each leaf block is at. It wraps the leaf block's own model and
 * takes its place in the game. A leaf block in full leaf is handed to the
 * wrapped model and looks exactly as without this mod; only a spot with
 * fewer leaves, or none, is drawn here.
 *
 * <h2>How a leaf block is drawn</h2>
 * The game asks a model twice per block while it builds a chunk:
 * <ol>
 *   <li>{@link #getModelData} is asked once, with the block's position.
 *       Here the model has the block's look worked out ({@link LeafLook}):
 *       the stage of the leaf calendar it is at, its six neighbors
 *       ({@link Surround}) and from them the pieces it gets (a
 *       {@link Recipe}, decided by {@link ShapeRules}). It hands back the
 *       finished faces of that recipe as a note for step 2, or no note
 *       at all for a block in full leaf.</li>
 *   <li>{@link #getQuads} is asked seven times, once per side of the block
 *       and once for "no side". With a note it answers the six sides with
 *       nothing and gives all faces of the recipe in the last answer.
 *       Without one it hands the question to the wrapped model.</li>
 * </ol>
 *
 * <h2>Speed</h2>
 * Both steps run for every leaf block of every chunk that is built, on
 * several threads at once. The faces of a recipe are made once and kept
 * ({@link Built}); two leaf blocks with the same recipe share them. Step 1
 * reads six neighbors, does a little arithmetic and one table lookup, and
 * makes no garbage. Step 2 is one lookup. In the months in which no tree
 * changes, the leaf calendar costs nothing at all.
 *
 * <h2>When the model steps aside</h2>
 * A leaf block in full leaf is drawn by the model this one wraps, so for
 * most of the year this model does nothing but ask the leaf calendar.
 * Anything that asks for faces without step 1 (a leaf block drawn in a
 * hand, by another mod, as a falling block) also gets the wrapped model's
 * answer.
 *
 * <h2>Fast graphics</h2>
 * Where leaves cannot be see-through (the game's "fast" graphics), a leaf
 * box shows its picture filled, as the game shows its own leaf blocks
 * there, and the faces are the same either way.
 *
 * <h2>Bare blocks</h2>
 * The bare block of a kind of leaves ({@link BareLeavesBlock}) is drawn by
 * the same model as the leaf block, through the same two steps. Asked
 * without step 1, the model answers with nothing for a bare block: that is
 * how the bare spots of a tree that is cut down fall as nothing.
 */
public final class LeafModel extends BakedModelWrapper<BakedModel> {

    /** The note from step 1 to step 2: the finished faces of the block's recipe. */
    static final ModelProperty<Built> BUILT = new ModelProperty<>();

    /**
     * A note for step 2 on a bare block: "draw this one as a whole leaf
     * block, with the model that is wrapped". Set when the leaf calendar
     * has the spot in full leaf.
     */
    private static final ModelProperty<Boolean> WHOLE = new ModelProperty<>();
    private static final ModelData WHOLE_DATA = ModelData.of(WHOLE, Boolean.TRUE);

    private static final Direction[] DIRECTIONS = Direction.values();

    /** The answer for the six sides of a block. */
    private static final List<BakedQuad> NOTHING = List.of();

    /** The pictures this kind of leaves is drawn with. */
    private final LeafSprites sprites;

    /** The tint number of the leaf block's own faces; the game colors faces with this number in the leaf color. */
    private final int tint;

    /** Everything built for the settings in use. Replaced as a whole when the settings change. */
    private volatile Cache cache = new Cache(-1, ShapeSettings.DEFAULT);

    /**
     * @param original the leaf block's own model
     * @param sprites  the pictures this kind of leaves is drawn with
     * @param tint     the tint number of the leaf block's own faces
     */
    LeafModel(BakedModel original, LeafSprites sprites, int tint) {
        super(original);
        this.sprites = sprites;
        this.tint = tint;
    }

    /** The model this one wraps. */
    BakedModel original() {
        return originalModel;
    }

    /** The pictures this kind of leaves is drawn with. */
    LeafSprites sprites() {
        return sprites;
    }

    /** How many different recipes were built for the settings in use. */
    int recipeCount() {
        return cache.recipeCount();
    }

    // ------------------------------------------------------------------
    // Step 1: which pieces this position gets
    // ------------------------------------------------------------------

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
        LeafModels.Active active = LeafModels.active();
        int recipe = recipe(active.settings(), ClientLeafClock.clock(), level, pos, state);
        if (recipe == Recipe.NONE) {
            ModelData plain = super.getModelData(level, pos, state, modelData);
            // A bare block that is to be drawn as a whole leaf block says so; see getQuads.
            if (state.getBlock() instanceof BareLeavesBlock) {
                return plain == ModelData.EMPTY ? WHOLE_DATA : plain.derive().with(WHOLE, Boolean.TRUE).build();
            }
            return plain;
        }
        Built built = built(active, recipe);
        // Leaf blocks carry no notes of their own, so nearly always the
        // ready-made note of the recipe can be handed out as it is.
        return modelData == ModelData.EMPTY ? built.data : modelData.derive().with(BUILT, built).build();
    }

    /**
     * The recipe of the leaf block at a position, for the given settings
     * and moment of the leaf calendar, or {@link Recipe#NONE} if the block
     * is drawn by the wrapped model. Also used by the tests, which compare
     * it with what they see.
     *
     * @param clock the leaf calendar, or null for "everything in full leaf"
     */
    static int recipe(ShapeSettings settings, @Nullable LeafClock clock, BlockAndTintGetter level, BlockPos pos, BlockState state) {
        // A chunk being built knows its blocks but not its biomes; those are read from the player's world.
        LevelReader biomes = clock == null ? null : level instanceof LevelReader world ? world : ClientLeafClock.biomes();
        return LeafLook.forThread().recipe(settings, clock, biomes, level, pos, state);
    }

    /** The finished faces of a recipe, built now if this is the first time it is needed. */
    private Built built(LeafModels.Active active, int recipe) {
        Cache current = cache;
        if (current.version != active.version()) {
            current = renew(active);
        }
        Built built = current.table.get(recipe);
        return built != null ? built : current.build(recipe);
    }

    /** Starts over after the settings changed. */
    private synchronized Cache renew(LeafModels.Active active) {
        Cache current = cache;
        if (current.version != active.version()) {
            current = new Cache(active.version(), active.settings());
            cache = current;
        }
        return current;
    }

    // ------------------------------------------------------------------
    // Step 2: the faces
    // ------------------------------------------------------------------

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                    ModelData data, @Nullable RenderType renderType) {
        Built built = data.get(BUILT);
        if (built == null) {
            // Whoever asks about a bare block without having asked first
            // where it stands (Dynamic Trees, for a tree that falls) gets
            // nothing: a bare block is bare unless the leaf calendar says
            // otherwise.
            if (state != null && state.getBlock() instanceof BareLeavesBlock && data.get(WHOLE) == null) {
                return NOTHING;
            }
            List<BakedQuad> quads = super.getQuads(state, side, rand, data, renderType);
            if (LeafModels.COUNTING) {
                LeafModels.count(side == null, quads.size(), 0);
            }
            return quads;
        }
        if (side != null) {
            return NOTHING;
        }
        if (LeafModels.COUNTING) {
            LeafModels.count(true, built.quads.size(), built.bark);
        }
        return built.quads;
    }

    // ------------------------------------------------------------------
    // What is kept
    // ------------------------------------------------------------------

    /**
     * The finished faces of one recipe. Nothing in it changes after it is
     * made, so it can be handed from thread to thread freely.
     */
    static final class Built {

        /** The recipe these faces were built from. */
        final int recipe;

        /** All faces of the recipe. */
        final List<BakedQuad> quads;

        /** How many of the faces belong to the mini branch. Only for the self test's counting. */
        final int bark;

        /** A ready-made note for step 2 that holds this object. */
        final ModelData data;

        Built(int recipe, List<BakedQuad> quads, int bark) {
            this.recipe = recipe;
            this.quads = quads;
            this.bark = bark;
            this.data = ModelData.of(BUILT, this);
        }
    }

    /**
     * Everything built for one set of settings: the single pieces, which
     * many recipes share, and the face lists of the recipes seen so far.
     */
    private final class Cache {

        /** The settings' running number in {@link LeafModels}. */
        final int version;
        final ShapeSettings settings;
        final RecipeTable<Built> table = new RecipeTable<>();

        // The pieces, made on first use. Only touched inside build().
        /** Leaf boxes by size in pixels and by the sides they are not joined on; six faces each, by side. */
        private final BakedQuad[][][] boxes = new BakedQuad[16][64][];
        /** Buds by size, growing direction and where they end. */
        private final Map<Integer, BakedQuad[]> buds = new HashMap<>();
        /** Mini branches by growing direction, by where they start, by variant and by the number of their thinner twigs. */
        private final BakedQuad[][][][][] branches = new BakedQuad[6][4][Recipe.VARIANTS][MiniBranch.MAX_FORKS + 1][];

        Cache(int version, ShapeSettings settings) {
            this.version = version;
            this.settings = settings;
        }

        synchronized int recipeCount() {
            return table.size();
        }

        /** Builds the faces of a recipe, unless another thread just did. */
        synchronized Built build(int recipe) {
            Built built = table.get(recipe);
            if (built == null) {
                built = make(recipe);
                table.put(recipe, built);
                LeafShade.smallerDrawn();
            }
            return built;
        }

        private Built make(int recipe) {
            if (Recipe.boxed(recipe)) {
                return makeBox(recipe);
            }
            // A spot without leaves: its mini branch, with a bud on the end in the days before the first leaves.
            List<BakedQuad> quads = new ArrayList<>(Recipe.FACES_PER_BUD + MiniBranch.faceCount(MiniBranch.FLUSH, MiniBranch.MAX_FORKS));
            Direction grow = Recipe.twig(recipe);
            int bark = 0;
            if (grow != null) {
                int base = Recipe.twigBase(recipe);
                int variant = Recipe.variant(recipe);
                int bud = Recipe.bud(recipe);
                // The bud sits where the end of the main twig is, also on a tree whose bark is not known.
                if (bud != 0) {
                    addAll(quads, bud(bud, grow, MiniBranch.tuftEnd(base, variant, bud, MiniBranch.upright(grow))));
                }
                if (sprites.bark() != null) {
                    bark = -quads.size();
                    addAll(quads, branch(grow, base, variant, settings.twigForks()));
                    bark += quads.size();
                }
            }
            return new Built(recipe, quads.isEmpty() ? NOTHING : List.copyOf(quads), bark);
        }

        /**
         * The faces of a recipe with a leaf box: the box, and the mini
         * branch if the spot shows one. The picture is the leaf texture of
         * the block at every stage: a spot shows how many leaves it has by
         * its size alone.
         */
        private Built makeBox(int recipe) {
            List<BakedQuad> quads = new ArrayList<>(Recipe.FACES_PER_BOX + MiniBranch.faceCount(MiniBranch.DEEP, MiniBranch.MAX_FORKS));
            addAll(quads, box(Recipe.boxSize(recipe), Recipe.open(recipe)));
            int bark = 0;
            Direction grow = Recipe.twig(recipe);
            if (grow != null && sprites.bark() != null) {
                bark = -quads.size();
                addAll(quads, branch(grow, Recipe.twigBase(recipe), Recipe.variant(recipe), settings.twigForks()));
                bark += quads.size();
            }
            return new Built(recipe, List.copyOf(quads), bark);
        }

        private BakedQuad[] box(int size, int free) {
            BakedQuad[][] row = boxes[size];
            if (row[free] == null) {
                row[free] = QuadMaker.leafBox(sprites.leaf(), size, free, tint);
            }
            return row[free];
        }

        private BakedQuad[] bud(int size, Direction grow, int end) {
            int key = size | grow.ordinal() << 4 | end << 8;
            return buds.computeIfAbsent(key, k -> QuadMaker.bud(sprites.leaf(), size, grow, end, tint));
        }

        /**
         * A mini branch: the main twig and thinner ones.
         *
         * @param forks how many thinner twigs at most
         */
        private BakedQuad[] branch(Direction grow, int base, int variant, int forks) {
            BakedQuad[][] row = branches[grow.ordinal()][base][variant];
            if (row[forks] == null) {
                List<BakedQuad> quads = new ArrayList<>(MiniBranch.faceCount(base, forks));
                for (MiniBranch.Box box : MiniBranch.boxes(base, variant, forks, MiniBranch.upright(grow))) {
                    addAll(quads, QuadMaker.box(sprites.bark(), box, grow));
                }
                row[forks] = quads.toArray(BakedQuad[]::new);
            }
            return row[forks];
        }

        private void addAll(List<BakedQuad> list, BakedQuad[] piece) {
            for (BakedQuad quad : piece) {
                list.add(quad);
            }
        }
    }
}
