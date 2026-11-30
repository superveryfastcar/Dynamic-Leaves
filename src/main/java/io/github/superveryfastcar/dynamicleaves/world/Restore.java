package io.github.superveryfastcar.dynamicleaves.world;

import com.google.common.collect.Iterables;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.block.BareLeavesBlock;
import io.github.superveryfastcar.dynamicleaves.block.Twins;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkType;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Turns every bare block of a whole world back into its leaf block, land
 * that nobody has visited included: the sweep behind
 * {@code /dynamicleaves restore}.
 *
 * <h2>Why</h2>
 * A bare block is a block of Dynamic Leaves. In a world the mod is taken out of,
 * every bare block left standing is lost, and the crown it belonged to
 * has a hole until Dynamic Trees grows a leaf there again. Switching the
 * bare blocks off ({@code bareBlocks = false}) lets the walker
 * ({@link LeafWalker}) put every chunk right as it comes into reach, but
 * only land somebody goes to. This sweep goes to the rest.
 *
 * <h2>How</h2>
 * <ol>
 *   <li>Every world is asked to write the chunks it holds that changed
 *       since they were last written: the work the game does at each of
 *       its own saves, every five minutes. The game does the writing on a
 *       worker of its own; the sweep waits for it without holding up the
 *       server, and only then reads the region files, so that every chunk
 *       that is loaded right now, in reach of a player or not, is in them
 *       as it stands.</li>
 *   <li>Then, one world at a time, every region file is read. Its first
 *       4,096 bytes say which of its 1,024 chunks have ever been written,
 *       and only those are visited.</li>
 *   <li>A chunk that the game holds is judged by what it holds. Any other
 *       chunk's data is read from its file by the game's chunk worker,
 *       off the server's thread, and nothing is loaded: a chunk that was
 *       never finished, or that holds no bare block, is done with
 *       there.</li>
 *   <li>Only a finished chunk with bare blocks is asked for in full. The
 *       sweep holds it with a ticket of its own, waits until the game has
 *       it ready, sweeps it ({@link LeafWalker#sweep}) and lets go; the
 *       game writes it back and unloads it again on its own.</li>
 *   <li>A chunk the game is unloading at that moment is no longer among
 *       the chunks it holds, and its newest form may not be written yet:
 *       the game writes it from its unload queue, which it only works
 *       through while a tick has time to spare. The sweep waits until the
 *       game is done with it, so that it never reads an older copy (since
 *       0.8.1).</li>
 *   <li>Last, once all region files of a world are done, the chunks the
 *       region files did not name are looked at, the same way (since
 *       0.8.1): every finished chunk the game holds, every finished chunk
 *       it is unloading at that moment, and every chunk it unloaded while
 *       the sweep ran. A chunk the game made after the last save, and
 *       could not write at the start because the game's own work on it was
 *       not finished, is in no region file yet; if the game unloads it
 *       before the last pass, it writes it then, and the sweep reads it
 *       from disk. A chunk the region files named was looked at already
 *       and is not looked at again: no bare block appears while a sweep
 *       runs. Sweeping a chunk the game holds in full costs little,
 *       since a section without bare blocks is passed over by its list of
 *       block states; a finished chunk the game holds only in part is
 *       loaded in full for a moment, as in the pass over the region
 *       files.</li>
 * </ol>
 * A few chunks set out per tick, so that the server keeps running; the
 * number can be given with the command. Nothing in a tick waits for the
 * disk: a chunk whose data or whose loading is not ready is looked at
 * again in the next tick. The sweep says how far it is every few seconds,
 * and what it did at the end.
 *
 * <h2>No new land</h2>
 * A region file names the half-made chunks around the land that has been
 * visited as well as the finished ones. Asking for one of those in full
 * would make it: its caves, its trees and its light, and half-made
 * chunks further out with it, so a sweep would go on making land for as
 * long as it ran. No bare block can stand in a chunk that was never
 * finished, so those are judged by their data alone and never asked for.
 *
 * <h2>What it costs</h2>
 * Reading a chunk's data is a part of what the game does when a player
 * comes near. Loading a finished chunk with bare blocks is the same work
 * the game does then, and writing it back is the same work as saving the
 * world. Chunks without bare blocks, most of a world, are only read.
 *
 * <h2>The light of a swept chunk</h2>
 * A leaf block dims the light a little and a bare block does not, so the
 * game works the light out anew wherever a block is swapped
 * ({@code LevelChunk.setBlockState} asks the light engine itself, see
 * {@link LeafWalker}). The light engine does that work spread over the
 * ticks that follow, and a chunk this sweep touched may be unloaded again
 * before its turn comes. Then the light written to disk for it is the
 * light of the bare crown, which is a shade too bright under the leaves
 * that came back. Nothing is broken by it: the game works the light of a
 * chunk out again the next time a player comes near it, and the mod is on
 * its way out of the world in any case. It is written down here because
 * it is the one thing a sweep leaves behind.
 *
 * <h2>Thread rule</h2>
 * Everything here runs on the server's main thread, from the end of each
 * tick of the server. The chunk data is read and written by the game's
 * own chunk worker; the sweep only reads the region files' first bytes
 * itself, a handful of bytes per region.
 */
public final class Restore {

    /** How many chunks a sweep visits per tick if nothing else is said. */
    public static final int DEFAULT_CHUNKS_PER_TICK = 4;

    /** The least and the most chunks per tick the command takes. */
    public static final int MIN_CHUNKS_PER_TICK = 1;
    public static final int MAX_CHUNKS_PER_TICK = 64;

    /** The most time one tick of the sweep may take, in billionths of a second. */
    private static final long NANOS_PER_TICK = 20_000_000L;

    /** How often the sweep says how far it is, in ticks. */
    private static final int REPORT_TICKS = 200;

    /**
     * How many ticks the sweep gives the game, after asking it to write
     * the worlds, before it waits for the writing to end. A chunk the game
     * was in the middle of unloading at the start is written a tick or
     * two later, from the game's own unloading.
     */
    private static final int SETTLE_TICKS = 20;

    /** How many chunks per chunk set out per tick may be on their way at once. */
    private static final int ON_THEIR_WAY_PER_CHUNK = 4;

    /** The least number of chunks that may be on their way at once. */
    private static final int LEAST_ON_THEIR_WAY = 16;

    /** How long the sweep waits for one chunk's data or loading before it gives up on that chunk, in ticks. */
    private static final int GIVE_UP_TICKS = 1200;

    /** The size of a region file's table of contents, and how many chunks it names. */
    private static final int HEADER_BYTES = 4096;
    private static final int CHUNKS_PER_REGION = 1024;
    private static final int REGION_WIDTH = 32;

    /** Holds a chunk the sweep has asked for in full until it is swept. */
    private static final TicketType<ChunkPos> TICKET = TicketType.create("dynamicleaves_restore", Comparator.comparingLong(ChunkPos::toLong));

    /**
     * What the sweep says when it comes to the last pass over a world, the
     * chunks the region files did not name (see the class notes), after the
     * world's name and before their number. Public for the tests, which
     * wait for it.
     */
    public static final String LAST_PASS = "the region files are done, last the chunks they did not name";

    /** The sweep that is running, or null. */
    @Nullable
    private static Restore running;

    /** Where the sweep says how far it is. */
    public interface Listener {
        /** Says how far the sweep is, in words. */
        void say(String message);
    }

    /** How far a sweep is. */
    public record Progress(String level, int levelsLeft, int regionsDone, int regions, long chunksVisited,
                           long blocksRestored, long seconds) {
    }

    /** Where a sweep is in its work on the world at the head of the queue. */
    private enum Phase {
        /** The worlds were asked to write their chunks; the game is given a moment to pass on what it was unloading. */
        SETTLING,
        /** Waiting for the game's chunk worker to finish writing the world. */
        WRITING,
        /** Going through the world's region files. */
        SWEEPING,
        /** Sweeping every chunk the game holds once more, from memory (see the class notes). */
        LOADED
    }

    private final MinecraftServer server;
    private final Listener listener;
    private final int chunksPerTick;
    private final int mostOnTheirWay;

    /** The names of the bare blocks, as chunk data names the blocks in it. */
    private final Set<String> bareNames;

    /** The worlds still to sweep; the one being swept is the first. */
    private final Deque<ServerLevel> levels = new ArrayDeque<>();

    /** The region files of the world being swept, still to read. */
    private final Deque<Path> regions = new ArrayDeque<>();

    /** The chunks of the region being swept, still to set out. */
    private final LongArrayList chunks = new LongArrayList();
    private int chunkAt;

    /** The chunks the region files did not name, for the last pass over a world, and how far that pass is. */
    private final LongArrayList loaded = new LongArrayList();
    private int loadedAt;

    /**
     * The chunks of the world being swept that set out from its region
     * files, so that the last pass does not look at them again.
     */
    private final LongOpenHashSet fromFiles = new LongOpenHashSet();

    /**
     * The chunks the game unloaded while the sweep runs, per world, for
     * the last pass over that world (see {@link #chunkUnloaded}).
     */
    private final Map<ResourceKey<Level>, LongOpenHashSet> unloaded = new HashMap<>();

    /** The chunks of the world being swept that have set out and are not done yet, in the order they set out. */
    private final List<Visit> onTheirWay = new ArrayList<>();

    private Phase phase = Phase.SETTLING;

    /** Done when the game's chunk worker has written what the world being swept was asked to write. */
    @Nullable
    private CompletableFuture<Void> written;

    private int regions0;
    private int regionsDone;
    private long chunksVisited;
    private long blocksRestored;
    private long chunksMissed;
    private long startedAt;
    private int ticks;

    /** Whether the sweep has said that bare blocks switched on behind it wait for it. */
    private boolean toldBareWaits;

    private Restore(MinecraftServer server, Listener listener, int chunksPerTick) {
        this.server = server;
        this.listener = listener;
        this.chunksPerTick = chunksPerTick;
        this.mostOnTheirWay = Math.max(LEAST_ON_THEIR_WAY, chunksPerTick * ON_THEIR_WAY_PER_CHUNK);
        this.bareNames = bareNames();
    }

    // ------------------------------------------------------------------
    // Starting and stopping
    // ------------------------------------------------------------------

    /**
     * Starts a sweep over every world of a server. Every world is asked to
     * write its changed chunks at once; the sweep goes through the region
     * files once that writing is done (see the class notes).
     *
     * @param server        the server
     * @param listener      where the sweep says how far it is
     * @param chunksPerTick how many chunks to set out per tick
     * @return false if a sweep is already running
     */
    public static boolean start(MinecraftServer server, Listener listener, int chunksPerTick) {
        if (running != null) {
            return false;
        }
        Restore restore = new Restore(server, listener, chunksPerTick);
        for (ServerLevel level : server.getAllLevels()) {
            restore.levels.add(level);
            // The work of one of the game's own saves: hands every chunk that changed since it was last written to the chunk worker.
            level.getChunkSource().save(false);
        }
        restore.startedAt = System.nanoTime();
        running = restore;
        listener.say("Restoring leaves: the worlds are being written to disk first.");
        return true;
    }

    /** Whether a sweep is running. */
    public static boolean isRunning() {
        return running != null;
    }

    /** How far the sweep is, or null if none is running. */
    @Nullable
    public static Progress progress() {
        Restore restore = running;
        return restore == null ? null : restore.where();
    }

    /**
     * How many chunks the running sweep has set out with and not finished
     * yet; 0 if none is running. For the tests.
     */
    public static int onTheirWay() {
        Restore restore = running;
        return restore == null ? 0 : restore.onTheirWay.size();
    }

    /**
     * Stops the sweep. Everything already swept stays swept, and every
     * chunk the sweep held is let go. Called on the server's thread.
     */
    public static void stop() {
        Restore restore = running;
        running = null;
        if (restore != null) {
            restore.letGoOfAll();
        }
    }

    /**
     * Tells whoever started the sweep, once per sweep, that the bare blocks
     * were switched on in the settings while it runs, and that they wait
     * for it ({@link LeafWalker#bareBlocksNow}). Nothing happens if no
     * sweep runs. Called on the server's thread.
     */
    public static void bareBlocksSwitchedOn() {
        Restore restore = running;
        if (restore != null && !restore.toldBareWaits) {
            restore.toldBareWaits = true;
            restore.listener.say("Bare blocks were switched on in the settings. They stay off until this restore "
                    + "has finished or is stopped, and then come back.");
        }
    }

    /**
     * What a sweep that has ended, finished or stopped, says about the bare
     * blocks if they are switched on in the settings: they were held off
     * while it ran ({@link LeafWalker#bareBlocksNow}) and come back now, near
     * the players first, so the world is not ready for Dynamic Leaves to be
     * taken out. They can only be on at the end if they were switched on
     * from the settings screen or in the file while the sweep ran, because
     * the command switches them off at the start.
     *
     * @return the warning, or null while the bare blocks are off
     */
    @Nullable
    public static String bareBlocksBackWarning() {
        return LeafWalker.settings().enabled()
                ? "But the bare blocks are switched on in the settings, so leaf spots near players go bare again now: "
                        + "switch them off (/dynamicleaves bare off) and restore again before taking Dynamic Leaves "
                        + "out of this world."
                : null;
    }

    /** Called when the server stops, so that nothing is left over. The tickets go with the server. */
    public static void serverStopped() {
        running = null;
    }

    /**
     * Notes a chunk the game unloads while a sweep runs, for the last pass
     * over its world (see the class notes). The game writes it as it
     * unloads; if it was new land that was in no region file when its
     * region was read, the pass over the region files missed it, and the
     * chunks the game holds no longer include it either. Called on the
     * server's thread, when the game unloads a finished chunk; a chunk of a
     * game client's world is passed over.
     *
     * @param level the world, as the unload event names it
     * @param chunk the chunk
     */
    public static void chunkUnloaded(LevelAccessor level, ChunkAccess chunk) {
        Restore restore = running;
        if (restore != null && level instanceof ServerLevel world && world.getServer() == restore.server) {
            restore.unloaded.computeIfAbsent(world.dimension(), key -> new LongOpenHashSet()).add(chunk.getPos().toLong());
        }
    }

    /**
     * Called at the end of every tick of the server.
     *
     * @param server the server
     */
    public static void tick(MinecraftServer server) {
        Restore restore = running;
        if (restore != null && restore.server == server) {
            restore.step();
        }
    }

    // ------------------------------------------------------------------
    // One tick of the sweep
    // ------------------------------------------------------------------

    private void step() {
        long deadline = System.nanoTime() + NANOS_PER_TICK;
        ticks++;
        ServerLevel level = levels.peek();
        if (level == null) {
            finish();
            return;
        }
        if (phase == Phase.SETTLING && ticks >= SETTLE_TICKS) {
            written = written(level);
            phase = Phase.WRITING;
        }
        if (phase == Phase.WRITING && written != null && written.isDone()) {
            listRegions(level);
            phase = Phase.SWEEPING;
        }
        if (phase == Phase.SWEEPING) {
            sweep(level, deadline);
            if (onTheirWay.isEmpty() && chunkAt >= chunks.size() && regions.isEmpty()) {
                // The region files are done: last, the chunks the game holds.
                listLoaded(level);
                phase = Phase.LOADED;
            }
        }
        if (phase == Phase.LOADED) {
            sweep(level, deadline);
        }
        if (phase == Phase.LOADED && onTheirWay.isEmpty() && loadedAt >= loaded.size()) {
            // This world is done: on to the next, whose chunks were written at the start as well.
            unloaded.remove(level.dimension());
            levels.poll();
            ServerLevel next = levels.peek();
            if (next == null) {
                finish();
                return;
            }
            written = written(next);
            phase = Phase.WRITING;
        }
        if (ticks % REPORT_TICKS == 0) {
            Progress at = where();
            listener.say(phase == Phase.SWEEPING || phase == Phase.LOADED
                    ? "Restoring leaves in " + at.level() + ": region " + at.regionsDone() + " of " + at.regions()
                            + ", " + at.chunksVisited() + " chunks looked at, " + at.blocksRestored() + " blocks restored."
                    : "Restoring leaves: waiting for " + at.level() + " to be written to disk.");
        }
    }

    /**
     * One tick's work on a world: first the chunks that are on their way
     * are taken on as far as they can go, then new ones set out, as many
     * as the command allows per tick and as long as the tick's time lasts.
     * New chunks come from the region files, or in the last pass
     * ({@link Phase#LOADED}) from the list of chunks the region files did
     * not name ({@link #listLoaded}). Every chunk is looked at once.
     */
    private void sweep(ServerLevel level, long deadline) {
        boolean lastPass = phase == Phase.LOADED;
        Iterator<Visit> waiting = onTheirWay.iterator();
        while (waiting.hasNext() && System.nanoTime() < deadline) {
            if (waiting.next().advance(level)) {
                waiting.remove();
                chunksVisited++;
            }
        }
        int setOut = 0;
        while (setOut < chunksPerTick && onTheirWay.size() < mostOnTheirWay && System.nanoTime() < deadline) {
            long next;
            if (lastPass) {
                if (loadedAt >= loaded.size()) {
                    break;
                }
                next = loaded.getLong(loadedAt++);
            } else {
                if (chunkAt >= chunks.size() && !nextRegion()) {
                    break;
                }
                next = chunks.getLong(chunkAt++);
                fromFiles.add(next);
            }
            Visit visit = new Visit(next);
            setOut++;
            if (visit.advance(level)) {
                chunksVisited++;
            } else {
                onTheirWay.add(visit);
            }
        }
    }

    /**
     * Lists the chunks of a world the region files did not name, for the
     * last pass over it (see the class notes): every finished chunk the
     * game holds right now or is unloading, and every chunk the game
     * unloaded while the sweep ran, but none that set out from a region
     * file. A chunk the game is unloading is in neither of the other two
     * lists: it left the chunks the game holds, and the game tells of its
     * unloading only once it hands it to be written. On a server that is
     * behind, the game unloads chunks only now and then, so many can wait
     * there. A chunk the game holds unfinished is left out: it has nothing
     * newer than the disk, and no bare block can stand in it. (Taking
     * every chunk the game holds would read about two thirds of them from
     * disk a second time: most hold no chunk yet, only a place for one.)
     * Each goes through the sweep like a chunk from a region file: one the
     * game still holds is swept from memory, one it has let go of is read
     * from disk once the game has written it.
     */
    private void listLoaded(ServerLevel level) {
        loaded.clear();
        loadedAt = 0;
        LongOpenHashSet listed = new LongOpenHashSet();
        ChunkMap map = level.getChunkSource().chunkMap;
        for (ChunkHolder holder : Iterables.concat(map.getChunks(), map.pendingUnloads.values())) {
            ChunkStatus status = holder.getPersistedStatus();
            long pos = holder.getPos().toLong();
            if (status != null && status.isOrAfter(ChunkStatus.FULL) && !fromFiles.contains(pos) && listed.add(pos)) {
                loaded.add(pos);
            }
        }
        LongOpenHashSet gone = unloaded.remove(level.dimension());
        if (gone != null) {
            for (long pos : gone) {
                if (!fromFiles.contains(pos) && listed.add(pos)) {
                    loaded.add(pos);
                }
            }
        }
        fromFiles.clear();
        listener.say("Restoring leaves in " + name(level) + ": " + LAST_PASS + " (" + loaded.size() + ").");
    }

    /**
     * One chunk on its way through the sweep. It is looked at again every
     * tick until it is done, and never waits for anything in a tick.
     */
    private final class Visit {

        private final ChunkPos pos;

        /** The tick it set out in. */
        private final int since;

        /** The reading of its data from disk, once asked for. */
        @Nullable
        private CompletableFuture<Optional<CompoundTag>> data;

        /** Whether the sweep holds it with its ticket. */
        private boolean held;

        Visit(long pos) {
            this.pos = new ChunkPos(pos);
            this.since = ticks;
        }

        /**
         * Takes the chunk as far as it can go in this tick.
         *
         * @return true if it is done with
         */
        boolean advance(ServerLevel level) {
            ServerChunkCache source = level.getChunkSource();
            if (held) {
                LevelChunk chunk = source.getChunkNow(pos.x, pos.z);
                if (chunk == null) {
                    return waitedTooLong(level);
                }
                blocksRestored += LeafWalker.of(level).sweep(chunk);
                letGo(level);
                return true;
            }
            if (data != null) {
                if (!data.isDone()) {
                    return waitedTooLong(level);
                }
                CompoundTag read = data.isCompletedExceptionally() ? null : data.join().orElse(null);
                // A chunk that could not be read is left alone, as the game itself would make it anew.
                if (read == null || ChunkSerializer.getChunkTypeFromTag(read) != ChunkType.LEVELCHUNK || !holdsBareBlocks(read, bareNames)) {
                    return true;
                }
                return hold(level);
            }
            // A chunk the game holds is judged by what it holds, which may be newer than what is on disk.
            ChunkHolder holder = source.chunkMap.getVisibleChunkIfPresent(pos.toLong());
            ChunkStatus status = holder == null ? null : holder.getPersistedStatus();
            if (status != null) {
                return !status.isOrAfter(ChunkStatus.FULL) || hold(level);
            }
            if (beingUnloaded(level, pos)) {
                // Not written yet: looked at again next tick (see the class notes).
                return waitedTooLong(level);
            }
            data = source.chunkMap.read(pos);
            return false;
        }

        /**
         * Sweeps the chunk now if the game has it ready, or else asks for it
         * in full and holds it until it is.
         *
         * @return true if it is done with
         */
        private boolean hold(ServerLevel level) {
            ServerChunkCache source = level.getChunkSource();
            LevelChunk chunk = source.getChunkNow(pos.x, pos.z);
            if (chunk != null) {
                blocksRestored += LeafWalker.of(level).sweep(chunk);
                return true;
            }
            source.addRegionTicket(TICKET, pos, 0, pos);
            held = true;
            return false;
        }

        /** Lets go of the chunk if the sweep holds it. */
        void letGo(ServerLevel level) {
            if (held) {
                level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos);
                held = false;
            }
        }

        /**
         * Whether the chunk has waited too long for its data or its loading.
         * Then it is let go, counted as missed, and done with.
         */
        private boolean waitedTooLong(ServerLevel level) {
            if (ticks - since < GIVE_UP_TICKS) {
                return false;
            }
            letGo(level);
            chunksMissed++;
            DynamicLeaves.LOGGER.warn("Dynamic Leaves restore: chunk {} of {} did not come in {} seconds and was left as it is.",
                    pos, level.dimension().location(), GIVE_UP_TICKS / 20);
            return true;
        }
    }

    /** Lets go of every chunk the sweep holds. */
    private void letGoOfAll() {
        ServerLevel level = levels.peek();
        if (level != null) {
            for (Visit visit : onTheirWay) {
                visit.letGo(level);
            }
        }
        onTheirWay.clear();
    }

    /**
     * Whether the game is unloading a chunk right now and has not written
     * it yet. Such a chunk is in none of the game's lists of chunks it
     * holds any more, and what is on disk for it may be older than what
     * the game is about to write. The game takes it off this list in the
     * same step in which it hands the chunk to its chunk worker to be
     * written, and the worker reads and writes in the order it is asked,
     * so a reading asked for afterwards finds the newest form.
     * Public for the tests.
     *
     * @param level the world
     * @param pos   the chunk
     * @return true while the game is unloading it and has not written it
     */
    public static boolean beingUnloaded(ServerLevel level, ChunkPos pos) {
        return level.getChunkSource().chunkMap.pendingUnloads.containsKey(pos.toLong());
    }

    /**
     * Done when the game's chunk worker has written everything it was
     * handed for a world so far, from the start of the sweep on.
     */
    private static CompletableFuture<Void> written(ServerLevel level) {
        if (level.getChunkSource().chunkMap.chunkScanner() instanceof IOWorker worker) {
            return worker.synchronize(false);
        }
        // Not the game's own chunk worker (another mod's): wait for it the plain way.
        level.getChunkSource().chunkMap.flushWorker();
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Takes the next region file of the world being swept and lists the
     * chunks in it that have ever been written.
     *
     * @return false if the world has no region file left
     */
    private boolean nextRegion() {
        chunks.clear();
        chunkAt = 0;
        while (!regions.isEmpty()) {
            regionsDone++;
            readRegion(regions.poll());
            if (!chunks.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Lists the region files of a world whose chunks are all written. */
    private void listRegions(ServerLevel level) {
        regions.clear();
        regionsDone = 0;
        chunks.clear();
        chunkAt = 0;
        Path folder = DimensionType.getStorageFolder(level.dimension(), server.getWorldPath(LevelResource.ROOT))
                .resolve("region");
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(folder)) {
            try (Stream<Path> found = Files.list(folder)) {
                found.filter(path -> path.getFileName().toString().endsWith(".mca"))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .forEach(files::add);
            } catch (IOException e) {
                DynamicLeaves.LOGGER.warn("Dynamic Leaves cannot read the chunks of {} from disk; only the chunks that are loaded "
                        + "are restored there.", level.dimension().location(), e);
            }
        }
        regions.addAll(files);
        regions0 = files.size();
        listener.say("Restoring leaves in " + name(level) + ": " + files.size() + " region files to go through.");
    }

    /** Puts the chunks of one region file into the queue. */
    private void readRegion(Path file) {
        for (long pos : chunksWrittenIn(file)) {
            chunks.add(pos);
        }
    }

    /**
     * Whether a chunk's data, as the game writes it to disk, holds any of
     * the given blocks. Each section of a chunk lists the block states it
     * holds (its palette), and the game writes only states that are used,
     * so the lists alone answer; the blocks themselves are not unpacked.
     * Public because the tests hand it chunk data made by hand.
     *
     * @param chunk     a chunk's data
     * @param bareNames the names of the blocks to look for, as the data
     *                  names them ({@code dynamicleaves:bare_oak_leaves})
     */
    public static boolean holdsBareBlocks(CompoundTag chunk, Set<String> bareNames) {
        ListTag sections = chunk.getList(ChunkSerializer.SECTIONS_TAG, Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            ListTag palette = sections.getCompound(i).getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
            for (int j = 0; j < palette.size(); j++) {
                if (bareNames.contains(palette.getCompound(j).getString("Name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The names of all bare blocks, as chunk data names them. Public for the tests. */
    public static Set<String> bareNames() {
        Set<String> names = new HashSet<>();
        for (BareLeavesBlock bare : Twins.bareBlocks()) {
            names.add(BuiltInRegistries.BLOCK.getKey(bare).toString());
        }
        return names;
    }

    /**
     * Which chunks of a region file have ever been written, read from its
     * table of contents: 1,024 numbers of four bytes, one per chunk, 0
     * for a chunk that was never written. Nothing else of the file is
     * read, and nothing is unpacked.
     *
     * <p>Public because the tests read a region file written by hand with
     * it.</p>
     *
     * @param file a region file, named {@code r.X.Z.mca}
     * @return the chunks it names, as {@link ChunkPos#asLong}; empty if
     *         the name is not a region's, the file is shorter than its
     *         table of contents, or it cannot be read
     */
    public static long[] chunksWrittenIn(Path file) {
        int[] here = parseRegionName(file.getFileName().toString());
        if (here == null) {
            return new long[0];
        }
        LongArrayList found = new LongArrayList();
        try {
            if (Files.size(file) < HEADER_BYTES) {
                // A region file the game made and never wrote a chunk into
                // can be shorter than its table of contents, or empty: it
                // names no chunk. (Before 0.8.1 this logged a warning with
                // the whole error.)
                return new long[0];
            }
        } catch (IOException e) {
            DynamicLeaves.LOGGER.warn("Dynamic Leaves cannot read {}; the chunks in it are not restored. ({})", file, e.toString());
            return new long[0];
        }
        try (InputStream in = Files.newInputStream(file);
             DataInputStream data = new DataInputStream(in)) {
            byte[] header = new byte[HEADER_BYTES];
            data.readFully(header);
            for (int index = 0; index < CHUNKS_PER_REGION; index++) {
                int at = index * 4;
                // Three bytes of offset and one of length; all zero means "never written".
                if ((header[at] | header[at + 1] | header[at + 2] | header[at + 3]) == 0) {
                    continue;
                }
                int x = here[0] * REGION_WIDTH + index % REGION_WIDTH;
                int z = here[1] * REGION_WIDTH + index / REGION_WIDTH;
                found.add(ChunkPos.asLong(x, z));
            }
        } catch (IOException e) {
            DynamicLeaves.LOGGER.warn("Dynamic Leaves cannot read {}; the chunks in it are not restored.", file, e);
        }
        return found.toLongArray();
    }

    /**
     * The x and z of a region from its file name, {@code r.X.Z.mca}, or
     * null if the name is not one. Public for the tests.
     */
    @Nullable
    public static int[] parseRegionName(String name) {
        String[] parts = name.split("\\.");
        if (parts.length != 4 || !"r".equals(parts[0])) {
            return null;
        }
        try {
            return new int[] {Integer.parseInt(parts[1]), Integer.parseInt(parts[2])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void finish() {
        Progress at = where();
        running = null;
        letGoOfAll();
        String warning = bareBlocksBackWarning();
        listener.say("Leaves restored: " + at.chunksVisited() + " chunks looked at, " + at.blocksRestored()
                + " bare blocks turned back into leaves, in " + at.seconds() + " seconds. "
                + (chunksMissed > 0 ? chunksMissed + " chunks could not be loaded and were left as they are (see the log). " : "")
                + (warning != null ? warning : "Dynamic Leaves can be taken out of this world now."));
        DynamicLeaves.LOGGER.info("Dynamic Leaves restored {} blocks in {} chunks.", at.blocksRestored(), at.chunksVisited());
    }

    private Progress where() {
        ServerLevel level = levels.peek();
        return new Progress(level == null ? "-" : name(level), Math.max(0, levels.size() - 1), regionsDone, regions0,
                chunksVisited, blocksRestored, (System.nanoTime() - startedAt) / 1_000_000_000L);
    }

    /** A world's name as a player knows it. */
    private static String name(ServerLevel level) {
        return level.dimension() == Level.OVERWORLD ? "the Overworld" : level.dimension().location().toString();
    }

}
