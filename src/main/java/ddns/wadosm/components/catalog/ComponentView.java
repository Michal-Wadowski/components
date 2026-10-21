package ddns.wadosm.components.catalog;

import io.micronaut.serde.annotation.Serdeable;

/**
 * A component as listed: the stored record plus its category path for display.
 */
@Serdeable
public record ComponentView(Component component, String categoryPath) {
}
