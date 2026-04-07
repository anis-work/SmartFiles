package com.anis.fileupload.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;

public interface ExtractService {

    ExtractResult processUpload(MultipartFile file, boolean savePhysical) throws IOException;

    // Define other methods from the original ExtractService class here
}

class ExtractServiceImpl implements ExtractService {

    private final JdbcTemplate jdbc;
    private final Path uploadDir;
    private final ObjectMapper mapper = new ObjectMapper();

    // Single target table with dynamic columns
    private static final String TABLE = "extracted_data";

    ExtractServiceImpl(JdbcTemplate jdbc, String uploadDir) {
        this.jdbc = jdbc;
        this.uploadDir = Paths.get(uploadDir);
    }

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
            // also allow by content type if needed
            throw new IllegalArgumentException("Unsupported file type. Upload CSV, JSON, or XLSX.");
        }
    }

    private void ensureBaseTable() {
        // Minimal base table. Dynamic columns will be added as needed.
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

    private ExtractResult importJson(String sourceName, String savedPath, byte[] bytes) throws IOException {
        JsonNode root = mapper.readTree(bytes);

        List<Map<String, String>> rows = new ArrayList<>();
        Set<String> headersSet = new LinkedHashSet<>();

        if (root.isArray()) {
            for (JsonNode n : root) {
                if (!n.isObject()) continue;
                Map<String, String> row = jsonObjectToRow(n, headersSet);
                rows.add(row);
            }
        } else if (root.isObject()) {
            rows.add(jsonObjectToRow(root, headersSet));
        } else {
            throw new IllegalArgumentException("JSON must be an object or array of objects.");
        }

        List<String> headers = new ArrayList<>(headersSet);
        ensureColumns(headers);

        int inserted = 0;
        for (Map<String, String> row : rows) {
            insertRow(sourceName, savedPath, row);
            inserted++;
        }
        return new ExtractResult(inserted, headers);
    }

    private Map<String, String> jsonObjectToRow(JsonNode obj, Set<String> headersSet) {
        Map<String, String> row = new LinkedHashMap<>();
        obj.fieldNames().forEachRemaining(k -> {
            headersSet.add(k);
            JsonNode v = obj.get(k);
            row.put(k, v == null || v.isNull() ? null : v.asText());
        });
        return row;
    }

    private ExtractResult importXlsx(String sourceName, String savedPath, InputStream in) throws IOException {
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getNumberOfSheets() > 0 ? wb.getSheetAt(0) : null;
            if (sheet == null) throw new IllegalArgumentException("XLSX has no sheets.");

            Iterator<Row> it = sheet.rowIterator();
            if (!it.hasNext()) throw new IllegalArgumentException("XLSX is empty.");

            Row headerRow = it.next();
            List<String> headers = new ArrayList<>();
            for (Cell c : headerRow) {
                String h = getCellString(c);
                if (h != null && !h.isBlank()) headers.add(h.trim());
            }
            if (headers.isEmpty()) throw new IllegalArgumentException("No headers found in first row.");

            ensureColumns(headers);

            int inserted = 0;
            while (it.hasNext()) {
                Row r = it.next();
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 0; i < headers.size(); i++) {
                    Cell c = r.getCell(i, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                    row.put(headers.get(i), c == null ? null : getCellString(c));
                }
                insertRow(sourceName, savedPath, row);
                inserted++;
            }
            return new ExtractResult(inserted, headers);
        }

//        catch (Exception e) {
//            if (e instanceof IOException) throw (IOException) e;
//            throw new IllegalArgumentException("Failed to read XLSX: " + e.getMessage(), e);
//        }

        catch (IOException exception)
        {
            throw new IOException("Failed to read XLSX: " + exception.getMessage(), exception);
        }
    }

    private String getCellString(Cell c) {
        return switch (c.getCellType()) {
            case STRING -> c.getStringCellValue();
            case BOOLEAN -> String.valueOf(c.getBooleanCellValue());
            case NUMERIC -> DateUtil.isCellDateFormatted(c)
                    ? String.valueOf(c.getLocalDateTimeCellValue())
                    : String.valueOf(c.getNumericCellValue());
            case FORMULA -> c.getCellFormula();
            case BLANK, _NONE, ERROR -> null;
        };
    }

    private void ensureColumns(List<String> headers) {
        for (String h : headers) {
            String col = sanitizeColumn(h);
            if (!columnExists(TABLE, col)) {
                jdbc.execute("ALTER TABLE " + TABLE + " ADD COLUMN " + col + " TEXT NULL");
            }
        }
    }

    private boolean columnExists(String table, String column) {
        Integer cnt = jdbc.queryForObject("""
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
            """, Integer.class, table, column);
        return cnt != null && cnt > 0;
    }

    private void insertRow(String sourceName, String savedPath, Map<String, String> row) {
        // build insert with dynamic columns
        List<String> cols = new ArrayList<>();
        List<Object> vals = new ArrayList<>();

        cols.add("source_file"); vals.add(sourceName);
        cols.add("saved_path");  vals.add(savedPath);
        cols.add("created_at");  vals.add(java.sql.Timestamp.valueOf(LocalDateTime.now()));

        for (Map.Entry<String, String> e : row.entrySet()) {
            String col = sanitizeColumn(e.getKey());
            cols.add(col);
            vals.add(e.getValue());
        }

        String placeholders = String.join(",", Collections.nCopies(cols.size(), "?"));
        String sql = "INSERT INTO " + TABLE + " (" + String.join(",", cols) + ") VALUES (" + placeholders + ")";
        jdbc.update(sql, vals.toArray());
    }

    private String sanitizeColumn(String raw) {
        if (raw == null) return "col_null";
        String c = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        if (c.isBlank()) c = "col_blank";
        if (Character.isDigit(c.charAt(0))) c = "c_" + c;
        // avoid reserved-ish base columns
        if (Set.of("id", "source_file", "saved_path", "created_at").contains(c)) c = "f_" + c;
        return c;
    }

    public record ExtractResult(int insertedRows, List<String> headers) { }
}