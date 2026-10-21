package ddns.wadosm.components.catalog;

import io.micronaut.serde.annotation.Serdeable;

/**
 * A tag that narrows a category, e.g. "Rail-to-rail" on Op-amp. It applies to the category and all its descendants.
 */
@Serdeable
public record Feature(String id, String name) {
}
