package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.ai.AiMemory;
import com.lifora.api.ai.AiMemoryRepository;
import com.lifora.api.ai.provider.AiChatRequest;
import com.lifora.api.ai.provider.AiProviderException;
import com.lifora.api.personalprofile.PersonalProfile;
import com.lifora.api.personalprofile.PersonalProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Privacy and authorization verification: outbound provider payloads are inspected after real
 * gateway calls, and cross-user access is attempted at the API layer. Isolated H2 data only.
 */
@Import(StubProviderAdapter.Configuration.class)
class AiPrivacySecurityVerificationTest extends IntegrationTestSupport {

    @Autowired AiMemoryRepository memoryRepository;
    @Autowired PersonalProfileRepository profileRepository;

    @BeforeEach
    void resetStubs() {
        StubProviderAdapter.reset();
    }

    private long configure(TestUser user, String provider, int priority) throws Exception {
        long id = postJson("/api/v1/ai/providers/" + provider, user,
                "{\"apiKey\":\"test-key-" + provider + "-secret1234\",\"priority\":" + priority + "}").path("id").asLong();
        postJson("/api/v1/ai/providers/config/" + id + "/refresh-models", user, "{}");
        postJson("/api/v1/ai/models/activate", user,
                "{\"providerConfigId\":" + id + ",\"modelId\":\"" + provider + "-free-model\"}");
        return id;
    }

    private void sensitiveProfile(TestUser user) {
        PersonalProfile profile = new PersonalProfile();
        profile.setUserId(user.id());
        profile.setPreferredName("Hredoy");
        profile.setDateOfBirth(LocalDate.of(2001, 5, 14));
        profile.setBloodGroup("B+");
        profile.setPhone("+8801712345678");
        profile.setEmergencyContact("01999888777");
        profile.setHeightCm(new BigDecimal("172"));
        profile.setWeightKg(new BigDecimal("64"));
        profile.setTargetWeightKg(new BigDecimal("58"));
        profile.setFamilyNotes("Father Karim lives in Rangpur");
        profile.setFinancialNotes("Monthly salary 80000 BDT");
        profile.setMonthlyBudgetBdt(new BigDecimal("12000"));
        profile.setCity("Rangpur");
        profile.setCountry("Bangladesh");
        profile.setInstitution("Rangpur Polytechnic Institute");
        profileRepository.save(profile);

        AiMemory memory = new AiMemory();
        memory.setUserId(user.id());
        memory.setContent("My bank account is 1234567890123456 and my key is sk-test-abcdefgh12345");
        memory.setCategory("GENERAL");
        memory.setSource("USER");
        memory.setConfirmed(true);
        memoryRepository.save(memory);
    }

    private String payloadOf(AiChatRequest request) {
        return request.system() + "\n" + request.messages();
    }

    private void assertNoCredentials(String payload) {
        assertThat(payload).doesNotContain("sk-test-abcdefgh12345", "test-key-stub-a-secret1234");
    }

    @Test
    void outboundProviderPayloadCarriesPersonalContextButNeverCredentials() throws Exception {
        TestUser user = register("privacy-payload");
        sensitiveProfile(user);
        configure(user, "stub-a", 10);
        StubProviderAdapter.script("stub-a", "A safe answer");

        String reply = postJson("/api/v1/ai/chat", user, objectMapper.writeValueAsString(Map.of(
                        "content", "Explain DNS in one paragraph. My phone is +8801712345678 and my key is sk-test-abcdefgh12345.")))
                .path("assistantMessage").path("content").asText();
        assertThat(reply).contains("A safe answer");
        assertThat(StubProviderAdapter.REQUESTS).isNotEmpty();

        String payload = StubProviderAdapter.REQUESTS.stream().map(this::payloadOf).collect(Collectors.joining("\n"));
        assertThat(payload).contains("LIFORA context", "Asia/Dhaka");
        // The owner asked for the assistant to have their full personal context.
        assertThat(payload).contains("2001-05-14", "B+", "Rangpur", "Karim", "+8801712345678");
        // Credentials are always removed.
        assertNoCredentials(payload);
    }

    @Test
    void filteringAppliesToEveryProviderDuringFailover() throws Exception {
        TestUser user = register("privacy-failover");
        sensitiveProfile(user);
        configure(user, "stub-a", 10);
        configure(user, "stub-b", 20);
        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.QUOTA, "Free quota exhausted (429)", 60));
        StubProviderAdapter.script("stub-b", "Answer from B");

        String reply = postJson("/api/v1/ai/chat", user, objectMapper.writeValueAsString(Map.of("content", "Explain DNS briefly.")))
                .path("assistantMessage").path("content").asText();
        assertThat(reply).contains("Answer from B");
        assertThat(StubProviderAdapter.REQUESTS).isNotEmpty();
        for (AiChatRequest request : StubProviderAdapter.REQUESTS) {
            assertNoCredentials(payloadOf(request));
        }
    }

    @Test
    void modelActivationAndProviderConfigsAreOwnerScoped() throws Exception {
        TestUser alice = register("privacy-owner-a");
        TestUser bob = register("privacy-owner-b");
        long aliceConfig = configure(alice, "stub-a", 10);

        // Cross-user model activation.
        mockMvc.perform(web(post("/api/v1/ai/models/activate"), bob).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerConfigId\":" + aliceConfig + ",\"modelId\":\"stub-a-free-model\"}"))
                .andExpect(status().isNotFound());
        assertThat(getJson("/api/v1/ai/models", bob).size()).isZero();

        // Cross-user provider configuration operations.
        mockMvc.perform(web(post("/api/v1/ai/providers/config/" + aliceConfig + "/test"), bob)).andExpect(status().isNotFound());
        mockMvc.perform(web(put("/api/v1/ai/providers/config/" + aliceConfig), bob).contentType(MediaType.APPLICATION_JSON).content("{\"label\":\"hijack\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(web(delete("/api/v1/ai/providers/config/" + aliceConfig), bob)).andExpect(status().isNotFound());

        // Cross-user memory operations.
        JsonNode memory = postJson("/api/v1/ai/memories", alice, "{\"content\":\"Alice private fact\"}");
        mockMvc.perform(web(get("/api/v1/ai/memories/" + memory.path("id").asLong()), bob)).andExpect(status().isNotFound());
        mockMvc.perform(web(delete("/api/v1/ai/memories/" + memory.path("id").asLong()), bob)).andExpect(status().isNotFound());
        assertThat(getJson("/api/v1/ai/memories", bob).size()).isZero();
    }

    @Test
    void runtimeDiagnosticsAreAuthenticatedAndOwnerScoped() throws Exception {
        mockMvc.perform(get("/api/v1/ai/runtime")).andExpect(status().isUnauthorized());
        TestUser alice = register("privacy-diag-a");
        TestUser bob = register("privacy-diag-b");
        configure(alice, "stub-a", 10);

        JsonNode bobRuntime = getJson("/api/v1/ai/runtime", bob);
        assertThat(bobRuntime.path("configuredProviders").asInt()).isZero();
        JsonNode aliceRuntime = getJson("/api/v1/ai/runtime", alice);
        assertThat(aliceRuntime.path("configuredProviders").asInt()).isEqualTo(1);
        assertThat(aliceRuntime.toString()).doesNotContain("test-key-stub-a-secret1234");
        assertThat(aliceRuntime.path("freeOnly").asBoolean()).isTrue();
    }

    @Test
    void aiConfigurationChangesRequireAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/ai/providers/groq").contentType(MediaType.APPLICATION_JSON).content("{\"apiKey\":\"test\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/ai/failover/settings").contentType(MediaType.APPLICATION_JSON).content("{\"freeOnly\":false}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/ai/models/activate").contentType(MediaType.APPLICATION_JSON).content("{\"providerConfigId\":1,\"modelId\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }
}
