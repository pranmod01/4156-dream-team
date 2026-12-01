// AI-generated (Claude, Claude Opus 5.5), reviewed by Rob
package labcli;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Sends requests to the Resource Allocator service and returns the parsed
 * JSON response. Every call except {@link #post} to {@code /clients} sends
 * the lab's API key in the {@code X-API-Key} header; that key is how the
 * service tells one client (lab) apart from another.
 */
public final class ApiClient {

    /** Header the service reads the API key from. */
    private static final String API_KEY_HEADER = "X-API-Key";

    /** Shared JDK HTTP client. */
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    /** Service base URL, without a trailing slash. */
    private final String baseUrl;

    /** The lab's API key, or null before registering. */
    private final String apiKey;

    /**
     * Creates a client for one lab.
     *
     * @param baseUrl the service's base URL, e.g. http://localhost:8080
     * @param apiKey the lab's API key, or null if it has none yet
     */
    public ApiClient(final String baseUrl, final String apiKey) {
        this.baseUrl = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
    }

    /**
     * Sends a GET request.
     *
     * @param path the path, e.g. /jobs/queue
     * @param query query parameters; null values are left out
     * @return the parsed response body
     */
    public Object get(final String path, final Map<String, Object> query) {
        return send("GET", path + queryString(query), null);
    }

    /**
     * Sends a POST request with a JSON body.
     *
     * @param path the path
     * @param body the body, written as JSON
     * @return the parsed response body
     */
    public Object post(final String path, final Map<String, Object> body) {
        return send("POST", path, body);
    }

    /**
     * Sends a PATCH request with a JSON body.
     *
     * @param path the path
     * @param body the body, written as JSON
     * @return the parsed response body
     */
    public Object patch(final String path, final Map<String, Object> body) {
        return send("PATCH", path, body);
    }

    /**
     * Sends a DELETE request.
     *
     * @param path the path
     * @return the parsed response body
     */
    public Object delete(final String path) {
        return send("DELETE", path, null);
    }

    private Object send(final String method, final String path,
            final Map<String, Object> body) {
        HttpRequest.BodyPublisher publisher = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(Json.write(body));
        HttpRequest.Builder request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                // Cloud Run can take a while to wake a cold instance.
                .timeout(Duration.ofSeconds(60))
                .header("Accept", "application/json")
                .method(method, publisher);
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        if (apiKey != null) {
            request.header(API_KEY_HEADER, apiKey);
        }

        HttpResponse<String> response;
        try {
            response = http.send(request.build(),
                    HttpResponse.BodyHandlers.ofString());
        } catch (IOException ex) {
            throw new ApiException(0, "Could not reach the service at "
                    + baseUrl + ". Is it running, and is the URL right? ("
                    + ex.getClass().getSimpleName() + ")", List.of());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(0, "Interrupted", List.of());
        }

        Object parsed = parseBody(response.body());
        int status = response.statusCode();
        if (status >= 200 && status < 300) {
            return parsed;
        }
        throw ApiException.fromResponse(status, parsed);
    }

    private static Object parseBody(final String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return Json.parse(body);
        } catch (IllegalArgumentException ex) {
            return body; // not JSON, e.g. an HTML error page from a proxy
        }
    }

    private static String queryString(final Map<String, Object> query) {
        if (query == null || query.isEmpty()) {
            return "";
        }
        StringJoiner joiner = new StringJoiner("&", "?", "");
        joiner.setEmptyValue("");
        for (Map.Entry<String, Object> entry : query.entrySet()) {
            if (entry.getValue() != null) {
                joiner.add(entry.getKey() + "=" + URLEncoder.encode(
                        String.valueOf(entry.getValue()),
                        StandardCharsets.UTF_8));
            }
        }
        return joiner.toString();
    }

    /**
     * An error answer from the service (or no answer at all), carrying
     * the HTTP status and the service's own explanation.
     */
    public static final class ApiException extends RuntimeException {

        /** Serialization version. */
        private static final long serialVersionUID = 1L;

        /** HTTP status, or 0 if the service could not be reached. */
        private final int status;

        /** Per-field validation messages, if the service sent any. */
        private final transient List<String> fieldErrors;

        /**
         * Creates the exception.
         *
         * @param status HTTP status, or 0 if there was no response
         * @param message the explanation
         * @param fieldErrors per-field validation messages
         */
        public ApiException(final int status, final String message,
                final List<String> fieldErrors) {
            super(message);
            this.status = status;
            this.fieldErrors = List.copyOf(fieldErrors);
        }

        /**
         * Builds the exception from an error response. The service sends
         * RFC 9457 problem details: {@code title}, {@code detail} and,
         * for body validation errors, an {@code errors} list.
         *
         * @param status the HTTP status
         * @param body the parsed response body
         * @return the exception
         */
        static ApiException fromResponse(final int status,
                final Object body) {
            String detail = null;
            List<String> errors = List.of();
            if (body instanceof Map) {
                Map<?, ?> problem = (Map<?, ?>) body;
                Object d = problem.get("detail");
                if (d == null) {
                    d = problem.get("title");
                }
                detail = d == null ? null : d.toString();
                if (problem.get("errors") instanceof List) {
                    errors = ((List<?>) problem.get("errors")).stream()
                            .map(String::valueOf).toList();
                }
            }
            if (detail == null) {
                detail = "The service answered HTTP " + status + ".";
            }
            return new ApiException(status, detail, errors);
        }

        /**
         * Returns the HTTP status.
         *
         * @return the status, or 0 if the service could not be reached
         */
        public int getStatus() {
            return status;
        }

        /**
         * Returns per-field validation messages.
         *
         * @return the messages, possibly empty
         */
        public List<String> getFieldErrors() {
            return fieldErrors;
        }
    }
}
