package io.github.superveryfastcar.dynamicleaves.world;

import com.dtteam.dynamictrees.block.sapling.DynamicSaplingBlock;
import com.dtteam.dynamictrees.event.TransitionSaplingToTreeEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;

/**
 * Saplings of Dynamic Trees rest in their place's winter, as the trees do
 * (since 0.8.4; coolcritter22's decision of 2026-12-02 on bug DL-7 of the
 * 0.7.1 playtest: "No, trees rest in winter". Bone meal does nothing on a
 * sapling while its place is in winter, with a short hint; it works again
 * in spring).
 *
 * <p>When a sapling rests is {@link TreeSeasons#saplingsRest}: exactly when
 * a tree on its spot would. Then:</p>
 * <ul>
 *   <li><b>Bone meal</b> does nothing: NeoForge's bone meal event is
 *       cancelled before anything happens, so no bone meal is used up and
 *       no particles show, and the player who used it reads a short hint
 *       above the hotbar ({@link #HINT}: "Saplings rest in winter"). A
 *       dispenser keeps its bone meal too. The event comes on both sides,
 *       and each answers by its own calendar and settings (the same in a
 *       pack), so the player's hand does not swing either; only the server
 *       sends the hint, so it shows once.</li>
 *   <li><b>By itself</b> a sapling does not sprout either. A sapling of
 *       Dynamic Trees turns into a young tree at its first random tick,
 *       about a minute after it is planted, in any season; without this,
 *       one that bone meal could not move would sprout a minute later
 *       anyway. Dynamic Trees asks first with its own event, which is
 *       cancelled here, so a sapling planted in winter waits for spring.
 *       Bone meal from other mods that skip the bone meal event also ends
 *       there.</li>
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
    }

    /** Bone meal on a resting sapling: nothing happens, nothing is used, and the player is told why. */
    private static void onBonemeal(BonemealEvent event) {
        if (!(event.getState().getBlock() instanceof DynamicSaplingBlock) || !TreeSeasons.saplingsRest(event.getLevel(), event.getPos())) {
            return;
        }
        // Cancelled and not successful: the bone meal counts as not used.
        event.setCanceled(true);
        Player player = event.getPlayer();
        if (player != null && !event.getLevel().isClientSide()) {
            player.displayClientMessage(Component.translatable(HINT), true);
        }
    }

    /** A resting sapling about to turn into a young tree, by itself or for any other reason: it waits. */
    private static void onSprout(TransitionSaplingToTreeEvent event) {
        if (!event.getLevel().isClientSide() && TreeSeasons.saplingsRest(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        }
    }
}
