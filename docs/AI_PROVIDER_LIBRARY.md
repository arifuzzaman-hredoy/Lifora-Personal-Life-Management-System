# LIFORA AI provider library

Settings → AI & integrations is the control plane for every AI provider. This document explains how it works and how to extend it.

## Architecture

```
Browser / desktop
   │  /api/v1/ai/* (Settings UI, chat)
   ▼
AiProviderController ── AiProviderService ── AiProviderRegistry ── AiProviderAdapter
   │                        │                                        ├─ GeminiAdapter
   ▼                        ▼                                        ├─ GroqAdapter
AiService (chat, tools) ── AiGateway (failover)                       ├─ OpenRouterAdapter
   │                        │                                        ├─ NvidiaAdapter
   ▼                        ▼                                        ├─ CloudflareAdapter
Local AI engine       ai_provider_configs / ai_provider_models      └─ CohereAdapter
                      ai_failover_events / user_preferences
```

- The **local engine** handles LIFORA intents and tools first (`AiService.generate`). Only when it has no answer does the request go to the provider gateway, so tool execution and confirmation never depend on a provider.
- `AiGateway` tries the user's enabled providers in priority order (active configuration first, then preferred provider, then priority), trying the active model first and other eligible free models afterwards.
- Adding a provider means adding one `AiProviderAdapter` Spring bean: the registry, UI cards and APIs are generated from its `definition()`.

## Supported providers

| Provider | Protocol | Model discovery | Notes |
|----------|----------|-----------------|-------|
| Google Gemini | Gemini REST `generateContent` | `GET /v1beta/models` | API key in `x-goog-api-key` |
| Groq | OpenAI-compatible | `GET /models` | Tool-capable models |
| OpenRouter | OpenAI-compatible | `GET /models` with pricing | Free status from zero pricing / `:free` |
| NVIDIA NIM | OpenAI-compatible | `GET /models` | Developer credits |
| Cloudflare Workers AI | Cloudflare REST + OpenAI-compatible chat | account model search | Account ID + API token |
| Cohere | Native `POST /v1/chat` | `GET /v1/models` | Command models |

## Security

- API keys are encrypted with AES-256-GCM (random 12-byte IV, 128-bit tag) before they are stored.
- The master key comes from `LIFORA_AI_ENCRYPTION_KEY` (32 base64 bytes). If it is not set, a dedicated sub-key is derived from `LIFORA_JWT_SECRET` with HKDF-SHA256. Both are server-side environment variables.
- Keys are never returned: API responses contain only a mask such as `tes…3210`, and the ciphertext field is `@JsonIgnore`.
- Keys are never logged. Provider errors are classified into kinds (quota, rate limit, auth, unavailable, model) and only the kind/status is stored.
- Every configuration, model and failover operation is owner-scoped (`findByIdAndUserId`).
- Push/notification content is unaffected; the provider selection never changes tool authorization or confirmation requirements.

## Free-only mode

- Always enforced. It is a hard server-side policy: the setting cannot be disabled, and the gateway ignores it even if the stored value is changed directly.
- A model can be activated or used only when its free status is `true`. Paid and unknown models are rejected - for activation, for the active model and for every automatic failover candidate.
- Free status is `true`/`false` when the provider exposes reliable pricing (OpenRouter), or comes from the curated `AiModelCatalog` allowlist with its review date. Unknown stays unknown - the app never assumes a model is free.
- The curated catalog expires after `LIFORA_AI_FREE_CATALOG_TTL_DAYS` (default 45), after which its entries count as unknown until re-verified.
- OpenRouter: a model is free only when it reports zero input and zero output pricing. A `:free` suffix alone is not evidence, models without pricing are rejected, and the `openrouter/free` router is rejected because its routing cannot be verified.
- The legacy single-provider setting may only reach the server's configured free endpoint or a loopback engine; arbitrary URLs are blocked.
- Automatic routing never selects a model known to be paid, even when free-only mode is turned off.
- No billing method is ever added, no paid request is made as fallback, and no model is upgraded silently.
- Provider billing is partly outside LIFORA's control; the UI states this explicitly.

## Quota monitoring (honest limits)

Providers do not expose a reliable remaining-quota API. LIFORA therefore:

- records quota exhaustion only from real HTTP 402 / quota-429 responses (and the provider's `Retry-After`/`retryDelay` when present);
- distinguishes temporary rate limiting (429 without quota wording) from quota exhaustion;
- stores `quota_exhausted_until` / `cooldown_until` per configuration and skips providers in that window;
- shows "quota until" and last success instead of inventing a remaining number.

## Automatic failover

Per provider configuration the gateway records cooldown/quota state and the reason. A request tries: active config + active model → other free models of that config → next provider by priority. On success the state is cleared (provider recovery). Short rate limits are retried once with the provider's retry delay; longer ones switch immediately. Every switch is stored in `ai_failover_events` and shown in the failover dashboard and in the assistant reply.

Duplicate operations are impossible by construction: tools run locally before any provider call, and pending confirmations are owner-bound, expiring and non-replayable.

## Memory management

- Memories are owner-scoped, categorized, ranked by keyword relevance + importance + recency, and only the relevant ones are sent to an external provider.
- Creating a memory that already exists (case/whitespace insensitive) merges into the existing row (importance is the maximum, category/source updated) instead of duplicating.
- Users can review, edit (content, category, importance) and delete memories in Settings → AI & integrations.

## Tests

`AiProviderLibraryIntegrationTest` covers registration, encryption, masking, deletion, ownership, discovery, free filtering, paid rejection, provider/model switching, quota detection, rate limiting, retry, recovery, local fallback, conversation preservation, tool capability routing and paid-model exclusion using deterministic stub adapters. `AiMemoryIntegrationTest` and `AiKeyCipherTest` cover memory dedupe/isolation/ranking and AES-GCM round-trip, tamper detection and masking. Real provider connections additionally require the user's API keys and are performed from the Settings UI (`Test connection`).
