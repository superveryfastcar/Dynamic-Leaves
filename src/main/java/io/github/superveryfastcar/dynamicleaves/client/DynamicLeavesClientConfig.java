package io.github.superveryfastcar.dynamicleaves.client;

import io.github.superveryfastcar.dynamicleaves.client.fall.FallSettings;
import io.github.superveryfastcar.dynamicleaves.shape.MiniBranch;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeSettings;
import io.github.superveryfastcar.dynamicleaves.shape.WinterTwigs;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The player's own settings, kept in {@code config/dynamicleaves-client.toml}
 * and shown in the game under Mods, Dynamic Leaves, Config. They change how
 * leaves are drawn for this player only.
 *
 * <p>Every number the leaves are drawn by while they fall and come back is
 * a setting here. The values the mod ships with are those of
 * {@link ShapeSettings#DEFAULT}.
 * When the leaves fall and come back is not a player's setting but a rule
 * of the world ({@link io.github.superveryfastcar.dynamicleaves.DynamicLeavesConfig}).</p>
 */
public final class DynamicLeavesClientConfig {

    /** The settings file's layout. */
    public static final ModConfigSpec SPEC;

    /** On which leaf spots of a bare tree a mini branch is drawn. */
    public static final ModConfigSpec.EnumValue<WinterTwigs> WINTER_TWIGS;

    /** How many thinner twigs leave the main twig of a mini branch. */
    public static final ModConfigSpec.IntValue TWIG_FORKS;

    /** With "more twigs": from which depth in the crown a leaf spot gets a twig. */
    public static final ModConfigSpec.IntValue TWIG_DEPTH;

    /** The size of the first leaves in spring. */
    public static final ModConfigSpec.IntValue FIRST_SIZE;

    /** The size of the half-grown leaves in spring. */
    public static final ModConfigSpec.IntValue HALF_SIZE;

    /** The size of the bud at the end of a mini branch, 0 for none. */
    public static final ModConfigSpec.IntValue BUD_SIZE;

    /** The size a leaf block shrinks to in autumn. */
    public static final ModConfigSpec.IntValue FALL_SIZE;

    /** The size of the last leaves in autumn. */
    public static final ModConfigSpec.IntValue LAST_SIZE;

    /** Whether leaves drift down from the crowns while the leaves fall. */
    public static final ModConfigSpec.BooleanValue FALLING_LEAVES;

    /** How many leaves fall. */
    public static final ModConfigSpec.IntValue FALL_AMOUNT;

    /** How far from the player leaves start, in blocks. */
    public static final ModConfigSpec.IntValue FALL_DISTANCE;

    /** How many leaves may be on their way at once. */
    public static final ModConfigSpec.IntValue FALL_MOST;

    /** How many leaves a leaf block lets go when it changes in view. */
    public static final ModConfigSpec.IntValue FALL_BURST;

    static {
        ShapeSettings standard = ShapeSettings.DEFAULT;
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("How the leaves of Dynamic Trees are drawn while they fall and come back, as seen by this player.",
                  "A leaf block in full leaf is always drawn as the game draws it.",
                  "Changes to this file are used as soon as it is saved.")
         .push("leaves");
        WINTER_TWIGS = b.comment("Small branches on trees that have lost their leaves, in the bark of the tree: one main twig",
                                 "that grows out of the wood, with thinner twigs that leave it (see \"Thinner twigs per branch\", twigForks).",
                                 "NONE: a bare tree shows the branches of Dynamic Trees only.",
                                 "NEAR: a small branch wherever a leaf block touches a branch.",
                                 "MORE: also on leaf blocks deeper in the crown (see \"More branches: from depth\", twigDepth).",
                                 "A denser winter crown.",
                                 "In spring the same small branches carry a bud, and then the first leaves.")
                .defineEnum("winterTwigs", standard.winterTwigs());
        TWIG_FORKS = b.comment("How many thinner twigs leave the main twig of a small branch, each in another direction.",
                               "The main twig is drawn from 5 faces and every thinner twig from 4 more. With 3 that is 17 faces",
                               "on every leaf block that touches a branch, all winter. Lower this if bare forests cost too many frames;",
                               "0 leaves the main twig alone.")
                .defineInRange("twigForks", standard.twigForks(), 0, MiniBranch.MAX_FORKS);
        b.pop();

        b.comment("The sizes leaves are drawn at while they fall and come back. A block has 16 pixels from one side to the other.",
                  "Leaves are never drawn smaller than half a block (8); only buds are smaller.",
                  "Also: from which depth in the crown small branches grow with \"Small branches in winter\" set to More.")
         .push("numbers");
        TWIG_DEPTH = b.comment("Only with \"Small branches in winter\" set to More (winterTwigs = MORE).",
                               "Dynamic Trees gives every leaf block a number for how well it is supplied,",
                               "1 at the far edge of the crown and higher toward the twig. A leaf block with this number",
                               "or more gets a small branch even if it touches no wood. It grows out of the leaf block it",
                               "hangs on to, and is thinner than one that grows out of wood.")
                .defineInRange("twigDepth", standard.twigDepth(), ShapeSettings.MIN_DEPTH, ShapeSettings.MAX_DEPTH);
        FIRST_SIZE = b.comment("Spring: the size of the first leaves on a leaf block, in pixels (a block is 16).",
                               "Leaves are never smaller than half a block; only buds are.")
                .defineInRange("firstSize", standard.firstSize(), ShapeSettings.MIN_LEAVES, ShapeSettings.MAX_LEAVES);
        HALF_SIZE = b.comment("Spring: the size of the half-grown leaves, in pixels. Not below",
                             "\"First leaves: size\" (firstSize).")
                .defineInRange("halfSize", standard.halfSize(), ShapeSettings.MIN_LEAVES, ShapeSettings.MAX_LEAVES);
        BUD_SIZE = b.comment("Spring: the size of the bud at the end of a small branch in the days before the first leaves,",
                             "in pixels. 0: no buds. (1 and 2 are read as 3: a bud as thin as its twig could not be seen.)")
                .defineInRange("budSize", standard.budSize(), 0, ShapeSettings.MAX_BUD);
        FALL_SIZE = b.comment("Autumn: the size a leaf block shrinks to when most of its leaves are gone, in pixels.",
                              "Not below \"Last leaves: size\" (lastSize). Before that, it is halfway between this and a whole block.")
                .defineInRange("fallSize", standard.fallSize(), ShapeSettings.MIN_LEAVES, ShapeSettings.MAX_LEAVES);
        LAST_SIZE = b.comment("Autumn: the size of the last leaves before a leaf block is bare, in pixels (a block is 16).",
                              "Leaves are never smaller than half a block; only buds are.")
                .defineInRange("lastSize", standard.lastSize(), ShapeSettings.MIN_LEAVES, ShapeSettings.MAX_LEAVES);
        b.pop();

        FallSettings fall = FallSettings.DEFAULT;
        b.comment("Leaves that drift down from the crowns while the leaves fall, in the last days of autumn.",
                  "They are a look of this player's game only: nothing falls in the world, and nothing piles up.")
         .push("fallingLeaves");
        FALLING_LEAVES = b.comment("false: no leaves drift down. Nothing is looked at either, so this costs nothing.")
                .define("fallingLeaves", fall.enabled());
        FALL_AMOUNT = b.comment("How many leaves fall: 1 is a few, 3 a steady fall, 10 a shower.",
                                "This is how many places near the player are looked at per tick, so it costs",
                                "a little more at a higher number even where there are no trees.")
                .defineInRange("amount", fall.amount(), FallSettings.MIN_AMOUNT, FallSettings.MAX_AMOUNT);
        FALL_DISTANCE = b.comment("How far from the player leaves may start, in blocks. Further: leaves in more of the view,",
                                  "but fewer close by, because the places are drawn from a larger space.")
                .defineInRange("distance", fall.distance(), FallSettings.MIN_DISTANCE, FallSettings.MAX_DISTANCE);
        FALL_MOST = b.comment("How many leaves may be on their way at once. 200 cost about as much as light rain.",
                              "0: none, and nothing is looked at either, the same as switching \"Falling leaves\" off",
                              "(fallingLeaves = false).")
                .defineInRange("most", fall.most(), FallSettings.MIN_MOST, FallSettings.MAX_MOST);
        FALL_BURST = b.comment("How many leaves a leaf block lets go in the moment it thins, shrinks or goes bare, so that the",
                               "change is not a sudden swap. Only for leaf blocks within \"How far from you (blocks)\" (distance) that the",
                               "player is looking toward, and never more leaves than \"Most leaves in the air\" (most) allows.",
                               "0: none, and nothing is looked at for it.")
                .defineInRange("burst", fall.burst(), FallSettings.MIN_BURST, FallSettings.MAX_BURST);
        b.pop();

        SPEC = b.build();
    }

    private DynamicLeavesClientConfig() {
    }

    /**
     * The shape settings as the file has them now, or the mod's own
     * values while the file is not read yet.
     */
    public static ShapeSettings shapeSettings() {
        if (!SPEC.isLoaded()) {
            return ShapeSettings.DEFAULT;
        }
        return new ShapeSettings(WINTER_TWIGS.get(), TWIG_DEPTH.get(), FIRST_SIZE.get(), HALF_SIZE.get(),
                TWIG_FORKS.get(), BUD_SIZE.get(), FALL_SIZE.get(), LAST_SIZE.get());
    }

    /**
     * The settings of the falling leaves as the file has them now, or the
     * mod's own values while the file is not read yet.
     */
    public static FallSettings fallSettings() {
        if (!SPEC.isLoaded()) {
            return FallSettings.DEFAULT;
        }
        return new FallSettings(FALLING_LEAVES.get(), FALL_AMOUNT.get(), FALL_DISTANCE.get(), FALL_MOST.get(), FALL_BURST.get());
    }
}
