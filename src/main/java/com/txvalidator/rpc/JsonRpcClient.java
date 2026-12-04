package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Minimal JSON-RPC 2.0 HTTP client used by chain fetchers.
 */
public final class JsonRpcClient {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final AtomicLong idSequence = new AtomicLong(1);
    private final Duration timeout;

    public JsonRpcClient() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                new ObjectMapper(),
                Duration.ofSeconds(30));
    }

    public JsonRpcClient(HttpClient httpClient, ObjectMapper objectMapper, Duration timeout) {
        this.httpClient = Objects.requireNonNull(httpClient);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.timeout = Objects.requireNonNull(timeout);
    }

    public JsonNode call(String endpoint, String method, List<Object> params) {
        try {
            ObjectNode body = objectMapper.createObjectNode();
            body.put("jsonrpc", "2.0");
            body.put("id", idSequence.getAndIncrement());
            body.put("method", method);
            ArrayNode paramsNode = body.putArray("params");
            if (params != null) {
                for (Object param : params) {
                    paramsNode.add(objectMapper.valueToTree(param));
                }
            }

            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new RpcException("HTTP " + response.statusCode() + " from " + endpoint + ": " + response.body());
            }

            JsonNode root = objectMapper.readTree(response.body());
            if (root.has("error") && !root.get("error").isNull()) {
                throw new RpcException("RPC error for " + method + ": " + root.get("error"));
            }
            return root.get("result");
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new RpcException("RPC call failed: " + method + " @ " + endpoint, e);
        }
    }

    public ObjectMapper objectMapper() {
        return objectMapper;
    }
}
