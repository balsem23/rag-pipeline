package com.example.rag;

import com.example.rag.ingestion.PdfIngestor;
import com.example.rag.ingestion.LegalChunker;
import com.example.rag.embedding.ONNXMiniLMEmbedding;
import com.example.rag.retrieval.VectorStore;
import com.example.rag.retrieval.SemanticSearch;
import com.example.rag.llm.LLMClient;
import com.example.rag.api.ChatServer;

import java.nio.file.Path;
import java.util.*;

public class Main {

    public static void main(String[] args) {
        try {
            System.out.println("Working directory = " + System.getProperty("user.dir"));

            // ---------------------------
            // 1) Load and read PDF
            // ---------------------------
            Path pdfPath = Path.of("data", "tunisia-law", "first_10_articles.pdf");

            System.out.println("Reading PDF from: " + pdfPath.toAbsolutePath());

            String rawText = PdfIngestor.extractText(pdfPath);
            System.out.println("Raw text length: " + rawText.length());

            // ---------------------------
            // 2) Chunk into articles
            // ---------------------------
            List<Map<String, String>> articles = LegalChunker.splitIntoLegalChunks(rawText);
            System.out.println("Number of detected articles: " + articles.size());

            // Preview first 2 articles
            for (int i = 0; i < Math.min(2, articles.size()); i++) {
                System.out.println("===== ARTICLE " + articles.get(i).get("id") + " =====");
                System.out.println(articles.get(i).get("text"));
                System.out.println();
            }

            // ---------------------------
            // 3) Load ONNX Embedding Model
            // ---------------------------
            Path modelPath = Path.of("models", "all-MiniLM-L6-v2", "model.onnx");
            Path tokenizerPath = Path.of("models", "all-MiniLM-L6-v2", "tokenizer.json");

            System.out.println("Loading embedding model...");

            // ---------------------------
            // 4) Embed ALL articles
            // ---------------------------
            Path embeddingsOut = Path.of("embeddings", "articles.json");
            List<Map<String, Object>> stored = new ArrayList<>();

            try (ONNXMiniLMEmbedding embedder =
                         new ONNXMiniLMEmbedding(modelPath, tokenizerPath)) {

                for (Map<String, String> chunk : articles) {

                    String articleId = chunk.get("id");
                    String articleText = chunk.get("text");

                    float[] vec = embedder.embed(articleText);

                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("id", articleId);
                    entry.put("text", articleText);
                    entry.put("embedding", vec);

                    stored.add(entry);

                    System.out.println("Embedded Article " + articleId);
                }
            }

            // ---------------------------
            // 5) Save embeddings to disk
            // ---------------------------
            VectorStore.saveEmbeddings(stored, embeddingsOut);
            System.out.println("Saved " + stored.size() +
                    " embeddings to: " + embeddingsOut.toAbsolutePath());

            // ---------------------------
            // 6) Initialize Semantic Search Engine
            // ---------------------------
            SemanticSearch search = new SemanticSearch(
                    embeddingsOut, modelPath, tokenizerPath
            );

            // ---------------------------
            // 7) Initialize LLM Client
            // ---------------------------
            String apiKey = System.getenv("GROQ_API_KEY");
            if (apiKey == null) {
                throw new RuntimeException("GROQ_API_KEY not set in environment variables!");
            }

            LLMClient llm = new LLMClient(apiKey);

            // ---------------------------
            // 8) START CHAT SERVER
            // ---------------------------
            ChatServer server = new ChatServer(search, llm);

            System.out.println("\n\n======================================");
            System.out.println("🚀 RAG Pipeline ready!");
            System.out.println("🟢 Chat API running at: http://localhost:8080/api/chat");
            System.out.println("======================================\n");

            server.start();

        } catch (Exception e) {
            System.err.println("Error during RAG pipeline: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
