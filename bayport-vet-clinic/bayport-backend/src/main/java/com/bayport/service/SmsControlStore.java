package com.bayport.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Persists the admin SMS outbound kill-switch so a pause survives restarts
 * without rewriting {@code sms.env} credentials.
 */
@Component
public class SmsControlStore {

    private static final Logger log = LoggerFactory.getLogger(SmsControlStore.class);

    private final Path controlFile;
    private final ObjectMapper objectMapper;
    private final AtomicBoolean outboundEnabled = new AtomicBoolean(true);

    public SmsControlStore(
            @Value("${bayport.sms.control-file:data/sms-control.json}") String controlFile,
            ObjectMapper objectMapper) {
        this.controlFile = Path.of(controlFile == null || controlFile.isBlank()
                ? "data/sms-control.json"
                : controlFile.trim());
        this.objectMapper = objectMapper;
        load();
    }

    public boolean isOutboundEnabled() {
        return outboundEnabled.get();
    }

    public synchronized void setOutboundEnabled(boolean enabled) {
        outboundEnabled.set(enabled);
        save();
    }

    public Path controlFile() {
        return controlFile;
    }

    private void load() {
        try {
            if (!Files.isRegularFile(controlFile)) {
                return;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> raw = objectMapper.readValue(controlFile.toFile(), Map.class);
            Object value = raw.get("outboundEnabled");
            if (value instanceof Boolean b) {
                outboundEnabled.set(b);
            } else if (value != null) {
                outboundEnabled.set(Boolean.parseBoolean(String.valueOf(value)));
            }
        } catch (Exception ex) {
            log.warn("Could not load SMS control file {}: {}", controlFile, ex.getMessage());
        }
    }

    private void save() {
        try {
            Path parent = controlFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("outboundEnabled", outboundEnabled.get());
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(controlFile.toFile(), body);
        } catch (Exception ex) {
            log.warn("Could not save SMS control file {}: {}", controlFile, ex.getMessage());
        }
    }
}
