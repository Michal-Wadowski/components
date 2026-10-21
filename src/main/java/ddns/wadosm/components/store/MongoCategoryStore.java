package ddns.wadosm.components.store;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.ReplaceOptions;
import ddns.wadosm.components.catalog.Category;
import jakarta.inject.Singleton;
import org.bson.Document;

import java.util.List;
import java.util.stream.StreamSupport;

@Singleton
public class MongoCategoryStore implements CategoryStore {

    static final String PARENT_ID = "parentId";
    private static final String ID = "_id";

    private final MongoCollection<Document> collection;
    private final JsonCodec codec;

    public MongoCategoryStore(CatalogDatabase database, JsonCodec codec) {
        this.collection = database.collection(CatalogDatabase.CATEGORIES);
        this.codec = codec;
    }

    @Override
    public List<Category> findAll() {
        return StreamSupport.stream(collection.find().spliterator(), false)
                .map(document -> codec.read(document, Category.class))
                .toList();
    }

    @Override
    public void save(Category category) {
        collection.replaceOne(Filters.eq(ID, category.id()), codec.document(category), new ReplaceOptions().upsert(true));
    }

    @Override
    public void delete(String id) {
        collection.deleteOne(Filters.eq(ID, id));
    }
}
