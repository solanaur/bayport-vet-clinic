package com.bayport.service.pdf;

import com.bayport.entity.InventoryItem;
import com.bayport.entity.Pet;
import com.bayport.service.PdfService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Generates sample PDFs for visual QA of the corporate design system.
 */
class PdfDesignSystemSmokeTest {

    @Test
    void generatesInventoryServicesAndProductsAndPetsPdfs() throws Exception {
        Path outDir = Path.of("target", "pdf-preview");
        Files.createDirectories(outDir);

        PdfService pdf = new PdfService("uploads");

        List<InventoryItem> services = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            InventoryItem item = new InventoryItem();
            item.setSku("SVC-" + i);
            item.setName(i == 3
                    ? "Comprehensive wellness examination with extended counseling for senior pets and dietary planning"
                    : "Clinic Service " + i);
            item.setCategory(i % 2 == 0 ? "Consultation" : "Surgery");
            item.setUnitPrice(new BigDecimal(i == 7 ? "12500.00" : (250 + i * 75) + ".00"));
            services.add(item);
        }
        byte[] servicesPdf = pdf.buildInventoryPdf(services, "services", "", "Front Office");
        Path servicesPath = outDir.resolve("inventory-services.pdf");
        Files.write(servicesPath, servicesPdf);
        assertTrue(servicesPdf.length > 1000);
        assertTrue(Files.size(servicesPath) > 1000);

        List<InventoryItem> products = new ArrayList<>();
        for (int i = 1; i <= 45; i++) {
            InventoryItem item = new InventoryItem();
            item.setSku("PRD-" + String.format("%03d", i));
            item.setName(i % 9 == 0
                    ? "Long-named veterinary supply item number " + i + " with extra descriptive text for wrapping"
                    : "Product " + i);
            item.setCategory(i % 2 == 0 ? "Medicine" : "Supply");
            item.setQuantity(i % 7);
            item.setReorderLevel(3);
            item.setUnitPrice(new BigDecimal((120 + i * 17) + ".50"));
            products.add(item);
        }
        byte[] productsPdf = pdf.buildInventoryPdf(products, "products", "wrap", "Front Office");
        Path productsPath = outDir.resolve("inventory-products-multipage.pdf");
        Files.write(productsPath, productsPdf);
        assertTrue(productsPdf.length > 2000);

        List<Pet> pets = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            Pet pet = new Pet();
            pet.setName("Pet " + i);
            pet.setSpecies(i % 2 == 0 ? "Canine" : "Feline");
            pet.setBreed("Mixed");
            pet.setGender(i % 2 == 0 ? "Male" : "Female");
            pet.setOwner("Owner " + i);
            pets.add(pet);
        }
        byte[] petsPdf = pdf.buildAllPetsPdf(pets);
        Path petsPath = outDir.resolve("pet-records-all.pdf");
        Files.write(petsPath, petsPdf);
        assertTrue(petsPdf.length > 1000);

        System.out.println("PDF previews written to " + outDir.toAbsolutePath());
    }
}
