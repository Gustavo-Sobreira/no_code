package br.uerj.multiagentes.persistence;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;

public final class MongoDatabaseProvider implements AutoCloseable {
    private static final String DEFAULT_URI = "mongodb://mongo:27017";
    private static final String DEFAULT_DATABASE = "analysis_results";

    private final MongoClient client;
    private final MongoDatabase database;

    public MongoDatabaseProvider() {
        this(
                System.getenv().getOrDefault("URI_MONGO", DEFAULT_URI),
                System.getenv().getOrDefault("MONGO_DB", DEFAULT_DATABASE));
    }

    public MongoDatabaseProvider(String connectionString, String databaseName) {
        client = MongoClients.create(connectionString);
        database = client.getDatabase(databaseName);
    }

    public MongoDatabase database() {
        return database;
    }

    @Override
    public void close() {
        client.close();
    }
}
