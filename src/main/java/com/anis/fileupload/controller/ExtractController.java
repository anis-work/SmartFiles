package com.anis.fileupload.controller;

import com.anis.fileupload.service.ExtractService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Controller
public class ExtractController {

    private final ExtractService extractService;



    public ExtractController(ExtractService extractService) {
        this.extractService = extractService;
    }

    @GetMapping(value = "/extract")
    public String extractPage() {
        return "extract";
    }

    @PostMapping(value = "/extract/upload")
    public String upload(@RequestParam("file") MultipartFile file,
                         @RequestParam(name = "savePhysical", defaultValue = "false") boolean savePhysical,
                         Model model) {
        try {
            ExtractService.ExtractResult r = extractService.processUpload(file, savePhysical);
            model.addAttribute("message",
                    "Processed successfully. Inserted rows: " + r.insertedRows() + ". Columns: " + r.headers());
        } catch (Exception e) {
            model.addAttribute("message", "Processing failed: " + e.getMessage());
        }
        return "extract";
    }
}