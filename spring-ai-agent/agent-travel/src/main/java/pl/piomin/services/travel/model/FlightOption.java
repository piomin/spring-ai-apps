package pl.piomin.services.travel.model;

/**
 * A return flight offer. {@code departureTime} is a 24h {@code HH:mm} time.
 */
public record FlightOption(long id, String fromCity, String toCity, String airline, String departureTime,
                           int durationMinutes, int stops, int pricePln) {

    public String describe() {
        return "%s -> %s, %s, departs %s, %d h %02d min, %s, %d PLN return".formatted(fromCity, toCity, airline,
                departureTime, durationMinutes / 60, durationMinutes % 60,
                stops == 0 ? "direct" : stops + " stop(s)", pricePln);
    }

}
