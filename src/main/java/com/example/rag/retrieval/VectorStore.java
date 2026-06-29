package com.example.rag.retrieval;

import java.io.FileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import com.fasterxml.jackson.databind.ObjectMapper;

public class VectorStore {

    private static final ObjectMapper mapper = new ObjectMapper();

    public static void saveEmbeddings(List<Map<String, Object>> items, Path path) throws Exception {
        // Create folder if missing
        Files.createDirectories(path.getParent());

        try (FileWriter writer = new FileWriter(path.toFile())) {
            mapper.writerWithDefaultPrettyPrinter().writeValue(writer, items);
        }
    }
}
