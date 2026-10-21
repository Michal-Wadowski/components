package ddns.wadosm.components.catalog;

import io.micronaut.context.event.StartupEvent;
import io.micronaut.runtime.event.annotation.EventListener;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;

/** Joins duplicate feature ids left by older versions (see {@link CatalogService#unifyFeatures()}) on every start. */
@Singleton
@RequiredArgsConstructor
public class FeatureMigration {

    private final CatalogService catalog;

    @EventListener
    void onStartup(StartupEvent event) {
        catalog.unifyFeatures();
    }
}
