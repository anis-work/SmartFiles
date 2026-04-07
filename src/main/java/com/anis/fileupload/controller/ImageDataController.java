package com.anis.fileupload.controller;

import com.anis.fileupload.entity.ImageData;
import com.anis.fileupload.service.GeminiChatService;
import com.anis.fileupload.service.ImageDataService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Controller
public class ImageDataController {

    private final ImageDataService service;
    private final GeminiChatService geminiChatService;

    public ImageDataController(ImageDataService service, GeminiChatService geminiChatService) {
        this.service = service;
        this.geminiChatService = geminiChatService;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("files", service.getAllFiles());
        return "index";
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String uploadFile(@RequestParam("file") MultipartFile file, Model model) {
        try {
            service.saveFile(file);
            model.addAttribute("message", "File uploaded successfully!");
        } catch (IOException e) {
            model.addAttribute("message", "File upload failed: " + e.getMessage());
        }
        model.addAttribute("files", service.getAllFiles());
        return "index";
    }

    @GetMapping("/files/{id}")
    public ResponseEntity<byte[]> getFile(@PathVariable Long id) {
        Optional<ImageData> fileData = service.getFileById(id);
        if (fileData.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        ImageData imageData = fileData.get();
        String safeName = imageData.getName() == null ? "file" : imageData.getName().replace("\"", "");

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(imageData.getType()))
                .contentLength(imageData.getSize())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + safeName + "\"")
                .body(imageData.getImageData());
    }

    @PostMapping("/delete/{id}")
    public String deleteSingle(@PathVariable Long id, Model model) {
        service.deleteById(id);
        model.addAttribute("message", "File deleted successfully!");
        model.addAttribute("files", service.getAllFiles());
        return "index";
    }

    @PostMapping("/deleteSelected")
    public String deleteSelected(@RequestParam(name = "selectedIds", required = false) List<Long> selectedIds,
                                 Model model) {
        if (selectedIds == null || selectedIds.isEmpty()) {
            model.addAttribute("message", "No files selected.");
        } else {
            service.deleteAllByIds(selectedIds);
            model.addAttribute("message", "Deleted " + selectedIds.size() + " file(s).");
        }
        model.addAttribute("files", service.getAllFiles());
        return "index";
    }

    @PostMapping(value = "/chat", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ChatResponse chat(@RequestBody ChatRequest req) {
        String answer = geminiChatService.answerWithSelectedFiles(req.question(), req.selectedIds());
        return new ChatResponse(answer);
    }

    public record ChatRequest(String question, List<Long> selectedIds) { }
    public record ChatResponse(String answer) { }
}