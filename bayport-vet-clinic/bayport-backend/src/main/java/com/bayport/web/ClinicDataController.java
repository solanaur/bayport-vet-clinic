package com.bayport.web;

import com.bayport.service.AuditLogService;
import com.bayport.service.ClinicBackupService;
import com.bayport.service.ClinicDataService;
import com.bayport.service.DataAccessLogService;
import com.bayport.service.SystemHealthService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class ClinicDataController {

    private final ClinicDataService clinicDataService;
    private final ClinicBackupService clinicBackupService;
    private final AuditLogService auditLogService;
    private final DataAccessLogService dataAccessLogService;
    private final SystemHealthService systemHealthService;

    public ClinicDataController(ClinicDataService clinicDataService,
                                ClinicBackupService clinicBackupService,
                                AuditLogService auditLogService,
                                DataAccessLogService dataAccessLogService,
                                SystemHealthService systemHealthService) {
        this.clinicDataService = clinicDataService;
        this.clinicBackupService = clinicBackupService;
        this.auditLogService = auditLogService;
        this.dataAccessLogService = dataAccessLogService;
        this.systemHealthService = systemHealthService;
    }

    @GetMapping("/dashboard/alerts")
    public Map<String, Object> alerts() {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.putAll(clinicDataService.alerts());
        body.put("backup", clinicBackupService.status());
        return body;
    }

    @GetMapping("/admin/health")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> adminHealth() {
        return systemHealthService.snapshot();
    }

    @GetMapping(value = "/records/export/{kind}/csv", produces = "text/csv")
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST')")
    public ResponseEntity<String> exportCsv(@PathVariable String kind) {
        String details = "Downloaded CSV export: " + kind;
        auditLogService.log("EXPORT", "Record", kind, details);
        dataAccessLogService.logOperation("Record", kind, "EXPORT", details);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + kind + ".csv\"")
                .body(clinicDataService.exportCsv(kind));
    }

    @GetMapping(value = "/records/export/{kind}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST')")
    public ResponseEntity<byte[]> exportPdf(@PathVariable String kind) {
        String details = "Downloaded PDF export: " + kind;
        auditLogService.log("EXPORT", "Record", kind, details);
        dataAccessLogService.logOperation("Record", kind, "EXPORT", details);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + kind + ".pdf\"")
                .body(clinicDataService.exportPdf(kind));
    }
}
