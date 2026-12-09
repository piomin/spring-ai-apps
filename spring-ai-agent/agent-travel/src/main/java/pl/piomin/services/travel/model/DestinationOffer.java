package pl.piomin.services.travel.model;

/**
 * What was found for a candidate destination. A flight or a hotel is {@code null} when the model chose none that exists.
 */
public record DestinationOffer(String destination, FlightOption flight, String flightReason, HotelOption hotel,
                               String hotelReason, String weather) {

    String describe() {
        return "Destination: %s%n  Flight: %s%n  Hotel: %s%n  Weather: %s%n".formatted(destination,
                flight == null ? "no suitable flight" : flight.describe() + " (" + flightReason + ")",
                hotel == null ? "no suitable hotel" : hotel.describe() + " (" + hotelReason + ")",
                weather);
    }

}
