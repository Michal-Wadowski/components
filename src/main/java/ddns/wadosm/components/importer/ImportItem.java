package ddns.wadosm.components.importer;

import ddns.wadosm.components.catalog.Source;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.serde.annotation.Serdeable;

import java.util.List;
import java.util.Map;

/**
 * One part to import, named the way a person or script would: category as a path of names ("Diode", "RF", "PIN"),
 * features by name. Missing categories and features are created, so an import may extend the type tree.
 */
@Serdeable
public record ImportItem(String partNumber, @Nullable List<String> aliases, List<String> categoryPath,
                         @Nullable List<String> features, @Nullable List<String> labels, @Nullable String packageType, @Nullable Integer pieces,
                         @Nullable String notes, @Nullable Map<String, String> specs, @Nullable Source source) {
}
