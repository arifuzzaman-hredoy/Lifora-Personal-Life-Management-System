package com.lifora.api.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.common.ApiException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class CloudflareAdapter extends OpenAiCompatibleAdapter {

    @Override
    public AiProviderDefinition definition() {
        return new AiProviderDefinition(
                "cloudflare", "Cloudflare Workers AI",
                "Serverless inference on Cloudflare's network with a free daily allocation of Neurons.",
                "https://workers.cloudflare.com", "https://dash.cloudflare.com/profile/api-tokens", "https://developers.cloudflare.com/workers-ai/",
                "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/v1",
                "Bearer API token + Account ID", "Cloudflare REST + OpenAI-compatible Chat Completions",
                "Free daily allocation of Neurons; usage beyond it is billed by Cloudflare.",
                true, true,
                List.of(new AiProviderDefinition.ConfigField("accountId", "Account ID", "32-character Cloudflare account id", true, false)));
    }

    private String accountId(AiProviderCredentials credentials) {
        String accountId = credentials.config("accountId");
        if (accountId == null || !accountId.trim().matches("[a-fA-F0-9]{32}")) {
            throw new AiProviderException(AiProviderException.Kind.BAD_REQUEST, "A 32-character Cloudflare account id is required");
        }
        return accountId.trim();
    }

    @Override
    protected String baseUrl(AiProviderCredentials credentials) {
        return "https://api.cloudflare.com/client/v4/accounts/" + accountId(credentials) + "/ai/v1";
    }

    @Override
    public List<AiModelInfo> discoverModels(AiProviderCredentials credentials) {
        String accountId = accountId(credentials);
        JsonNode root = AiHttpSupport.getJson(
                "https://api.cloudflare.com/client/v4/accounts/" + accountId + "/ai/models/search?per_page=100",
                headers(credentials));
        if (!root.path("success").asBoolean(true)) {
            throw new AiProviderException(AiProviderException.Kind.AUTH, "Cloudflare rejected the API token");
        }
        List<AiModelInfo> models = new ArrayList<>();
        for (JsonNode raw : root.path("result")) {
            String name = raw.path("name").asText("");
            if (name.isBlank()) continue;
            String task = raw.path("task").path("name").asText("");
            boolean chat = task.isBlank() || task.toLowerCase(java.util.Locale.ROOT).contains("text generation");
            if (!chat) continue;
            models.add(new AiModelInfo(name, raw.path("display_name").asText(name), null, true, false,
                    name.toLowerCase(java.util.Locale.ROOT).contains("vision"), null, null));
        }
        return models;
    }
}
