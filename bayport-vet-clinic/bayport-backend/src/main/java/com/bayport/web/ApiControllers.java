package com.bayport.web;

import com.bayport.dto.AppointmentRequest;
import com.bayport.dto.ReportSummary;
import com.bayport.entity.*;
import com.bayport.exception.ResourceNotFoundException;
import com.bayport.service.PdfService;
import com.bayport.service.BayportService;
import com.bayport.service.InventoryService;
import com.bayport.service.PosService;
import com.bayport.service.ReportService;
import com.bayport.storage.FileStorageService;
import com.bayport.security.RecordAccessService;
import com.bayport.security.SecurityUtils;
import com.bayport.service.AuditLogService;
import com.bayport.service.DataAccessLogService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ApiControllers {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ApiControllers.class);

    private final BayportService bayportService;
    private final ReportService reportService;
    private final PdfService pdfService;
    private final String uploadDir;
    private final FileStorageService fileStorageService;
    private final com.bayport.repository.UserRepository userRepository;
    private final PosService posService;
    private final InventoryService inventoryService;
    private final RecordAccessService recordAccessService;
    private final AuditLogService auditLogService;
    private final DataAccessLogService dataAccessLogService;

    public ApiControllers(
            BayportService bayportService,
            ReportService reportService,
            PdfService pdfService,
            @Value("${bayport.upload-dir:uploads}") String uploadDir,
            com.bayport.repository.UserRepository userRepository,
            PosService posService,
            InventoryService inventoryService,
            FileStorageService fileStorageService,
            RecordAccessService recordAccessService,
            AuditLogService auditLogService,
            DataAccessLogService dataAccessLogService
    ) {
        this.bayportService = bayportService;
        this.reportService = reportService;
        this.pdfService = pdfService;
        this.uploadDir = (uploadDir == null || uploadDir.isBlank()) ? "uploads" : uploadDir;
        this.userRepository = userRepository;
        this.posService = posService;
        this.inventoryService = inventoryService;
        this.fileStorageService = fileStorageService;
        this.recordAccessService = recordAccessService;
        this.auditLogService = auditLogService;
        this.dataAccessLogService = dataAccessLogService;
    }

    private void logDownload(String action, String entityName, String entityId, String details) {
        auditLogService.log(action, entityName, entityId, details);
        dataAccessLogService.logOperation(entityName, entityId, "DOWNLOAD", details);
    }

    private ResponseEntity<Map<String, Object>> adminReportsDenied(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access Denied", "message", "Authentication required"));
        }
        if (!SecurityUtils.isAdministrator(auth, userRepository)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access Denied", "message", "Only administrators can access reports"));
        }
        return null;
    }

    private LocalDate[] resolveReportRange(String period, String from, String to) {
        LocalDate today = LocalDate.now();
        LocalDate start;
        LocalDate end;
        switch (period) {
            case "day" -> { start = today; end = today; }
            case "week" -> { start = today.minusDays(6); end = today; }
            case "month" -> { start = today.withDayOfMonth(1); end = today; }
            case "custom" -> {
                start = LocalDate.parse(Objects.requireNonNull(from, "from is required for custom period"));
                end = LocalDate.parse(Objects.requireNonNull(to, "to is required for custom period"));
            }
            default -> { start = today; end = today; }
        }
        return new LocalDate[] { start, end };
    }

    /* --------- Pets --------- */
    @GetMapping("/pets")
    public ResponseEntity<List<Pet>> listPets(){
        return ResponseEntity.ok(recordAccessService.filterPets(bayportService.getAllPets()));
    }

    /**
     * Recent POS sales (same contract as {@code SalesController}); exposed here so the route is
     * registered with the primary {@code /api} controller (avoids static-resource 404 in some deployments).
     */
    @GetMapping({"/sales/pos-recent", "/sales/pos/history"})
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST','VET','STAFF')")
    public ResponseEntity<List<Map<String, Object>>> salesPosRecent(
            @RequestParam(name = "limit", defaultValue = "40") int limit) {
        return ResponseEntity.ok(posService.recentPosSales(limit));
    }

    @GetMapping("/pets/{id}")
    public ResponseEntity<Pet> getPet(@PathVariable("id") long id) {
        try {
            recordAccessService.requirePetAccess(id);
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.FORBIDDEN) {
                auditLogService.log("UNAUTHORIZED_RECORD_ACCESS_ATTEMPT", "Pet", String.valueOf(id),
                        "Denied pet access", null);
            }
            throw ex;
        }
        return bayportService.getPetById(id).map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping(value = "/pets/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadPetProfilePdf(@PathVariable("id") long id) {
        recordAccessService.requirePetAccess(id);
        return bayportService.getPetById(id)
                .map(pet -> {
                    byte[] pdf = pdfService.buildPetProfilePdf(pet);
                    logDownload("DOWNLOAD_PET_PROFILE", "Pet", String.valueOf(id),
                            "Downloaded pet profile PDF for " + pet.getName());
                    return ResponseEntity.ok()
                            .header(HttpHeaders.CONTENT_DISPOSITION,
                                    "attachment; filename=Pet_Profile_" + pet.getName().replaceAll("[^a-zA-Z0-9]", "_") + "_" + id + ".pdf")
                            .body(pdf);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping(value = "/pets/pdf/all", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadAllPetsPdf() {
        List<Pet> pets = recordAccessService.filterPets(bayportService.getAllPetsWithDetails());
        if (pets.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        byte[] pdf = pdfService.buildAllPetsPdf(pets);
        logDownload("DOWNLOAD_ALL_PETS", "Pet", "all",
                "Downloaded all-pets PDF (" + pets.size() + " pets)");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=All_Pets_Report_" + LocalDate.now() + ".pdf")
                .body(pdf);
    }

    @PostMapping("/pets")
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST','VET','STAFF')")
    public Pet createPet(@RequestBody Pet p){
        if (p.getProcedures() == null) p.setProcedures(new ArrayList<>());
        // Only admins/front office may set veterinarian assignment; vets cannot self-assign arbitrary IDs from client
        var me = recordAccessService.requireCurrentUser();
        if (recordAccessService.isVeterinarian(me) && !recordAccessService.isAdmin(me) && !recordAccessService.isFrontOffice(me)) {
            p.setAssignedVeterinarianId(me.getId());
        } else if (p.getAssignedVeterinarianId() != null) {
            userRepository.findById(p.getAssignedVeterinarianId()).ifPresent(u -> {
                if (!recordAccessService.isVeterinarian(u)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assigned user must be a veterinarian");
                }
            });
        }
        Pet saved = bayportService.savePet(p);
        auditLogService.log("PET_CREATED", "Pet", String.valueOf(saved.getId()), "Pet created", null);
        return saved;
    }

    @PutMapping("/pets/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST','VET','STAFF')")
    public ResponseEntity<?> updatePet(@PathVariable("id") long id,
                                       @RequestBody Pet pet) {
        recordAccessService.requirePetAccess(id);
        if (bayportService.getPetById(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        var me = recordAccessService.requireCurrentUser();
        if (recordAccessService.isVeterinarian(me) && !recordAccessService.isAdmin(me) && !recordAccessService.isFrontOffice(me)) {
            // Vets cannot reassign pets away from themselves via mass assignment
            Pet existing = bayportService.getPetById(id).orElseThrow();
            pet.setAssignedVeterinarianId(existing.getAssignedVeterinarianId());
        }
        Pet updated = bayportService.updatePet(id, pet);
        auditLogService.log("PET_UPDATED", "Pet", String.valueOf(id), "Pet updated", null);
        return ResponseEntity.ok(updated);
    }

    @GetMapping("/pets/{id}/changes")
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST','VET','STAFF')")
    public ResponseEntity<?> getPetChanges(@PathVariable("id") long id) {
        recordAccessService.requirePetAccess(id);
        if (bayportService.getPetById(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(bayportService.getPetChangeHistory(id));
    }


    @DeleteMapping("/pets/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST')")
    public ResponseEntity<Void> deletePet(@PathVariable long id){
        if (bayportService.getPetById(id).isEmpty()) return ResponseEntity.notFound().build();
        bayportService.softDeletePet(id);
        auditLogService.log("PET_DELETED", "Pet", String.valueOf(id), "Pet soft-deleted", null);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/pets/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String,String>> uploadPhoto(@PathVariable long id,
                      @RequestPart("file") MultipartFile file) throws IOException {
        recordAccessService.requirePetAccess(id);
        Pet pet = bayportService.getPetById(id).orElse(null);
        if (pet == null) return ResponseEntity.notFound().build();
        String photoUrl = fileStorageService.store(file);
        pet.setPhoto(photoUrl);
        bayportService.updatePet(id, pet);
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "photo";
        String details = "Uploaded pet photo \"" + fileName + "\" for pet " + id;
        auditLogService.log("UPLOAD_PET_PHOTO", "Pet", String.valueOf(id), details);
        dataAccessLogService.logOperation("Pet", String.valueOf(id), "UPLOAD", details);
        return ResponseEntity.ok(Map.of("url", pet.getPhoto()));
    }

    @PostMapping(value = "/inventory/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST')")
    public ResponseEntity<Map<String, String>> uploadInventoryPhoto(@PathVariable long id,
                                                                    @RequestPart("file") MultipartFile file) throws IOException {
        InventoryItem item = inventoryService.get(id);
        if (com.bayport.service.InventoryRules.isService(item)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Photos are not used for service items"));
        }
        String photoUrl = fileStorageService.store(file);
        item.setPhoto(photoUrl);
        inventoryService.update(id, item);
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "photo";
        String details = "Uploaded inventory photo \"" + fileName + "\" for item " + id;
        auditLogService.log("UPLOAD_INVENTORY_PHOTO", "Inventory", String.valueOf(id), details);
        dataAccessLogService.logOperation("Inventory", String.valueOf(id), "UPLOAD", details);
        return ResponseEntity.ok(Map.of("url", photoUrl));
    }

    @PostMapping("/pets/{id}/procedures")
    public ResponseEntity<Pet> addProcedure(@PathVariable long id, @RequestBody Procedure proc){
        try {
            recordAccessService.requirePetAccess(id);
            Pet pet = bayportService.addProcedureToPet(id, proc);
            return ResponseEntity.ok(pet);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PutMapping("/pets/{petId}/procedures/{procedureId}")
    public ResponseEntity<Procedure> updateProcedure(@PathVariable long petId,
                                                     @PathVariable long procedureId,
                                                     @RequestBody Procedure body) {
        try {
            recordAccessService.requirePetAccess(petId);
            Procedure updated = bayportService.updateProcedure(petId, procedureId, body);
            return ResponseEntity.ok(updated);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @DeleteMapping("/pets/{petId}/procedures/{procedureId}")
    public ResponseEntity<Void> deleteProcedure(@PathVariable long petId,
                                                @PathVariable long procedureId) {
        try {
            recordAccessService.requirePetAccess(petId);
            bayportService.deleteProcedure(petId, procedureId);
            return ResponseEntity.noContent().build();
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /* --------- Appointments --------- */
    @GetMapping("/appointments")
    public ResponseEntity<List<Appointment>> listAppointments(
            @RequestParam(name = "vet", required = false) String vet,
            @RequestParam(name = "unassigned", required = false) Boolean unassigned,
            @RequestParam(name = "currentUser", required = false) String currentUser,
            @RequestParam(name = "date", required = false) String date) {

        // Ignore client-supplied currentUser; scope from SecurityContext
        String authUser = recordAccessService.requireCurrentUser().getUsername();

        if (date != null && !date.isBlank()) {
            try {
                LocalDate appointmentDate = LocalDate.parse(date);
                List<Appointment> appointmentsByDate = recordAccessService.filterAppointments(
                        bayportService.getAppointmentsByDate(appointmentDate));
                return ResponseEntity.ok(appointmentsByDate);
            } catch (Exception e) {
                return ResponseEntity.badRequest().build();
            }
        }

        List<Appointment> all = recordAccessService.filterAppointments(
                bayportService.getAllAppointmentsForUser(authUser));

        if (vet != null && !vet.isBlank()) {
            all = all.stream().filter(a -> vet.equalsIgnoreCase(Objects.toString(a.getVet(), ""))).toList();
        }
        if (Boolean.TRUE.equals(unassigned)) {
            all = all.stream().filter(a -> a.getVet()==null || a.getVet().isBlank()).toList();
        }
        return ResponseEntity.ok(all);
    }

    @GetMapping("/appointments/vets")
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST','VET','VETERINARIAN','STAFF')")
    public List<Map<String, String>> listAppointmentVets() {
        return bayportService.listAssignableVeterinarians();
    }

    @GetMapping("/appointments/{id}")
    public ResponseEntity<Appointment> getAppointment(@PathVariable long id) {
        return bayportService.getAppointmentById(id)
                .map(a -> {
                    recordAccessService.requireAppointmentAccess(a);
                    return ResponseEntity.ok(a);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/appointments")
    public ResponseEntity<?> createAppt(@RequestBody AppointmentRequest request) {
        try {
            Appointment created = bayportService.createAppointment(request);
            return ResponseEntity.ok(created);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500)
                    .body(Map.of("error", "Failed to create appointment: " + e.getMessage()));
        }
    }

    @PostMapping("/appointments/{id}/approve")
    public ResponseEntity<?> approve(@PathVariable("id") long id) {
        try {
            bayportService.getAppointmentById(id).ifPresent(recordAccessService::requireAppointmentAccess);
            Appointment appointment = bayportService.approveAppointment(id);
            return ResponseEntity.ok(appointment);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/appointments/{id}/done")
    public ResponseEntity<Appointment> done(@PathVariable("id") long id) {
        try {
            bayportService.getAppointmentById(id).ifPresent(recordAccessService::requireAppointmentAccess);
            Appointment appointment = bayportService.markAppointmentDone(id);
            return ResponseEntity.ok(appointment);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/appointments/{id}/cancel")
    public ResponseEntity<?> cancelAppt(@PathVariable("id") long id) {
        try {
            bayportService.getAppointmentById(id).ifPresent(recordAccessService::requireAppointmentAccess);
            Appointment appointment = bayportService.cancelAppointment(id);
            return ResponseEntity.ok(appointment);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (ResourceNotFoundException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/appointments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST')")
    public ResponseEntity<Void> deleteAppt(@PathVariable("id") long id) {
        if (bayportService.getAppointmentById(id).isEmpty()) return ResponseEntity.notFound().build();
        bayportService.deleteAppointment(id);
        return ResponseEntity.noContent().build();
    }

    /* --------- Prescriptions --------- */
    @GetMapping("/prescriptions")
    public ResponseEntity<List<Prescription>> listRx(){
        return ResponseEntity.ok(recordAccessService.filterPrescriptions(bayportService.getAllPrescriptions()));
    }

    @GetMapping("/prescriptions/{id}")
    public ResponseEntity<Prescription> getRx(@PathVariable long id) {
        return bayportService.getPrescriptionById(id)
                .map(rx -> {
                    recordAccessService.requirePrescriptionAccess(rx);
                    return ResponseEntity.ok(rx);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/prescriptions")
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN')")
    public Prescription createRx(@RequestBody Prescription r){
        if (r.getPetId() != null) {
            recordAccessService.requirePetAccess(r.getPetId());
        }
        Prescription saved = bayportService.savePrescription(r);
        auditLogService.log("PRESCRIPTION_CREATED", "Prescription", String.valueOf(saved.getId()), "Rx created", null);
        return saved;
    }

    @PutMapping("/prescriptions/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST')")
    public ResponseEntity<Prescription> updateRx(@PathVariable long id, @RequestBody Prescription body) {
        Optional<Prescription> existing = bayportService.getPrescriptionById(id);
        if (existing.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        recordAccessService.requirePrescriptionAccess(existing.get());
        Prescription updated = bayportService.updatePrescription(id, body);
        auditLogService.log("PRESCRIPTION_UPDATED", "Prescription", String.valueOf(id), "Rx updated", null);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/prescriptions/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN')")
    public ResponseEntity<Void> deleteRx(@PathVariable long id) {
        Optional<Prescription> existing = bayportService.getPrescriptionById(id);
        if (existing.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        recordAccessService.requirePrescriptionAccess(existing.get());
        bayportService.deletePrescription(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/prescriptions/{id}/dispense")
    @PreAuthorize("hasAnyRole('ADMIN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST')")
    public ResponseEntity<Prescription> dispense(@PathVariable long id){
        try {
            Prescription prescription = bayportService.dispensePrescription(id);
            return ResponseEntity.ok(prescription);
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PatchMapping("/prescriptions/{id}/archive")
    @PreAuthorize("hasAnyRole('ADMIN','VET','VETERINARIAN','FRONT_OFFICE','RECEPTIONIST','PHARMACIST')")
    public ResponseEntity<Prescription> archive(@PathVariable long id,
                                                @RequestParam(defaultValue = "true") boolean archived) {
        try {
            bayportService.getPrescriptionById(id).ifPresent(recordAccessService::requirePrescriptionAccess);
            return ResponseEntity.ok(bayportService.archivePrescription(id, archived));
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }


    /* --------- Reports & Ops --------- */
    @GetMapping("/ops/log")
    @PreAuthorize("hasRole('ADMIN')")
    public List<OperationLog> opsLog(
            @RequestParam String from,
            @RequestParam String to
    ){
        LocalDate f = LocalDate.parse(from);
        LocalDate t = LocalDate.parse(to);
        return bayportService.getOperationLogsBetween(f, t);
    }

    /**
     * Recent POS sales for the front-desk screen. Uses the same URL prefix as {@code /reports/summary}
     * so it resolves reliably (avoids static-resource 404 on {@code /sales/pos-recent} in some deployments).
     * Intentionally not restricted to admin — same audience as checkout.
     */
    @GetMapping("/reports/pos-sales-recent")
    public ResponseEntity<List<Map<String, Object>>> reportsPosSalesRecent(
            @RequestParam(name = "limit", defaultValue = "40") int limit) {
        return ResponseEntity.ok(posService.recentPosSales(limit));
    }

    @GetMapping("/reports/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> summary(
            @RequestParam(name = "period", defaultValue = "day") String period,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to
    ){
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        ResponseEntity<Map<String, Object>> denied = adminReportsDenied(auth);
        if (denied != null) {
            return denied;
        }

        try {
            LocalDate[] range = resolveReportRange(period, from, to);
            return ResponseEntity.ok(reportService.summarize(range[0], range[1], period));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Unable to generate summary", "details", e.getMessage()));
        }
    }

    /* --------- Health / Status --------- */
    /**
     * Public liveness for cold-start polling. Ops detail lives on {@code GET /api/admin/health}.
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> body = new HashMap<>();
        body.put("status", "UP");
        body.put("timestamp", java.time.Instant.now().toString());
        try {
            bayportService.countActivePets();
            body.put("databaseConnected", true);
        } catch (Exception dbEx) {
            body.put("databaseConnected", false);
        }
        return ResponseEntity.ok(body);
    }

    @GetMapping("/pets/search")
    public ResponseEntity<List<Pet>> searchPets(
            @RequestParam(name = "name", required = false) String name,
            @RequestParam(name = "q", required = false) String q) {
        String query = (q != null && !q.isBlank()) ? q : name;
        return ResponseEntity.ok(bayportService.searchPets(query));
    }

    @GetMapping(value = "/prescriptions/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadPrescriptionPdf(@PathVariable long id,
                                                          @RequestParam(name = "group", required = false) String groupKey) {
        return bayportService.getPrescriptionById(id)
                .map(firstPrescription -> {
                    List<Prescription> prescriptions = enrichPrescriptionsForPdf(resolvePrescriptionGroup(firstPrescription, groupKey));
                    byte[] pdf = pdfService.buildPrescriptionPdf(prescriptions);
                    bayportService.markPrescriptionGroupPrinted(id, groupKey);
                    String petLabel = firstPrescription.getPet() != null ? firstPrescription.getPet() : "pet";
                    logDownload("DOWNLOAD_PRESCRIPTION", "Prescription", String.valueOf(id),
                            "Downloaded prescription PDF for " + petLabel
                                    + (firstPrescription.getDate() != null ? " (" + firstPrescription.getDate() + ")" : ""));
                    return ResponseEntity.ok()
                            .header(HttpHeaders.CONTENT_DISPOSITION,
                                    "attachment; filename=Prescription_" + firstPrescription.getPet() + "_" + firstPrescription.getDate() + ".pdf")
                            .body(pdf);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    private List<Prescription> enrichPrescriptionsForPdf(List<Prescription> prescriptions) {
        for (Prescription rx : prescriptions) {
            if (rx.getPetId() != null) {
                bayportService.getPetById(rx.getPetId()).ifPresent(pet -> {
                    rx.setPetEntity(pet);
                    if (rx.getOwner() == null || rx.getOwner().isBlank()) {
                        rx.setOwner(pet.getOwner());
                    }
                    if (rx.getPet() == null || rx.getPet().isBlank()) {
                        rx.setPet(pet.getName());
                    }
                });
            }
            if ((rx.getPrescriberLicenseNo() == null || rx.getPrescriberLicenseNo().isBlank())
                    && rx.getPrescriber() != null && !rx.getPrescriber().isBlank()) {
                String license = bayportService.lookupPrescriberLicenseNo(rx.getPrescriber());
                if (license != null && !license.isBlank()) {
                    rx.setPrescriberLicenseNo(license);
                }
            }
        }
        return prescriptions;
    }

    private List<Prescription> resolvePrescriptionGroup(Prescription firstPrescription, String groupKey) {
        if (groupKey != null && !groupKey.isBlank()) {
            String[] parts = groupKey.split("_", 3);
            if (parts.length >= 3) {
                Long petId = Long.parseLong(parts[0]);
                String date = parts[1];
                String prescriber = parts[2];
                List<Prescription> grouped = bayportService.getAllPrescriptions().stream()
                        .filter(p -> p.getPetId() != null && p.getPetId().equals(petId))
                        .filter(p -> p.getDate() != null && p.getDate().toString().equals(date))
                        .filter(p -> prescriber.equals(p.getPrescriber()))
                        .collect(java.util.stream.Collectors.toList());
                if (!grouped.isEmpty()) {
                    return grouped;
                }
            }
        }
        List<Prescription> grouped = bayportService.getAllPrescriptions().stream()
                .filter(p -> p.getPetId() != null && p.getPetId().equals(firstPrescription.getPetId()))
                .filter(p -> p.getDate() != null && firstPrescription.getDate() != null &&
                        p.getDate().equals(firstPrescription.getDate()))
                .filter(p -> firstPrescription.getPrescriber() != null &&
                        firstPrescription.getPrescriber().equals(p.getPrescriber()))
                .collect(java.util.stream.Collectors.toList());
        return grouped.isEmpty() ? java.util.Collections.singletonList(firstPrescription) : grouped;
    }

    @GetMapping(value = "/reports/summary/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> downloadReportPdf(
            @RequestParam(name = "period", defaultValue = "day") String period,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "preparedBy", required = false) String preparedBy
    ) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!SecurityUtils.isAdministrator(auth, userRepository)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(("{\"error\":\"Access Denied\",\"message\":\"Only administrators can export reports\"}")
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }

        try {
            LocalDate[] range = resolveReportRange(period, from, to);
            ReportSummary summary = reportService.summarize(range[0], range[1], period);
            byte[] pdf = pdfService.buildSummaryPdf(summary, preparedBy);

            String filename = String.format("Bayport_Summary_%s_%s.pdf",
                    range[0].toString(), range[1].toString());

            logDownload("DOWNLOAD_REPORT", "Report", period,
                    "Downloaded financial summary PDF (" + period + ") from " + range[0] + " to " + range[1]);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                    .body(pdf);
        } catch (Exception e) {
            log.error("reports/summary/pdf failed", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @DeleteMapping("/admin/reset-data")
    public ResponseEntity<Map<String, Object>> resetData(@RequestBody AdminResetRequest request) {
        auditLogService.log("SYSTEM_RESET_BLOCKED", "System", "reset", "Data wipe was refused");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "success", false,
                "message", "Wiping clinic records is disabled. Restore from a backup instead."
        ));
    }

    public record AdminResetRequest(String username, String password) {}
}
