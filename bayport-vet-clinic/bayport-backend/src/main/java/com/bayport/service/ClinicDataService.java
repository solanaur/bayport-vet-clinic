package com.bayport.service;

import com.bayport.entity.InventoryItem;
import com.bayport.repository.InventoryItemRepository;
import com.bayport.repository.OwnerRepository;
import com.bayport.repository.PetRepository;
import com.bayport.service.pdf.PdfColumn;
import com.bayport.service.pdf.PdfLayout;
import com.bayport.service.pdf.PdfReportTheme;
import com.lowagie.text.Document;
import com.lowagie.text.pdf.PdfPTable;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
        String kindKey = kind == null ? "" : kind.toLowerCase(Locale.ROOT);
        try {
            PdfReportTheme theme = PdfReportTheme.create();
            boolean landscape = headers.size() >= 6;
            Document document = landscape ? PdfLayout.createLandscapeDocument() : PdfLayout.createPortraitDocument();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfLayout.openWriter(document, out, "Front Office", theme);
            document.open();

            String title = switch (kindKey) {
                case "owners" -> "PET RECORDS — OWNERS";
                case "pets" -> "PET RECORDS — PETS";
                case "appointments" -> "APPOINTMENT REPORT";
                case "invoices" -> "BILLING — INVOICES";
                case "prescriptions" -> "PRESCRIPTION RECORDS";
                case "inventory" -> "INVENTORY — STOCK";
                default -> "CLINIC DATA — " + PdfLayout.humanizeKind(kind).toUpperCase(Locale.ROOT);
            };

            PdfLayout.addHeader(document, theme);
            PdfLayout.addDocumentTitle(document, theme, title);
            Map<String, String> meta = new LinkedHashMap<>();
            meta.put("Type", PdfLayout.humanizeKind(kind));
            meta.put("Records Listed", String.valueOf(rows.size()));
            PdfLayout.addMetadata(document, theme, PdfLayout.metadataWithGenerated(meta));

            float equal = 100f / Math.max(1, headers.size());
            PdfColumn[] columns = new PdfColumn[headers.size()];
            for (int i = 0; i < headers.size(); i++) {
                columns[i] = new PdfColumn(PdfLayout.humanizeKind(headers.get(i)), equal);
            }

            if (rows.isEmpty()) {
                PdfLayout.addEmptyNotice(document, theme, "No records to display.");
            } else {
                PdfPTable table = PdfLayout.createTable(theme, columns);
                for (List<String> row : rows) {
                    String[] values = new String[columns.length];
                    for (int i = 0; i < columns.length; i++) {
                        values[i] = i < row.size() && row.get(i) != null ? row.get(i) : "";
                    }
                    PdfLayout.addBodyRow(table, theme, columns, values);
                }
                document.add(table);
            }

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
            case "pets" -> List.of("petCode", "name", "species", "breed", "owner", "recordStatus");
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
                    .map(pet -> List.of(text(pet.getPetCode()), text(pet.getName()), text(pet.getSpecies()), text(pet.getBreed()), text(pet.getOwner()), text(pet.getRecordStatus())))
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
