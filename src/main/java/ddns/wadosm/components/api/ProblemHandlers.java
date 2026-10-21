package ddns.wadosm.components.api;

import ddns.wadosm.components.catalog.CatalogException;
import ddns.wadosm.components.catalog.NotFoundException;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Error;

@Controller
public class ProblemHandlers {

    @Error(global = true, exception = CatalogException.class)
    public HttpResponse<Problem> invalid(HttpRequest<?> request, CatalogException e) {
        return HttpResponse.badRequest(new Problem(e.getMessage()));
    }

    @Error(global = true, exception = NotFoundException.class)
    public HttpResponse<Problem> notFound(HttpRequest<?> request, NotFoundException e) {
        return HttpResponse.<Problem>notFound().body(new Problem(e.getMessage()));
    }
}
