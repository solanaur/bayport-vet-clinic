package com.bayport.web;

import com.bayport.dto.VaccinationScheduleItem;
import com.bayport.entity.PetMedicalRecord;
import com.bayport.repository.PrescriptionRepository;
import com.bayport.security.RecordAccessService;
import com.bayport.service.AuditLogService;
import com.bayport.service.DataAccessLogService;
import com.bayport.service.PdfService;
import com.bayport.service.PetMedicalRecordService;
import com.bayport.service.PetMedicalRecordService.MedicalHistoryBundle;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/pets/{petId}/medical-records")
public class PetMedicalRecordController {

    private final PetMedicalRecordService medicalRecordService;
    private final PdfService pdfService;
    private final PrescriptionRepository prescriptionRepository;
    private final RecordAccessService recordAccessService;
    private final AuditLogService auditLogService;
    private final DataAccessLogService dataAccessLogService;

    public PetMedicalRecordController(
            PetMedicalRecordService medicalRecordService,
            PdfService pdfService,
            PrescriptionRepository prescriptionRepository,
            RecordAccessService recordAccessService,
            AuditLogService auditLogService,
            DataAccessLogService dataAccessLogService) {
        this.medicalRecordService = medicalRecordService;
        this.pdfService = pdfService;
        this.prescriptionRepository = prescriptionRepository;
        this.recordAccessService = recordAccessService;
        this.auditLogService = auditLogService;
        this.dataAccessLogService = dataAccessLogService;
    }

    @GetMapping
    public List<PetMedicalRecord> list(@PathVariable Long petId) {
        recordAccessService.requirePetAccess(petId);
        return medicalRecordService.listByPet(petId);
    }

    @GetMapping("/{recordId}")
    public PetMedicalRecord get(@PathVariable Long petId, @PathVariable Long recordId) {
        recordAccessService.requirePetAccess(petId);
        return medicalRecordService.getById(petId, recordId);
    }

    @PostMapping
    public PetMedicalRecord create(@PathVariable Long petId, @RequestBody PetMedicalRecord record) {
        recordAccessService.requirePetAccess(petId);
        return medicalRecordService.create(petId, record);
    }

    @PutMapping("/{recordId}")
    public PetMedicalRecord update(
            @PathVariable Long petId,
            @PathVariable Long recordId,
            @RequestBody PetMedicalRecord record) {
        recordAccessService.requirePetAccess(petId);
        return medicalRecordService.update(petId, recordId, record);
    }

    @DeleteMapping("/{recordId}")
    public ResponseEntity<Void> delete(@PathVariable Long petId, @PathVariable Long recordId) {
        recordAccessService.requirePetAccess(petId);
        medicalRecordService.delete(petId, recordId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/{recordId}/attachment", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PetMedicalRecord uploadAttachment(
            @PathVariable Long petId,
            @PathVariable Long recordId,
            @RequestParam("file") MultipartFile file) throws Exception {
        recordAccessService.requirePetAccess(petId);
        PetMedicalRecord saved = medicalRecordService.attachFile(petId, recordId, file);
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "file";
        String details = "Uploaded medical attachment \"" + fileName + "\" for pet " + petId
                + " (record " + recordId + ")";
        auditLogService.log("UPLOAD_ATTACHMENT", "MedicalRecord", String.valueOf(recordId), details);
        dataAccessLogService.logOperation("MedicalRecord", String.valueOf(recordId), "UPLOAD", details);
        return saved;
    }
}

@RestController
@RequestMapping("/api/pets")
class PetMedicalHistoryController {

    private final PetMedicalRecordService medicalRecordService;
    private final PdfService pdfService;
    private final PrescriptionRepository prescriptionRepository;
    private final RecordAccessService recordAccessService;
    private final AuditLogService auditLogService;
    private final DataAccessLogService dataAccessLogService;

    PetMedicalHistoryController(
            PetMedicalRecordService medicalRecordService,
            PdfService pdfService,
            PrescriptionRepository prescriptionRepository,
            RecordAccessService recordAccessService,
            AuditLogService auditLogService,
            DataAccessLogService dataAccessLogService) {
        this.medicalRecordService = medicalRecordService;
        this.pdfService = pdfService;
        this.prescriptionRepository = prescriptionRepository;
        this.recordAccessService = recordAccessService;
        this.auditLogService = auditLogService;
        this.dataAccessLogService = dataAccessLogService;
    }

    @GetMapping("/{petId}/vaccination-schedule")
    public List<VaccinationScheduleItem> vaccinationSchedule(@PathVariable Long petId) {
        recordAccessService.requirePetAccess(petId);
        return medicalRecordService.getVaccinationSchedule(petId);
    }

    @GetMapping(value = "/{petId}/medical-history/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadMedicalHistoryPdf(@PathVariable Long petId) {
        recordAccessService.requirePetAccess(petId);
        MedicalHistoryBundle bundle = medicalRecordService.loadHistoryBundle(petId);
        var prescriptions = prescriptionRepository.findByPetId(petId);
        byte[] pdf = pdfService.buildMedicalHistoryPdf(
                bundle.pet(),
                bundle.records(),
                prescriptions,
                bundle.vaccinationSchedule(),
                bundle.reminders());
        String petName = bundle.pet().getName() != null ? bundle.pet().getName() : "pet";
        String details = "Downloaded medical history PDF for " + petName + " (pet " + petId + ")";
        auditLogService.log("DOWNLOAD_MEDICAL_HISTORY", "MedicalHistory", String.valueOf(petId), details);
        dataAccessLogService.logOperation("MedicalHistory", String.valueOf(petId), "DOWNLOAD", details);
        String safeName = petName.replaceAll("[^a-zA-Z0-9]", "_");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=Medical_History_" + safeName + "_" + petId + ".pdf")
                .body(pdf);
    }
}
