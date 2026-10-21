package ddns.wadosm.components.api;

import ddns.wadosm.components.importer.ImportItem;
import ddns.wadosm.components.importer.ImportResult;
import ddns.wadosm.components.importer.Importer;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Post;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * Bulk add for scripts: POST a JSON array of ImportItem. Safe to repeat, see Importer.
 */
@Controller("/api/import")
@ExecuteOn(TaskExecutors.BLOCKING)
@RequiredArgsConstructor
public class ImportController {

    private final Importer importer;

    @Post
    public ImportResult run(@Body List<ImportItem> items) {
        return importer.run(items);
    }
}
