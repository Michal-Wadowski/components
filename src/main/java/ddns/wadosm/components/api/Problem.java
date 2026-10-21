package ddns.wadosm.components.api;

import io.micronaut.serde.annotation.Serdeable;

/**
 * Body of a 4xx answer; the web app shows the message as it is.
 */
@Serdeable
public record Problem(String message) {
}
