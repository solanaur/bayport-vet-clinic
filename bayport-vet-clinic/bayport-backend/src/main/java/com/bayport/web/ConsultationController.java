package com.bayport.web;

import com.bayport.dto.ConsultationCreateRequest;
import com.bayport.dto.ConsultationFollowUpRequest;
import com.bayport.dto.ConsultationSaveResponse;
import com.bayport.entity.Consultation;
import com.bayport.security.RecordAccessService;
import com.bayport.service.AuditLogService;
import com.bayport.service.ConsultationService;
import com.bayport.service.DataAccessLogService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/consultations")
public class ConsultationController {

    private final ConsultationService consultationService;
    private final RecordAccessService recordAccessService;
    private final AuditLogService auditLogService;
    private final DataAccessLogService dataAccessLogService;

    public ConsultationController(ConsultationService consultationService,
                                  RecordAccessService recordAccessService,
                                  AuditLogService auditLogService,
                                  DataAccessLogService dataAccessLogService) {
        this.consultationService = consultationService;
        this.recordAccessService = recordAccessService;
        this.auditLogService = auditLogService;
        this.dataAccessLogService = dataAccessLogService;
    }

    /** Front desk books appointments only — create/update is vet or admin. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN')")
    public ConsultationSaveResponse create(@RequestBody ConsultationCreateRequest request) {
        if (request == null || request.getPetId() == null) {
            throw new IllegalArgumentException("petId is required");
        }
        recordAccessService.requirePetAccess(request.getPetId());
        return consultationService.saveConsultation(request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN')")
    public Consultation get(@PathVariable("id") long id) {
        Consultation consultation = consultationService.getConsultation(id);
        recordAccessService.requirePetAccess(consultation.getPetId());
        return consultation;
    }

    @PutMapping("/{id}/follow-up")
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN')")
    public Consultation updateFollowUp(@PathVariable("id") long id,
                                       @RequestBody ConsultationFollowUpRequest request) {
        Consultation existing = consultationService.getConsultation(id);
        recordAccessService.requirePetAccess(existing.getPetId());
        return consultationService.updateFollowUp(id, request);
    }

    @GetMapping(value = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN')")
    public ResponseEntity<byte[]> downloadCaseSummaryPdf(@PathVariable("id") long id) {
        Consultation consultation = consultationService.getConsultation(id);
        recordAccessService.requirePetAccess(consultation.getPetId());
        byte[] pdf = consultationService.buildCaseSummaryPdf(id);
        String datePart = consultation.getConsultDate() != null
                ? consultation.getConsultDate().toString()
                : "consult";
        String details = "Downloaded case summary PDF for consultation " + id
                + " (pet " + consultation.getPetId() + ", " + datePart + ")";
        auditLogService.log("DOWNLOAD_CASE_SUMMARY", "Consultation", String.valueOf(id), details);
        dataAccessLogService.logOperation("Consultation", String.valueOf(id), "DOWNLOAD", details);
        String filename = "Case_Summary_" + id + "_" + datePart + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(pdf);
    }
}
