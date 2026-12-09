package pl.piomin.services.travel.model;

import java.util.ArrayList;
import java.util.List;

public record WeatherCriteria(Integer minTempC, Integer maxTempC, String notes) {

    public String describe() {
        List<String> parts = new ArrayList<>();
        if (minTempC != null || maxTempC != null) {
            parts.add("daytime temperature " + (minTempC != null ? minTempC : "any") + " to "
                    + (maxTempC != null ? maxTempC : "any") + " C");
        }
        if (notes != null && !notes.isBlank()) {
            parts.add(notes);
        }
        return parts.isEmpty() ? "none" : String.join("; ", parts);
    }

}
