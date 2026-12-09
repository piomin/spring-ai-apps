package pl.piomin.services.travel.model;

import java.util.List;

public record TripCriteria(String summary, String departureCity, String startDate, String endDate,
                           List<String> candidates) {
}
