package ddns.wadosm.components.api;

import ddns.wadosm.components.catalog.CatalogService;
import ddns.wadosm.components.catalog.Category;
import ddns.wadosm.components.catalog.Feature;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Delete;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Put;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.annotation.Status;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import io.micronaut.serde.annotation.Serdeable;
import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * The type tree: kinds (top level), subtypes of any depth, and feature tags per node.
 */
@Controller("/api/categories")
@ExecuteOn(TaskExecutors.BLOCKING)
@RequiredArgsConstructor
public class CategoriesController {

    private final CatalogService catalog;

    /** Flat list in tree order (parents before children, siblings sorted); the app builds the tree from parentId. */
    @Get
    public List<Category> list() {
        return catalog.tree().all();
    }

    @Post
    @Status(HttpStatus.CREATED)
    public Category create(@Body CategoryRequest request) {
        return catalog.createCategory(request.parentId(), request.name(), request.aliases());
    }

    @Put("/{id}")
    public Category update(String id, @Body CategoryRequest request) {
        return catalog.updateCategory(id, request.name(), request.aliases(), request.parentId(), request.order());
    }

    @Delete("/{id}")
    @Status(HttpStatus.NO_CONTENT)
    public void delete(String id, @Nullable @QueryValue String reassignTo) {
        catalog.deleteCategory(id, reassignTo);
    }

    @Post("/{id}/features")
    @Status(HttpStatus.CREATED)
    public Feature addFeature(String id, @Body FeatureRequest request) {
        return catalog.addFeature(id, request.name());
    }

    @Put("/{id}/features/{featureId}")
    public Feature renameFeature(String id, String featureId, @Body FeatureRequest request) {
        return catalog.renameFeature(id, featureId, request.name());
    }

    @Delete("/{id}/features/{featureId}")
    @Status(HttpStatus.NO_CONTENT)
    public void deleteFeature(String id, String featureId) {
        catalog.deleteFeature(id, featureId);
    }

    @Serdeable
    public record CategoryRequest(String name, @Nullable String parentId, @Nullable List<String> aliases,
                                  @Nullable Integer order) {
    }

    @Serdeable
    public record FeatureRequest(String name) {
    }
}
