package ddns.wadosm.components.api;

import ddns.wadosm.components.catalog.CatalogService;
import ddns.wadosm.components.catalog.Component;
import ddns.wadosm.components.catalog.ComponentQuery;
import ddns.wadosm.components.catalog.ComponentView;
import ddns.wadosm.components.catalog.SearchResult;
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
import lombok.RequiredArgsConstructor;

import java.util.List;

@Controller("/api/components")
@ExecuteOn(TaskExecutors.BLOCKING)
@RequiredArgsConstructor
public class ComponentsController {

    private final CatalogService catalog;

    @Get
    public SearchResult search(@Nullable @QueryValue String category, @Nullable @QueryValue List<String> feature,
                               @Nullable @QueryValue List<String> label, @Nullable @QueryValue String q,
                               @Nullable @QueryValue("package") String packageType) {
        return catalog.search(new ComponentQuery(category, feature, label, q, packageType));
    }

    /** Adds and/or removes one label on the given parts. */
    @Post("/labels")
    @Status(HttpStatus.NO_CONTENT)
    public void label(@Body LabelRequest request) {
        catalog.label(request.ids(), request.add(), request.remove());
    }

    @Get("/{id}")
    public ComponentView get(String id) {
        return catalog.get(id);
    }

    @Post
    @Status(HttpStatus.CREATED)
    public Component create(@Body Component component) {
        return catalog.create(component);
    }

    @Put("/{id}")
    public Component update(String id, @Body Component component) {
        return catalog.update(id, component);
    }

    /** Folds part {id} into part {into}; {id} is deleted. */
    @Post("/{id}/merge")
    public Component merge(String id, @QueryValue String into) {
        return catalog.merge(id, into);
    }

    @Delete("/{id}")
    @Status(HttpStatus.NO_CONTENT)
    public void delete(String id) {
        catalog.delete(id);
    }
}
