package ddns.wadosm.components.api;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.serde.annotation.Serdeable;

import java.util.List;

@Serdeable
public record LabelRequest(List<String> ids, @Nullable String add, @Nullable String remove) {
}
