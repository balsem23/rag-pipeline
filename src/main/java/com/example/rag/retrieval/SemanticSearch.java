package com.example.rag.retrieval;

import com.example.rag.embedding.ONNXMiniLMEmbedding;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class SemanticSearch {

    private final List<Map<String, Object>> store;
    private final ONNXMiniLMEmbedding embedder;

    // Minimum similarity score required to consider an article relevant
    private static final float SCORE_THRESHOLD = 0.30f;

    public SemanticSearch(Path jsonEmbeddings, Path model, Path tokenizer) throws Exception {
        store = new ObjectMapper().readValue(Files.readAllBytes(jsonEmbeddings), List.class);
        embedder = new ONNXMiniLMEmbedding(model, tokenizer);
        System.out.println("SemanticSearch loaded " + store.size() + " articles.");
    }

    // Normalize vector
    private float[] normalize(float[] v) {
        float sum = 0;
        for (float x : v) sum += x * x;
        float norm = (float) Math.sqrt(sum);

        float[] out = new float[v.length];
        for (int i = 0; i < v.length; i++) out[i] = v[i] / norm;
        return out;
    }

    // Cosine similarity
    private float cosine(float[] a, float[] b) {
        float dot = 0;
        for (int i = 0; i < a.length; i++) dot += a[i] * b[i];
        return dot;
    }

    public List<Map<String, Object>> search(String query, int k) throws Exception {

        // Embed and normalize query vector
        float[] q = normalize(embedder.embed(query));

        List<Map<String, Object>> results = new ArrayList<>();

        // Optional: extract simple keywords to boost relevance
        String[] keywords = query.toLowerCase().split("\\s+");

        for (Map<String, Object> art : store) {

            // Retrieve stored embedding
            List<Double> vecList = (List<Double>) art.get("embedding");
            float[] a = new float[vecList.size()];
            for (int i = 0; i < vecList.size(); i++) a[i] = vecList.get(i).floatValue();

            // Similarity score
            float score = cosine(q, normalize(a));

            // Keyword heuristic for additional boosting
            String textLower = art.get("text").toString().toLowerCase();
            for (String kw : keywords) {
                if (kw.length() > 3 && textLower.contains(kw)) {
                    score += 0.05f; // small bonus (safe)
                }
            }

            // Store everything
            Map<String, Object> hit = new HashMap<>();
            hit.put("id", art.get("id"));
            hit.put("text", art.get("text"));
            hit.put("score", score);

            results.add(hit);
        }

        // Sort by descending score
        results.sort((a, b) -> Float.compare((float)b.get("score"), (float)a.get("score")));

        // Filter out irrelevant chunks
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> r : results) {
            float sc = (float) r.get("score");
            if (sc >= SCORE_THRESHOLD) filtered.add(r);
            if (filtered.size() == k) break;
        }

        // ❗ If nothing relevant found → return empty list (important for LLM behavior)
        if (filtered.isEmpty()) return List.of();

        return filtered;
    }
}
