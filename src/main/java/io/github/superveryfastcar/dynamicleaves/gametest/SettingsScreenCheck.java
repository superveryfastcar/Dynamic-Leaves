package io.github.superveryfastcar.dynamicleaves.gametest;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/**
 * Checks this mod's settings the way NeoForge's settings screen (Mods menu,
 * Config button) shows them, so that no setting turns up there with a raw
 * key or a choice in capitals.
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
 *   <li>Every setting and section has a comment (shown as its tooltip) or a
 *       {@code .tooltip} text.</li>
 *   <li>Every choice setting (an enum) implements {@link TranslatableEnum} and
 *       each choice's name is in the language file. Otherwise the screen
 *       shows the constant names, such as {@code YEAR_BELOW}.</li>
 *   <li>Every list that may grow has a "+" button (a new-entry supplier), and
 *       the entry it adds is already valid, so "Done" stays usable.</li>
 *   <li>Every setting has a type the screen can edit.</li>
 *   <li>No number shows with a long tail of digits (0.10000000149011612 for
 *       0.1, from a {@code float} turned into a {@code double}).</li>
 * </ul>
 * <p>{@link #unlistedFiles} adds a check that every config file the mod has
 * registered is in the list given to the check, so a new file cannot be
 * forgotten.</p>
 *
 * <p>It reads the language file straight from the mod's resources, so it
 * also works on a dedicated server (the game tests), where the game has no
 * client language loaded. The same class is in each of our mods that has
 * settings; only the package differs.</p>
 */
public final class SettingsScreenCheck {

    /**
     * One config file of the mod.
     *
     * @param type the file's type, which also gives its name ({@code <mod>-<type>.toml})
     * @param spec the file's description
     */
    public record ConfigFile(ModConfig.Type type, ModConfigSpec spec) {

        /** The file name NeoForge gives a file registered without its own name. */
        String fileName(String modId) {
            return String.format(Locale.ROOT, "%s-%s.toml", modId, type.extension());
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
     * that are missing from the given list, one line each, so that a new file
     * cannot be left out of {@link #problems}. Needs a running game (a game
     * test), since only then are the files registered.
     *
     * @param modId the mod's id
     * @param files the files given to {@link #problems}
     */
    public static List<String> unlistedFiles(String modId, List<ConfigFile> files) {
        List<String> problems = new ArrayList<>();
        for (ModConfig registered : ModConfigs.getModConfigs(modId)) {
            boolean listed = files.stream().anyMatch(f -> f.spec() == registered.getSpec());
            if (!listed) {
                problems.add(registered.getFileName() + " is registered but not checked: add it to the list of files");
            }
        }
        return problems;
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
                if (!lang.containsKey(nameKey + ".tooltip") && isBlank(valueSpec.getComment())) {
                    problems.add(where + " has no comment and no tooltip text");
                }
                checkValue(where, value, valueSpec, lang, problems);
            } else if (raw instanceof UnmodifiableConfig subsection && valueSpecs.get(key) instanceof UnmodifiableConfig subSpecs) {
                if (subSpecs.isEmpty()) {
                    continue;
                }
                String levelKey = spec.getLevelTranslationKey(fullPath);
                String nameKey = levelKey != null ? levelKey : modId + ".configuration." + key;
                need(lang, nameKey, "the name of section " + where, problems);
                if (!lang.containsKey(nameKey + ".tooltip") && isBlank(spec.getLevelComment(fullPath))) {
                    problems.add("section " + where + " has no comment and no tooltip text");
                }
                walk(modId, file, spec, subsection, specs(subSpecs), fullPath, lang, problems);
            } else {
                problems.add(where + " is something the settings screen cannot show");
            }
        }
    }

    /** The checks that depend on what kind of setting it is. */
    private static void checkValue(String where, ModConfigSpec.ConfigValue<?> value, ModConfigSpec.ValueSpec spec,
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
        } else if (fallback instanceof Enum<?>) {
            Class<?> type = spec.getClazz();
            if (type == null || !TranslatableEnum.class.isAssignableFrom(type)) {
                problems.add(where + " is a choice whose enum does not implement TranslatableEnum: the screen shows the constant names");
                return;
            }
            for (Object constant : type.getEnumConstants()) {
                if (spec.test(constant)) {
                    Component name = ((TranslatableEnum) constant).getTranslatedName();
                    if (name.getContents() instanceof TranslatableContents contents) {
                        need(lang, contents.getKey(), "the name of choice " + ((Enum<?>) constant).name() + " of " + where, problems);
                    } else if (name.getString().isBlank()) {
                        problems.add(where + ": choice " + ((Enum<?>) constant).name() + " has an empty name");
                    }
                }
            }
        } else if (!(value instanceof ModConfigSpec.BooleanValue || fallback instanceof Boolean
                || fallback instanceof Integer || fallback instanceof Long || fallback instanceof Double
                || fallback instanceof String)) {
            problems.add(where + " has a type the settings screen cannot edit (" + fallback.getClass().getSimpleName() + ")");
        }
        checkNumber(where, "default", fallback, problems);
        if (spec.getRange() != null) {
            checkNumber(where, "lowest value", spec.getRange().getMin(), problems);
            checkNumber(where, "highest value", spec.getRange().getMax(), problems);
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

    /** The descriptions of a section, by key. ({@code valueMap()} is marked outdated, but it is what NeoForge's screen reads.) */
    @SuppressWarnings("deprecation")
    private static Map<String, Object> specs(UnmodifiableConfig config) {
        return config.valueMap();
    }

    /** Adds a problem if the language file lacks the key. */
    private static void need(Map<String, String> lang, String key, String what, List<String> problems) {
        if (!lang.containsKey(key) || lang.get(key).isBlank()) {
            problems.add("missing " + key + " (" + what + ")");
        }
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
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
