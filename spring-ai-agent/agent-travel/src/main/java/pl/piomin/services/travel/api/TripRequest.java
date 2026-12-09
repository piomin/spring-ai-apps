package pl.piomin.services.travel.api;

/**
 * The preferences of the traveller: either the Markdown text itself, or the name of a ready profile. Exactly one of them.
 */
public record TripRequest(String preferences, String profile) {
}
