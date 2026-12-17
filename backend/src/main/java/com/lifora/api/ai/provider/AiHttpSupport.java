package com.lifora.api.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Locale;
import java.util.Map;

/** Shared HTTP plumbing and error classification for provider adapters. Never logs requests or keys. */
final class AiHttpSupport {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static volatile int readTimeoutMs = 30_000;
    private static volatile RestClient client;

    private AiHttpSupport() {}

    private static RestClient client() {
        RestClient current = client;
        if (current == null) {
            synchronized (AiHttpSupport.class) {
                if (client == null) client = buildClient(readTimeoutMs);
                current = client;
            }
        }
        return current;
    }

    /** Test-only: lowers the read timeout so timeout handling is verified without 30 second waits. */
    static void setReadTimeoutForTests(int milliseconds) {
        readTimeoutMs = Math.max(50, milliseconds);
        client = null;
    }

    private static RestClient buildClient(int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.min(8000, timeoutMs));
        factory.setReadTimeout(timeoutMs);
        return RestClient.builder().requestFactory(factory).build();
    }

    static JsonNode getJson(String url, Map<String, String> headers) {
        return request(HttpMethod.GET, url, headers, null);
    }

    static JsonNode postJson(String url, Map<String, String> headers, Object body) {
        return request(HttpMethod.POST, url, headers, body);
    }

    private static JsonNode request(HttpMethod method, String url, Map<String, String> headers, Object body) {
        try {
            RestClient.RequestBodySpec spec = client().method(method)
                    .uri(url)
                    .headers(h -> headers.forEach(h::set));
            String response = (body == null ? spec.retrieve() : spec.body(body).retrieve()).body(String.class);
            if (response == null || response.isBlank()) return MAPPER.createObjectNode();
            return MAPPER.readTree(response);
        } catch (RestClientResponseException e) {
            throw classify(e.getStatusCode().value(), e.getResponseBodyAsString(), e.getResponseHeaders());
        } catch (AiProviderException e) {
            throw e;
        } catch (Exception e) {
            throw new AiProviderException(AiProviderException.Kind.UNAVAILABLE, "Could not reach the provider (" + e.getClass().getSimpleName() + ")");
        }
    }

    /** Maps an HTTP error to a provider-neutral failure kind. The raw body is never included. */
    static AiProviderException classify(int status, String body, HttpHeaders headers) {
        String lower = body == null ? "" : body.toLowerCase(Locale.ROOT);
        Integer retryAfter = retryAfter(headers, body);
        if (status == 401 || status == 403) {
            return new AiProviderException(AiProviderException.Kind.AUTH, "Authentication failed (" + status + ")", retryAfter);
        }
        if (status == 402) {
            return new AiProviderException(AiProviderException.Kind.QUOTA, "Billing or free credits exhausted (402)", retryAfter);
        }
        if (status == 429) {
            boolean quota = lower.contains("quota") || lower.contains("insufficient") || lower.contains("exceeded")
                    || lower.contains("resource_exhausted") || lower.contains("billing");
            return new AiProviderException(
                    quota ? AiProviderException.Kind.QUOTA : AiProviderException.Kind.RATE_LIMIT,
                    quota ? "Free quota exhausted (429)" : "Rate limited (429)",
                    retryAfter);
        }
        if (status == 404) {
            return new AiProviderException(AiProviderException.Kind.MODEL_UNAVAILABLE, "Model or endpoint not found (404)", null);
        }
        if (status >= 500) {
            return new AiProviderException(AiProviderException.Kind.UNAVAILABLE, "Provider unavailable (" + status + ")", retryAfter);
        }
        if (status == 400 && (lower.contains("api key") || lower.contains("invalid key") || lower.contains("api_key"))) {
            return new AiProviderException(AiProviderException.Kind.AUTH, "API key rejected (" + status + ")", null);
        }
        return new AiProviderException(AiProviderException.Kind.BAD_REQUEST, "Provider rejected the request (" + status + ")", retryAfter);
    }

    private static Integer retryAfter(HttpHeaders headers, String body) {
        try {
            String header = headers == null ? null : headers.getFirst("Retry-After");
            if (header != null) {
                return clamp(Integer.parseInt(header.trim()));
            }
        } catch (NumberFormatException ignored) {
            // HTTP-date Retry-After values are ignored; the default cooldown applies.
        }
        if (body != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?:retryDelay|retry_after|retry after)[\"'\\s:=]+(\\d+)", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(body);
            if (m.find()) return clamp(Integer.parseInt(m.group(1)));
        }
        return null;
    }

    private static Integer clamp(int seconds) {
        return Math.max(1, Math.min(seconds, 86_400));
    }
}
