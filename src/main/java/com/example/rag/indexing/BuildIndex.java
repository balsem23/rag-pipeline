package com.example.rag.indexing;

import com.example.rag.ingestion.LegalChunker;
import com.example.rag.ingestion.PdfIngestor;
import com.example.rag.embedding.ONNXMiniLMEmbedding;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.util.*;

public class BuildIndex {

    public static void main(String[] args) throws Exception {

        Path pdfPath = Path.of("data/tunisia-law/first_10_articles.pdf");

        Path modelPath = Path.of("models/all-MiniLM-L6-v2/model.onnx");
        Path tokenizerPath = Path.of("models/all-MiniLM-L6-v2/tokenizer.json");
        Path outputJson = Path.of("embeddings.json");

        System.out.println("📄 Loading PDF...");
        String raw = PdfIngestor.extractText(pdfPath);

        System.out.println("🔪 Splitting into legal article chunks (LegalChunker)...");
        List<Map<String, String>> articles = LegalChunker.splitIntoLegalChunks(raw);

        System.out.println("⚙ Generating embeddings...");
        ONNXMiniLMEmbedding embedder = new ONNXMiniLMEmbedding(modelPath, tokenizerPath);

        List<Map<String, Object>> index = new ArrayList<>();

        for (Map<String, String> article : articles) {

            String articleId = article.get("id");    // "6", "6-1", "6 bis", etc.
            String text = article.get("text");

            float[] vec = embedder.embed(text);

            Map<String, Object> item = new HashMap<>();
            item.put("id", articleId);               // REAL article number
            item.put("text", text);

            // Convert float[] to List<Double>
            List<Double> list = new ArrayList<>();
            for (float f : vec) list.add((double) f);
            item.put("embedding", list);

            index.add(item);
        }

        embedder.close();

        System.out.println("💾 Saving index to embeddings.json ...");
        ObjectMapper mapper = new ObjectMapper();
        mapper.writerWithDefaultPrettyPrinter().writeValue(outputJson.toFile(), index);

        System.out.println("✅ DONE! Created index with " + index.size() + " legal articles.");
    }
}
