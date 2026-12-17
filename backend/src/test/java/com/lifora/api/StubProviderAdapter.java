package com.lifora.api;

import com.lifora.api.ai.provider.*;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Deterministic provider adapters for tests. Each stub serves three models (free, paid, unknown),
 * records every chat request and replays a scripted queue of responses or exceptions.
 *
 * No real API keys are used anywhere in the suite.
 */
public class StubProviderAdapter implements AiProviderAdapter {
    public static final Map<String, Deque<Object>> QUEUES = new ConcurrentHashMap<>();
    public static final List<AiChatRequest> REQUESTS = new CopyOnWriteArrayList<>();

    private final String id;

    public StubProviderAdapter(String id) {
        this.id = id;
    }

    public static void reset() {
        QUEUES.clear();
        REQUESTS.clear();
    }

    public static void script(String providerId, Object... results) {
        QUEUES.computeIfAbsent(providerId, key -> new ArrayDeque<>()).addAll(Arrays.asList(results));
    }

    public static List<AiChatRequest> requestsFor(String modelPrefix) {
        return REQUESTS.stream().filter(r -> r.model() != null && r.model().startsWith(modelPrefix)).toList();
    }

    @Override
    public AiProviderDefinition definition() {
        return new AiProviderDefinition(id, "Stub " + id, "Test provider " + id, "https://stub.example", "https://stub.example/keys",
                "https://stub.example/docs", "https://stub.example/v1", "Test key", "OpenAI-compatible", "Free for tests",
                true, true, AiProviderDefinition.noFields());
    }

    @Override
    public List<AiModelInfo> discoverModels(AiProviderCredentials credentials) {
        return List.of(
                new AiModelInfo(id + "-free-model", id + " free model", 128000L, true, false, false, true, "Test free model"),
                new AiModelInfo(id + "-paid-model", id + " paid model", 128000L, true, false, false, false, "Test paid model"),
                new AiModelInfo(id + "-unknown-model", id + " unknown model", 16000L, false, false, false, null, null));
    }

    @Override
    public void testConnection(AiProviderCredentials credentials) {
        Object next = peek();
        if (next instanceof AiProviderException error) {
            QUEUES.get(id).pollFirst();
            throw error;
        }
        if (next instanceof String) QUEUES.get(id).pollFirst();
    }

    @Override
    public AiChatResponse chat(AiProviderCredentials credentials, AiChatRequest request) {
        REQUESTS.add(request);
        Object next = QUEUES.getOrDefault(id, new ArrayDeque<>()).pollFirst();
        if (next instanceof AiProviderException error) throw error;
        if (next instanceof AiChatResponse response) return response;
        if (next instanceof String text) return new AiChatResponse(text, request.model(), 10, 5);
        return new AiChatResponse("Default stub reply from " + id + " using " + request.model(), request.model(), 10, 5);
    }

    private Object peek() {
        return QUEUES.getOrDefault(id, new ArrayDeque<>()).peekFirst();
    }

    @TestConfiguration
    public static class Configuration {
        @Bean
        public AiProviderAdapter stubProviderA() {
            return new StubProviderAdapter("stub-a");
        }

        @Bean
        public AiProviderAdapter stubProviderB() {
            return new StubProviderAdapter("stub-b");
        }

        @Bean
        public AiProviderAdapter stubProviderC() {
            return new StubProviderAdapter("stub-c");
        }
    }
}
