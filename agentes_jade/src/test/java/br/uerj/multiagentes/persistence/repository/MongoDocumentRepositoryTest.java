package br.uerj.multiagentes.persistence.repository;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class MongoDocumentRepositoryTest {
    @Test
    void acceptsContractCompliantDocument() {
        Document document = new Document("run_id", "run-1")
                .append("created_at", "2026-06-24T15:30:22Z")
                .append("agent_status", new Document("git_agent", "pending"))
                .append("selected_versions", List.of(
                        new Document("commit_sha", "abc123")
                                .append("author_date", "2026-06-24T15:20:00Z")));

        assertDoesNotThrow(() -> MongoDocumentRepository.validateDocument(document));
    }

    @Test
    void rejectsMissingRequiredFields() {
        Document document = new Document("run_id", "run-1");

        assertThrows(
                IllegalArgumentException.class,
                () -> MongoDocumentRepository.validateDocument(document));
    }

    @Test
    void rejectsNonSnakeCaseNestedFields() {
        Document document = new Document("run_id", "run-1")
                .append("created_at", "2026-06-24T15:30:22Z")
                .append("agent_status", new Document("gitAgent", "pending"));

        assertThrows(
                IllegalArgumentException.class,
                () -> MongoDocumentRepository.validateDocument(document));
    }
}
