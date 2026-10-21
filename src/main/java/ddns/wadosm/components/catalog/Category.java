package ddns.wadosm.components.catalog;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.serde.annotation.Serdeable;
import lombok.With;

import java.util.List;
import java.util.Optional;

/**
 * One node of the type tree. A null parent makes it a top-level kind (Diode, Op-amp, ...).
 */
@Serdeable
@With
public record Category(String id, String name, @Nullable String parentId, List<String> aliases, List<Feature> features,
                       int order) {

    public Category {
        aliases = Optional.ofNullable(aliases).map(List::copyOf).orElse(List.of());
        features = Optional.ofNullable(features).map(List::copyOf).orElse(List.of());
    }

    public Optional<String> parent() {
        return Optional.ofNullable(parentId);
    }
}
