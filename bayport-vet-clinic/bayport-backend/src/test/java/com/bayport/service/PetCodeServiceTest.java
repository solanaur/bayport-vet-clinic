package com.bayport.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PetCodeServiceTest {

    @Test
    void formatsSixDigitCodes() {
        assertEquals("BVC-PET-000001", PetCodeService.format(1));
        assertEquals("BVC-PET-000042", PetCodeService.format(42));
        assertEquals("BVC-PET-999999", PetCodeService.format(999999));
    }

    @Test
    void validatesCanonicalCodes() {
        assertTrue(PetCodeService.isValid("BVC-PET-000001"));
        assertTrue(PetCodeService.isValid("bvc-pet-000002"));
        assertFalse(PetCodeService.isValid("PET-1"));
        assertFalse(PetCodeService.isValid("BVC-PET-1"));
        assertFalse(PetCodeService.isValid(null));
    }

    @Test
    void normalizesSearchInput() {
        assertEquals("BVC-PET-000007", PetCodeService.normalizeForSearch("bvc-pet-7"));
        assertEquals("BVC-PET-000007", PetCodeService.normalizeForSearch("7"));
        assertEquals("BVC-PET-000007", PetCodeService.normalizeForSearch("BVC-PET-000007"));
    }
}
