package ddns.wadosm.components.catalog;

import io.micronaut.core.annotation.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Search filters. The category includes its whole subtree, every feature and label must be present, every word of
 * the text must appear somewhere (normalized, so "op amp" finds "Op-amp").
 */
public record ComponentQuery(@Nullable String categoryId, List<String> features, List<String> labels,
                             @Nullable String text, @Nullable String packageType) {

    public ComponentQuery {
        features = Optional.ofNullable(features).map(List::copyOf).orElse(List.of());
        labels = Optional.ofNullable(labels).map(List::copyOf).orElse(List.of());
    }

    public static ComponentQuery all() {
        return new ComponentQuery(null, List.of(), List.of(), null, null);
    }

    public List<String> words() {
        return Optional.ofNullable(text).stream()
                .flatMap(t -> Arrays.stream(t.trim().split("\\s+")))
                .map(Names::key)
                .filter(word -> !word.isEmpty())
                .toList();
    }

    public ComponentQuery withoutCategory() {
        return new ComponentQuery(null, features, labels, text, packageType);
    }
}
