package com.eventplanner.ai;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.HttpOptions;

/** Adaptee: owns the concrete official SDK interaction, not application planning logic. */
public class GeminiAPIClient implements AutoCloseable {
    private static final System.Logger LOGGER = System.getLogger(GeminiAPIClient.class.getName());
    /** Owned transport boundary, injectable without credentials or network access in lifecycle tests. */
    interface Session extends AutoCloseable {
        String generate(String prompt);
        @Override void close();
    }

    private final java.util.function.Supplier<Session> sessionFactory;
    private Session session;
    private boolean closed;

    public GeminiAPIClient() { this(GeminiAPIClient::openSession); }

    /** Evaluation-only bounded transport; normal GUI and CLI retain their original settings. */
    public static GeminiAPIClient forEvaluation(int timeoutMillis) {
        if (timeoutMillis < 1) throw new IllegalArgumentException("Timeout must be positive.");
        return new GeminiAPIClient(() -> openSession(timeoutMillis, true));
    }

    GeminiAPIClient(java.util.function.Supplier<Session> sessionFactory) {
        this.sessionFactory = java.util.Objects.requireNonNull(sessionFactory);
    }

    private static Session openSession() {
        return openSession(60_000, false);
    }
    /** Short, deterministic SDK backoff: the SDK can sleep beyond its call timeout. */
    static HttpOptions.Builder evaluationHttpOptions(int timeoutMillis) {
        return HttpOptions.builder().timeout(timeoutMillis).retryOptions(
                com.google.genai.types.HttpRetryOptions.builder().attempts(2)
                    .initialDelay(0.1).maxDelay(0.1).jitter(0.0).build());
    }
    private static Session openSession(int timeoutMillis, boolean bounded) {
        GeminiConfiguration configuration = GeminiConfiguration.load();
        var options = bounded ? evaluationHttpOptions(timeoutMillis) : HttpOptions.builder().timeout(timeoutMillis);
        Client client = Client.builder().apiKey(configuration.apiKey())
                .httpOptions(options.build()).build();
        return new Session() {
            @Override public String generate(String prompt) {
                var config = GenerateContentConfig.builder().responseMimeType("application/json").build();
                return client.models.generateContent(configuration.model(), prompt, config).text();
            }

            @Override public void close() {
                // The SDK owns dispatcher shutdown, connection-pool eviction and cache cleanup.
                client.close();
            }
        };
    }

    public synchronized String generateContent(String prompt) {
        if (closed) throw new PlanningException("Gemini client is closed. Start a new planning session.");
        try {
            // One lazily opened SDK client per application session; ordinary commands need no key.
            if (session == null) session = sessionFactory.get();
            String text = session.generate(prompt);
            if (text == null || text.isBlank()) {
                throw new PlanningException("Gemini returned no text (possibly blocked). Try revising the ideas.");
            }
            return text;
        } catch (PlanningException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            LOGGER.log(System.Logger.Level.WARNING, diagnostic(ex));
            throw new PlanningException(safeMessage(ex));
        }
    }

    static String safeMessage(Throwable failure) {
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
        boolean io = false;
        for (Throwable cause = failure; cause != null && seen.size() < 8 && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof ApiException api) return switch (api.code()) {
                case 500, 502, 503, 504 -> "Gemini provider is unavailable (HTTP " + api.code() + "); please retry later.";
                case 400, 401, 403, 404 -> "Gemini rejected the request (HTTP " + api.code() + "); check credentials, model configuration and access.";
                case 429 -> "Gemini quota or rate limit was reached (HTTP 429); please retry later.";
                default -> "Gemini rejected the request (HTTP " + api.code() + "); please retry or check configuration.";
            };
            if (cause instanceof java.net.SocketTimeoutException || cause instanceof java.net.http.HttpTimeoutException
                    || cause instanceof java.util.concurrent.TimeoutException)
                return "Gemini request timed out; no generated results were saved. Please retry.";
            if (cause instanceof java.io.IOException) io = true;
        }
        return io ? "Gemini network or I/O request failed; check connectivity and retry."
                : "Gemini request failed; check configuration and retry.";
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        Session owned = session;
        session = null;
        if (owned != null) {
            try {
                owned.close();
            } catch (RuntimeException ex) {
                LOGGER.log(System.Logger.Level.WARNING, diagnostic(ex));
                throw new PlanningException("Gemini client cleanup failed. Request resources may not have closed completely.");
            }
        }
    }

    /** Allowlisted details only: arbitrary SDK messages can contain credentials or event data. */
    static String diagnostic(Throwable failure) {
        StringBuilder result = new StringBuilder("Gemini request failed; exception=");
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
        for (Throwable cause = failure; cause != null && seen.size() < 8 && seen.add(cause);
                cause = cause.getCause()) {
            if (cause != failure) result.append("; causedBy=");
            result.append(cause.getClass().getName());
            if (cause instanceof ApiException api) {
                result.append("; httpStatus=").append(api.code()).append("; detail=").append(switch (api.code()) {
                    case 400 -> "invalid request or API key";
                    case 401 -> "authentication rejected";
                    case 403 -> "permission denied; check key restrictions and model access";
                    case 404 -> "resource/model unavailable for this API";
                    case 429 -> "quota or rate limit exceeded";
                    case 500, 502, 503, 504 -> "service unavailable or server error";
                    default -> "API rejected request";
                });
            } else if (cause instanceof java.net.UnknownHostException) {
                result.append("; detail=DNS lookup failed");
            } else if (cause instanceof javax.net.ssl.SSLException) {
                result.append("; detail=TLS connection failed");
            } else if (cause instanceof java.net.SocketTimeoutException) {
                result.append("; detail=network timeout");
            } else if (cause instanceof java.net.ConnectException) {
                result.append("; detail=network connection failed");
            }
        }
        return result.toString();
    }
}
