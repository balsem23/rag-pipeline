package com.example.rag.ingestion;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Ingestion utilities for legal PDFs like the Tunisian Code du Travail.
 */
public class PdfIngestor {

    /**
     * Extract raw text from a PDF file.
     */
    public static String extractText(Path pdfPath) throws IOException {
        File file = pdfPath.toFile();

        try (PDDocument document = PDDocument.load(file)) {
            PDFTextStripper stripper = new PDFTextStripper();
            // Optional: keep simple layout
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        }
    }

    /**
     * Split a big legal text into article-level chunks.
     *
     * We detect "Article 1", "Art. 1" etc.
     * (We can later add Arabic pattern "الفصل" too.)
     */
    public static List<String> splitByArticle(String rawText) {
        // Normalize line breaks a bit
        String normalized = rawText.replace("\r\n", "\n");

        // Regex: lookahead on "Article <number>" or "Art. <number>"
        Pattern articlePattern = Pattern.compile("(?=\\b(?:Article|Art\\.)\\s+\\d+)", Pattern.CASE_INSENSITIVE);

        String[] parts = articlePattern.split(normalized);

        List<String> articles = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;

            // Only keep chunks that really look like articles
            if (trimmed.toLowerCase().startsWith("article") ||
                trimmed.toLowerCase().startsWith("art.")) {
                articles.add(trimmed);
            }
        }
        return articles;
    }
}
