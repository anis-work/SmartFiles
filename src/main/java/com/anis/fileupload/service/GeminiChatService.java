package com.anis.fileupload.service;

import com.anis.fileupload.entity.ImageData;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

public class GeminiChatService {

    private final GeminiClient geminiClient;
    private final ImageDataService imageDataService;

    // conservative limit to keep requests bounded
    private static final int MAX_CONTEXT_CHARS = 30_000;

    public GeminiChatService(GeminiClient geminiClient, ImageDataService imageDataService) {
        this.geminiClient = geminiClient;
        this.imageDataService = imageDataService;
    }

    public String answerWithSelectedFiles(String question, List<Long> selectedIds) {
        if (question == null || question.isBlank()) {
            return "Please provide a question.";
        }
        if (selectedIds == null || selectedIds.isEmpty()) {
            return "Please select at least one file.";
        }

        StringBuilder ctx = new StringBuilder();
        ctx.append("You are a helpful assistant. Answer using ONLY the provided file contents.\n")
                .append("If the answer is not present in the files, say you don't know.\n\n")
                .append("=== FILE CONTEXT START ===\n");

        for (Long id : selectedIds) {
            Optional<ImageData> opt = imageDataService.getFileById(id);
            if (opt.isEmpty()) continue;

            ImageData f = opt.get();
            String name = f.getName() == null ? ("file-" + id) : f.getName();
            String type = f.getType() == null ? "" : f.getType().toLowerCase();

            String extracted = extractTextIfPossible(f.getImageData(), type, name);
            if (extracted == null) {
                ctx.append("\n--- ").append(name).append(" (").append(type).append(") ---\n")
                        .append("[Non-text/binary file: content not injected]\n");
            } else {
                ctx.append("\n--- ").append(name).append(" (").append(type).append(") ---\n")
                        .append(extracted).append("\n");
            }

            if (ctx.length() > MAX_CONTEXT_CHARS) {
                ctx.setLength(MAX_CONTEXT_CHARS);
                ctx.append("\n[Context truncated]\n");
                break;
            }
        }

        ctx.append("\n=== FILE CONTEXT END ===\n\n")
                .append("Question: ").append(question);

        return geminiClient.generate(ctx.toString());
    }

    private String extractTextIfPossible(byte[] bytes, String contentType, String fileName) {
        if (bytes == null || bytes.length == 0) return null;

        // allow common "text-like" content types
        if (contentType.startsWith("text/")) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        if (contentType.contains("json") || contentType.contains("xml") || contentType.contains("csv")) {
            return new String(bytes, StandardCharsets.UTF_8);
        }

        // fallback by extension
        String lower = fileName == null ? "" : fileName.toLowerCase();
        if (lower.endsWith(".txt") || lower.endsWith(".csv") || lower.endsWith(".json") || lower.endsWith(".xml")) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return null;
    }
}