package com.example.rag.llm;

import okhttp3.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.concurrent.TimeUnit;

public class LLMClient {

    private static final String API_URL = "https://api.groq.com/openai/v1/chat/completions";

    private final OkHttpClient client = new OkHttpClient.Builder()
            .callTimeout(15, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build();

    private final ObjectMapper mapper = new ObjectMapper();
    private final String apiKey;

    public LLMClient(String apiKey) {
        this.apiKey = apiKey;
    }

    private static String trimArticle(String text) {
        return text.length() > 2000 ? text.substring(0, 2000) + "..." : text;
    }

    public String generateAnswer(String question, List<String> contextArticles) throws Exception {

        System.out.println("⚠ USING NEW SYSTEM PROMPT ⚠");
        System.out.println("🧠 QUESTION SENT TO LLM = " + question);

        StringBuilder ctx = new StringBuilder();
        for (int i = 0; i < contextArticles.size(); i++) {
            ctx.append("=== Article ").append(i + 1).append(" ===\n");
            ctx.append(trimArticle(contextArticles.get(i))).append("\n\n");
        }

        String systemPrompt = """
Tu es un assistant juridique spécialisé dans le droit tunisien.

RÈGLES :
1. Tu réponds toujours clairement en te basant *uniquement* sur les extraits fournis.
2. Tu cites les articles utilisés.
3. Tu n'inventes jamais d'information absente des articles.
4. Tu ne dis jamais : "Je ne comprends pas", "Répétez", "Je suis désolé".
5. Si une question est générale (ex : "types de contrats"), tu réponds :
   - ce que les articles fournis permettent d’affirmer
   - puis tu indiques que les autres informations ne figurent pas dans les extraits fournis.
""";

        String userPrompt = """
QUESTION :
%s

ARTICLES DISPONIBLES :
%s

RÉPONDS DE MANIÈRE CLAIRE, STRUCTURÉE ET BASÉE SUR LES ARTICLES CI-DESSUS.
""".formatted(question, ctx.toString());

        List<Map<String, String>> messages = List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
        );

        Map<String, Object> payload = new HashMap<>();
        payload.put("model", "llama-3.1-8b-instant");
        payload.put("messages", messages);
        payload.put("temperature", 0.1);
        payload.put("max_tokens", 350);

        Request request = new Request.Builder()
                .url(API_URL)
                .addHeader("Authorization", "Bearer " + apiKey)
                .post(RequestBody.create(
                        mapper.writeValueAsString(payload),
                        MediaType.get("application/json")
                ))
                .build();

        Response response = client.newCall(request).execute();

        if (!response.isSuccessful()) {
            throw new RuntimeException("Groq API Error: " + response.body().string());
        }

        String body = response.body().string();
        Map<?, ?> json = mapper.readValue(body, Map.class);

        List<?> choices = (List<?>) json.get("choices");
        Map<?, ?> choice0 = (Map<?, ?>) choices.get(0);
        Map<?, ?> message = (Map<?, ?>) choice0.get("message");

        return message.get("content").toString();
    }
}
