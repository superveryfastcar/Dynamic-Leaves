package io.github.superveryfastcar.dynamicleaves.world;

import io.github.superveryfastcar.dynamicleaves.block.Twins;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;

/**
 * Passes every new distance of a shedding leaf block on to the players who
 * see it (since 0.8.1). Called by the patch into Dynamic Trees
 * ({@code mixin.DynamicLeavesBlockMixin}) right after Dynamic Trees has
 * written the distance, which it does without telling the players.
 *
 * <p>The players' games draw each leaf spot's stage in autumn and spring
 * from that distance ({@code LeafLook}), and the server's walker swaps the
 * real blocks by it ({@link LeafWalker}). With an old distance in a
 * player's game the two could disagree by a stage: a leaf drawn bare that
 * the server still keeps as a leaf block, or the other way round. So the
 * walker is told as well: if the new distance asks for the other block of
 * the pair, the walker swaps it in the next tick, not at the next step of
 * the leaf calendar.</p>
 *
 * <h2>Thread rule</h2>
 * Only acts on the server's main thread; Dynamic Trees also works out
 * distances while it generates the world, on other threads, and that is
 * left alone (no player sees a chunk being generated).
 */
public final class LeafDistanceSync {

    /**
     * How many distance changes were passed on since the game started. For
     * the tests. Only touched on the server's main thread.
     */
    private static long passedOn;

    /** Not meant to be created: everything here is static. */
    private LeafDistanceSync() {
    }

    /**
     * Dynamic Trees has just written a new distance into a leaf block: tells
     * the players who see that chunk, and the walker. The game gathers the
     * changes per section and sends them once per tick, and drops them if
     * nobody sees the chunk. The walker looks at the block's chunk in the
     * next tick if the block is now the wrong one of its pair
     * ({@link LeafWalker#noticed}). While every leaf is out that is
     * answered without a look at the block's biome, which the rest of the
     * year costs one.
     *
     * <p>Left alone: world generation; any world that is not a running
     * server's own; any thread but the server's; leaf kinds without a bare
     * block (they look the same in every season, so a player's game has
     * nothing to disagree about); and bare blocks themselves, whose own
     * writes already reach the players
     * ({@code BareLeavesBlock.appearanceChangesWithHydro}).</p>
     *
     * @param block    the leaf block Dynamic Trees worked on
     * @param level    the world it was handed
     * @param pos      the leaf block's place
     * @param worldgen true while the world is being generated
     */
    public static void distanceChanged(Block block, LevelAccessor level, BlockPos pos, boolean worldgen) {
        if (worldgen || !(level instanceof ServerLevel server) || !server.getServer().isSameThread()) {
            return;
        }
        if (Twins.bareOf(block) == null) {
            return;
        }
        server.getChunkSource().blockChanged(pos);
        LeafWalker.noticed(server, pos, server.getBlockState(pos));
        passedOn++;
    }

    /**
     * @return how many distance changes were passed on since the game
     *         started (for the tests)
     */
    public static long passedOn() {
        return passedOn;
    }
}
