package io.github.superveryfastcar.dynamicleaves.world;

import com.dtteam.dynamictrees.block.sapling.DynamicSaplingBlock;
import com.dtteam.dynamictrees.config.DTConfigs;
import com.dtteam.dynamictrees.event.TransitionSaplingToTreeEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;

/**
 * Saplings that grow into trees of Dynamic Trees rest in their place's
 * winter, as the trees do (since 0.8.4; coolcritter22's decision of
 * 2026-12-02 on bug DL-7 of the 0.7.1 playtest: "No, trees rest in winter".
 * Bone meal does nothing on a sapling while its place is in winter, with a
 * short hint; it works again in spring).
 *
 * <h2>Which saplings</h2>
 * Dynamic Trees' own saplings, and the game's own saplings that Dynamic
 * Trees turns into its trees when they grow: with its setting
 * {@code replaceVanillaSaplings} on (the pack turns it on), a game sapling
 * that was not swapped for a Dynamic Trees sapling when it was planted (one
 * planted while crouching, one put there by a command or a structure, one
 * planted before the setting was on) becomes a young tree of Dynamic Trees
 * when it grows ({@link #growsIntoDynamicTree}).
 *
 * <h2>What resting means</h2>
 * When a sapling rests is {@link TreeSeasons#saplingsRest}. Then:
 * <ul>
 *   <li><b>Bone meal</b> does nothing: NeoForge's bone meal event is
 *       cancelled before anything happens, so no bone meal is used up and
 *       no particles show, and the player who used it reads a short hint
 *       above the hotbar ({@link #HINT}: "Saplings rest in winter"). A
 *       dispenser keeps its bone meal too. Only the server decides: the
 *       rule rests on settings that each game reads from its own files, and
 *       a player's game that refused on its own while the server let the
 *       sapling grow would show a tree growing without the hand moving, and
 *       would go on to use the item in the other hand. So the hand swings
 *       as for any use of bone meal, and the hint says why nothing grew.</li>
 *   <li><b>By itself</b> a sapling does not sprout either. A sapling of
 *       Dynamic Trees turns into a young tree at its first random tick,
 *       about a minute after it is planted, in any season; without this,
 *       one that bone meal could not move would sprout a minute later
 *       anyway. Dynamic Trees asks first with its own event, which is
 *       cancelled here, so a sapling planted in winter waits for spring.
 *       Bone meal from other mods that skip the bone meal event also ends
 *       there.</li>
 *   <li><b>A game sapling</b> grows by the game's own rules (two steps, by
 *       random ticks or bone meal), and at its second step the game asks
 *       with NeoForge's event for a growing tree. Dynamic Trees answers that
 *       event by taking the sapling away and then planting its young tree,
 *       which this class's sprouting rule above would stop, so the sapling
 *       would be gone and no tree there (found in the second review of
 *       0.8.4). That event is therefore cancelled here before Dynamic Trees
 *       hears it ({@link EventPriority#HIGHEST}): the sapling stays as it
 *       is until spring.</li>
 * </ul>
 */
public final class RestingSaplings {

    /** The key of the hint a player reads when bone meal does nothing on a resting sapling. */
    public static final String HINT = "dynamicleaves.sapling.rests";

    /** Not meant to be created: everything here is static. */
    private RestingSaplings() {
    }

    /**
     * Listens on the game's event bus.
     *
     * @param gameBus NeoForge's event bus
     */
    public static void register(IEventBus gameBus) {
        gameBus.addListener(RestingSaplings::onBonemeal);
        gameBus.addListener(RestingSaplings::onSprout);
        // First of all, so that Dynamic Trees' own listener (which takes the sapling away) never hears a cancelled one.
        gameBus.addListener(EventPriority.HIGHEST, RestingSaplings::onTreeGrows);
    }

    /**
     * Whether a block is a sapling that grows into a tree of Dynamic Trees:
     * one of Dynamic Trees' own, or a game sapling that Dynamic Trees
     * replaces when it grows (its setting {@code replaceVanillaSaplings}).
     *
     * @param state the block
     * @return whether it is such a sapling
     */
    public static boolean growsIntoDynamicTree(BlockState state) {
        return state.getBlock() instanceof DynamicSaplingBlock
                || DTConfigs.COMMON.replaceVanillaSaplings.get() && DynamicSaplingBlock.shouldReplaceSaplingWhenGrown(state);
    }

    /** Bone meal on a resting sapling, on the server: nothing happens, nothing is used, and the player is told why. */
    private static void onBonemeal(BonemealEvent event) {
        Level level = event.getLevel();
        if (level.isClientSide() || !growsIntoDynamicTree(event.getState()) || !TreeSeasons.saplingsRest(level, event.getPos())) {
            return;
        }
        // Cancelled and not successful: the bone meal counts as not used.
        event.setCanceled(true);
        Player player = event.getPlayer();
        if (player != null) {
            player.displayClientMessage(Component.translatable(HINT), true);
        }
    }

    /** A resting sapling of Dynamic Trees about to turn into a young tree, by itself or for any other reason: it waits. */
    private static void onSprout(TransitionSaplingToTreeEvent event) {
        if (!event.getLevel().isClientSide() && TreeSeasons.saplingsRest(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    /** A resting game sapling that Dynamic Trees would replace, about to grow its tree: it stays a sapling. */
    private static void onTreeGrows(BlockGrowFeatureEvent event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide()
                && growsIntoDynamicTree(level.getBlockState(event.getPos()))
                && TreeSeasons.saplingsRest(level, event.getPos())) {
            event.setCanceled(true);
        }
    }
}
