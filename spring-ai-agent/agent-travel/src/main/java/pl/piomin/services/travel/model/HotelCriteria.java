package pl.piomin.services.travel.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the traveller wants from the hotel; a missing value means no requirement.
 * @param notes anything else that matters for the choice of the hotel
 */
public record HotelCriteria(Integer maxPricePerNightPln, Double minRating, Integer minStars,
                            Double maxDistanceToCenterKm, Boolean breakfastRequired, String notes) {

    public String describe() {
        List<String> parts = new ArrayList<>();
        if (maxPricePerNightPln != null) {
            parts.add("price up to " + maxPricePerNightPln + " PLN per night");
        }
        if (minRating != null) {
            parts.add(String.format(Locale.ROOT, "rating at least %.1f", minRating));
        }
        if (minStars != null) {
            parts.add("at least " + minStars + " stars");
        }
        if (maxDistanceToCenterKm != null) {
            parts.add(String.format(Locale.ROOT, "up to %.1f km from the center", maxDistanceToCenterKm));
        }
        if (Boolean.TRUE.equals(breakfastRequired)) {
            parts.add("breakfast included");
        }
        if (notes != null && !notes.isBlank()) {
            parts.add(notes);
        }
        return parts.isEmpty() ? "none" : String.join("; ", parts);
    }

}
