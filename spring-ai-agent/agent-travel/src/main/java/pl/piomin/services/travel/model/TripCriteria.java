package pl.piomin.services.travel.model;

import java.util.List;

/**
 * The preferences of the traveller taken apart: what each of the agents that search flights, hotels and weather has to
 * look for.
 */
public record TripCriteria(String summary, String departureCity, String startDate, String endDate,
                           FlightCriteria flights, HotelCriteria hotels, WeatherCriteria weather,
                           List<String> candidates) {
}
