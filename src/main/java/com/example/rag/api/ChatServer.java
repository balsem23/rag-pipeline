package com.example.rag.api;

import com.example.rag.retrieval.SemanticSearch;
import com.example.rag.llm.LLMClient;
import com.sun.net.httpserver.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ChatServer {

    private final SemanticSearch search;
    private final LLMClient llm;

    private final ObjectMapper mapper = new ObjectMapper();

    public ChatServer(SemanticSearch search, LLMClient llm) {
        this.search = search;
        this.llm = llm;
    }

    public void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);

        server.createContext("/api/chat", new ChatHandler());

        System.out.println("🚀 ChatServer running at: http://localhost:8080/api/chat");
        server.start();
    }

    class ChatHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {

            if (exchange.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
                sendCors(exchange, 200, "");
                return;
            }

            if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                sendCors(exchange, 405, "{\"error\":\"Only POST allowed\"}");
                return;
            }

            // Read request body
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

            // Extract question from ANY possible field
            String question = extractJsonField(body, "question");
            if (question == null || question.isBlank()) question = extractJsonField(body, "prompt");
            if (question == null || question.isBlank()) question = extractJsonField(body, "message");
            if (question == null || question.isBlank()) question = extractJsonField(body, "msg");
            if (question == null || question.isBlank()) question = extractJsonField(body, "text");
            if (question == null || question.isBlank()) question = extractJsonField(body, "query");

            if (question == null || question.isBlank()) {
                System.out.println("❌ EMPTY QUESTION RECEIVED. RAW BODY = " + body);
                sendCors(exchange, 400, "{\"error\":\"Missing question field\"}");
                return;
            }

            question = question.trim();
            System.out.println("🟢 QUESTION RECEIVED: " + question);

            try {
                // Retrieve top 5 relevant articles
                List<Map<String, Object>> hits = search.search(question, 5);

                List<String> context = new ArrayList<>();
                for (int i = 0; i < Math.min(5, hits.size()); i++) {
                    context.add((String) hits.get(i).get("text"));
                }

                // Generate model answer
                String rawAnswer = llm.generateAnswer(question, context);

                Map<String, Object> json = new LinkedHashMap<>();
                json.put("answer", sanitizeText(rawAnswer));
                json.put("sources", context);

                String response = mapper.writeValueAsString(json);
                sendCors(exchange, 200, response);

            } catch (Exception e) {
                sendCors(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    private String extractJsonField(String json, String field) {
        try {
            JsonNode node = mapper.readTree(json);
            if (node.has(field)) {
                return node.get(field).asText();
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String sanitizeText(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= 32 || c == '\n' || c == '\r' || c == '\t') {
                out.append(c);
            }
        }
        return out.toString();
    }

    private String escapeJson(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 32) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.toString();
    }

    private void sendCors(HttpExchange ex, int status, String body) throws IOException {
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        ex.getResponseHeaders().add("Access-Control-Allow-Methods", "POST, OPTIONS");

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}
