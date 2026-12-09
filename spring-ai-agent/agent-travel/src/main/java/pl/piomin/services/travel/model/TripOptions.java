package pl.piomin.services.travel.model;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public record TripOptions(List<TripOption> ranking, String summary) {

    /**
     * Joins the ranking of the advisor with the offers; a destination the advisor made up has no offer and is dropped.
     */
    public static TripOptions of(Recommendation recommendation, List<DestinationOffer> offers) {
        List<TripOption> ranking = recommendation.ranking().stream()
                .sorted(Comparator.comparingInt(RankedDestination::position))
                .flatMap(ranked -> offers.stream()
                        .filter(offer -> offer.destination().equalsIgnoreCase(ranked.destination().strip()))
                        .findFirst()
                        .map(offer -> new TripOption(ranked.position(), offer.destination(), ranked.reason(),
                                offer.flight(), offer.hotel(), offer.weather()))
                        .stream())
                .toList();
        if (ranking.isEmpty()) {
            throw new IllegalStateException("The advisor ranked no destination that was researched");
        }
        return new TripOptions(ranking, recommendation.summary());
    }

    /**
     * The option the user chose, by position or by destination name.
     */
    public Optional<TripOption> find(String answer) {
        String text = answer.strip();
        return ranking.stream()
                .filter(o -> text.equals(String.valueOf(o.position())) || text.equalsIgnoreCase(o.destination()))
                .findFirst();
    }

}
