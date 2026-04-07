package com.anis.fileupload.service.impl;

import com.anis.fileupload.service.ExtractService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class ExtractServiceImpl implements ExtractService {

    private final JdbcTemplate jdbc;
    private final Path uploadDir;
    private final ObjectMapper mapper = new ObjectMapper();

    private static final String TABLE = "extracted_data";

    public ExtractServiceImpl(JdbcTemplate jdbc, String uploadDir) {
        this.jdbc = jdbc;
        this.uploadDir = Paths.get(uploadDir);
    }

    @Override
    public ExtractResult processUpload(MultipartFile file, boolean savePhysical) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file uploaded.");
        }

        ensureBaseTable();

        String originalName = Optional.ofNullable(file.getOriginalFilename()).orElse("upload");
        String savedPath = null;

        byte[] bytes = file.getBytes();

        if (savePhysical) {
            Files.createDirectories(uploadDir);
            String safeName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
            Path target = uploadDir.resolve(System.currentTimeMillis() + "_" + safeName);
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
            savedPath = target.toAbsolutePath().toString();
        }

        String lower = originalName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".csv")) {
            return importCsv(originalName, savedPath, new ByteArrayInputStream(bytes));
        } else if (lower.endsWith(".json")) {
            return importJson(originalName, savedPath, bytes);
        } else if (lower.endsWith(".xlsx")) {
            return importXlsx(originalName, savedPath, new ByteArrayInputStream(bytes));
        } else {
            throw new IllegalArgumentException("Unsupported file type. Upload CSV, JSON, or XLSX.");
        }
    }

    private void ensureBaseTable() {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS extracted_data (
              id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
              source_file VARCHAR(512) NULL,
              saved_path VARCHAR(1024) NULL,
              created_at DATETIME NOT NULL
            )
            """);
    }

    private ExtractResult importCsv(String sourceName, String savedPath, InputStream in) throws IOException {
        try (Reader reader = new InputStreamReader(in);
             CSVParser parser = CSVFormat.DEFAULT
                     .builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setTrim(true)
                     .build()
                     .parse(reader)) {

            Map<String, Integer> headerMap = parser.getHeaderMap();
            List<String> headers = new ArrayList<>(headerMap.keySet());
            ensureColumns(headers);

            int inserted = 0;
            for (CSVRecord r : parser) {
                Map<String, String> row = new LinkedHashMap<>();
                for (String h : headers) row.put(h, r.get(h));
                insertRow(sourceName, savedPath, row);
                inserted++;
            }
            return new ExtractResult(inserted, headers);
        }
    }

    // Other methods (importJson, importXlsx, ensureColumns, insertRow) would be implemented similarly
}