package com.example.rag.embedding;

public interface EmbeddingClient {
    /**
     * Returns an embedding vector for a given text.
     */
    float[] embed(String text) throws Exception;
}
