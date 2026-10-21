package ddns.wadosm.components.store;

import io.micronaut.serde.ObjectMapper;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The single place where stored records are converted to and from Mongo documents (through JSON).
 * The record's "id" is the document's "_id".
 */
@Singleton
@RequiredArgsConstructor
public class JsonCodec {

    private static final JsonWriterSettings PLAIN_JSON = JsonWriterSettings.builder().outputMode(JsonMode.RELAXED).build();
    private static final String ID = "id";
    private static final String MONGO_ID = "_id";

    private final ObjectMapper objectMapper;

    public Document document(Object value) {
        Document document = Document.parse(json(value));
        document.put(MONGO_ID, document.remove(ID));
        return document;
    }

    public <T> T read(Document document, Class<T> type) {
        Document copy = new Document(document);
        copy.put(ID, copy.remove(MONGO_ID));
        try {
            return objectMapper.readValue(copy.toJson(PLAIN_JSON), type);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read stored " + type.getSimpleName(), e);
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot serialize " + value.getClass().getSimpleName(), e);
        }
    }
}
