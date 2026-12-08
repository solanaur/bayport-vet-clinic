package com.bayport.util;

import com.bayport.entity.Pet;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;

/**
 * Formats pet age for display / PDF / email.
 * Prefers live DOB calculation so animals under 1 year show weeks/months instead of "0 years".
 */
public final class PetAgeFormatter {

    private PetAgeFormatter() {}

    public static String format(Pet pet) {
        if (pet == null) return "N/A";
        if (pet.getDateOfBirth() != null) {
            String fromDob = fromDateOfBirth(pet.getDateOfBirth());
            if (StringUtils.hasText(fromDob)) return fromDob;
        }
        String display = pet.getAgeDisplay() != null ? pet.getAgeDisplay().trim() : "";
        if (StringUtils.hasText(display) && !display.matches("(?i)0(\\.0+)?\\s*(years?|yrs?)")) {
            return display;
        }
        if (pet.getAge() != null && pet.getAge() > 0) {
            return pet.getAge() == 1 ? "1 year" : pet.getAge() + " years";
        }
        if (StringUtils.hasText(display)) return display;
        return "N/A";
    }

    public static String fromDateOfBirth(LocalDate dob) {
        if (dob == null) return null;
        LocalDate today = LocalDate.now();
        if (dob.isAfter(today)) return null;

        Period period = Period.between(dob, today);
        int totalMonths = period.getYears() * 12 + period.getMonths();
        if (totalMonths < 1) {
            long days = ChronoUnit.DAYS.between(dob, today);
            long weeks = Math.max(0, days / 7);
            return weeks == 1 ? "1 week" : weeks + " weeks";
        }
        if (totalMonths < 12) {
            return totalMonths == 1 ? "1 month" : totalMonths + " months";
        }
        int years = totalMonths / 12;
        int remMonths = totalMonths % 12;
        String base = years == 1 ? "1 year" : years + " years";
        if (remMonths > 0) {
            base += remMonths == 1 ? " 1 month" : " " + remMonths + " months";
        }
        return base;
    }
}
