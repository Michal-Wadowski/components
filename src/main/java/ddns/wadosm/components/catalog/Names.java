package ddns.wadosm.components.catalog;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Text normalization shared by ids, name matching and search, so "Op-amp", "opamp" and "OP AMP" are the same thing.
 * The web app has the same rules in js/match.js.
 */
public final class Names {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_DASHES = Pattern.compile("^-+|-+$");

    private Names() {
    }

    /** Lowercase letters and digits only: the key for "is this the same name". */
    public static String key(String text) {
        return NON_ALNUM.matcher(folded(text)).replaceAll("");
    }

    /** Readable id part: "Rail-to-rail (RRIO)" gives "rail-to-rail-rrio". */
    public static String slug(String text) {
        return EDGE_DASHES.matcher(NON_ALNUM.matcher(folded(text)).replaceAll("-")).replaceAll("");
    }

    /** Trimmed, blanks dropped, and of names with the same key only the first spelling kept. */
    public static List<String> distinctTrimmed(List<String> names) {
        Map<String, String> byKey = new LinkedHashMap<>();
        Optional.ofNullable(names).orElse(List.of()).stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(name -> !key(name).isEmpty())
                .forEach(name -> byKey.putIfAbsent(key(name), name));
        return List.copyOf(byKey.values());
    }

    private static String folded(String text) {
        return DIACRITICS.matcher(Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD))
                .replaceAll("").toLowerCase(Locale.ROOT);
    }
}
