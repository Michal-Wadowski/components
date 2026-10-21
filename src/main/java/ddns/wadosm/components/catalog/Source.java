package ddns.wadosm.components.catalog;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.serde.annotation.Serdeable;

import java.util.Optional;

/**
 * Where a component came from, e.g. one AliExpress order line. kind + itemId + orderId identify it for imports.
 */
@Serdeable
public record Source(String kind, @Nullable String itemId, @Nullable String orderId, @Nullable String date,
                     @Nullable String status, @Nullable String store, @Nullable String title, @Nullable String url,
                     @Nullable Integer pieces) {

    public Optional<String> key() {
        return Optional.ofNullable(itemId).map(item -> kind + ":" + item + ":" + Optional.ofNullable(orderId).orElse(""));
    }
}
