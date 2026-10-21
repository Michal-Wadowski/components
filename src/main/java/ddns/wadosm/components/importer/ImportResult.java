package ddns.wadosm.components.importer;

import io.micronaut.serde.annotation.Serdeable;

import java.util.List;

@Serdeable
public record ImportResult(int created, int merged, int skipped, List<String> newCategories, List<String> newFeatures,
                           List<String> errors) {
}
