package com.lifora.api.ai.provider;

import org.springframework.stereotype.Component;

@Component
public class NvidiaAdapter extends OpenAiCompatibleAdapter {
    @Override
    public AiProviderDefinition definition() {
        return new AiProviderDefinition(
                "nvidia", "NVIDIA NIM",
                "NVIDIA's hosted NIM microservices for Llama, Mistral, DeepSeek, Qwen and NVIDIA models.",
                "https://build.nvidia.com", "https://build.nvidia.com/settings/api-keys", "https://docs.nvidia.com/nim/",
                "https://integrate.api.nvidia.com/v1", "Bearer API key (nvapi-...)", "OpenAI-compatible Chat Completions",
                "Free API credits for developer accounts on build.nvidia.com; limits are set by NVIDIA.",
                true, true, AiProviderDefinition.noFields());
    }
}
