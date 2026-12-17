package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.ai.provider.AiChatRequest;
import com.lifora.api.ai.provider.AiProviderException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reliability regressions for long technical requests, provider outages, context integrity and
 * the Combined Analysis request identification. Uses deterministic stub providers only.
 */
@Import(StubProviderAdapter.Configuration.class)
class AiReliabilityIntegrationTest extends IntegrationTestSupport {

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

    private JsonNode chat(TestUser user, String content, Long conversationId) throws Exception {
        String body = conversationId == null
                ? objectMapper.writeValueAsString(java.util.Map.of("content", content))
                : objectMapper.writeValueAsString(java.util.Map.of("content", content, "conversationId", conversationId));
        return postJson("/api/v1/ai/chat", user, body);
    }

    private static String rustProgram(int lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= lines; i++) {
            sb.append("fn handler_").append(String.format("%03d", i)).append("() -> &'static str { \"line ").append(i).append("\" }\n");
        }
        return sb.toString();
    }

    private AiChatRequest lastRequest() {
        return StubProviderAdapter.REQUESTS.get(StubProviderAdapter.REQUESTS.size() - 1);
    }

    @Test
    void hundredLineRustRequestReachesProviderWithALargeBudget() throws Exception {
        TestUser user = register("reliability-100");
        configure(user, "stub-a", 10);
        StubProviderAdapter.script("stub-a", rustProgram(100));
        JsonNode reply = chat(user, "Write a 100-line Rust program that prints numbered lines.", null);
        String content = reply.path("assistantMessage").path("content").asText();
        assertThat(content.lines().count()).isEqualTo(100);
        assertThat(lastRequest().maxTokens()).isGreaterThanOrEqualTo(4096);
        assertThat(lastRequest().system()).contains("Task completeness always wins over brevity");
        assertThat(lastRequest().system()).contains("Never pad with numbered comments", "current stable library APIs");
        assertThat(reply.path("assistantMessage").path("provider").asText()).startsWith("stub-a");
    }

    @Test
    void paddedLineCountAnswersAreFlagged() throws Exception {
        TestUser user = register("reliability-padding");
        configure(user, "stub-a", 10);
        StringBuilder padded = new StringBuilder("fn main() { println!(\"hello\"); }\n");
        for (int i = 1; i <= 120; i++) padded.append("// ").append(i).append("\n");
        StubProviderAdapter.script("stub-a", padded.toString());
        JsonNode reply = chat(user, "Give me 120 lines of Rust code", null);
        assertThat(reply.path("assistantMessage").path("content").asText()).contains("numbered filler");
    }

    @Test
    void fiveHundredLineRustResponseIsStoredCompletely() throws Exception {
        TestUser user = register("reliability-500");
        configure(user, "stub-a", 10);
        String program = rustProgram(500);
        assertThat(program.length()).isGreaterThan(12_000); // would have been truncated by the old 12k limit
        StubProviderAdapter.script("stub-a", program);
        JsonNode reply = chat(user, "Write a 500-line Rust program with 500 handler functions.", null);
        String content = reply.path("assistantMessage").path("content").asText();
        assertThat(content.lines().count()).isEqualTo(500);
        assertThat(content).contains("handler_500").doesNotEndWith("…");
        assertThat(lastRequest().maxTokens()).isGreaterThanOrEqualTo(4096);
    }

    @Test
    void completeApplicationRequestIsNotHijackedByLocalReports() throws Exception {
        TestUser user = register("reliability-app");
        configure(user, "stub-a", 10);
        StubProviderAdapter.script("stub-a", "```rust\nfn main() { println!(\"app\"); }\n```");
        JsonNode reply = chat(user, "Build a complete Rust application for a habit tracker with study reminders.", null);
        String content = reply.path("assistantMessage").path("content").asText();
        assertThat(content).contains("fn main()");
        assertThat(content).doesNotContain("### Habit Report", "### Study overview");
        assertThat(reply.path("assistantMessage").path("provider").asText()).startsWith("stub-a");
    }

    @Test
    void cloudProviderUnavailableFallsBackToTheNextProvider() throws Exception {
        TestUser user = register("reliability-fallback");
        configure(user, "stub-a", 10);
        configure(user, "stub-b", 20);
        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.UNAVAILABLE, "Provider unavailable (503)"));
        StubProviderAdapter.script("stub-b", "```rust\nfn main() {}\n```");
        JsonNode reply = chat(user, "Write a Rust hello world program.", null);
        assertThat(reply.path("assistantMessage").path("content").asText()).contains("fn main()");
        assertThat(reply.path("assistantMessage").path("provider").asText()).startsWith("stub-b");
    }

    @Test
    void allProvidersFailingReturnsAnHonestCodeLimitation() throws Exception {
        TestUser user = register("reliability-all-fail");
        configure(user, "stub-a", 10);
        StubProviderAdapter.script("stub-a", new AiProviderException(AiProviderException.Kind.QUOTA, "Free quota exhausted (429)", 120));
        JsonNode reply = chat(user, "Implement a Rust binary that parses command line arguments.", null);
        String content = reply.path("assistantMessage").path("content").asText();
        assertThat(reply.path("assistantMessage").path("provider").asText()).isEqualTo("local-fallback");
        assertThat(content).contains("can't generate the requested code");
        assertThat(content).doesNotContain("### Study overview", "Quick snapshot");
    }

    @Test
    void localOnlyFallbackForProgrammingRequestIsHonest() throws Exception {
        TestUser user = register("reliability-local-only");
        JsonNode reply = chat(user, "Write a 100-line Rust program for a queue.", null);
        String content = reply.path("assistantMessage").path("content").asText();
        assertThat(reply.path("assistantMessage").path("provider").asText()).isEqualTo("local-limited");
        assertThat(content).contains("programming/code request");
        assertThat(content).doesNotContain("### Your goals", "### Study overview");
    }

    @Test
    void instructionUpdateKeepsPriorContextAndRoles() throws Exception {
        TestUser user = register("reliability-context");
        configure(user, "stub-a", 10);
        StubProviderAdapter.script("stub-a", "CAP answer");
        JsonNode first = chat(user, "Summarize the CAP theorem", null);
        long conversationId = first.path("conversation").path("id").asLong();
        StubProviderAdapter.script("stub-a", "Rust focus answer");
        chat(user, "Update: focus on Rust instead", conversationId);

        AiChatRequest request = lastRequest();
        List<AiChatRequest.AiChatMessage> messages = request.messages();
        assertThat(messages.get(messages.size() - 1).content()).isEqualTo("Update: focus on Rust instead");
        assertThat(messages.stream().filter(m -> "assistant".equals(m.role()) && m.content().contains("CAP answer")).count()).isEqualTo(1);
        assertThat(messages.stream().filter(m -> m.content().contains("Summarize the CAP theorem")).count()).isEqualTo(1);
    }

    @Test
    void combinedAnalysisIdentifiesTheCurrentUserRequest() throws Exception {
        TestUser user = register("reliability-multi");
        String prompt = "Analyze my education, career and projects together.";
        JsonNode reply = chat(user, prompt, null);
        String content = reply.path("assistantMessage").path("content").asText();
        assertThat(reply.path("assistantMessage").path("provider").asText()).isEqualTo("local-multi");
        assertThat(content).contains("_Original request: " + prompt + "_");
    }

    @Test
    void assistantResponsesAreNeverStoredAsUserMessages() throws Exception {
        TestUser user = register("reliability-roles");
        configure(user, "stub-a", 10);
        StubProviderAdapter.script("stub-a", "Assistant-only text");
        JsonNode first = chat(user, "Explain DNS", null);
        long conversationId = first.path("conversation").path("id").asLong();
        JsonNode conversation = getJson("/api/v1/ai/conversations/" + conversationId, user);
        assertThat(conversation.path("messages").get(0).path("role").asText()).isEqualTo("user");
        assertThat(conversation.path("messages").get(1).path("role").asText()).isEqualTo("assistant");
        assertThat(conversation.path("messages").get(1).path("content").asText()).isEqualTo("Assistant-only text");
    }
}
