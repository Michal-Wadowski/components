package ddns.wadosm.components.store;

import ddns.wadosm.components.catalog.Category;

import java.util.List;

public interface CategoryStore {

    List<Category> findAll();

    void save(Category category);

    void delete(String id);
}
