package io.github.superveryfastcar.dynamicleaves.client.model;

import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import com.dtteam.dynamictrees.tree.family.Family;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.block.BareLeavesBlock;
import io.github.superveryfastcar.dynamicleaves.block.Twins;
import io.github.superveryfastcar.dynamicleaves.client.ClientLeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import io.github.superveryfastcar.dynamicleaves.shape.LeafLook;
import io.github.superveryfastcar.dynamicleaves.shape.LeafShade;
import io.github.superveryfastcar.dynamicleaves.shape.Recipe;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeRules;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeSettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.atomic.LongAdder;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The leaf models as a whole: the settings they draw by, and putting them
 * in place of Dynamic Trees' own leaf models when the game loads its
 * resources.
 *
 * <h2>Thread rule</h2>
 * Leaf models are asked on the chunk-building threads, many at once. They
 * read the settings as one object that never changes ({@link Active});
 * when the player changes a setting, a new object takes its place and the
 * landscape is drawn again.
 */
public final class LeafModels {

    /**
     * The settings the models draw by, with a running number that goes up
     * with every change, so that a model can tell that what it built is out
     * of date.
     */
    public record Active(ShapeSettings settings, int version) {
    }

    /**
     * Whether the models count the blocks and faces they hand out. Only
     * the developer's self test asks for it; in a normal game the counting
     * code is never run.
     */
    static final boolean COUNTING = Boolean.getBoolean("dynamicleaves.dev.selfTest");

    private static final LongAdder BLOCKS = new LongAdder();
    private static final LongAdder FACES = new LongAdder();
    private static final LongAdder BARK = new LongAdder();

    /** The settings in use. */
    private static volatile Active current = new Active(ShapeSettings.DEFAULT, 0);

    /** The models that were put in place at the last loading of resources. */
    private static volatile List<LeafModel> models = List.of();

    /**
     * What decides how a leaf model is wrapped: the model, and the bark of
     * the tree the leaves grow on. Two kinds of leaves that share a model
     * but grow on different wood get a wrapper each.
     */
    private record Wrapped(BakedModel model, @Nullable TextureAtlasSprite bark) {
    }

    private LeafModels() {
    }

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    /** The settings in use. */
    public static ShapeSettings settings() {
        return current.settings();
    }

    /**
     * Takes new settings into use and has the landscape drawn again, if
     * they differ from the ones in use.
     */
    public static synchronized void setSettings(ShapeSettings settings) {
        Active before = current;
        if (settings.equals(before.settings())) {
            return;
        }
        current = new Active(settings, before.version() + 1);
        redraw();
    }

    /** The settings to draw by right now, with their running number. */
    static Active active() {
        return current;
    }

    /**
     * Whether a leaf block of Dynamic Trees is drawn smaller than a whole
     * block right now: as a box of leaves, or without leaves. The rule
     * behind {@link LeafShade}; called from the threads that build the
     * landscape, many times per block.
     *
     * <p>In summer (and without a leaf calendar) the answer is "no" at
     * once. Otherwise the spot's stage is read the same way the models
     * read it ({@link LeafLook#stage}), which remembers its answers per
     * thread.</p>
     *
     * @param level the blocks as the part of the game that draws sees them
     */
    public static boolean drawnSmaller(BlockState state, BlockGetter level, BlockPos pos) {
        LeafClock clock = ClientLeafClock.clock();
        if (clock == null || clock.allFull()) {
            return false;
        }
        // A chunk being built knows its blocks but not its biomes; those are read from the player's world.
        LevelReader biomes = level instanceof LevelReader world ? world : ClientLeafClock.biomes();
        LeafStage stage = LeafLook.forThread().stage(clock, biomes, state, pos.getX(), pos.getY(), pos.getZ());
        if (stage == LeafStage.FULL) {
            return false;
        }
        // A stage whose size is set to a whole block is drawn by the game's own model.
        return stage.leafless() || ShapeRules.stageSize(current.settings(), stage) < ShapeRules.WHOLE_BLOCK;
    }

    /** How many ticks after the first smaller leaf was drawn the soft shadow patch is looked for: 10 seconds. */
    private static final int SHADE_CHECK_TICKS = 200;

    /** Ticks since the first smaller leaf was drawn, or -1 once the look is done. Only the game's main thread. */
    private static int shadeCheckTicks;

    /**
     * Says in the log, once, if the patch that shades the faces of smaller
     * leaves like a whole block's is not in place (the game's own drawing
     * or Sodium's changed, see {@link LeafShade}). The patches are
     * optional and cannot be looked for at start
     * ({@code DynamicLeavesMixinPlugin}), so this looks while the game
     * runs: the drawing code asks {@link LeafShade#shadedLikeWhole} within
     * moments of drawing a smaller leaf, so ten seconds after the first one
     * was drawn it has asked, or the patch is missing. Runs every tick
     * until then, on the game's main thread.
     *
     * @param event the tick (unused)
     */
    public static void checkShadePatch(ClientTickEvent.Post event) {
        if (shadeCheckTicks < 0 || !LeafShade.anySmallerDrawn()) {
            return;
        }
        if (LeafShade.patchAsked()) {
            shadeCheckTicks = -1;
        } else if (++shadeCheckTicks >= SHADE_CHECK_TICKS) {
            shadeCheckTicks = -1;
            DynamicLeaves.LOGGER.warn("Dynamic Leaves could not patch how the faces of smaller leaves are shaded (the drawing code of the"
                    + " game or of Sodium changed): smaller leaves are shaded darker than the whole leaf blocks next to them.");
        }
    }

    /** Has every chunk on screen built again, on the game's main thread. */
    private static void redraw() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return;
        }
        minecraft.execute(() -> {
            if (minecraft.level != null && minecraft.levelRenderer != null) {
                minecraft.levelRenderer.allChanged();
            }
        });
    }

    // ------------------------------------------------------------------
    // Putting the models in place
    // ------------------------------------------------------------------

    /**
     * Wraps the model of every Dynamic Trees leaf block that is drawn as a
     * plain cube with one leaf texture. Called by the game each time it has
     * loaded its models, also after a change of resource packs.
     *
     * <p>Leaf blocks that are drawn some other way are left alone and
     * named in the log.</p>
     */
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        // The game often shares one finished model between many block
        // states (all states of a leaf block, for one). Each is looked at
        // and wrapped once.
        Map<Wrapped, BakedModel> decided = new HashMap<>();
        List<LeafModel> wrapped = new ArrayList<>();
        TreeSet<String> done = new TreeSet<>();
        TreeSet<String> skipped = new TreeSet<>();
        TreeSet<String> withoutBark = new TreeSet<>();
        RandomSource random = RandomSource.create();
        for (Block block : BuiltInRegistries.BLOCK) {
            // A bare block gets the model of its leaf further down.
            if (!(block instanceof DynamicLeavesBlock leaves) || block instanceof BareLeavesBlock
                    || !(leaves.getLeavesProperties().getPrimitiveLeaves().getBlock() instanceof LeavesBlock)) {
                continue;
            }
            String name = BuiltInRegistries.BLOCK.getKey(block).toString();
            TextureAtlasSprite bark = bark(event, leaves);
            if (bark == null) {
                withoutBark.add(name);
            }
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = event.getModels().get(location);
                if (model == null || model instanceof LeafModel) {
                    continue;
                }
                Wrapped key = new Wrapped(model, bark);
                BakedModel replacement = decided.get(key);
                if (replacement == null) {
                    LeafModel leafModel = wrapOne(model, state, random, bark);
                    if (leafModel != null) {
                        wrapped.add(leafModel);
                    }
                    replacement = leafModel != null ? leafModel : model;
                    decided.put(key, replacement);
                }
                if (replacement != model) {
                    event.getModels().put(location, replacement);
                    done.add(name);
                } else {
                    skipped.add(name);
                }
            }
        }
        // A bare block is drawn by the same model as its leaf, so that a
        // spot looks the same whichever of the two stands there. Where the
        // leaf was left alone, the bare block keeps the empty model its
        // block state file names and is not drawn at all.
        int bareKinds = 0;
        for (BareLeavesBlock bare : Twins.bareBlocks()) {
            DynamicLeavesBlock leaf = bare.leaf();
            boolean any = false;
            for (BlockState state : bare.getStateDefinition().getPossibleStates()) {
                BakedModel model = leaf == null ? null : event.getModels().get(BlockModelShaper.stateToModelLocation(Twins.swap(state, leaf)));
                if (model instanceof LeafModel) {
                    event.getModels().put(BlockModelShaper.stateToModelLocation(state), model);
                    any = true;
                }
            }
            if (any) {
                bareKinds++;
            }
        }
        models = List.copyOf(wrapped);
        DynamicLeaves.LOGGER.info("Dynamic Leaves: leaves that change with the seasons for {} kinds of Dynamic Trees leaves: {}", done.size(), done);
        DynamicLeaves.LOGGER.info("Dynamic Leaves: {} of {} bare blocks are drawn by the model of their leaves", bareKinds, Twins.bareBlocks().size());
        if (!withoutBark.isEmpty()) {
            DynamicLeaves.LOGGER.info("Dynamic Leaves: no mini branches for {} (no bark found for their tree)", withoutBark);
        }
        if (!skipped.isEmpty()) {
            DynamicLeaves.LOGGER.info("Dynamic Leaves: left alone, because not drawn as a plain cube with one texture: {}", skipped);
        }
    }

    /**
     * The bark of the tree a kind of leaves grows on, for its mini
     * branches: the bark the tree's own branches are drawn in. Dynamic
     * Trees' branch model gives its bark as its "particle" picture (the
     * one that flies off when a branch is broken). If the tree has no
     * branch block or that model has no picture, the tree's ordinary log
     * is asked, and after that the oak log.
     *
     * @return the bark, or null if none of the three has a picture
     */
    @Nullable
    private static TextureAtlasSprite bark(ModelEvent.ModifyBakingResult event, DynamicLeavesBlock leaves) {
        TextureAtlasSprite bark = null;
        try {
            Family family = leaves.getLeavesProperties().getFamily();
            bark = family.getBranch().map(branch -> particle(event, branch)).orElse(null);
            if (bark == null) {
                bark = family.getPrimitiveLog().map(log -> particle(event, log)).orElse(null);
            }
        } catch (RuntimeException e) {
            // Leaves of a tree that is not set up the usual way: the oak log will do.
            DynamicLeaves.LOGGER.debug("Dynamic Leaves: could not find the tree of {}", leaves, e);
        }
        return bark != null ? bark : particle(event, Blocks.OAK_LOG);
    }

    /** The "particle" picture of a block's model, or null if it has none. */
    @Nullable
    private static TextureAtlasSprite particle(ModelEvent.ModifyBakingResult event, Block block) {
        BakedModel model = event.getModels().get(BlockModelShaper.stateToModelLocation(block.defaultBlockState()));
        if (model == null) {
            return null;
        }
        try {
            TextureAtlasSprite sprite = model.getParticleIcon(ModelData.EMPTY);
            return sprite == null || MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name()) ? null : sprite;
        } catch (RuntimeException e) {
            // A model from another mod that cannot be asked this way.
            return null;
        }
    }

    /**
     * Looks at one leaf model and wraps it if it is a plain cube: exactly
     * one face on each of the six sides, all with the same picture and
     * tint, and nothing else.
     *
     * <p>The leaf texture of the cube is the picture the smaller leaf
     * spots and the buds are drawn with: the same leaves, only smaller.</p>
     *
     * @param bark the bark of the tree these leaves grow on, or null
     * @return the wrapper, or null if the model is drawn some other way
     */
    @Nullable
    private static LeafModel wrapOne(BakedModel model, BlockState state, RandomSource random, @Nullable TextureAtlasSprite bark) {
        TextureAtlasSprite leaf = null;
        int tint = 0;
        try {
            random.setSeed(42L);
            if (!model.getQuads(state, null, random, ModelData.EMPTY, null).isEmpty()) {
                return null;
            }
            for (Direction side : Direction.values()) {
                random.setSeed(42L);
                List<BakedQuad> quads = model.getQuads(state, side, random, ModelData.EMPTY, null);
                if (quads.size() != 1) {
                    return null;
                }
                BakedQuad quad = quads.get(0);
                if (leaf == null) {
                    leaf = quad.getSprite();
                    tint = quad.getTintIndex();
                } else if (quad.getSprite() != leaf || quad.getTintIndex() != tint) {
                    return null;
                }
            }
        } catch (RuntimeException e) {
            // A model from another mod that cannot be asked this way: leave it alone.
            DynamicLeaves.LOGGER.debug("Dynamic Leaves: could not look at the model of {}", state, e);
            return null;
        }
        if (leaf == null) {
            return null;
        }
        return new LeafModel(model, new LeafSprites(leaf, bark), tint);
    }

    // ------------------------------------------------------------------
    // For tests
    // ------------------------------------------------------------------

    /** How many leaf models were put in place at the last loading of resources. */
    public static int wrappedCount() {
        return models.size();
    }

    /** How many different recipes all leaf models together built for the settings in use. */
    public static int recipeCount() {
        int count = 0;
        for (LeafModel model : models) {
            count += model.recipeCount();
        }
        return count;
    }

    /**
     * Whether the block at a position is drawn by one of Dynamic Leaves' leaf
     * models.
     */
    public static boolean drawsAt(BlockAndTintGetter level, BlockPos pos) {
        return draws(level.getBlockState(pos));
    }

    /** Whether a block state is drawn by one of Dynamic Leaves' leaf models. */
    public static boolean draws(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state) instanceof LeafModel;
    }

    /**
     * The recipe the leaf model draws the block at a position by right
     * now: with the settings in use and at this moment of the leaf
     * calendar. {@link Recipe#NONE} if the block's model is not one of
     * ours, or if the block is drawn by the model it had before (in full
     * leaf). See {@link Recipe}.
     */
    public static int recipeAt(BlockAndTintGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        if (!(model instanceof LeafModel)) {
            return Recipe.NONE;
        }
        return LeafModel.recipe(current.settings(), ClientLeafClock.clock(), level, pos, state);
    }

    /**
     * How many faces the leaf model really hands out for the block at a
     * position where leaves are see-through, asked the way the game asks
     * it, or -1 if the block's model is not one of ours.
     */
    public static int faceCountAt(BlockAndTintGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        if (!(model instanceof LeafModel)) {
            return -1;
        }
        ModelData data = model.getModelData(level, pos, state, ModelData.EMPTY);
        RandomSource random = RandomSource.create(42L);
        int count = model.getQuads(state, null, random, data, null).size();
        for (Direction side : Direction.values()) {
            count += model.getQuads(state, side, random, data, null).size();
        }
        return count;
    }

    /**
     * Counts one answer of a leaf model. Only called when {@link #COUNTING} is on.
     *
     * @param block whether this answer is the one that stands for the block
     * @param faces how many faces were handed out
     * @param bark  how many of them belong to a mini branch
     */
    static void count(boolean block, int faces, int bark) {
        if (block) {
            BLOCKS.increment();
        }
        FACES.add(faces);
        BARK.add(bark);
    }

    /** Sets the counters back to zero. */
    public static void resetCounters() {
        BLOCKS.reset();
        FACES.reset();
        BARK.reset();
    }

    /**
     * The counters since the last reset: leaf blocks handed to the chunk
     * builder, their faces, and how many of those belong to mini branches.
     * All zero unless the game runs as the developer's self test.
     */
    public static long[] counters() {
        return new long[] {BLOCKS.sum(), FACES.sum(), BARK.sum()};
    }
}
