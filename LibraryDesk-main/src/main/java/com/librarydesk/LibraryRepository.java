package com.librarydesk;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class LibraryRepository {

    private static final Logger log = LoggerFactory.getLogger(LibraryRepository.class);

    private final ObjectMapper objectMapper;
    private final String filePath;

    public LibraryRepository() {
        this("library.json");
    }

    public LibraryRepository(String filePath) {
        this.filePath = filePath;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.objectMapper.enable(SerializationFeature.INDENT_OUTPUT);
        this.objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.objectMapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    public void save(Library library) throws IOException {
        Path targetPath = Path.of(filePath).toAbsolutePath();
        Path parentDir = targetPath.getParent();
        if (parentDir != null) {
            Files.createDirectories(parentDir);
        }

        Path tempPath = Files.createTempFile(parentDir != null ? parentDir : Path.of("."), "library-", ".tmp");
        try {
            objectMapper.writeValue(tempPath.toFile(), library);
            try {
                Files.move(tempPath, targetPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tempPath);
        }
    }

    public Library load() throws IOException {
        Path targetPath = Path.of(filePath);
        if (!Files.exists(targetPath)) {
            return new Library();
        }

        try {
            JsonNode root = objectMapper.readTree(targetPath.toFile());
            if (root == null || !root.isObject()) {
                throw new IOException("Root JSON value is not an object.");
            }

            migrateLegacyIssueRecords(root);
            return objectMapper.treeToValue(root, Library.class);
        } catch (IOException ex) {
            Path backupPath = Path.of(filePath + ".bak");
            log.warn("Corrupt library file '{}'. Backing up to '{}' and starting with an empty library. Cause: {}",
                    filePath, backupPath, ex.getMessage());
            try {
                Files.move(targetPath, backupPath, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveEx) {
                log.warn("Failed to back up corrupt library file '{}': {}", filePath, moveEx.getMessage());
            }
            return new Library();
        }
    }

    private void migrateLegacyIssueRecords(JsonNode root) {
        JsonNode issueRecords = root.get("issueRecords");
        if (issueRecords == null || !issueRecords.isArray()) {
            return;
        }

        for (JsonNode element : issueRecords) {
            if (!element.isObject()) {
                continue;
            }
            ObjectNode recordNode = (ObjectNode) element;
            if (recordNode.has("book") && recordNode.get("book").isObject()) {
                if (!recordNode.has("isbn") || recordNode.get("isbn").isNull()) {
                    JsonNode isbnNode = recordNode.get("book").get("isbn");
                    if (isbnNode != null && !isbnNode.isNull()) {
                        recordNode.put("isbn", isbnNode.asText());
                    }
                }
                recordNode.remove("book");
            }
            if (recordNode.has("student") && recordNode.get("student").isObject()) {
                if (!recordNode.has("studentId") || recordNode.get("studentId").isNull()) {
                    JsonNode studentIdNode = recordNode.get("student").get("studentId");
                    if (studentIdNode != null && !studentIdNode.isNull()) {
                        recordNode.put("studentId", studentIdNode.asText());
                    }
                }
                recordNode.remove("student");
            }
        }
    }
}
