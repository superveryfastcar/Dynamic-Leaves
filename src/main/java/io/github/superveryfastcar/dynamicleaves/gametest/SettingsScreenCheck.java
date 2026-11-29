package io.github.superveryfastcar.dynamicleaves.gametest;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;
import org.slf4j.Logger;

/**
 * Checks this mod's settings the way NeoForge's settings screen (Mods menu,
 * Config button) shows them, so that no setting turns up there with a raw
 * key, a choice in capitals or a name that is cut off.
 *
 * <p>The screen ({@code net.neoforged.neoforge.client.gui.ConfigurationScreen})
 * looks up these texts, and this check looks for each of them in the mod's
 * English language file:</p>
 * <ul>
 *   <li>{@code <mod>.configuration.title}: the title of the mod's settings.</li>
 *   <li>{@code <mod>.configuration.section.<file name with dots>}, and the same
 *       with {@code .title}: the name of each file (for example
 *       {@code rest.configuration.section.rest.client.toml}).</li>
 *   <li>The name of every setting and section: the translation key given in
 *       the code, or else {@code <mod>.configuration.<last part of its path>}.
 *       A missing one shows as that key on the screen.</li>
 * </ul>
 * <p>And it checks:</p>
 * <ul>
 *   <li>Every name fits on its row. The screen gives a name 150 pixels and
 *       cuts a longer one off with "...". Sections and lists show their name
 *       with "..." after it, so theirs must fit in 144. The widths are those
 *       of the game's default font, built into this class (see
 *       {@link #width}), because a game test has no font to measure with.</li>
 *   <li>Every setting and section has a description of its own: a comment
 *       (shown as its tooltip) or a {@code .tooltip} text. The lines NeoForge
 *       adds to a comment by itself ({@code Default:}, {@code Range:},
 *       {@code Allowed Values:}) do not count.</li>
 *   <li>Every choice setting (an enum) implements {@link TranslatableEnum},
 *       each choice's name is in the language file, and the setting has a
 *       {@code .tooltip} text. Otherwise the screen shows the constant names,
 *       such as {@code YEAR_BELOW}, on the button or in the tooltip.</li>
 *   <li>Every list that may grow has a "+" button (a new-entry supplier), and
 *       the entry it adds is already valid, so "Done" stays usable.</li>
 *   <li>Every setting has a type the screen can edit (a true/false setting
 *       must be made with {@code define(path, boolean)}, which gives a
 *       {@code BooleanValue}).</li>
 *   <li>No number shows with a long tail of digits (0.10000000149011612 for
 *       0.1, from a {@code float} turned into a {@code double}).</li>
 * </ul>
 * <p>{@link #unlistedFiles} adds a check, in a running game, that every config
 * file the mod has registered on that side is in the list given to the check
 * under its real name, so a new file cannot be forgotten. A file the mod
 * registers only in its client code is not registered in a game test, which
 * runs on a server, so it has to be listed by hand.</p>
 *
 * <p>It reads the language file straight from the mod's resources, so it
 * works without a game client, where no language is loaded (in a game test
 * on a server, or in a plain unit test). The same class is in each of our
 * mods that has settings; only the package differs.</p>
 *
 * <p>For tests that a change made on the screen really reaches the mod, it
 * also has {@link #needingRestart} (which settings the screen says need the
 * world reopened or the game restarted), {@link #announceChange} (what the
 * screen's "Done" does, without writing the file) and
 * {@link #restoreAfterTest}.</p>
 */
public final class SettingsScreenCheck {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * The longest failure message for a game test. The test framework also
     * writes the message into a book beside the test, whose pages hold 1024
     * characters; a longer message makes it log an error of its own.
     */
    private static final int MESSAGE_LENGTH = 1000;

    /** Room for a name on its row, in pixels: the label is a button's width (150). */
    static final int NAME_WIDTH = 150;

    /** Room for a section's or list's name: they show {@code "<name>..."}, and the dots take 6 pixels. */
    static final int SECTION_NAME_WIDTH = NAME_WIDTH - 6;

    /**
     * Widths in pixels of the characters from space (32) to {@code ~} (126)
     * in the game's default font, one character each: {@code '0'} plus the
     * width. A width is the character's advance, its picture in
     * {@code textures/font/ascii.png} plus one pixel of gap (a space is 4).
     */
    private static final String ASCII_WIDTHS =
            "42466662444626266666666666225656766666666466666666666666666464663666665662653666666646666664247";

    /**
     * The same for U+00A0 to U+00FF (from {@code textures/font/accented.png}
     * and {@code nonlatin_european.png}), {@code ':'} meaning 10. The two the
     * pictures lack (the no-break space and the cedilla) count as
     * {@link #UNKNOWN_WIDTH}.
     */
    private static final String LATIN1_WIDTHS =
            ":26686264857648656553672:4578886666666:6666644447666666666666666666666:6666633446666666666666666";

    /**
     * The width counted for any other character: that of the widest one in
     * the tables, so that a name with such a character is never passed by
     * mistake.
     */
    private static final int UNKNOWN_WIDTH = 10;

    /**
     * One config file of the mod.
     *
     * @param type the file's type
     * @param spec the file's description
     * @param name the file's name if the mod registered it with a name of its
     *             own, or null for NeoForge's {@code <mod>-<type>.toml}
     */
    public record ConfigFile(ModConfig.Type type, ModConfigSpec spec, String name) {

        /**
         * A file registered without a name of its own.
         *
         * @param type the file's type, which gives its name ({@code <mod>-<type>.toml})
         * @param spec the file's description
         */
        public ConfigFile(ModConfig.Type type, ModConfigSpec spec) {
            this(type, spec, null);
        }

        /** The file's name, as NeoForge and its settings screen know it. */
        String fileName(String modId) {
            return name != null ? name : String.format(Locale.ROOT, "%s-%s.toml", modId, type.extension());
        }
    }

    private SettingsScreenCheck() {
    }

    /**
     * Every problem found, one line each; an empty list if there is none.
     *
     * @param modId the mod's id
     * @param files every config file of the mod
     */
    public static List<String> problems(String modId, List<ConfigFile> files) {
        List<String> problems = new ArrayList<>();
        Map<String, String> lang = readLanguage(modId, problems);
        need(lang, modId + ".configuration.title", "the title of the settings", problems);
        for (ConfigFile file : files) {
            String key = modId + ".configuration.section." + file.fileName(modId).replaceAll("[^a-zA-Z0-9]+", ".")
                    .replaceFirst("^\\.", "").replaceFirst("\\.$", "").toLowerCase(Locale.ENGLISH);
            need(lang, key, "the name of " + file.fileName(modId), problems);
            need(lang, key + ".title", "the title of " + file.fileName(modId), problems);
            walk(modId, file, file.spec(), file.spec().getValues(), specs(file.spec().getSpec()), new ArrayList<>(), lang, problems);
        }
        return problems;
    }

    /**
     * The config files the mod has registered with NeoForge on this side
     * that are missing from the given list or listed under another name, one
     * line each, so that a new file cannot be left out of {@link #problems}.
     * Needs a running game (a game test), since only then are the files
     * registered; files registered only in client code are not seen there.
     *
     * @param modId the mod's id
     * @param files the files given to {@link #problems}
     */
    public static List<String> unlistedFiles(String modId, List<ConfigFile> files) {
        List<String> problems = new ArrayList<>();
        for (ModConfig registered : ModConfigs.getModConfigs(modId)) {
            ConfigFile listed = files.stream().filter(f -> f.spec() == registered.getSpec()).findFirst().orElse(null);
            if (listed == null) {
                problems.add(registered.getFileName() + " is registered but not checked: add it to the list of files");
            } else if (!registered.getFileName().equals(listed.fileName(modId))) {
                problems.add(registered.getFileName() + " is listed as " + listed.fileName(modId)
                        + ": give the list the name the file is registered with");
            }
        }
        return problems;
    }

    /**
     * A test's failure message: as many of the problems as fit in a game
     * test's message, then how many more there are. Every problem is also
     * written to the log, so none is lost.
     *
     * @param problems the problems found, at least one
     */
    public static String failureMessage(List<String> problems) {
        StringBuilder message = new StringBuilder("The settings screen has " + problems.size()
                + (problems.size() == 1 ? " problem:" : " problems (all of them are in the log):"));
        int shown = 0;
        for (String problem : problems) {
            LOGGER.error("Settings screen problem: {}", problem);
            String line = "\n" + problem;
            if (message.length() + line.length() <= MESSAGE_LENGTH - 40) {
                message.append(line);
                shown++;
            }
        }
        if (shown == 0) {
            message.append("\n").append(problems.getFirst(), 0, Math.min(problems.getFirst().length(), MESSAGE_LENGTH - 120)).append("...");
            shown = 1;
        }
        if (shown < problems.size()) {
            message.append("\n... and ").append(problems.size() - shown).append(" more");
        }
        return message.toString();
    }

    /**
     * Every setting in a config file, those in sections included, in the
     * order of the file.
     *
     * @param spec the file's description
     */
    public static List<ModConfigSpec.ConfigValue<?>> values(ModConfigSpec spec) {
        List<ModConfigSpec.ConfigValue<?>> values = new ArrayList<>();
        collectValues(spec.getValues(), values);
        return values;
    }

    /**
     * The settings of a config file that the screen marks as needing the
     * world to be reopened or the game to be restarted, one line each (path
     * and restart type); an empty list if every setting applies at once.
     *
     * @param spec the file's description
     */
    public static List<String> needingRestart(ModConfigSpec spec) {
        return values(spec).stream()
                .filter(value -> value.getSpec().restartType() != ModConfigSpec.RestartType.NONE)
                .map(value -> String.join(".", value.getPath()) + " (" + value.getSpec().restartType() + ")")
                .toList();
    }

    /**
     * Tells the mod that settings in a file have changed, the way the screen
     * does when "Done" is pressed: NeoForge saves the file and posts
     * {@code ModConfigEvent.Reloading} for it to the mod. This posts the same
     * event but does not write the file, so a test leaves the settings of the
     * test run as they were. Give the new values with {@code set()} first, as
     * the screen does.
     *
     * @param modId the mod's id
     * @param spec  the file whose settings changed; it must be registered by
     *              the mod on this side
     */
    public static void announceChange(String modId, ModConfigSpec spec) {
        ModConfig config = ModConfigs.getModConfigs(modId).stream()
                .filter(registered -> registered.getSpec() == spec)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("the config file is not registered by " + modId + " on this side"));
        ModList.get().getModContainerById(modId).orElseThrow().acceptEvent(new ModConfigEvent.Reloading(config));
    }

    /**
     * Runs {@code restore} when the test ends, whether it passed or failed,
     * so that a test which changes settings leaves them as they were for the
     * tests after it.
     *
     * @param helper  the running test
     * @param restore puts the settings back (and tells the mod, with
     *                {@link #announceChange})
     */
    public static void restoreAfterTest(GameTestHelper helper, Runnable restore) {
        helper.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo info) {
            }

            @Override
            public void testPassed(GameTestInfo info, GameTestRunner runner) {
                restore.run();
            }

            @Override
            public void testFailed(GameTestInfo info, GameTestRunner runner) {
                restore.run();
            }

            @Override
            public void testAddedForRerun(GameTestInfo original, GameTestInfo rerun, GameTestRunner runner) {
            }
        });
    }

    /**
     * The width of a text in the game's default font, in pixels, as the
     * screen measures a name (plain text, no bold).
     *
     * @param text the text
     */
    static int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 32 && c <= 126) {
                width += ASCII_WIDTHS.charAt(c - 32) - '0';
            } else if (c >= 0xA0 && c <= 0xFF) {
                width += LATIN1_WIDTHS.charAt(c - 0xA0) - '0';
            } else {
                width += UNKNOWN_WIDTH;
            }
        }
        return width;
    }

    /**
     * One section (or the top of a file), entry by entry, the same way the
     * screen builds its rows.
     */
    private static void walk(String modId, ConfigFile file, ModConfigSpec spec, UnmodifiableConfig values,
                             Map<String, Object> valueSpecs, List<String> path, Map<String, String> lang, List<String> problems) {
        for (UnmodifiableConfig.Entry entry : values.entrySet()) {
            String key = entry.getKey();
            List<String> fullPath = new ArrayList<>(path);
            fullPath.add(key);
            String where = file.fileName(modId) + " " + String.join(".", fullPath);
            Object raw = entry.getRawValue();
            if (raw instanceof ModConfigSpec.ConfigValue<?> value && valueSpecs.get(key) instanceof ModConfigSpec.ValueSpec valueSpec) {
                String nameKey = valueSpec.getTranslationKey() != null ? valueSpec.getTranslationKey() : modId + ".configuration." + key;
                need(lang, nameKey, "the name of " + where, problems);
                boolean list = valueSpec instanceof ModConfigSpec.ListValueSpec;
                checkWidth(where, lang.get(nameKey), list ? SECTION_NAME_WIDTH : NAME_WIDTH, problems);
                if (!hasText(lang, nameKey + ".tooltip") && ownComment(valueSpec.getComment()).isBlank()) {
                    problems.add(where + " has no description: give it a comment or a " + nameKey + ".tooltip text");
                }
                checkValue(where, nameKey, value, valueSpec, lang, problems);
            } else if (raw instanceof UnmodifiableConfig subsection && valueSpecs.get(key) instanceof UnmodifiableConfig subSpecs) {
                if (subSpecs.isEmpty()) {
                    continue;
                }
                String levelKey = spec.getLevelTranslationKey(fullPath);
                String nameKey = levelKey != null ? levelKey : modId + ".configuration." + key;
                need(lang, nameKey, "the name of section " + where, problems);
                checkWidth("section " + where, lang.get(nameKey), SECTION_NAME_WIDTH, problems);
                if (!hasText(lang, nameKey + ".tooltip") && ownComment(spec.getLevelComment(fullPath)).isBlank()) {
                    problems.add("section " + where + " has no description: give it a comment or a " + nameKey + ".tooltip text");
                }
                walk(modId, file, spec, subsection, specs(subSpecs), fullPath, lang, problems);
            } else {
                problems.add(where + " is something the settings screen cannot show");
            }
        }
    }

    /** The checks that depend on what kind of setting it is. */
    private static void checkValue(String where, String nameKey, ModConfigSpec.ConfigValue<?> value, ModConfigSpec.ValueSpec spec,
                                   Map<String, String> lang, List<String> problems) {
        Object fallback = spec.getDefault();
        if (spec instanceof ModConfigSpec.ListValueSpec list) {
            List<?> start = fallback instanceof List<?> l ? l : List.of();
            ModConfigSpec.Range<Integer> size = list.getSizeRange();
            boolean mayGrow = size == null || size.test(start.size() + 1);
            if (!mayGrow) {
                return;
            }
            if (list.getNewElementSupplier() == null) {
                problems.add(where + " is a list without a \"+\" button: give it a new-entry supplier");
                return;
            }
            List<Object> grown = new ArrayList<>(start);
            grown.add(list.getNewElementSupplier().get());
            if (!list.test(grown)) {
                problems.add(where + ": the entry \"+\" adds (" + grown.getLast() + ") is not valid, so Done would stay grey");
            }
            return;
        }
        if (!editable(value, fallback)) {
            problems.add(where + " has a type the settings screen cannot edit (" + value.getClass().getSimpleName() + " of "
                    + fallback.getClass().getSimpleName() + "; a true/false setting needs define(path, boolean))");
        }
        if (fallback instanceof Enum<?>) {
            checkChoice(where, nameKey, spec, lang, problems);
        }
        checkNumber(where, "default", fallback, problems);
        if (spec.getRange() != null) {
            checkNumber(where, "lowest value", spec.getRange().getMin(), problems);
            checkNumber(where, "highest value", spec.getRange().getMax(), problems);
        }
    }

    /**
     * Whether the screen gives this setting a control (and not just a grey
     * text): the same cases as {@code ConfigurationSectionScreen.rebuild()}.
     * A plain {@code ConfigValue} is editable for text, whole numbers,
     * decimals and choices; otherwise only the typed values are, so a
     * true/false setting made as a plain {@code ConfigValue<Boolean>} is not.
     */
    private static boolean editable(ModConfigSpec.ConfigValue<?> value, Object fallback) {
        if (value.getClass() == ModConfigSpec.ConfigValue.class) {
            return fallback instanceof String || fallback instanceof Integer || fallback instanceof Long
                    || fallback instanceof Double || fallback instanceof Enum<?>;
        }
        return value instanceof ModConfigSpec.BooleanValue || value instanceof ModConfigSpec.IntValue
                || value instanceof ModConfigSpec.LongValue || value instanceof ModConfigSpec.DoubleValue
                || value instanceof ModConfigSpec.EnumValue<?>;
    }

    /**
     * A choice setting: each choice has a readable name on the button, and
     * the setting has a {@code .tooltip} text, because without one the
     * tooltip is the comment, to which NeoForge adds "Allowed Values: " with
     * the constant names.
     */
    private static void checkChoice(String where, String nameKey, ModConfigSpec.ValueSpec spec,
                                    Map<String, String> lang, List<String> problems) {
        Class<?> type = spec.getClazz();
        if (type == null || !TranslatableEnum.class.isAssignableFrom(type)) {
            problems.add(where + " is a choice whose enum does not implement TranslatableEnum: the screen shows the constant names");
            return;
        }
        if (!hasText(lang, nameKey + ".tooltip")) {
            problems.add(where + " is a choice without a " + nameKey + ".tooltip text: its tooltip would end with "
                    + "\"Allowed Values:\" and the constant names");
        }
        for (Object constant : type.getEnumConstants()) {
            if (!spec.test(constant)) {
                continue;
            }
            String constantName = ((Enum<?>) constant).name();
            Component name = ((TranslatableEnum) constant).getTranslatedName();
            if (name.getContents() instanceof TranslatableContents contents) {
                need(lang, contents.getKey(), "the name of choice " + constantName + " of " + where, problems);
            } else if (name.getString().isBlank()) {
                problems.add(where + ": choice " + constantName + " has an empty name");
            } else if (name.getString().equals(constantName)) {
                problems.add(where + ": choice " + constantName + " is named with its constant name; give it a readable one");
            }
        }
    }

    /**
     * Adds a problem if a name is too wide for its row, where the screen
     * would cut it off with "...".
     *
     * @param where the setting or section, for the message
     * @param name  its name from the language file, or null if missing (reported elsewhere)
     * @param room  the room on the row in pixels
     */
    private static void checkWidth(String where, String name, int room, List<String> problems) {
        if (name == null) {
            return;
        }
        int width = width(name);
        if (width > room) {
            problems.add(where + ": the name \"" + name + "\" is " + width + " pixels wide, but its row has room for "
                    + room + ", so the screen cuts it off; shorten it and say the rest in the description");
        }
    }

    /**
     * Adds a problem if a number would show with a long tail of digits, such
     * as 0.10000000149011612 for 0.1. That happens when a {@code float} is
     * turned into a {@code double}: the screen and the file show the
     * double's every digit.
     */
    private static void checkNumber(String where, String what, Object number, List<String> problems) {
        if (number instanceof Double d && !d.isNaN() && !d.isInfinite() && (double) (float) d.doubleValue() == d
                && !Double.toString(d).equals(Float.toString((float) d.doubleValue()))) {
            problems.add(where + ": the " + what + " shows as " + d + " on the screen; give it as a double ("
                    + (float) d.doubleValue() + ") instead of a float");
        }
    }

    /**
     * A comment as the mod wrote it: without the lines NeoForge adds by
     * itself (" Default: ..." and " Range: ..." for a number with limits,
     * "Allowed Values: ..." for a choice), which say nothing about what the
     * setting does. An empty text for no comment.
     */
    private static String ownComment(String comment) {
        if (comment == null) {
            return "";
        }
        return comment.lines()
                .filter(line -> !line.startsWith(" Default: ") && !line.startsWith(" Range: ") && !line.startsWith("Allowed Values: "))
                .collect(Collectors.joining("\n"));
    }

    /** Adds every setting of a section, and of the sections in it, to the list. */
    private static void collectValues(UnmodifiableConfig section, List<ModConfigSpec.ConfigValue<?>> values) {
        for (UnmodifiableConfig.Entry entry : section.entrySet()) {
            if (entry.getRawValue() instanceof ModConfigSpec.ConfigValue<?> value) {
                values.add(value);
            } else if (entry.getRawValue() instanceof UnmodifiableConfig subsection) {
                collectValues(subsection, values);
            }
        }
    }

    /** The descriptions of a section, by key. ({@code valueMap()} is marked outdated, but it is what NeoForge's screen reads.) */
    @SuppressWarnings("deprecation")
    private static Map<String, Object> specs(UnmodifiableConfig config) {
        return config.valueMap();
    }

    /** Adds a problem if the language file lacks the key or its text is blank. */
    private static void need(Map<String, String> lang, String key, String what, List<String> problems) {
        if (!hasText(lang, key)) {
            problems.add("missing " + key + " (" + what + ")");
        }
    }

    /** Whether the language file has the key with a text that is not blank. */
    private static boolean hasText(Map<String, String> lang, String key) {
        String text = lang.get(key);
        return text != null && !text.isBlank();
    }

    /** The mod's English language file, from its resources. */
    private static Map<String, String> readLanguage(String modId, List<String> problems) {
        Map<String, String> lang = new HashMap<>();
        String path = "/assets/" + modId + "/lang/en_us.json";
        try (InputStream in = SettingsScreenCheck.class.getResourceAsStream(path)) {
            if (in == null) {
                problems.add("there is no language file " + path);
                return lang;
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                    lang.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
        } catch (Exception e) {
            problems.add("the language file " + path + " could not be read: " + e);
        }
        return lang;
    }
}
