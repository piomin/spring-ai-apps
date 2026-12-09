package pl.piomin.services.travel.model;

import java.util.ArrayList;
import java.util.List;

/**
 * What the traveller wants from the flight; a missing value means no requirement.
 * @param earliestDeparture 24h {@code HH:mm}, flights leaving earlier are not wanted
 * @param notes anything else that matters for the choice of the flight
 */
public record FlightCriteria(Integer maxPricePln, Integer maxStops, String earliestDeparture,
                             Integer maxDurationHours, String notes) {

    public String describe() {
        List<String> parts = new ArrayList<>();
        if (maxPricePln != null) {
            parts.add("return price up to " + maxPricePln + " PLN");
        }
        if (maxStops != null) {
            parts.add("at most " + maxStops + " stop(s)");
        }
        if (earliestDeparture != null && !earliestDeparture.isBlank()) {
            parts.add("no departure before " + earliestDeparture);
        }
        if (maxDurationHours != null) {
            parts.add("duration up to " + maxDurationHours + " h");
        }
        if (notes != null && !notes.isBlank()) {
            parts.add(notes);
        }
        return parts.isEmpty() ? "none" : String.join("; ", parts);
    }

}
