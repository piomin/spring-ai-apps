package pl.piomin.services.travel.model;

/**
 * The flight chosen by the model: only the id of an option it was given, so the offer itself is always read back from
 * the database.
 */
public record FlightChoice(long flightId, String reason) {
}
