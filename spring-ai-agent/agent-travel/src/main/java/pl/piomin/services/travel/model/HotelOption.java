package pl.piomin.services.travel.model;

import java.util.Locale;

public record HotelOption(long id, String city, String name, int stars, double rating, int pricePerNightPln,
                          double distanceToCenterKm, boolean breakfastIncluded) {

    public String describe() {
        return String.format(Locale.ROOT, "%s, %d stars, rating %.1f, %d PLN per night, %.1f km from the center, %s",
                name, stars, rating, pricePerNightPln, distanceToCenterKm,
                breakfastIncluded ? "breakfast included" : "no breakfast");
    }

}
