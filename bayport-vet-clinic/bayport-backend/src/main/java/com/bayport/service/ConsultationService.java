package com.bayport.service;

import com.bayport.dto.ConsultationCreateRequest;
import com.bayport.dto.ConsultationSaveResponse;
import com.bayport.dto.ConsultationServiceRequest;
import com.bayport.entity.BillingRecord;
import com.bayport.entity.Consultation;
import com.bayport.entity.Owner;
import com.bayport.entity.Pet;
import com.bayport.entity.Prescription;
import com.bayport.entity.Procedure;
import com.bayport.exception.ResourceNotFoundException;
import com.bayport.repository.ConsultationRepository;
import com.bayport.repository.OwnerRepository;
import com.bayport.repository.PetRepository;
import com.bayport.repository.PrescriptionRepository;
import com.bayport.repository.ProcedureRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class ConsultationService {

    private final ConsultationRepository consultationRepository;
    private final ProcedureRepository procedureRepository;
    private final PetRepository petRepository;
    private final OwnerRepository ownerRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final BayportService bayportService;
    private final BillingService billingService;
    private final PdfService pdfService;

    public ConsultationService(ConsultationRepository consultationRepository,
                               ProcedureRepository procedureRepository,
                               PetRepository petRepository,
                               OwnerRepository ownerRepository,
                               PrescriptionRepository prescriptionRepository,
                               BayportService bayportService,
                               BillingService billingService,
                               PdfService pdfService) {
        this.consultationRepository = consultationRepository;
        this.procedureRepository = procedureRepository;
        this.petRepository = petRepository;
        this.ownerRepository = ownerRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.bayportService = bayportService;
        this.billingService = billingService;
        this.pdfService = pdfService;
    }

    public ConsultationSaveResponse saveConsultation(ConsultationCreateRequest request) {
        if (request == null || request.getPetId() == null) {
            throw new IllegalArgumentException("petId is required");
        }
        if (request.getServices() == null || request.getServices().isEmpty()) {
            throw new IllegalArgumentException("Add at least one service for this consultation");
        }
        for (ConsultationServiceRequest service : request.getServices()) {
            if (service == null || !StringUtils.hasText(service.getName())) {
                throw new IllegalArgumentException("Each service needs a name");
            }
        }

        Pet pet = petRepository.findById(request.getPetId())
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + request.getPetId()));

        Consultation consultation = new Consultation();
        consultation.setPetId(pet.getId());
        consultation.setAppointmentId(request.getAppointmentId());
        consultation.setConsultDate(parseConsultDate(request.getDate()));
        consultation.setConsultTime(StringUtils.hasText(request.getTime()) ? request.getTime().trim() : null);
        consultation.setDiagnosis(trimToNull(request.getDiagnosis()));
        consultation.setNotes(trimToNull(request.getNotes()));
        consultation.setVet(trimToNull(request.getVet()));
        consultation.setCreatedAt(LocalDateTime.now());
        Consultation saved = consultationRepository.save(consultation);

        for (ConsultationServiceRequest service : request.getServices()) {
            Procedure procedure = new Procedure();
            procedure.setConsultationId(saved.getId());
            procedure.setPerformedAt(saved.getConsultDate());
            procedure.setName(service.getName().trim());
            procedure.setCategory(trimToNull(service.getCategory()));
            procedure.setLabType(trimToNull(service.getLabType()));
            procedure.setMedications(trimToNull(service.getMedications()));
            procedure.setNotes(sharedNotes(saved, service));
            procedure.setCost(service.getCost());
            procedure.setVet(saved.getVet());
            bayportService.addProcedureToPet(pet.getId(), procedure);
        }

        List<Procedure> procedures = procedureRepository.findByConsultationIdOrderByIdAsc(saved.getId());
        Pet billedPet = petRepository.findById(pet.getId()).orElse(pet);
        BillingRecord invoice = billingService.billConsultation(billedPet, saved, procedures);

        ConsultationSaveResponse response = new ConsultationSaveResponse();
        response.setConsultation(saved);
        response.setProcedures(procedures);
        response.setInvoice(invoice);
        return response;
    }

    @Transactional(readOnly = true)
    public Consultation getConsultation(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Consultation id is required");
        }
        return consultationRepository.findById(id)
                .filter(c -> !Boolean.TRUE.equals(c.getDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Consultation not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public byte[] buildCaseSummaryPdf(Long consultationId) {
        Consultation consultation = getConsultation(consultationId);
        Pet pet = petRepository.findById(consultation.getPetId())
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + consultation.getPetId()));
        Owner owner = null;
        if (pet.getOwnerId() != null) {
            owner = ownerRepository.findById(pet.getOwnerId()).orElse(null);
        }
        List<Procedure> procedures = procedureRepository.findByConsultationIdOrderByIdAsc(consultation.getId());
        List<Prescription> prescriptions = findPrescriptionsForConsultation(consultation, procedures);
        String license = bayportService.lookupPrescriberLicenseNo(consultation.getVet());
        return pdfService.buildCaseSummaryPdf(consultation, pet, owner, procedures, prescriptions, license);
    }

    private List<Prescription> findPrescriptionsForConsultation(Consultation consultation, List<Procedure> procedures) {
        Set<Long> procedureIds = procedures == null ? Set.of() : procedures.stream()
                .map(Procedure::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        List<Prescription> byPet = prescriptionRepository.findByPetId(consultation.getPetId());
        if (byPet == null || byPet.isEmpty()) {
            return List.of();
        }
        List<Prescription> linked = byPet.stream()
                .filter(rx -> rx.getConsultationProcedureId() != null
                        && procedureIds.contains(rx.getConsultationProcedureId()))
                .filter(rx -> !Boolean.TRUE.equals(rx.getDeleted()))
                .toList();
        if (!linked.isEmpty()) {
            return linked;
        }
        // Fallback: same pet + consultation date (legacy rows without procedure linkage)
        LocalDate consultDate = consultation.getConsultDate();
        if (consultDate == null) {
            return List.of();
        }
        return byPet.stream()
                .filter(rx -> !Boolean.TRUE.equals(rx.getDeleted()))
                .filter(rx -> consultDate.equals(rx.getDate()))
                .toList();
    }

    private static LocalDate parseConsultDate(String raw) {
        if (!StringUtils.hasText(raw)) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Consultation date must be yyyy-MM-dd");
        }
    }

    private static String sharedNotes(Consultation consultation, ConsultationServiceRequest service) {
        if (StringUtils.hasText(service.getNotes())) {
            return service.getNotes().trim();
        }
        String diagnosis = consultation.getDiagnosis() != null ? consultation.getDiagnosis() : "N/A";
        String notes = consultation.getNotes() != null ? consultation.getNotes() : "N/A";
        return "Diagnosis: " + diagnosis + "\nClinical Notes: " + notes;
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
