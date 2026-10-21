package ddns.wadosm.components.store;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import ddns.wadosm.components.catalog.Component;
import ddns.wadosm.components.catalog.ComponentQuery;
import ddns.wadosm.components.catalog.Names;
import ddns.wadosm.components.catalog.Source;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.bson.conversions.Bson;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * Components with three derived fields kept for the database to match on: searchText (normalized words), partKey
 * (normalized part number, to merge repeated purchases) and sourceKeys (import dedup, unique). They never reach the API.
 */
@Singleton
public class MongoComponentStore implements ComponentStore {

    static final String CATEGORY_ID = "categoryId";
    static final String FEATURES = "features";
    static final String LABELS = "labels";
    static final String PART_KEY = "partKey";
    static final String SOURCE_KEYS = "sourceKeys";
    private static final String SEARCH_TEXT = "searchText";
    private static final String PACKAGE_TYPE = "packageType";
    private static final String ID = "_id";
    private static final String COUNT = "count";

    private final MongoCollection<Document> collection;
    private final JsonCodec codec;

    public MongoComponentStore(CatalogDatabase database, JsonCodec codec) {
        this.collection = database.collection(CatalogDatabase.COMPONENTS);
        this.codec = codec;
    }

    @Override
    public List<Component> find(ComponentQuery query, Set<String> categoryIds) {
        List<Bson> filters = new ArrayList<>();
        Optional.ofNullable(categoryIds).ifPresent(ids -> filters.add(Filters.in(CATEGORY_ID, ids)));
        if (!query.features().isEmpty()) {
            filters.add(Filters.all(FEATURES, query.features()));
        }
        if (!query.labels().isEmpty()) {
            filters.add(Filters.all(LABELS, query.labels()));
        }
        query.words().forEach(word -> filters.add(Filters.regex(SEARCH_TEXT, Pattern.quote(word))));
        Optional.ofNullable(query.packageType()).filter(p -> !p.isBlank())
                .ifPresent(packageType -> filters.add(Filters.eq(PACKAGE_TYPE, packageType)));
        Bson filter = filters.isEmpty() ? new Document() : Filters.and(filters);
        return StreamSupport.stream(collection.find(filter).sort(Sorts.ascending(PART_KEY)).spliterator(), false)
                .map(this::read)
                .toList();
    }

    @Override
    public Optional<Component> findById(String id) {
        return first(Filters.eq(ID, id));
    }

    @Override
    public Optional<Component> findBySourceKey(String sourceKey) {
        return first(Filters.eq(SOURCE_KEYS, sourceKey));
    }

    @Override
    public Optional<Component> findByPartNumber(String partNumber, String categoryId) {
        return first(Filters.and(Filters.eq(PART_KEY, Names.key(partNumber)), Filters.eq(CATEGORY_ID, categoryId)));
    }

    @Override
    public void save(Component component) {
        Document document = codec.document(component);
        document.put(SEARCH_TEXT, component.searchText());
        document.put(PART_KEY, Names.key(component.partNumber()));
        List<String> sourceKeys = component.sources().stream().map(Source::key).flatMap(Optional::stream).toList();
        // Absent rather than empty: the unique sparse index would treat every empty array as the same value
        if (!sourceKeys.isEmpty()) {
            document.put(SOURCE_KEYS, sourceKeys);
        }
        collection.replaceOne(Filters.eq(ID, component.id()), document, new ReplaceOptions().upsert(true));
    }

    @Override
    public void delete(String id) {
        collection.deleteOne(Filters.eq(ID, id));
    }

    @Override
    public Map<String, Integer> countByCategory() {
        return StreamSupport.stream(collection.aggregate(List.of(
                        Aggregates.group("$" + CATEGORY_ID, Accumulators.sum(COUNT, 1)))).spliterator(), false)
                .collect(Collectors.toMap(document -> document.getString(ID), document -> document.getInteger(COUNT)));
    }

    @Override
    public void moveToCategory(Collection<String> fromCategoryIds, String toCategoryId) {
        collection.updateMany(Filters.in(CATEGORY_ID, fromCategoryIds), Updates.set(CATEGORY_ID, toCategoryId));
    }

    @Override
    public void removeFeature(String featureId, Collection<String> categoryIds) {
        collection.updateMany(Filters.and(Filters.eq(FEATURES, featureId), Filters.in(CATEGORY_ID, categoryIds)),
                Updates.pull(FEATURES, featureId));
    }

    @Override
    public void replaceFeature(String fromFeatureId, String toFeatureId) {
        // Two steps: one update cannot add to and pull from the same array
        collection.updateMany(Filters.eq(FEATURES, fromFeatureId), Updates.addToSet(FEATURES, toFeatureId));
        collection.updateMany(Filters.eq(FEATURES, fromFeatureId), Updates.pull(FEATURES, fromFeatureId));
    }

    private Optional<Component> first(Bson filter) {
        return Optional.ofNullable(collection.find(filter).first()).map(this::read);
    }

    private Component read(Document document) {
        Document stored = new Document(document);
        stored.remove(SEARCH_TEXT);
        stored.remove(PART_KEY);
        stored.remove(SOURCE_KEYS);
        return codec.read(stored, Component.class);
    }
}
