package com.imtidad.util;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.Properties;

/**
 * Optional large-language-model (LLM) client for the IMTIDAD AI module.
 *
 * <p>Speaks the OpenAI-compatible chat-completions protocol using only
 * the JDK ({@code java.net.http}) — no new dependencies. The default
 * endpoint is Google Gemini's OpenAI-compatible API with the
 * {@code gemini-2.5-flash} model, but any compatible provider works by
 * changing the configuration.</p>
 *
 * <p>Configuration, environment variables first, then
 * {@code /config.properties} on the classpath (same pattern as
 * {@link DatabaseConnection}):</p>
 *
 * <ul>
 *   <li>{@code AI_API_KEY} / {@code ai.api.key} — the provider API key.
 *       Optional: without it the app keeps working with the classical
 *       TF-IDF + rules pipeline.</li>
 *   <li>{@code AI_BASE_URL} / {@code ai.base.url} — default
 *       {@code https://generativelanguage.googleapis.com/v1beta/openai}.</li>
 *   <li>{@code AI_MODEL} / {@code ai.model} — default
 *       {@code gemini-2.5-flash}.</li>
 * </ul>
 *
 * <p><b>Safety contract: this class never throws.</b> A missing or
 * placeholder key, a network failure, a timeout, an HTTP error or a
 * malformed response all return {@link Optional#empty()}, and callers
 * fall back to their deterministic behaviour. The API key is never
 * logged or included in any message.</p>
 */
public final class AiLlmClient {

    private static final String CONFIG_FILE = "/config.properties";
    private static final String DEFAULT_BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/openai";
    private static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final int MAX_PROMPT_CHARS = 6000;

    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final HttpClient httpClient;

    /** Reads configuration from the environment / config.properties. */
    public AiLlmClient() {
        Properties config = loadConfiguration();
        this.apiKey = firstNonBlank(System.getenv("AI_API_KEY"),
                config.getProperty("ai.api.key"));
        String configuredBase = firstNonBlank(System.getenv("AI_BASE_URL"),
                config.getProperty("ai.base.url"));
        this.baseUrl = stripTrailingSlash(
                configuredBase == null ? DEFAULT_BASE_URL : configuredBase);
        String configuredModel = firstNonBlank(System.getenv("AI_MODEL"),
                config.getProperty("ai.model"));
        this.model = configuredModel == null ? DEFAULT_MODEL : configuredModel;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /** True when a real-looking API key is configured. */
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank()
                && !"CHANGE_ME".equalsIgnoreCase(apiKey.trim());
    }

    /** The configured model name (for honest source notes in the UI). */
    public String modelName() {
        return model;
    }

    /**
     * Asks the LLM one question. Returns the reply text, or empty when
     * the LLM is not configured or anything goes wrong. Never throws.
     */
    public Optional<String> ask(String systemPrompt, String userPrompt) {
        if (!isConfigured() || userPrompt == null || userPrompt.isBlank()) {
            return Optional.empty();
        }
        try {
            String body = "{"
                    + "\"model\":\"" + escapeJson(model) + "\","
                    + "\"temperature\":0.3,"
                    + "\"messages\":["
                    + "{\"role\":\"system\",\"content\":\""
                    + escapeJson(systemPrompt == null ? "" : systemPrompt) + "\"},"
                    + "{\"role\":\"user\",\"content\":\""
                    + escapeJson(truncate(userPrompt)) + "\"}"
                    + "]}";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return Optional.empty();
            }
            return extractContent(response.body())
                    .map(String::trim)
                    .filter(text -> !text.isEmpty());
        } catch (Exception e) {
            // Offline, timeout, bad URL, malformed reply: caller falls back.
            return Optional.empty();
        }
    }

    // --- configuration helpers -------------------------------------------

    private static Properties loadConfiguration() {
        Properties properties = new Properties();
        try (InputStream input = AiLlmClient.class.getResourceAsStream(CONFIG_FILE)) {
            if (input != null) {
                properties.load(input);
            }
        } catch (Exception ignored) {
            // Missing/unreadable config simply means "not configured".
        }
        return properties;
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first.trim();
        }
        if (second != null && !second.isBlank()) {
            return second.trim();
        }
        return null;
    }

    private static String stripTrailingSlash(String value) {
        String result = value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static String truncate(String text) {
        return text.length() <= MAX_PROMPT_CHARS
                ? text : text.substring(0, MAX_PROMPT_CHARS);
    }

    // --- minimal JSON handling (no external library) ---------------------

    static String escapeJson(String text) {
        StringBuilder out = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    /**
     * Extracts {@code choices[0].message.content} from a chat-completions
     * response. Finds the first {@code "content"} string value after the
     * {@code "message"} key and decodes JSON escapes. Returns empty on
     * any malformed input.
     */
    static Optional<String> extractContent(String json) {
        if (json == null) {
            return Optional.empty();
        }
        int messageAt = json.indexOf("\"message\"");
        int searchFrom = messageAt >= 0 ? messageAt : 0;
        int contentAt = json.indexOf("\"content\"", searchFrom);
        if (contentAt < 0) {
            return Optional.empty();
        }
        int colon = json.indexOf(':', contentAt + "\"content\"".length());
        if (colon < 0) {
            return Optional.empty();
        }
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != '"') {
            return Optional.empty();
        }
        StringBuilder out = new StringBuilder();
        i++; // skip opening quote
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '"') {
                return Optional.of(out.toString());
            }
            if (c == '\\') {
                if (i + 1 >= json.length()) {
                    return Optional.empty();
                }
                char esc = json.charAt(i + 1);
                switch (esc) {
                    case '"' -> { out.append('"'); i += 2; }
                    case '\\' -> { out.append('\\'); i += 2; }
                    case '/' -> { out.append('/'); i += 2; }
                    case 'n' -> { out.append('\n'); i += 2; }
                    case 'r' -> { out.append('\r'); i += 2; }
                    case 't' -> { out.append('\t'); i += 2; }
                    case 'b' -> { out.append('\b'); i += 2; }
                    case 'f' -> { out.append('\f'); i += 2; }
                    case 'u' -> {
                        if (i + 5 >= json.length()) {
                            return Optional.empty();
                        }
                        try {
                            int code = Integer.parseInt(json.substring(i + 2, i + 6), 16);
                            out.append((char) code);
                        } catch (NumberFormatException e) {
                            return Optional.empty();
                        }
                        i += 6;
                    }
                    default -> { return Optional.empty(); }
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return Optional.empty(); // unterminated string
    }
}
