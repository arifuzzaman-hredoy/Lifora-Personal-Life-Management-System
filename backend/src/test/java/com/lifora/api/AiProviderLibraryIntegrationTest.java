package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.ai.AiService;
import com.lifora.api.ai.provider.*;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(StubProviderAdapter.Configuration.class)
class AiProviderLibraryIntegrationTest extends IntegrationTestSupport {

    @Autowired AiProviderConfigRepository configRepository;
    @Autowired AiProviderModelRepository modelRepository;
    @Autowired AiProviderService providerService;
    @Autowired AiGateway aiGateway;
    @Autowired PreferenceService preferenceService;
    @Autowired TaskRepository taskRepository;
    @Autowired AiKeyCipher keyCipher;

    @BeforeEach
    void resetStubs() {
        StubProviderAdapter.reset();
    }

    private long configure(TestUser user, String provider, int priority) throws Exception {
        JsonNode created = postJson("/api/v1/ai/providers/" + provider, user,
                "{\"apiKey\":\"test-key-" + provider + "-1234\",\"priority\":" + priority + "}");
        long id = created.path("id").asLong();
        postJson("/api/v1/ai/providers/config/" + id + "/refresh-models", user, "{}");
        return id;
    }

    private void activate(TestUser user, long configId, String model) throws Exception {
        postJson("/api/v1/ai/models/activate", user,
                "{\"providerConfigId\":" + configId + ",\"modelId\":\"" + model + "\"}");
    }

    private JsonNode chat(TestUser user, String content, Long conversationId) throws Exception {
        String body = conversationId == null
                ? "{\"content\":\"" + content + "\"}"
                : "{\"content\":\"" + content + "\",\"conversationId\":" + conversationId + "}";
        return postJson("/api/v1/ai/chat", user, body);
    }

    // ------------------------------------------------------------------ library & keys

    @Test
    void providerLibraryListsAllSupportedProvidersWithRealMetadata() throws Exception {
        TestUser user = register("provider-library");
        JsonNode overview = getJson("/api/v1/ai/providers", user);
        List<String> ids = new java.util.ArrayList<>();
        for (JsonNode provider : overview.path("providers")) {
            ids.add(provider.path("definition").path("id").asText());
            assertThat(provider.path("definition").path("apiEndpoint").asText()).isNotBlank();
            assertThat(provider.path("definition").path("docsUrl").asText()).isNotBlank();
            assertThat(provider.path("definition").path("signupUrl").asText()).isNotBlank();
        }
        assertThat(ids).contains("gemini", "groq", "openrouter", "nvidia", "cloudflare", "cohere");
        JsonNode cloudflare = null;
        for (JsonNode provider : overview.path("providers")) {
            if ("cloudflare".equals(provider.path("definition").path("id").asText())) cloudflare = provider;
        }
        assertThat(cloudflare).isNotNull();
        assertThat(cloudflare.path("definition").path("configFields").get(0).path("key").asText()).isEqualTo("accountId");
        assertThat(overview.path("settings").path("freeOnly").asBoolean()).isTrue();
        assertThat(overview.path("settings").path("autoProviderSwitch").asBoolean()).isTrue();
        assertThat(overview.path("settings").path("autoModelSwitch").asBoolean()).isTrue();
        assertThat(overview.path("settings").path("localFallback").asBoolean()).isTrue();
    }

    @Test
    void apiKeysAreEncryptedMaskedAndNeverReturnedInPlaintext() throws Exception {
        TestUser user = register("provider-keys");
        String secret = "test-key-stub-a-9876543210";
        JsonNode created = postJson("/api/v1/ai/providers/stub-a", user, "{\"apiKey\":\"" + secret + "\"}");
        long id = created.path("id").asLong();

        AiProviderConfig stored = configRepository.findByIdAndUserId(id, user.id()).orElseThrow();
        assertThat(stored.getApiKeyEncrypted()).isNotNull();
        assertThat(stored.getApiKeyEncrypted()).doesNotContain(secret);
        assertThat(keyCipher.decrypt(stored.getApiKeyEncrypted())).isEqualTo(secret);
        assertThat(stored.getApiKeyMask()).isEqualTo("tes…3210");

        String apiJson = objectMapper.writeValueAsString(created);
        assertThat(apiJson).doesNotContain(secret);
        assertThat(apiJson).doesNotContain(stored.getApiKeyEncrypted());
        assertThat(created.path("keyMask").asText()).isEqualTo("tes…3210");
        assertThat(created.path("hasKey").asBoolean()).isTrue();

        // Deleting the key (clearKey) removes both ciphertext and mask.
        postJson("/api/v1/ai/providers/config/" + id + "/refresh-models", user, "{}");
        assertThat(modelRepository.findByProviderConfigIdAndUserIdOrderByModelIdAsc(id, user.id())).isNotEmpty();
        putJson("/api/v1/ai/providers/config/" + id, user, "{\"clearKey\":true}");
        AiProviderConfig cleared = configRepository.findByIdAndUserId(id, user.id()).orElseThrow();
        assertThat(cleared.getApiKeyEncrypted()).isNull();
        assertThat(cleared.getApiKeyMask()).isNull();

        // Deleting the configuration removes it and its models.
        mockMvc.perform(web(delete("/api/v1/ai/providers/config/" + id), user)).andExpect(status().isNoContent());
        assertThat(configRepository.findByIdAndUserId(id, user.id())).isEmpty();
        assertThat(modelRepository.findByProviderConfigIdAndUserIdOrderByModelIdAsc(id, user.id())).isEmpty();
    }

    @Test
    void providerConfigurationsAreOwnerScoped() throws Exception {
        TestUser alice = register("provider-owner-a");
        TestUser bob = register("provider-owner-b");
        long id = configure(alice, "stub-a", 10);

        mockMvc.perform(web(put("/api/v1/ai/providers/config/" + id), bob).contentType(MediaType.APPLICATION_JSON).content("{\"label\":\"hijack\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(web(post("/api/v1/ai/providers/config/" + id + "/test"), bob))
                .andExpect(status().isNotFound());
        mockMvc.perform(web(post("/api/v1/ai/providers/config/" + id + "/refresh-models"), bob))
                .andExpect(status().isNotFound());
        mockMvc.perform(web(delete("/api/v1/ai/providers/config/" + id), bob))
                .andExpect(status().isNotFound());
        assertThat(configRepository.findByIdAndUserId(id, alice.id())).isPresent();
    }

    @Test
    void cloudflareRequiresAnAccountId() throws Exception {
        TestUser user = register("provider-cloudflare");
        mockMvc.perform(web(post("/api/v1/ai/providers/cloudflare"), user).contentType(MediaType.APPLICATION_JSON).content("{\"apiKey\":\"test-token\"}"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ models & free-only

    @Test
    void modelDiscoveryFreeFilteringAndPaidRejection() throws Exception {
        TestUser user = register("provider-models");
        long id = configure(user, "stub-a", 10);

        JsonNode all = getJson("/api/v1/ai/models?provider=stub-a", user);
        assertThat(all.size()).isEqualTo(3);
        JsonNode free = getJson("/api/v1/ai/models?provider=stub-a&freeOnly=true", user);
        assertThat(free.size()).isEqualTo(1);
        assertThat(free.get(0).path("modelId").asText()).isEqualTo("stub-a-free-model");
        assertThat(free.get(0).path("free").asBoolean()).isTrue();
        assertThat(getJson("/api/v1/ai/models?search=paid", user).size()).isEqualTo(1);
        assertThat(getJson("/api/v1/ai/models?search=unknown", user).get(0).path("free").isNull()).isTrue();

        // Free-only mode (default) refuses paid and unknown models.
        mockMvc.perform(web(post("/api/v1/ai/models/activate"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerConfigId\":" + id + ",\"modelId\":\"stub-a-paid-model\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(web(post("/api/v1/ai/models/activate"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerConfigId\":" + id + ",\"modelId\":\"stub-a-unknown-model\"}"))
                .andExpect(status().isBadRequest());
        activate(user, id, "stub-a-free-model");
        JsonNode overview = getJson("/api/v1/ai/providers", user);
        assertThat(overview.path("active").path("provider").asText()).isEqualTo("stub-a");
        assertThat(overview.path("active").path("model").asText()).isEqualTo("stub-a-free-model");
    }

    // ------------------------------------------------------------------ failover

    @Test
    void quotaExhaustionSwitchesProviderAndRecordsTheEvent() throws Exception {
        TestUser user = register("provider-failover");
        long a = configure(user, "stub-a", 10);
        long b = configure(user, "stub-b", 20);
        activate(user, a, "stub-a-free-model");
        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.QUOTA, "Free quota exhausted (429)", 120));
        StubProviderAdapter.script("stub-b", "Answer from stub B");

        JsonNode reply = chat(user, "Summarize the CAP theorem in two sentences", null);
        assertThat(reply.path("assistantMessage").path("content").asText()).contains("Answer from stub B");
        assertThat(reply.path("assistantMessage").path("provider").asText()).startsWith("stub-b");

        AiProviderConfig configA = configRepository.findByIdAndUserId(a, user.id()).orElseThrow();
        assertThat(configA.getQuotaExhaustedUntil()).isNotNull();
        JsonNode failover = getJson("/api/v1/ai/failover", user);
        assertThat(failover.path("events").size()).isGreaterThanOrEqualTo(1);
        assertThat(failover.path("events").get(0).path("fromProvider").asText()).isEqualTo("stub-a");
        assertThat(failover.path("events").get(0).path("toProvider").asText()).isEqualTo("stub-b");
        assertThat(failover.path("events").get(0).path("reason").asText()).isEqualTo("QUOTA");
        assertThat(configRepository.findByIdAndUserId(b, user.id()).orElseThrow().getRequestCount()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void rateLimitSetsCooldownInsteadOfQuota() throws Exception {
        TestUser user = register("provider-ratelimit");
        long a = configure(user, "stub-a", 10);
        long b = configure(user, "stub-b", 20);
        activate(user, a, "stub-a-free-model");
        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.RATE_LIMIT, "Rate limited (429)", 30));
        StubProviderAdapter.script("stub-b", "B after rate limit");

        JsonNode reply = chat(user, "Explain consistent hashing briefly", null);
        assertThat(reply.path("assistantMessage").path("content").asText()).contains("B after rate limit");
        AiProviderConfig configA = configRepository.findByIdAndUserId(a, user.id()).orElseThrow();
        assertThat(configA.getCooldownUntil()).isNotNull();
        assertThat(configA.getQuotaExhaustedUntil()).isNull();
        assertThat(configA.getRateLimitCount()).isEqualTo(1);
    }

    @Test
    void shortRateLimitIsRetriedOnTheSameProvider() throws Exception {
        TestUser user = register("provider-retry");
        long a = configure(user, "stub-a", 10);
        activate(user, a, "stub-a-free-model");
        StubProviderAdapter.script("stub-a",
                new AiProviderException(AiProviderException.Kind.RATE_LIMIT, "Rate limited (429)", 1),
                "Retried answer");

        JsonNode reply = chat(user, "Explain the difference between TCP and UDP", null);
        assertThat(reply.path("assistantMessage").path("content").asText()).contains("Retried answer");
        assertThat(reply.path("assistantMessage").path("provider").asText()).startsWith("stub-a");
    }

    @Test
    void providerRecoversAfterItsQuotaWindow() throws Exception {
        TestUser user = register("provider-recovery");
        long a = configure(user, "stub-a", 10);
        activate(user, a, "stub-a-free-model");
        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.QUOTA, "Free quota exhausted (429)", 120));
        chat(user, "Describe load balancing", null);

        AiProviderConfig configA = configRepository.findByIdAndUserId(a, user.id()).orElseThrow();
        assertThat(configA.getQuotaExhaustedUntil()).isAfter(Instant.now());
        configA.setQuotaExhaustedUntil(Instant.now().minusSeconds(5));
        configA.setCooldownUntil(null);
        configRepository.save(configA);

        StubProviderAdapter.script("stub-a", "A recovered");
        JsonNode reply = chat(user, "Describe a reverse proxy", null);
        assertThat(reply.path("assistantMessage").path("content").asText()).contains("A recovered");
        assertThat(reply.path("assistantMessage").path("provider").asText()).startsWith("stub-a");
    }

    @Test
    void allProvidersFailingFallsBackToTheLocalEngine() throws Exception {
        TestUser user = register("provider-local-fallback");
        long a = configure(user, "stub-a", 10);
        activate(user, a, "stub-a-free-model");
        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.UNAVAILABLE, "Provider unavailable (503)"));
        JsonNode reply = chat(user, "Explain mutual TLS in one paragraph", null);
        assertThat(reply.path("assistantMessage").path("provider").asText()).isEqualTo("local-fallback");
        assertThat(reply.path("assistantMessage").path("content").asText()).containsIgnoringCase("local");
    }

    @Test
    void conversationHistoryIsPreservedWhenSwitchingProvider() throws Exception {
        TestUser user = register("provider-context");
        long a = configure(user, "stub-a", 10);
        long b = configure(user, "stub-b", 20);
        activate(user, a, "stub-a-free-model");
        StubProviderAdapter.script("stub-a", "First answer from A");
        JsonNode first = chat(user, "Summarize the CAP theorem", null);
        long conversationId = first.path("conversation").path("id").asLong();

        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.QUOTA, "Free quota exhausted (429)", 120));
        StubProviderAdapter.script("stub-b", "Second answer from B");
        chat(user, "And explain eventual consistency", conversationId);

        AiChatRequest lastRequest = StubProviderAdapter.REQUESTS.get(StubProviderAdapter.REQUESTS.size() - 1);
        String sent = lastRequest.messages().toString();
        assertThat(sent).contains("Summarize the CAP theorem");
        assertThat(sent).contains("First answer from A");
        assertThat(sent).contains("And explain eventual consistency");
        assertThat(lastRequest.system()).contains("LIFORA context");

        JsonNode conversation = getJson("/api/v1/ai/conversations/" + conversationId, user);
        assertThat(conversation.path("messages").size()).isEqualTo(4);
    }

    @Test
    void toolOperationIsNeverExecutedTwiceByFailover() throws Exception {
        TestUser user = register("provider-idempotent");
        long a = configure(user, "stub-a", 10);
        activate(user, a, "stub-a-free-model");
        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.UNAVAILABLE, "Provider unavailable (503)"));
        String title = "Failover duplicate guard " + System.nanoTime();
        chat(user, "Add task " + title, null);
        assertThat(taskRepository.findByUserId(user.id()).stream().filter(t -> title.equals(t.getTitle())).count()).isEqualTo(1);
    }

    @Test
    void capabilityRoutingSkipsModelsWithoutToolSupport() throws Exception {
        TestUser user = register("provider-tools");
        long a = configure(user, "stub-a", 10);
        UserPreference pref = preferenceService.getOrCreate(user.id());
        pref.setAiFreeOnly(false);
        pref.setAiActiveProviderConfigId(a);
        pref.setAiActiveModel("stub-a-unknown-model");
        pref.setAiProviderEnabled(true);
        preferenceService.save(pref);

        AiGateway.GatewayReply reply = aiGateway.chat(user.id(),
                List.of(new AiChatRequest.AiChatMessage("user", "Use a tool please")),
                "system", true, false);
        assertThat(reply).isNotNull();
        assertThat(StubProviderAdapter.REQUESTS).isNotEmpty();
        assertThat(StubProviderAdapter.REQUESTS.stream().noneMatch(r -> "stub-a-unknown-model".equals(r.model()))).isTrue();
    }

    @Test
    void automaticRoutingNeverSelectsAKnownPaidModel() throws Exception {
        TestUser user = register("provider-paid-guard");
        long a = configure(user, "stub-a", 10);
        UserPreference pref = preferenceService.getOrCreate(user.id());
        pref.setAiFreeOnly(false);
        pref.setAiActiveProviderConfigId(a);
        pref.setAiActiveModel("stub-a-paid-model");
        pref.setAiProviderEnabled(true);
        preferenceService.save(pref);

        AiGateway.GatewayReply reply = aiGateway.chat(user.id(),
                List.of(new AiChatRequest.AiChatMessage("user", "Explain subnet masks")),
                "system", false, false);
        assertThat(reply).isNotNull();
        assertThat(StubProviderAdapter.REQUESTS.stream().noneMatch(r -> r.model().endsWith("-paid-model"))).isTrue();
    }

    @Test
    void freeOnlyPolicyCannotBeDisabled() throws Exception {
        TestUser user = register("provider-strict-policy");
        JsonNode updated = putJson("/api/v1/ai/failover/settings", user, "{\"freeOnly\":false}");
        assertThat(updated.path("freeOnly").asBoolean()).isTrue();
        assertThat(preferenceService.getOrCreate(user.id()).isAiFreeOnly()).isTrue();
    }

    @Test
    void directGatewayCallCannotBypassFreeOnlyPolicy() throws Exception {
        TestUser user = register("provider-bypass");
        long a = configure(user, "stub-a", 10);
        // Remove every free/unknown model so only a known paid model remains for this provider.
        for (AiProviderModel model : modelRepository.findByProviderConfigIdAndUserIdOrderByModelIdAsc(a, user.id())) {
            if (!model.getModelId().endsWith("paid-model")) modelRepository.delete(model);
        }
        UserPreference pref = preferenceService.getOrCreate(user.id());
        pref.setAiFreeOnly(false);
        pref.setAiActiveProviderConfigId(a);
        pref.setAiActiveModel("stub-a-paid-model");
        pref.setAiProviderEnabled(true);
        preferenceService.save(pref);
        StubProviderAdapter.reset();

        AiGateway.GatewayReply reply = aiGateway.chat(user.id(),
                List.of(new AiChatRequest.AiChatMessage("user", "Explain quicksort")),
                "system", false, false);
        assertThat(reply).isNull();
        assertThat(StubProviderAdapter.REQUESTS).isEmpty();
    }

    @Test
    void settingsCanDisableFailoverAndLocalFallback() throws Exception {
        TestUser user = register("provider-settings");
        JsonNode updated = putJson("/api/v1/ai/failover/settings", user,
                "{\"autoProviderSwitch\":false,\"autoModelSwitch\":false,\"freeOnly\":true,\"localFallback\":false,\"maxRetries\":1,\"cooldownSeconds\":30,\"preferredProvider\":\"stub-b\"}");
        assertThat(updated.path("autoProviderSwitch").asBoolean()).isFalse();
        assertThat(updated.path("autoModelSwitch").asBoolean()).isFalse();
        assertThat(updated.path("localFallback").asBoolean()).isFalse();
        assertThat(updated.path("maxRetries").asInt()).isEqualTo(1);
        assertThat(updated.path("preferredProvider").asText()).isEqualTo("stub-b");
    }
}
