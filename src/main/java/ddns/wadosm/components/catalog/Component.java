package ddns.wadosm.components.catalog;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.serde.annotation.Serdeable;
import lombok.With;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * One part in stock. "packageType" because "package" is a Java keyword. Labels are free text of the owner's own
 * (drawer, box), outside the type tree; kept trimmed and without repeats that differ only in case or punctuation.
 */
@Serdeable
@With
public record Component(@Nullable String id, String partNumber, List<String> aliases, String categoryId,
                        List<String> features, List<String> labels, @Nullable String packageType, @Nullable Integer pieces,
                        @Nullable String notes, Map<String, String> specs, List<Source> sources,
                        @Nullable Instant createdAt, @Nullable Instant updatedAt) {

    public Component {
        aliases = Optional.ofNullable(aliases).map(List::copyOf).orElse(List.of());
        features = Optional.ofNullable(features).map(List::copyOf).orElse(List.of());
        labels = Names.distinctTrimmed(labels);
        specs = Optional.ofNullable(specs).map(Map::copyOf).orElse(Map.of());
        sources = Optional.ofNullable(sources).map(List::copyOf).orElse(List.of());
    }

    /** Everything a free-text query may hit, normalized; stored next to the document for the database to match. */
    public String searchText() {
        Stream<String> sourceTitles = sources.stream().map(Source::title);
        Stream<String> specValues = specs.entrySet().stream().map(spec -> spec.getKey() + " " + spec.getValue());
        return Stream.of(Stream.of(partNumber, packageType, notes), aliases.stream(), labels.stream(), sourceTitles,
                        specValues)
                .flatMap(s -> s)
                .filter(text -> text != null && !text.isBlank())
                .map(Names::key)
                .reduce((a, b) -> a + " " + b)
                .orElse("");
    }
}
