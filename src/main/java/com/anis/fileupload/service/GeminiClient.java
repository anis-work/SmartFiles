package com.anis.fileupload.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

public class GeminiClient {

    private final String apiKey;
    private final String model;
    private final HttpClient http;
    private final ObjectMapper mapper;

    public GeminiClient(String apiKey, String model) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("gemini.apiKey must be configured");
        }
        this.apiKey = apiKey;
        this.model = (model == null || model.isBlank()) ? "gemini-2.0-flash" : model;
        this.http = HttpClient.newHttpClient();
        this.mapper = new ObjectMapper();
    }

    public String generate(String prompt) {
        try {
            String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + model + ":generateContent?key=" + apiKey;

            String jsonBody =
                    """
                    {
                      "contents": [
                        { "role": "user", "parts": [ { "text": %s } ] }
                      ]
                    }
                    """.formatted(mapper.writeValueAsString(prompt));

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() / 100 != 2) {
                return "Gemini API error (" + res.statusCode() + "): " + res.body();
            }

            JsonNode root = mapper.readTree(res.body());
            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                return "Gemini returned no candidates.";
            }

            JsonNode text = candidates.get(0).path("content").path("parts");
            if (!text.isArray() || text.isEmpty()) {
                return "Gemini returned an empty response.";
            }

            return text.get(0).path("text").asText("Gemini returned no text.");
        } catch (Exception e) {
            return "Gemini request failed: " + e.getMessage();
        }
    }
}