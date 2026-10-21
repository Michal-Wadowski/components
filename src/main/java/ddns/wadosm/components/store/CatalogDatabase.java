package ddns.wadosm.components.store;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import io.micronaut.context.annotation.Value;
import jakarta.inject.Singleton;
import org.bson.Document;

/**
 * The app's database. No migration tool (like footprint): indexes are ensured here, idempotently, on startup, and
 * stored records tolerate missing fields.
 */
@Singleton
public class CatalogDatabase {

    static final String CATEGORIES = "categories";
    static final String COMPONENTS = "components";

    private final MongoDatabase database;

    public CatalogDatabase(MongoClient client, @Value("${components.mongodb.database}") String databaseName) {
        this.database = client.getDatabase(databaseName);
        ensureIndexes();
    }

    MongoCollection<Document> collection(String name) {
        return database.getCollection(name);
    }

    private void ensureIndexes() {
        MongoCollection<Document> components = collection(COMPONENTS);
        components.createIndex(Indexes.ascending(MongoComponentStore.CATEGORY_ID));
        components.createIndex(Indexes.ascending(MongoComponentStore.FEATURES));
        components.createIndex(Indexes.ascending(MongoComponentStore.LABELS));
        components.createIndex(Indexes.ascending(MongoComponentStore.PART_KEY));
        components.createIndex(Indexes.ascending(MongoComponentStore.SOURCE_KEYS),
                new IndexOptions().unique(true).sparse(true));
        collection(CATEGORIES).createIndex(Indexes.ascending(MongoCategoryStore.PARENT_ID));
    }
}
