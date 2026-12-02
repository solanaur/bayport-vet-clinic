package com.bayport.service;

import com.bayport.entity.InventoryItem;
import com.bayport.repository.InventoryItemRepository;
import com.bayport.repository.OwnerRepository;
import com.bayport.repository.PetRepository;
import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ClinicDataService {

    private final OwnerRepository ownerRepository;
    private final PetRepository petRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final BayportService bayportService;
    private final BillingService billingService;

    public ClinicDataService(OwnerRepository ownerRepository,
                             PetRepository petRepository,
                             InventoryItemRepository inventoryItemRepository,
                             BayportService bayportService,
                             BillingService billingService) {
        this.ownerRepository = ownerRepository;
        this.petRepository = petRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.bayportService = bayportService;
        this.billingService = billingService;
    }

    public String exportCsv(String kind) {
        List<String> headers = exportHeaders(kind);
        StringBuilder csv = new StringBuilder(String.join(",", headers)).append('\n');
        for (List<String> row : exportRows(kind)) {
            csv.append(row.stream().map(ClinicDataService::cell).collect(Collectors.joining(","))).append('\n');
        }
        return csv.toString();
    }

    public byte[] exportPdf(String kind) {
        List<String> headers = exportHeaders(kind);
        List<List<String>> rows = exportRows(kind);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph("Bayport Veterinary Clinic — " + kind));
            PdfPTable table = new PdfPTable(headers.size());
            for (String header : headers) {
                table.addCell(header);
            }
            for (List<String> row : rows) {
                for (String value : row) {
                    table.addCell(value == null ? "" : value);
                }
            }
            document.add(table);
            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Could not build the PDF.");
        }
    }

    public Map<String, Object> alerts() {
        List<Map<String, Object>> lowStock = new ArrayList<>();
        List<Map<String, Object>> expiring = new ArrayList<>();
        LocalDate soon = LocalDate.now().plusDays(90);
        for (InventoryItem item : inventoryItemRepository.findAll()) {
            if (item.getQuantity() != null && item.getReorderLevel() != null && item.getQuantity() <= item.getReorderLevel()) {
                lowStock.add(Map.of("name", item.getName(), "quantity", item.getQuantity()));
            }
            if (item.getExpiryDate() != null && !item.getExpiryDate().isAfter(soon)) {
                expiring.add(Map.of("name", item.getName(), "expiryDate", item.getExpiryDate().toString()));
            }
        }
        return Map.of("lowStock", lowStock, "expiring", expiring);
    }

    private List<String> exportHeaders(String kind) {
        return switch (kind == null ? "" : kind.toLowerCase(Locale.ROOT)) {
            case "owners" -> List.of("fullName", "phone", "email", "address");
            case "pets" -> List.of("name", "species", "breed", "owner", "recordStatus");
            case "appointments" -> List.of("date", "time", "vet", "owner", "status");
            case "invoices" -> List.of("id", "ownerName", "petName", "amount", "status");
            case "prescriptions" -> List.of("pet", "drug", "dosage", "prescriber", "date");
            case "inventory" -> List.of("name", "sku", "quantity", "reorderLevel", "batchNo", "expiryDate");
            default -> throw new IllegalArgumentException("Unknown export type.");
        };
    }

    private List<List<String>> exportRows(String kind) {
        return switch (kind == null ? "" : kind.toLowerCase(Locale.ROOT)) {
            case "owners" -> ownerRepository.findAll().stream()
                    .filter(owner -> owner.getDeleted() == null || !owner.getDeleted())
                    .map(owner -> List.of(text(owner.getFullName()), text(owner.getPhone()), text(owner.getEmail()), text(owner.getAddress())))
                    .toList();
            case "pets" -> petRepository.findAll().stream()
                    .filter(pet -> pet.getDeleted() == null || !pet.getDeleted())
                    .map(pet -> List.of(text(pet.getName()), text(pet.getSpecies()), text(pet.getBreed()), text(pet.getOwner()), text(pet.getRecordStatus())))
                    .toList();
            case "appointments" -> bayportService.getAllAppointments().stream()
                    .map(row -> List.of(String.valueOf(row.getDate()), text(row.getTime()), text(row.getVet()), text(row.getOwner()), text(row.getStatus())))
                    .toList();
            case "invoices" -> billingService.listAll().stream()
                    .map(row -> List.of(String.valueOf(row.getId()), text(row.getOwnerName()), text(row.getPetName()), String.valueOf(row.getAmount()), String.valueOf(row.getStatus())))
                    .toList();
            case "prescriptions" -> bayportService.getAllPrescriptions().stream()
                    .map(row -> List.of(text(row.getPet()), text(row.getDrug()), text(row.getDosage()), text(row.getPrescriber()), String.valueOf(row.getDate())))
                    .toList();
            case "inventory" -> inventoryItemRepository.findAll().stream()
                    .map(row -> List.of(text(row.getName()), text(row.getSku()), String.valueOf(row.getQuantity()), String.valueOf(row.getReorderLevel()), text(row.getBatchNo()), String.valueOf(row.getExpiryDate())))
                    .toList();
            default -> List.of();
        };
    }

    private static String cell(String value) {
        String text = value == null ? "" : value;
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
