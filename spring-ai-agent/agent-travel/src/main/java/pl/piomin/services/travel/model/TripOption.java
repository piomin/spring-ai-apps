package pl.piomin.services.travel.model;

/**
 * A ranked destination with the flight and the hotel chosen for it.
 */
public record TripOption(int position, String destination, String reason, FlightOption flight, HotelOption hotel,
                         String weather) {
}
