package com.lifora.api.ai.provider;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercises the real adapter HTTP code (URL building, headers, JSON parsing and error
 * classification) against a local mock server. No real provider or API key is involved.
 */
class AiProviderAdapterHttpTest {
    static HttpServer server;
    static String base;
    static final AtomicReference<String> lastAuth = new AtomicReference<>();
    static final AtomicReference<String> lastBody = new AtomicReference<>();
    static final AtomicReference<String> openRouterResponse = new AtomicReference<>(
            "{\"data\":[{\"id\":\"free-model\",\"name\":\"Free\",\"context_length\":8192,\"pricing\":{\"prompt\":\"0\",\"completion\":\"0\"},\"architecture\":{\"input_modalities\":[\"text\"]},\"supported_parameters\":[\"tools\"]},{\"id\":\"paid-model\",\"name\":\"Paid\",\"pricing\":{\"prompt\":\"0.001\",\"completion\":\"0.002\"},\"supported_parameters\":[]},{\"id\":\"suffix:free\",\"name\":\"Suffix but no pricing\",\"supported_parameters\":[]},{\"id\":\"openrouter/free\",\"name\":\"Free router\",\"pricing\":{\"prompt\":\"0\",\"completion\":\"0\"},\"supported_parameters\":[]}]}");

    @BeforeAll
    static void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            json(exchange, 200, "{\"models\":[{\"name\":\"models/gemini-test\",\"displayName\":\"Gemini Test\",\"inputTokenLimit\":1000,\"supportedGenerationMethods\":[\"generateContent\"]},{\"name\":\"models/embed-1\",\"supportedGenerationMethods\":[\"embedContent\"]}]}");
        });
        server.createContext("/v1beta/models/gemini-test:generateContent", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            lastBody.set(read(exchange));
            json(exchange, 200, "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Gemini reply\"}]},\"finishReason\":\"STOP\"}],\"usageMetadata\":{\"promptTokenCount\":3,\"candidatesTokenCount\":5}}");
        });
        server.createContext("/slow/models", exchange -> {
            try { Thread.sleep(2000); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            json(exchange, 200, "{\"data\":[]}");
        });
        server.createContext("/openai/models", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            json(exchange, 200, "{\"data\":[{\"id\":\"llama-test\"},{\"id\":\"qwen-test\"}]}");
        });
        server.createContext("/openai/chat/completions", exchange -> {
            lastBody.set(read(exchange));
            json(exchange, 200, "{\"model\":\"llama-test\",\"choices\":[{\"message\":{\"content\":\"Groq reply\"}}],\"usage\":{\"prompt_tokens\":4,\"completion_tokens\":2}}");
        });
        server.createContext("/openai-truncated/chat/completions", exchange -> {
            read(exchange);
            json(exchange, 200, "{\"model\":\"llama-test\",\"choices\":[{\"message\":{\"content\":\"partial code\"},\"finish_reason\":\"length\"}]}");
        });
        server.createContext("/openai-rate/models", exchange -> {
            exchange.getResponseHeaders().add("Retry-After", "30");
            json(exchange, 429, "{\"error\":{\"message\":\"rate limit reached\"}}");
        });
        server.createContext("/openai-quota/models", exchange -> json(exchange, 429, "{\"error\":{\"message\":\"You exceeded your current quota\"}}"));
        server.createContext("/openai-auth/models", exchange -> json(exchange, 401, "{\"error\":{\"message\":\"invalid api key\"}}"));
        server.createContext("/openrouter/models", exchange -> json(exchange, 200, openRouterResponse.get()));
        server.createContext("/cohere/v1/models", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            json(exchange, 200, "{\"models\":[{\"name\":\"command-test\",\"endpoints\":[\"chat\"],\"context_length\":4096},{\"name\":\"embed-test\",\"endpoints\":[\"embed\"]}]}");
        });
        server.createContext("/cohere/v1/chat", exchange -> {
            lastBody.set(read(exchange));
            json(exchange, 200, "{\"message\":{\"content\":[{\"text\":\"Cohere reply\"}]},\"usage\":{\"tokens\":{\"input_tokens\":7,\"output_tokens\":3}}}");
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    static void json(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    static String read(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    static class TestGemini extends GeminiAdapter {
        @Override
        protected String baseUrl() {
            return base + "/v1beta";
        }
    }

    static class TestGroq extends GroqAdapter {
        private final String prefix;

        TestGroq(String prefix) {
            this.prefix = prefix;
        }

        @Override
        protected String baseUrl(AiProviderCredentials credentials) {
            return base + prefix;
        }
    }

    static class TestOpenRouter extends OpenRouterAdapter {
        @Override
        protected String baseUrl(AiProviderCredentials credentials) {
            return base + "/openrouter";
        }
    }

    static class TestCohere extends CohereAdapter {
        @Override
        protected String baseUrl() {
            return base + "/cohere";
        }
    }

    private static AiChatRequest request(String model) {
        return new AiChatRequest(model, List.of(new AiChatRequest.AiChatMessage("user", "hello")), "system prompt", false, false, 100, 0.2);
    }

    @Test
    void geminiDiscoversModelsAndGeneratesContent() {
        lastAuth.set(null);
        TestGemini adapter = new TestGemini();
        AiProviderCredentials credentials = new AiProviderCredentials("test-gemini-key", Map.of());

        List<AiModelInfo> models = adapter.discoverModels(credentials);
        assertEquals(1, models.size());
        assertEquals("gemini-test", models.get(0).id());
        assertEquals(1000L, models.get(0).contextWindow());
        assertEquals("test-gemini-key", lastAuth.get());

        AiChatResponse response = adapter.chat(credentials, request("gemini-test"));
        assertEquals("Gemini reply", response.text());
        assertEquals(3, response.promptTokens());
        assertEquals(5, response.completionTokens());
        assertTrue(lastBody.get().contains("systemInstruction"));
    }

    @Test
    void openAiCompatibleAdapterDiscoversAndChats() {
        TestGroq adapter = new TestGroq("/openai");
        AiProviderCredentials credentials = new AiProviderCredentials("test-groq-key", Map.of());
        List<AiModelInfo> models = adapter.discoverModels(credentials);
        assertEquals(List.of("llama-test", "qwen-test"), models.stream().map(AiModelInfo::id).toList());
        assertEquals("Bearer test-groq-key", lastAuth.get());

        AiChatResponse response = adapter.chat(credentials, request("llama-test"));
        assertEquals("Groq reply", response.text());
        assertEquals(4, response.promptTokens());
        assertTrue(lastBody.get().contains("\"model\":\"llama-test\""));
    }

    @Test
    void truncatedProviderOutputIsFlagged() {
        AiChatResponse response = new TestGroq("/openai-truncated").chat(new AiProviderCredentials("test-key", Map.of()), request("llama-test"));
        assertTrue(response.text().startsWith("partial code"));
        assertTrue(response.text().contains("output limit"));
        assertTrue(response.text().contains("may be incomplete"));
    }

    @Test
    void httpErrorsAreClassified() {
        AiProviderCredentials credentials = new AiProviderCredentials("test-key", Map.of());

        AiProviderException rate = assertThrows(AiProviderException.class, () -> new TestGroq("/openai-rate").discoverModels(credentials));
        assertEquals(AiProviderException.Kind.RATE_LIMIT, rate.getKind());
        assertEquals(30, rate.getRetryAfterSeconds());

        AiProviderException quota = assertThrows(AiProviderException.class, () -> new TestGroq("/openai-quota").discoverModels(credentials));
        assertEquals(AiProviderException.Kind.QUOTA, quota.getKind());

        AiProviderException auth = assertThrows(AiProviderException.class, () -> new TestGroq("/openai-auth").discoverModels(credentials));
        assertEquals(AiProviderException.Kind.AUTH, auth.getKind());
    }

    @Test
    void openRouterOnlyAcceptsExplicitlyZeroPricedModels() {
        TestOpenRouter adapter = new TestOpenRouter();
        AiProviderCredentials credentials = new AiProviderCredentials("test-openrouter-key", Map.of());
        List<AiModelInfo> models = adapter.discoverModels(credentials);
        AiModelInfo free = models.stream().filter(m -> m.id().equals("free-model")).findFirst().orElseThrow();
        AiModelInfo paid = models.stream().filter(m -> m.id().equals("paid-model")).findFirst().orElseThrow();
        AiModelInfo suffixOnly = models.stream().filter(m -> m.id().equals("suffix:free")).findFirst().orElseThrow();
        AiModelInfo router = models.stream().filter(m -> m.id().equals("openrouter/free")).findFirst().orElseThrow();

        assertEquals(Boolean.TRUE, free.free());
        assertEquals(Boolean.FALSE, paid.free());
        assertNull(suffixOnly.free(), "a :free suffix without zero pricing is not evidence");
        assertNull(router.free(), "router routing cannot be verified as zero-cost");
        assertTrue(free.supportsTools());
        assertEquals(8192L, free.contextWindow());

        // The provider starts charging for the same model: the next discovery must flip it to paid.
        openRouterResponse.set("{\"data\":[{\"id\":\"free-model\",\"name\":\"Free\",\"pricing\":{\"prompt\":\"0.0002\",\"completion\":\"0.0004\"},\"supported_parameters\":[\"tools\"]}]}");
        List<AiModelInfo> changed = adapter.discoverModels(credentials);
        assertEquals(Boolean.FALSE, changed.get(0).free());
    }

    @Test
    void cohereAdapterDiscoversChatModelsAndChats() {
        TestCohere adapter = new TestCohere();
        AiProviderCredentials credentials = new AiProviderCredentials("test-cohere-key", Map.of());
        List<AiModelInfo> models = adapter.discoverModels(credentials);
        assertEquals(1, models.size());
        assertEquals("command-test", models.get(0).id());
        assertEquals("Bearer test-cohere-key", lastAuth.get());

        AiChatResponse response = adapter.chat(credentials, request("command-test"));
        assertEquals("Cohere reply", response.text());
        assertEquals(7, response.promptTokens());
        assertTrue(lastBody.get().contains("\"preamble\":\"system prompt\""));
    }

    @Test
    void readTimeoutIsReportedAsProviderUnavailable() {
        AiHttpSupport.setReadTimeoutForTests(500);
        try {
            AiProviderException error = assertThrows(AiProviderException.class,
                    () -> new TestGroq("/slow").discoverModels(new AiProviderCredentials("test-key", Map.of())));
            assertEquals(AiProviderException.Kind.UNAVAILABLE, error.getKind());
        } finally {
            AiHttpSupport.setReadTimeoutForTests(30_000);
        }
    }

    @Test
    void cloudflareNeedsAnAccountId() {
        CloudflareAdapter adapter = new CloudflareAdapter();
        AiProviderException error = assertThrows(AiProviderException.class,
                () -> adapter.discoverModels(new AiProviderCredentials("test-token", Map.of())));
        assertEquals(AiProviderException.Kind.BAD_REQUEST, error.getKind());
    }
}
