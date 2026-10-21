package ddns.wadosm.components.store;

import ddns.wadosm.components.catalog.Component;
import ddns.wadosm.components.catalog.ComponentQuery;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface ComponentStore {

    /** Matches all filters except the category, which is given as the ids of its subtree (null = any). */
    List<Component> find(ComponentQuery query, Set<String> categoryIds);

    Optional<Component> findById(String id);

    Optional<Component> findBySourceKey(String sourceKey);

    Optional<Component> findByPartNumber(String partNumber, String categoryId);

    void save(Component component);

    void delete(String id);

    Map<String, Integer> countByCategory();

    void moveToCategory(Collection<String> fromCategoryIds, String toCategoryId);

    void removeFeature(String featureId, Collection<String> categoryIds);

    void replaceFeature(String fromFeatureId, String toFeatureId);
}
