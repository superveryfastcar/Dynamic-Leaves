package io.github.superveryfastcar.dynamicleaves.gametest;

import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import com.dtteam.dynamictrees.tree.TreeHelper;
import com.dtteam.dynamictrees.tree.species.Species;
import com.dtteam.dynamictrees.worldgen.JoCode;
import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import io.github.superveryfastcar.dynamicleaves.season.SeasonSettings;
import io.github.superveryfastcar.dynamicleaves.shape.LeafLook;
import io.github.superveryfastcar.dynamicleaves.shape.MiniBranch;
import io.github.superveryfastcar.dynamicleaves.shape.Recipe;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeRules;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeSettings;
import io.github.superveryfastcar.dynamicleaves.shape.Surround;
import io.github.superveryfastcar.dynamicleaves.shape.WinterTwigs;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Automatic tests for Dynamic Leaves. They run inside a real (headless) Minecraft
 * server with {@code ./gradlew runGameTestServer}, which exits with an error
 * if any test fails.
 *
 * <h2>What is tested</h2>
 * <ol>
 *   <li><b>The rules as arithmetic</b>: how a recipe is packed, how the
 *       boxes of a mini branch and a leaf box are laid out (and that no
 *       two of their faces ever share a plane), how the surroundings of a
 *       block are packed, that the numbers of the settings are kept in
 *       range, and that a position's variant is spread evenly. What each
 *       stage of the leaf calendar draws is tested in
 *       {@link LeafCalendarGameTests}.</li>
 *   <li><b>Real trees</b>: an oak, a birch, a dark oak and a spruce of
 *       Dynamic Trees are planted by command, and every one of their leaf
 *       blocks is read the way the leaf model reads it. The tests check
 *       that neighbors agree about the side between them and that twigs
 *       point away from the wood. Then each tree is taken through a whole
 *       year of the leaf calendar, step by step: a block in full leaf is
 *       always the game's own, no leaf spot is ever drawn from more faces
 *       of leaves than the game's 6, neighbors must agree at every step
 *       about the side between them, and a kind that does not shed must
 *       look the same all year. The faces per leaf block through the year
 *       are written to the log.</li>
 * </ol>
 * What the game client really draws is checked by the self test in the
 * {@code dev} package, which needs a screen (or a pretend one).
 *
 * <h2>Why the tree tests ask for open sky</h2>
 * The game walls every test in with invisible blocks, and puts a lid on
 * top unless the test asks for open sky. A tree planted under the lid
 * would be cut off at four blocks. Each tree test has a batch of its own,
 * so that only one tree stands at a time; the crowns are wider than the
 * space between two tests.
 *
 * <h2>Why nothing depends on where a test stands</h2>
 * The game puts each test at a place of its choosing, and a leaf block's
 * variant depends on its place in the world. So no check here expects a
 * particular variant at a particular block; the checks hold for every
 * variant, or go through all of them.
 *
 * <p>These classes are left out of the released jar (see {@code build.gradle}).</p>
 */
@GameTestHolder(DynamicLeaves.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DynamicLeavesGameTests {

    private static final Direction[] DIRECTIONS = Direction.values();

    /** Where a mini branch can start. */
    private static final int[] BASES = {MiniBranch.FLUSH, MiniBranch.REACH, MiniBranch.DEEP};

    /**
     * The faces the unmodded game draws for every leaf block. No leaf spot
     * is ever drawn from more faces of leaves.
     */
    private static final int PLAIN_FACES = 6;

    /** One of the largest oaks Dynamic Trees knows, as its growth code. */
    static final String BIG_OAK = "JOJxOOKPz+vnSx8nSR+beJnzzz89x98+txuJXvzePt6WJ9y98mOOJ67+SPkxJ+fy8";

    private DynamicLeavesGameTests() {
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    /** The failures already written to the log, so that each is written once. */
    private static final Set<String> LOGGED_FAILURES = ConcurrentHashMap.newKeySet();

    /**
     * A failed check: writes it to the log, then stops the test. The log
     * matters because the game's own report of a failed test is short.
     */
    static GameTestAssertException failure(String message) {
        if (LOGGED_FAILURES.size() < 1000 && LOGGED_FAILURES.add(message)) {
            DynamicLeaves.LOGGER.warn("Dynamic Leaves test: a check did not hold: {}", message);
        }
        return new GameTestAssertException(message);
    }

    /** Fails the test with a message unless the condition holds. */
    static void check(boolean condition, String message) {
        if (!condition) {
            throw failure(message);
        }
    }

    /** The bit of one side in a set of sides. */
    private static int bit(Direction side) {
        return 1 << side.ordinal();
    }

    /** Where the face of a box on the given side lies, along that side's axis, in pixels. */
    private static float facePlane(MiniBranch.Box box, Direction side) {
        return switch (side) {
            case WEST -> box.x0();
            case EAST -> box.x1();
            case DOWN -> box.y0();
            case UP -> box.y1();
            case NORTH -> box.z0();
            case SOUTH -> box.z1();
        };
    }

    // ------------------------------------------------------------------
    // The rules as arithmetic
    // ------------------------------------------------------------------

    /** Whatever is packed into a recipe comes out again unchanged, and the face counts add up. */
    @GameTest(template = "empty", batch = "dynamicleaves_rules")
    public static void recipePacksAndUnpacks(GameTestHelper helper) {
        check(!Recipe.boxed(Recipe.NONE) && Recipe.twig(Recipe.NONE) == null && Recipe.bud(Recipe.NONE) == 0
                && Recipe.leafQuadCount(Recipe.NONE) == 0, "the mark for a whole leaf block of the game carries no pieces");
        for (LeafStage stage : LeafStage.values()) {
            for (int open = 0; open < 64; open++) {
                // Variants 0, 5, 10 and 15 give all three starts of a mini branch (the variant modulo 3).
                for (int variant = 0; variant < Recipe.VARIANTS; variant += 5) {
                    int base = BASES[variant % 3];
                    for (int twig = -1; twig < 6; twig++) {
                        Direction twigSide = twig < 0 ? null : DIRECTIONS[twig];
                        for (int forks = 0; forks <= MiniBranch.MAX_FORKS; forks += MiniBranch.MAX_FORKS) {
                            // A main twig has five faces, each thinner twig four more; the thin kind has two at most.
                            int twigFaces = twigSide == null ? 0
                                    : 5 + 4 * Math.min(forks, base == MiniBranch.DEEP ? MiniBranch.DEEP_FORKS : MiniBranch.MAX_FORKS);
                            // A leaf box of every size, with or without a mini branch.
                            for (int size = 1; size < ShapeRules.WHOLE_BLOCK; size++) {
                                int recipe = Recipe.box(open, size, stage);
                                if (twigSide != null) {
                                    recipe = Recipe.withTwig(Recipe.withVariant(recipe, variant), twigSide, base);
                                }
                                String what = stage + " box " + size + " free " + open + " variant " + variant + " twig " + twigSide
                                        + " start " + base + " forks " + forks;
                                check(recipe >= 0, "a recipe is never negative: " + what);
                                check(Recipe.boxed(recipe) && Recipe.boxSize(recipe) == size && Recipe.bud(recipe) == 0, "a box of its size, no bud: " + what);
                                check(Recipe.open(recipe) == open && Recipe.boxJoined(recipe) == (~open & Recipe.OPEN_MASK),
                                        "the sides it is not joined on kept: " + what);
                                check(Recipe.stage(recipe) == stage, "stage kept: " + what);
                                check(Recipe.variant(recipe) == (twigSide == null ? 0 : variant), "a box alone has no variant: " + what);
                                check(Recipe.twig(recipe) == twigSide && (twigSide == null || Recipe.twigBase(recipe) == base),
                                        "the mini branch kept: " + what);
                                check(Recipe.leafQuadCount(recipe) == Recipe.FACES_PER_BOX && Recipe.twigFaces(recipe, forks) == twigFaces
                                        && Recipe.quadCount(recipe, forks) == Recipe.FACES_PER_BOX + twigFaces, "faces counted: " + what);
                            }
                            // A spot without leaves: nothing, a mini branch, or a mini branch with a bud.
                            for (int bud = 0; bud <= ShapeSettings.MAX_BUD; bud++) {
                                if (bud != 0 && twigSide == null) {
                                    break;
                                }
                                int recipe = Recipe.withStage(Recipe.start(open, variant), stage);
                                if (twigSide != null) {
                                    recipe = Recipe.withTwig(recipe, twigSide, base);
                                }
                                if (bud != 0) {
                                    recipe = Recipe.withBud(recipe, bud);
                                }
                                String what = stage + " bud " + bud + " open " + open + " variant " + variant + " twig " + twigSide
                                        + " start " + base + " forks " + forks;
                                check(recipe >= 0 && !Recipe.boxed(recipe) && Recipe.boxSize(recipe) == 0, "no leaf box: " + what);
                                check(Recipe.open(recipe) == open && Recipe.variant(recipe) == variant && Recipe.stage(recipe) == stage,
                                        "open sides, variant and stage kept: " + what);
                                check(Recipe.twig(recipe) == twigSide && (twigSide == null || Recipe.twigBase(recipe) == base),
                                        "the mini branch kept: " + what);
                                check(Recipe.bud(recipe) == bud, "the bud kept: " + what);
                                int leafFaces = bud == 0 ? 0 : Recipe.FACES_PER_BUD;
                                check(Recipe.leafQuadCount(recipe) == leafFaces && Recipe.quadCount(recipe, forks) == leafFaces + twigFaces,
                                        "faces counted: " + what);
                            }
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    /**
     * The boxes of a mini branch: one main twig that comes out of the
     * wood, thinner twigs that leave it at right angles in different
     * directions, the faces that are counted are the faces that are
     * there, every face lies on a quarter pixel and none in a plane a bud
     * could have a face in, and one that stands upright is the short kind.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_rules")
    public static void miniBranchBoxes(GameTestHelper helper) {
        Set<String> looks = new HashSet<>();
        check(MiniBranch.upright(Direction.UP) && MiniBranch.upright(Direction.DOWN) && !MiniBranch.upright(Direction.NORTH)
                && !MiniBranch.upright(Direction.EAST), "a mini branch that grows up or down is the upright kind, a level one is not");
        // Both kinds of every start: the level one, and the short one that stands upright.
        for (int kind = 0; kind < BASES.length * 2; kind++) {
            int base = BASES[kind >> 1];
            boolean upright = (kind & 1) != 0;
            boolean deep = base == MiniBranch.DEEP;
            // The short kind is for mini branches that start at the wood; the link of a chain is the same both ways.
            boolean shortKind = upright && !deep;
            float thick = deep ? 1.0F : 2.0F;
            for (int variant = 0; variant < Recipe.VARIANTS; variant++) {
                for (int wanted = 0; wanted <= MiniBranch.MAX_FORKS; wanted++) {
                    String what = "start " + base + (upright ? " upright" : " level") + " variant " + variant + " wanted " + wanted;
                    List<MiniBranch.Box> boxes = MiniBranch.boxes(base, variant, wanted, upright);
                    int forks = Math.min(wanted, deep ? MiniBranch.DEEP_FORKS : MiniBranch.MAX_FORKS);
                    check(MiniBranch.forks(base, wanted) == forks && boxes.size() == 1 + forks, "a main twig and " + forks + " thinner ones: " + what);
                    int faces = 0;
                    for (MiniBranch.Box box : boxes) {
                        faces += Integer.bitCount(box.faces());
                    }
                    check(faces == MiniBranch.faceCount(base, wanted) && faces == 5 + 4 * forks, "five faces for the main twig and four for every thinner one, got " + faces + ": " + what);

                    // The main twig: a square stick up the middle, from the wood to its end.
                    MiniBranch.Box stem = boxes.get(0);
                    check(stem.along() == 1 && stem.strip() == 0, "the main twig is long in the direction the mini branch grows in: " + what);
                    check(stem.x1() - stem.x0() == thick && stem.z1() - stem.z0() == thick && stem.x0() + stem.x1() == 16.0F && stem.z0() + stem.z1() == 16.0F,
                            "it is " + thick + " thick and stands in the middle of the block's side: " + what);
                    float from = base == MiniBranch.REACH ? -MiniBranch.REACH_BACK : deep ? -MiniBranch.DEEP_BACK : 0.0F;
                    check(stem.y0() == from && stem.y1() == MiniBranch.length(base, variant, upright), "it starts where its kind starts and ends at its length: " + what);
                    if (shortKind) {
                        // The owner's rule: nothing goes straight up for more than about two thirds of a block.
                        // What stands on a limb is its stub or the gap to its bark, then the main twig. The
                        // thinnest limb has a stub of seven pixels; the thinnest limb without a stub (two
                        // pixels from its middle to its bark) leaves six pixels to the block's side.
                        float below = base == MiniBranch.REACH ? 6.0F : 7.0F;
                        check(stem.y1() >= 1.0F && below + stem.y1() >= 8.0F && below + stem.y1() <= 32.0F / 3.0F,
                                "an upright mini branch stands half to two thirds of a block above its limb, got " + (below + stem.y1()) + " pixels: " + what);
                    } else {
                        check(stem.y1() >= 8.0F && stem.y1() <= 13.0F, "it reaches past the middle of the block and stays inside it: " + what);
                    }
                    check(!stem.has(Direction.DOWN) && stem.has(Direction.UP), "its near end is in the wood and not drawn, its far end is: " + what);

                    // The thinner twigs.
                    Set<Direction> ways = new HashSet<>();
                    StringBuilder look = new StringBuilder().append(kind);
                    for (int i = 1; i < boxes.size(); i++) {
                        MiniBranch.Box fork = boxes.get(i);
                        check(fork.along() != 1 && fork.strip() == i, "a thinner twig lies across the main twig and shows a strip of bark of its own: " + what);
                        // On an upright one the thinner twigs are spread over the limb's stub too, so they may
                        // leave below the block's side: two pixels clear of the bark of the thinnest limb.
                        float lowest = !shortKind ? 0.0F : base == MiniBranch.REACH ? -4.0F : -5.0F;
                        check(fork.y1() - fork.y0() == 1.0F && fork.y0() > lowest && fork.y1() < stem.y1(), "it is one pixel thick and leaves the main twig below its end: " + what);
                        boolean alongX = fork.along() == 0;
                        float length = alongX ? fork.x1() - fork.x0() : fork.z1() - fork.z0();
                        float width = alongX ? fork.z1() - fork.z0() : fork.x1() - fork.x0();
                        check(width == 1.0F && length >= 3.0F && length <= 6.0F, "it is one pixel wide and three to six long: " + what);
                        // It touches a side of the main twig, and the face there is the one that is not drawn.
                        Direction toward;
                        if (alongX) {
                            toward = fork.x0() == stem.x1() ? Direction.WEST : fork.x1() == stem.x0() ? Direction.EAST : null;
                            check(fork.z0() >= stem.z0() && fork.z1() <= stem.z1(), "it sits on the side of the main twig: " + what);
                        } else {
                            toward = fork.z0() == stem.z1() ? Direction.NORTH : fork.z1() == stem.z0() ? Direction.SOUTH : null;
                            check(fork.x0() >= stem.x0() && fork.x1() <= stem.x1(), "it sits on the side of the main twig: " + what);
                        }
                        check(toward != null && !fork.has(toward) && !fork.has(toward.getOpposite()) && Integer.bitCount(fork.faces()) == MiniBranch.FORK_FACES,
                                "it starts on the main twig, and only its four long sides are drawn: " + what);
                        check(ways.add(toward), "no two thinner twigs of a mini branch point the same way: " + what);
                        check(fork.x0() >= 0.0F && fork.x1() <= 16.0F && fork.z0() >= 0.0F && fork.z1() <= 16.0F, "it stays inside the block: " + what);
                        look.append(' ').append(toward).append(fork.y0()).append('+').append(length);
                    }
                    if (wanted == MiniBranch.MAX_FORKS) {
                        looks.add(look.append(' ').append(stem.y1()).toString());
                    }

                    // Every face on a quarter pixel and none in a side of the block. None in a plane that a
                    // bud can have a face in: a bud sits in the middle across the mini branch, 3 to 8 pixels
                    // wide, with faces on whole and half pixels; along it its faces lie on whole pixels.
                    for (MiniBranch.Box box : boxes) {
                        for (Direction side : DIRECTIONS) {
                            if (!box.has(side)) {
                                continue;
                            }
                            float at = facePlane(box, side);
                            check(at * 4.0F == Math.round(at * 4.0F), "every face of a mini branch lies on a quarter pixel, got " + at + ": " + what);
                            check(at != 0.0F && at != 16.0F, "no face of a mini branch lies in a side of its block: " + what);
                            boolean onHalf = at * 2.0F == Math.round(at * 2.0F);
                            if (side.getAxis() == Direction.Axis.Y) {
                                check(at != Math.round(at), "no face across the mini branch on a whole pixel, got " + at + ": " + what);
                            } else {
                                check(!onHalf || Math.abs(at - 8.0F) < ShapeSettings.MIN_BUD / 2.0F,
                                        "no face along the mini branch where the side of a bud could be, got " + at + ": " + what);
                            }
                        }
                    }
                }
                // The bud on the end of the main twig holds that end and stays inside the block.
                for (int size = ShapeSettings.MIN_BUD; size <= ShapeSettings.MAX_BUD; size++) {
                    int end = MiniBranch.tuftEnd(base, variant, size, upright);
                    float length = MiniBranch.length(base, variant, upright);
                    check(end <= 16 && end - size >= 0, "a bud of " + size + " on the main twig stays inside the block: start " + base + " variant " + variant + (upright ? " upright" : ""));
                    check(end > length && end - size < length, "and holds the end of the main twig: start " + base + " variant " + variant + " size " + size);
                }
            }
        }
        // Sixteen variants give sixteen different mini branches of each kind.
        check(looks.size() == BASES.length * 2 * Recipe.VARIANTS, "every variant gives another mini branch, level and upright, got " + looks.size() + " different ones");
        check(MiniBranch.STEM_FACES == 5 && MiniBranch.FORK_FACES == 4 && MiniBranch.faceCount(MiniBranch.FLUSH, 3) == 17,
                "a whole mini branch is drawn from seventeen faces");
        helper.succeed();
    }

    /**
     * Where a leaf box lies in its block: it reaches the side of the block
     * on every joined side, its size from a joined side, in the middle
     * between two open ones; every face that is not in a side of the block
     * lies an eighth of a pixel in from a whole pixel. Two faces in the
     * same plane flicker, so no face of a leaf box may ever lie in a plane
     * that a face of a mini branch can lie in, whichever way the mini
     * branch is turned: the last leaves of autumn and the first of spring
     * are drawn around their twig.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_rules")
    public static void leafBoxesNeverMeetATwig(GameTestHelper helper) {
        // Every plane a face of a mini branch can lie in. Turned to grow another way, a plane at a
        // place stays at that place or goes to 16 less it, along one axis or another.
        Set<Float> twigPlanes = new HashSet<>();
        for (int base : BASES) {
            for (int upright = 0; upright < 2; upright++) {
                for (int variant = 0; variant < Recipe.VARIANTS; variant++) {
                    for (MiniBranch.Box box : MiniBranch.boxes(base, variant, MiniBranch.MAX_FORKS, upright == 1)) {
                        for (Direction side : DIRECTIONS) {
                            if (box.has(side)) {
                                twigPlanes.add(facePlane(box, side));
                                twigPlanes.add(16.0F - facePlane(box, side));
                            }
                        }
                    }
                }
            }
        }
        check(!twigPlanes.contains(0.0F) && !twigPlanes.contains(16.0F), "no face of a mini branch lies in a side of its block");
        float back = ShapeRules.DRAWN_BACK;
        check(back > 0.0F && back < 0.25F && back * 4.0F != Math.round(back * 4.0F), "a drawn-back face is off the quarter pixels, by less than a quarter");
        // Every size a leaf box can have: the sizes of the settings, and halfway from the largest to a whole block.
        for (int size = 1; size < ShapeRules.WHOLE_BLOCK; size++) {
            for (int free = 0; free < 64; free++) {
                float[] bounds = ShapeRules.boxBounds(size, free);
                String what = "size " + size + " free " + free;
                for (Direction.Axis axis : Direction.Axis.values()) {
                    int index = axis.ordinal();
                    boolean lowFree = (free & bit(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE))) != 0;
                    boolean highFree = (free & bit(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE))) != 0;
                    float lo = bounds[index];
                    float hi = bounds[3 + index];
                    String at = what + " along " + axis + ": " + lo + " to " + hi;
                    check(lo >= 0.0F && lo < hi && hi <= 16.0F, "the box lies inside its block: " + at);
                    check(lowFree ? lo - (float) Math.floor(lo) == back : lo == 0.0F,
                            "on a joined side in the side of the block, else an eighth in from a whole pixel: " + at);
                    check(highFree ? (float) Math.ceil(hi) - hi == back : hi == 16.0F,
                            "on a joined side in the side of the block, else an eighth in from a whole pixel: " + at);
                    float expected = !lowFree && !highFree ? 16.0F : lowFree && highFree ? size - 2.0F * back : size - back;
                    check(hi - lo == expected, "joined on both sides the whole block, else its size from the joined side: " + at);
                    if (lowFree && highFree) {
                        check(Math.abs(lo + hi - 16.0F) <= 1.0F, "between two open sides it sits in the middle: " + at);
                    }
                    if (lowFree) {
                        check(!twigPlanes.contains(lo), "never in a plane of a mini branch: " + at);
                    }
                    if (highFree) {
                        check(!twigPlanes.contains(hi), "never in a plane of a mini branch: " + at);
                    }
                }
            }
        }
        helper.succeed();
    }

    /** The packed surroundings give back what was put in; a block hangs on to wood first, and a twig grows away from there. */
    @GameTest(template = "empty", batch = "dynamicleaves_rules")
    public static void surroundPacksAndUnpacks(GameTestHelper helper) {
        for (int open = 0; open < 64; open++) {
            for (int wood = -1; wood < 6; wood++) {
                for (int heart = -1; heart < 6; heart++) {
                    for (int loaded = 0; loaded < 2; loaded++) {
                        Direction woodSide = wood < 0 ? null : DIRECTIONS[wood];
                        Direction heartSide = heart < 0 ? null : DIRECTIONS[heart];
                        int packed = Surround.of(open, woodSide, heartSide, loaded == 1);
                        String what = "open " + open + " wood " + woodSide + " heart " + heartSide + " loaded " + loaded;
                        check(Surround.open(packed) == open, "open sides kept: " + what);
                        check(Surround.openCount(packed) == Integer.bitCount(open), "open sides counted: " + what);
                        check(Surround.wood(packed) == woodSide, "wood kept: " + what);
                        check(Surround.heart(packed) == heartSide, "heart kept: " + what);
                        check(Surround.loaded(packed) == (loaded == 1), "load kept: " + what);
                        for (Direction side : DIRECTIONS) {
                            check(Surround.isOpen(packed, side) == ((open & bit(side)) != 0), "side " + side + " read back: " + what);
                        }
                        Direction support = Surround.support(packed);
                        if (woodSide != null) {
                            check(support == woodSide, "a block hangs on to the wood first: " + what);
                        } else if (heartSide != null) {
                            check(support == heartSide, "without wood, a block hangs on to the heart of the crown: " + what);
                        } else if (open == 63) {
                            check(support == null, "a block that touches nothing hangs on to nothing: " + what);
                        } else {
                            check(support != null && !Surround.isOpen(packed, support), "else a block hangs on to a covered side: " + what);
                            if (!Surround.isOpen(packed, Direction.DOWN)) {
                                check(support == Direction.DOWN, "and to the one below, if that is covered: " + what);
                            }
                        }
                        check(Surround.grow(packed) == (support == null ? Direction.UP : support.getOpposite()),
                                "a twig grows away from the side the block hangs on to, or up: " + what);
                    }
                }
            }
        }
        helper.succeed();
    }

    /** Numbers outside their range are pulled back into it. */
    @GameTest(template = "empty", batch = "dynamicleaves_rules")
    public static void settingsStayInRange(GameTestHelper helper) {
        ShapeSettings wild = new ShapeSettings(null, 99, 99, 1, 99, 1, 99, 1);
        check(wild.winterTwigs() == WinterTwigs.NEAR, "a missing choice of winter twigs becomes the mod's own");
        check(wild.twigDepth() == ShapeSettings.MAX_DEPTH, "the twig depth at most " + ShapeSettings.MAX_DEPTH);
        check(wild.firstSize() == ShapeSettings.MAX_LEAVES && wild.halfSize() == ShapeSettings.MAX_LEAVES,
                "the leaves of spring in range, the half-grown ones not smaller than the first: " + wild.firstSize() + ", " + wild.halfSize());
        check(wild.lastSize() == ShapeSettings.MIN_LEAVES && wild.fallSize() == ShapeSettings.MAX_LEAVES,
                "the leaves of autumn in range: " + wild.fallSize() + ", " + wild.lastSize());
        ShapeSettings tiny = new ShapeSettings(WinterTwigs.NONE, -5, 1, 1, -4, -1, 1, 1);
        check(tiny.twigDepth() == ShapeSettings.MIN_DEPTH && tiny.firstSize() == ShapeSettings.MIN_LEAVES && tiny.halfSize() == ShapeSettings.MIN_LEAVES
                        && tiny.fallSize() == ShapeSettings.MIN_LEAVES && tiny.lastSize() == ShapeSettings.MIN_LEAVES,
                "leaves are never smaller than half a block: " + tiny);
        check(ShapeSettings.MIN_LEAVES == 8 && ShapeSettings.MAX_LEAVES < ShapeRules.WHOLE_BLOCK, "leaves are at least half a block and less than a whole one");
        ShapeSettings later = new ShapeSettings(WinterTwigs.MORE, 3, 13, 9, 2, 4, 9, 13);
        check(later.halfSize() == 13 && later.fallSize() == 13, "a spot does not shrink while it grows, nor grow while it shrinks: " + later);
        check(wild.twigForks() == MiniBranch.MAX_FORKS && tiny.twigForks() == 0 && wild.withTwigForks(-4).twigForks() == 0,
                "the thinner twigs of a mini branch: 0 to " + MiniBranch.MAX_FORKS);
        check(wild.budSize() == ShapeSettings.MIN_BUD && tiny.budSize() == 0 && wild.withBudSize(0).budSize() == 0
                        && wild.withBudSize(99).budSize() == ShapeSettings.MAX_BUD,
                "a bud is never as thin as its twig, and 0 means none: " + wild.budSize());
        check(ShapeSettings.MAX_BUD <= ShapeSettings.MIN_LEAVES, "only buds are smaller than half a block");
        ShapeSettings standard = ShapeSettings.DEFAULT;
        check(standard.equals(new ShapeSettings(standard.winterTwigs(), standard.twigDepth(), standard.firstSize(), standard.halfSize(),
                        standard.twigForks(), standard.budSize(), standard.fallSize(), standard.lastSize())),
                "the mod's own numbers are all in range");
        check(standard.firstSize() == 8 && standard.halfSize() == 12 && standard.fallSize() == 12 && standard.lastSize() == 8
                        && ShapeRules.stageSize(standard, LeafStage.THIN) == 14,
                "the mod's own sizes: 14, 12 and 8 in autumn, 8 and 12 in spring");
        check(standard.withWinterTwigs(WinterTwigs.MORE).winterTwigs() == WinterTwigs.MORE, "changed copies");
        helper.succeed();
    }

    /** A position's variant never changes, and all 16 variants are about equally common. */
    @GameTest(template = "empty", batch = "dynamicleaves_rules")
    public static void variantsAreSpreadEvenly(GameTestHelper helper) {
        int[] counts = new int[Recipe.VARIANTS];
        int sameAsNeighbor = 0;
        int size = 24;
        for (int x = -size; x < size; x++) {
            for (int y = -size; y < size; y++) {
                for (int z = -size; z < size; z++) {
                    int variant = ShapeRules.variant(x, y, z);
                    check(variant >= 0 && variant < Recipe.VARIANTS, "a variant is between 0 and 15");
                    check(variant == ShapeRules.variant(x, y, z), "a position's variant never changes");
                    counts[variant]++;
                    if (variant == ShapeRules.variant(x + 1, y, z)) {
                        sameAsNeighbor++;
                    }
                }
            }
        }
        int total = 8 * size * size * size;
        int expected = total / Recipe.VARIANTS;
        for (int variant = 0; variant < Recipe.VARIANTS; variant++) {
            check(Math.abs(counts[variant] - expected) < expected / 10,
                    "variant " + variant + " comes up " + counts[variant] + " times, expected about " + expected);
        }
        check(Math.abs(sameAsNeighbor - expected) < expected / 10,
                "a neighbor has the same variant about one time in 16: " + sameAsNeighbor + " of " + total);
        helper.succeed();
    }


    // ------------------------------------------------------------------
    // Real trees
    // ------------------------------------------------------------------

    /** A big oak: a wide crown with many buried leaf blocks. */
    @GameTest(template = "empty", batch = "dynamicleaves_tree_oak", skyAccess = true)
    public static void aBigOak(GameTestHelper helper) {
        Tree tree = Tree.plant(helper, "dynamictrees:oak", BIG_OAK);
        try {
            tree.checkAll(true);
            tree.checkYear(true);
        } finally {
            tree.remove();
        }
        helper.succeed();
    }

    /** A birch: a narrow crown, nearly every leaf block at the edge. */
    @GameTest(template = "empty", batch = "dynamicleaves_tree_birch", skyAccess = true)
    public static void aBirch(GameTestHelper helper) {
        Tree tree = Tree.plant(helper, "dynamictrees:birch", Tree.storedCode("dynamictrees:birch", 0));
        try {
            tree.checkAll(false);
            tree.checkYear(true);
        } finally {
            tree.remove();
        }
        helper.succeed();
    }

    /** A dark oak: thick limbs and a broad, flat crown. */
    @GameTest(template = "empty", batch = "dynamicleaves_tree_dark_oak", skyAccess = true)
    public static void aDarkOak(GameTestHelper helper) {
        Tree tree = Tree.plant(helper, "dynamictrees:dark_oak", Tree.storedCode("dynamictrees:dark_oak", 0));
        try {
            tree.checkAll(true);
            tree.checkYear(true);
        } finally {
            tree.remove();
        }
        helper.succeed();
    }

    /** A spruce: thin layers of leaves around a single trunk. */
    @GameTest(template = "empty", batch = "dynamicleaves_tree_spruce", skyAccess = true)
    public static void aSpruce(GameTestHelper helper) {
        Tree tree = Tree.plant(helper, "dynamictrees:spruce", Tree.storedCode("dynamictrees:spruce", 0));
        try {
            tree.checkAll(false);
            tree.checkYear(false);
        } finally {
            tree.remove();
        }
        helper.succeed();
    }

    /**
     * Every other kind of tree, one after another, in several of the
     * shapes Dynamic Trees has stored for it. Acacia, mangrove and azalea
     * have thin crowns like the spruce.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_tree_others", skyAccess = true)
    public static void everyOtherKind(GameTestHelper helper) {
        for (String kind : List.of("dynamictrees:jungle", "dynamictrees:acacia", "dynamictrees:cherry", "dynamictrees:mangrove", "dynamictrees:azalea")) {
            for (int rank : new int[] {0, 12}) {
                Tree tree = Tree.plant(helper, kind, Tree.storedCode(kind, rank));
                try {
                    tree.checkAll(false);
                    tree.checkYear(false);
                } finally {
                    tree.remove();
                }
            }
        }
        helper.succeed();
    }

    /**
     * What a leaf block leans on, read from real blocks: another leaf block
     * below, and snow lying on top, which a smaller leaf spot must hold up.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_rules")
    public static void snowOnTopIsSeen(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block oakLeaves = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(ResourceLocation.parse("dynamictrees:oak_leaves"));
        check(oakLeaves instanceof DynamicLeavesBlock, "Dynamic Trees' oak leaves exist");
        ShapeSettings settings = ShapeSettings.DEFAULT;
        int fall = settings.fallSize();
        BlockPos leaf = helper.absolutePos(new BlockPos(3, 2, 3));
        // Flags 2 and 16: tell the clients, but let no neighbor react. A leaf
        // block in thin air would otherwise be removed by Dynamic Trees.
        level.setBlock(leaf, oakLeaves.defaultBlockState(), 2 | 16);
        BlockState state = level.getBlockState(leaf);
        check(state.is(oakLeaves), "the leaf block is placed");

        int alone = Surround.read(level, leaf, state);
        check(Surround.open(alone) == 63 && !Surround.loaded(alone), "a leaf block in thin air is open on all sides with nothing on top");
        check(Surround.wood(alone) == null && Surround.heart(alone) == null && Surround.support(alone) == null
                        && Surround.grow(alone) == Direction.UP,
                "with no wood and no leaves around it hangs on to nothing, and a twig would grow up");
        check(ShapeRules.recipe(settings, alone, 0, LeafStage.FULL, false) == Recipe.NONE, "in full leaf it is the game's own block");
        int aloneRecipe = ShapeRules.recipe(settings, alone, 0, LeafStage.THINNER, false);
        check(!Recipe.boxed(aloneRecipe) && Recipe.quadCount(aloneRecipe, settings.twigForks()) == 0,
                "with fewer leaves and nothing to lean on it would hang in the air: nothing is drawn");

        // On top of a better supplied leaf block it is an outermost tip: a smaller one sits on that block.
        level.setBlock(leaf.below(), oakLeaves.defaultBlockState().setValue(LeavesBlock.DISTANCE, 4), 2 | 16);
        level.setBlock(leaf, oakLeaves.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), 2 | 16);
        state = level.getBlockState(leaf);
        int tip = Surround.read(level, leaf, state);
        check(Surround.openCount(tip) == 5 && !Surround.isOpen(tip, Direction.DOWN), "the leaf block below covers the bottom side");
        check(Surround.heart(tip) == Direction.DOWN && Surround.support(tip) == Direction.DOWN && Surround.grow(tip) == Direction.UP,
                "the better supplied leaf block marks the heart; the tip hangs on to it and a twig grows away from it");
        int tipRecipe = ShapeRules.recipe(settings, tip, 0, LeafStage.THINNER, false);
        check(Recipe.boxed(tipRecipe) && Recipe.boxSize(tipRecipe) == fall && Recipe.boxJoined(tipRecipe) == bit(Direction.DOWN),
                "with fewer leaves it is a leaf box sitting on the block below");
        check(Recipe.quadCount(tipRecipe, settings.twigForks()) == Recipe.FACES_PER_BOX, "from six faces");

        level.setBlock(leaf.above(), Blocks.SNOW.defaultBlockState(), 2 | 16);
        int snowed = Surround.read(level, leaf, state);
        check(Surround.loaded(snowed), "a layer of snow on top is seen");
        check(Surround.isOpen(snowed, Direction.UP), "a layer of snow does not cover the top side");
        int recipe = ShapeRules.recipe(settings, snowed, 0, LeafStage.THINNER, false);
        check(Recipe.boxed(recipe) && Recipe.boxJoined(recipe) == (bit(Direction.DOWN) | bit(Direction.UP)),
                "with snow on top the leaf box reaches up to it, so that the snow does not hang in the air");

        // A full block on a side covers it and is no load.
        level.setBlock(leaf.above(), Blocks.STONE.defaultBlockState(), 2 | 16);
        level.setBlock(leaf.east(), oakLeaves.defaultBlockState().setValue(LeavesBlock.DISTANCE, 2), 2 | 16);
        int covered = Surround.read(level, leaf, level.getBlockState(leaf));
        check(!Surround.isOpen(covered, Direction.UP) && !Surround.loaded(covered), "a full block covers the top side and is no load");
        check(!Surround.isOpen(covered, Direction.EAST), "another leaf block covers the east side");
        check(Surround.heart(covered) == Direction.DOWN, "the best supplied neighbor stays the heart");
        check(Surround.openCount(covered) == 3, "three sides stay open");
        // Read as when the neighboring leaf blocks have no leaves, the sides toward them are open.
        int bare = Surround.read(level, leaf, level.getBlockState(leaf), new BlockPos.MutableBlockPos(), Surround.NO_LEAF_COVERS);
        check(Surround.isOpen(bare, Direction.EAST) && Surround.isOpen(bare, Direction.DOWN) && !Surround.isOpen(bare, Direction.UP),
                "a side toward a leaf block without leaves is open; the stone still covers");

        for (BlockPos pos : List.of(leaf, leaf.above(), leaf.east(), leaf.below())) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        helper.succeed();
    }

    /**
     * A Dynamic Trees tree planted for a test, with all its leaf blocks
     * found and read. Also used by the tests of the bare blocks.
     */
    static final class Tree {

        /** How far from the trunk, and how high, leaf blocks are looked for. */
        static final int REACH = 20;
        static final int HEIGHT = 56;

        final ServerLevel level;
        final String species;
        /** The block the tree stands on. */
        final BlockPos root;
        /** Where the tree had leaf blocks when it was planted. */
        final List<BlockPos> leaves = new ArrayList<>();

        private Tree(ServerLevel level, String species, BlockPos root) {
            this.level = level;
            this.species = species;
            this.root = root;
        }

        /**
         * One of the tree shapes Dynamic Trees has stored for a species, as
         * its growth code, counted from the largest.
         */
        static String storedCode(String species, int rank) {
            Species found = Species.REGISTRY.get(ResourceLocation.parse(species));
            check(found != null && found.isValid(), "Dynamic Trees knows the species " + species);
            List<JoCode> codes = new ArrayList<>(found.getJoCodes());
            check(!codes.isEmpty(), "Dynamic Trees has stored tree shapes for " + species);
            codes.sort(Comparator.comparingInt((JoCode code) -> code.toString().length()).reversed());
            return codes.get(Math.min(rank, codes.size() - 1)).toString();
        }

        /** Plants a full-grown tree in the middle of the test's area and finds its leaf blocks. Its soil is spent: it grows no more. */
        static Tree plant(GameTestHelper helper, String species, String code) {
            return plant(helper, species, code, 0);
        }

        /**
         * Plants a tree in the middle of the test's area and finds its leaf
         * blocks.
         *
         * @param fertility how much the soil under the tree still has to
         *                  give, 0 to 15; a tree on spent soil (0) does not
         *                  grow
         */
        static Tree plant(GameTestHelper helper, String species, String code, int fertility) {
            return plant(helper, species, code, fertility, 0);
        }

        /**
         * Plants a tree in the middle of the test's area, standing on a
         * block of dirt some way up in the air, and finds its leaf blocks.
         *
         * @param fertility how much the soil under the tree still has to
         *                  give, 0 to 15
         * @param raise     how many blocks above the floor of the test's
         *                  area the tree's soil is (0: on the floor)
         */
        static Tree plant(GameTestHelper helper, String species, String code, int fertility, int raise) {
            ServerLevel level = helper.getLevel();
            MinecraftServer server = level.getServer();
            BlockPos root = helper.absolutePos(new BlockPos(3, raise, 3));
            level.setBlock(root, Blocks.DIRT.defaultBlockState(), 2);
            boolean[] succeeded = {false};
            server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack().withLevel(level).withSuppressedOutput()
                            .withCallback((success, value) -> succeeded[0] = success),
                    "dt settree " + root.getX() + " " + root.getY() + " " + root.getZ() + " " + species + " " + code + " 0 " + fertility);
            check(succeeded[0], "Dynamic Trees plants a " + species);
            return at(level, species, root);
        }

        /**
         * A tree that already stands, planted by whatever means, with its
         * leaf blocks found.
         *
         * @param root the block the tree stands on
         */
        static Tree at(ServerLevel level, String species, BlockPos root) {
            Tree tree = new Tree(level, species, root);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = 0; y <= HEIGHT; y++) {
                for (int x = -REACH; x <= REACH; x++) {
                    for (int z = -REACH; z <= REACH; z++) {
                        pos.setWithOffset(root, x, y, z);
                        if (level.getBlockState(pos).getBlock() instanceof DynamicLeavesBlock) {
                            tree.leaves.add(pos.immutable());
                        }
                    }
                }
            }
            return tree;
        }

        /** Takes the tree out of the world again, so that the next test finds the place empty. */
        void remove() {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = 0; y <= HEIGHT; y++) {
                for (int x = -REACH; x <= REACH; x++) {
                    for (int z = -REACH; z <= REACH; z++) {
                        pos.setWithOffset(root, x, y, z);
                        BlockState state = level.getBlockState(pos);
                        if (state.getBlock() instanceof DynamicLeavesBlock || TreeHelper.isBranch(state) || TreeHelper.isRooty(state)
                                || pos.equals(root)) {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                        }
                    }
                }
            }
        }


        /**
         * All checks on a real tree in full leaf.
         *
         * @param fullCrown whether the tree has a full, rounded crown with
         *                  leaf blocks buried inside it
         */
        void checkAll(boolean fullCrown) {
            check(leaves.size() >= 40, "the " + species + " has leaves: " + leaves.size());
            int buried = 0;
            int nextToWood = 0;
            int[] byOpenSides = new int[7];
            for (BlockPos leaf : leaves) {
                BlockState state = level.getBlockState(leaf);
                int around = Surround.read(level, leaf, state);
                buried += Surround.open(around) == 0 ? 1 : 0;
                byOpenSides[Surround.openCount(around)]++;
                // Neighbors agree about the side between them.
                for (Direction side : DIRECTIONS) {
                    BlockPos near = leaf.relative(side);
                    BlockState other = level.getBlockState(near);
                    if (other.getBlock() instanceof LeavesBlock) {
                        check(!Surround.isOpen(around, side), "no open side toward another leaf block at " + leaf + " " + side);
                        check(!Surround.isOpen(Surround.read(level, near, other), side.getOpposite()),
                                "and the other leaf block agrees, at " + near);
                    } else if (other.isAir()) {
                        check(Surround.isOpen(around, side), "a side toward air is open at " + leaf + " " + side);
                    }
                }
                // Twigs point away from the wood.
                Direction wood = Surround.wood(around);
                if (wood != null) {
                    nextToWood++;
                    check(TreeHelper.isBranch(level.getBlockState(leaf.relative(wood))), "the wood side really has a branch, at " + leaf);
                    check(Surround.grow(around) == wood.getOpposite(), "a twig grows away from the branch, at " + leaf);
                    check((Surround.woodSides(around) & bit(wood)) != 0, "the branch is one of the sides a leaf box leans on, at " + leaf);
                } else {
                    for (Direction side : DIRECTIONS) {
                        BlockState other = level.getBlockState(leaf.relative(side));
                        check(!TreeHelper.isBranch(other), "a branch next to a leaf block is noticed, at " + leaf + " " + side + " of the " + species
                                + ": " + other + (other.isSolidRender(level, leaf.relative(side)) ? " (a full block)" : ""));
                    }
                    check(Surround.woodSides(around) == 0, "no branch to lean on where there is none, at " + leaf);
                    Direction heart = Surround.heart(around);
                    if (heart != null) {
                        BlockState inner = level.getBlockState(leaf.relative(heart));
                        check(inner.getBlock() instanceof LeavesBlock
                                        && inner.getValue(LeavesBlock.DISTANCE) > state.getValue(LeavesBlock.DISTANCE),
                                "the heart side has a better supplied leaf block, at " + leaf);
                    }
                }
            }
            check(nextToWood > 0, "some leaf blocks of the " + species + " touch a branch");
            if (fullCrown) {
                check(buried * 20 >= leaves.size(), "a full crown has buried leaf blocks: " + buried + " of " + leaves.size());
            }
            DynamicLeaves.LOGGER.info("Dynamic Leaves test: {} with {} leaf blocks, {} next to a branch, by open sides 0 to 6: {}",
                    species, leaves.size(), nextToWood, Arrays.toString(byOpenSides));
        }

        /**
         * The tree through a whole year of the leaf calendar, with the
         * mod's own rules and the Calendar mod's own seasons, one step
         * after another. The date of the world is not touched: a clock is
         * made by hand for every step.
         *
         * @param sheds whether this kind of tree loses its leaves
         */
        void checkYear(boolean sheds) {
            SeasonSettings rules = SeasonSettings.DEFAULT;
            CalendarRules year = CalendarRules.DEFAULT;
            check(SeasonsApi.hasWinter(level.getNoiseBiome(root.getX() >> 2, root.getY() >> 2, root.getZ() >> 2).value()),
                    "the test world has a winter where the " + species + " stands");
            LeafLook look = LeafLook.forThread();
            int count = leaves.size();
            BlockState[] states = new BlockState[count];
            for (int i = 0; i < count; i++) {
                states[i] = level.getBlockState(leaves.get(i));
            }
            long steps = (long) year.yearLength() * rules.stepsPerDay();
            long winterStart = (long) (year.firstDayOfYear(Season.WINTER) - 1) * rules.stepsPerDay();
            StringBuilder report = new StringBuilder();
            // The mod's own settings, and with more twigs on bare trees.
            for (ShapeSettings shape : List.of(ShapeSettings.DEFAULT, ShapeSettings.DEFAULT.withWinterTwigs(WinterTwigs.MORE))) {
                int forks = shape.twigForks();
                for (int i = 0; i < count; i++) {
                    check(look.recipe(shape, null, null, level, leaves.get(i), states[i]) == Recipe.NONE,
                            "without a clock every leaf block is in full leaf and is the game's own, at " + leaves.get(i));
                }
                double winterFaces = 0;
                double mostFaces = 0;
                long mostAt = 0;
                int twigs = 0;
                // A kind that keeps its leaves is the same at every step; a few steps show it.
                for (long step = 0; step < steps; step += sheds ? 1 : 37) {
                    LeafClock clock = LeafClock.of(rules, year, step);
                    String when = species + ", " + shape.winterTwigs() + " twigs, step " + step;
                    long faces = 0;
                    int bare = 0;
                    int twigsNow = 0;
                    String notBare = "";
                    for (int i = 0; i < count; i++) {
                        BlockPos leaf = leaves.get(i);
                        LeafStage stage = look.stage(clock, level, states[i], leaf.getX(), leaf.getY(), leaf.getZ());
                        int recipe = look.recipe(shape, clock, level, level, leaf, states[i]);
                        if (stage != LeafStage.BARE && notBare.isEmpty()) {
                            notBare = ", for one " + stage + " at " + leaf + " with supply number " + Surround.depth(states[i]);
                        }
                        if (!sheds || clock.allFull()) {
                            check(stage == LeafStage.FULL, "in full leaf, at " + leaf + ": " + when);
                        }
                        if (stage == LeafStage.FULL) {
                            check(recipe == Recipe.NONE, "a block in full leaf is the game's own, at " + leaf + ": " + when);
                            faces += PLAIN_FACES;
                            continue;
                        }
                        check(recipe >= 0 && Recipe.stage(recipe) == stage, "the recipe carries the stage of the block, at " + leaf + ": " + when);
                        check(Recipe.leafQuadCount(recipe) <= PLAIN_FACES,
                                "never more faces of leaves than the game's 6, got " + Recipe.leafQuadCount(recipe) + " at " + leaf + ": " + when);
                        faces += Recipe.quadCount(recipe, forks);
                        bare += stage == LeafStage.BARE ? 1 : 0;
                        twigsNow += Recipe.twig(recipe) != null && stage == LeafStage.BARE ? 1 : 0;
                        if (!sheds) {
                            continue;
                        }
                        // Neighbors agree: a side toward a leaf block is open exactly if that block has no leaves.
                        for (Direction side : DIRECTIONS) {
                            BlockPos near = leaf.relative(side);
                            BlockState other = level.getBlockState(near);
                            if (other.getBlock() instanceof LeavesBlock) {
                                boolean leafy = !look.stage(clock, level, other, near.getX(), near.getY(), near.getZ()).leafless();
                                check((Recipe.open(recipe) >> side.ordinal() & 1) == (leafy ? 0 : 1),
                                        "a side toward a leaf block is open exactly if that block has lost its leaves, at " + leaf + " " + side + ": " + when);
                            }
                        }
                    }
                    double perBlock = faces / (double) count;
                    if (step >= winterStart) {
                        check(!sheds || bare == count, "in winter every leaf block of a tree that sheds is bare: " + when + ", " + bare + " of " + count + notBare);
                        winterFaces = perBlock;
                        twigs = twigsNow;
                    }
                    if (perBlock > mostFaces) {
                        mostFaces = perBlock;
                        mostAt = step;
                    }
                }
                report.append(String.format(Locale.ROOT, "; %s twigs: winter %.2f (%d mini branches), most %.2f on day %d",
                        shape.winterTwigs().name().toLowerCase(Locale.ROOT), winterFaces, twigs, mostFaces, mostAt / rules.stepsPerDay() + 1));
            }
            DynamicLeaves.LOGGER.info("Dynamic Leaves test: {} through the year, {} leaf blocks, faces per leaf block (summer {}, the game's own){}",
                    species, count, PLAIN_FACES, report);
        }
    }
}
