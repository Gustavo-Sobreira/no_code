package br.uerj.multiagentes.persistence.repository;

import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.Updates;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.InsertOneResult;
import com.mongodb.client.result.UpdateResult;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.bson.Document;

public abstract class MongoDocumentRepository {
    private static final Pattern SNAKE_CASE = Pattern.compile("[a-z][a-z0-9]*(?:_[a-z0-9]+)*");

    private final MongoCollection<Document> collection;

    protected MongoDocumentRepository(MongoDatabase database, String collectionName) {
        Objects.requireNonNull(database, "database must not be null");
        collection = database.getCollection(collectionName);
    }

    public InsertOneResult insert(Document document) {
        validateDocument(document);
        return collection.insertOne(document);
    }

    public FindIterable<Document> findByRunId(String runId) {
        return collection.find(Filters.eq("run_id", requireText(runId, "run_id")));
    }

    public Document findFirstByRunId(String runId) {
        return findByRunId(runId).first();
    }

    public UpdateResult replaceFirstByRunId(String runId, Document document) {
        validateDocument(document);
        String normalizedRunId = requireText(runId, "run_id");
        if (!normalizedRunId.equals(document.getString("run_id"))) {
            throw new IllegalArgumentException("run_id must match the replacement document");
        }
        return collection.replaceOne(
                Filters.eq("run_id", normalizedRunId),
                document,
                new ReplaceOptions().upsert(false));
    }

    public DeleteResult deleteByRunId(String runId) {
        return collection.deleteMany(Filters.eq("run_id", requireText(runId, "run_id")));
    }

    public UpdateResult updateFirstByRunId(String runId, Map<String, Object> fields) {
        String normalizedRunId = requireText(runId, "run_id");
        if (fields == null || fields.isEmpty()) {
            throw new IllegalArgumentException("fields must not be empty");
        }
        fields.forEach((key, value) -> {
            for (String pathPart : key.split("\\.")) {
                if (!SNAKE_CASE.matcher(pathPart).matches()) {
                    throw new IllegalArgumentException("MongoDB field must use snake_case: " + key);
                }
            }
            validateNestedValue(value);
        });
        return collection.updateOne(
                Filters.eq("run_id", normalizedRunId),
                Updates.combine(fields.entrySet().stream()
                        .map(entry -> Updates.set(entry.getKey(), entry.getValue()))
                        .toList()));
    }

    public String collectionName() {
        return collection.getNamespace().getCollectionName();
    }

    public static void validateDocument(Document document) {
        Objects.requireNonNull(document, "document must not be null");
        requireText(document.getString("run_id"), "run_id");
        requireText(document.getString("created_at"), "created_at");
        validateKeys(document);
    }

    private static void validateKeys(Document document) {
        document.forEach((key, value) -> {
            if (!"_id".equals(key) && !SNAKE_CASE.matcher(key).matches()) {
                throw new IllegalArgumentException("MongoDB field must use snake_case: " + key);
            }
            validateNestedValue(value);
        });
    }

    private static void validateNestedValue(Object value) {
        if (value instanceof Document nestedDocument) {
            validateKeys(nestedDocument);
        } else if (value instanceof List<?> values) {
            values.forEach(MongoDocumentRepository::validateNestedValue);
        }
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }
}
