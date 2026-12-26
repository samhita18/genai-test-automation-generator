package generator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Talks to any OpenAI-compatible chat endpoint: a local Ollama model, Groq, and others. */
public final class LlmClient {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String baseUrl, model, apiKey;

    public LlmClient(String baseUrl, String model, String apiKey) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.model = model;
        this.apiKey = apiKey == null ? "" : apiKey;
    }

    /** LLM_BASE_URL, LLM_MODEL and LLM_API_KEY; by default a local Ollama with Mistral. */
    public static LlmClient fromEnvironment() {
        Map<String, String> env = System.getenv();
        return new LlmClient(env.getOrDefault("LLM_BASE_URL", "http://localhost:11434/v1"),
                env.getOrDefault("LLM_MODEL", "mistral"), env.get("LLM_API_KEY"));
    }

    public String model() { return model; }

    public String chat(String system, String user) throws IOException {
        String body = JSON.writeValueAsString(Map.of("model", model, "temperature", 0,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(Map.of("role", "system", "content", system), Map.of("role", "user", "content", user))));
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .timeout(Duration.ofMinutes(3)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (!apiKey.isEmpty()) request.header("Authorization", "Bearer " + apiKey);
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IOException("LLM returned HTTP " + response.statusCode());
            JsonNode content = JSON.readTree(response.body()).at("/choices/0/message/content");
            if (content.isMissingNode()) throw new IOException("LLM response had no message");
            return content.asText();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }
}
