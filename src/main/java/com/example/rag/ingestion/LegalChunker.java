package com.example.rag.ingestion;

import java.util.*;
import java.util.regex.*;

public class LegalChunker {

    /**
     * IMPROVED REGEX – handles all real Tunisian law formats:
     *
     *  Article 6
     *  Article 6-1
     *  Article 6.1
     *  Article 6 bis
     *  Article 6 ter
     *  Article 6 nouveau
     *  Art. 6
     *  ART. 6
     *  ARTICLE 6
     *
     * Group 2 = normalized article ID
     */
    private static final Pattern ARTICLE_PATTERN = Pattern.compile(
            "(?mi)^\\s*(?:Article|Art\\.?|ART\\.?)\\s*"
            + "(\\d+(?:[-\\.]\n?\\d+)?"   // 6 or 6-1 or 6.1
            + "(?:\\s*(?:bis|ter|quater|quinquies|nouveau|ancien))?)" // optional suffix
            + "\\b"
    );

    /**
     * Splits text into clean article chunks.
     */
    public static List<Map<String, String>> splitIntoLegalChunks(String text) {

        List<Map<String, String>> chunks = new ArrayList<>();

        if (text == null || text.length() < 20) {
            System.err.println("⚠ PDF text too small or null.");
            return chunks;
        }

        // Remove common PDF garbage
        text = text.replaceAll("(?mi)IMPRIMERIE OFFICIELLE.*", "");
        text = text.replaceAll("(?mi)TABLE DES MATIERES.*", "");
        text = text.replaceAll("(?mi)Page\\s+\\d+.*", "");

        Matcher matcher = ARTICLE_PATTERN.matcher(text);

        List<Integer> starts = new ArrayList<>();
        List<String> articleNumbers = new ArrayList<>();

        while (matcher.find()) {
            String rawId = matcher.group(1);

            if (rawId == null) continue;

            // Normalize ID → remove double spaces, fix weird unicode
            String id = rawId.trim().replaceAll("[^0-9a-zA-Z\\-\\.]+", " ");

            starts.add(matcher.start());
            articleNumbers.add(id);
        }

        if (starts.isEmpty()) {
            System.err.println("⚠ No article markers detected!");
            return chunks;
        }

        System.out.println("Detected article markers: " + starts.size());

        for (int i = 0; i < starts.size(); i++) {
            int start = starts.get(i);
            int end = (i + 1 < starts.size()) ? starts.get(i + 1) : text.length();

            String raw = text.substring(start, end).trim();

            // Keep all articles (removed 60-char rule)
            if (raw.length() < 10) continue;

            Map<String, String> map = new HashMap<>();
            map.put("id", articleNumbers.get(i));  // safe normalized ID
            map.put("text", raw);
            chunks.add(map);
        }

        // Debug print
        System.out.println("\n==== ARTICLE NUMBERS DETECTED ====");
        for (Map<String, String> c : chunks) {
            System.out.println(" - Article " + c.get("id"));
        }
        System.out.println("=================================\n");

        return chunks;
    }
}
