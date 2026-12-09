package pl.piomin.services.travel.model;

import java.util.List;

/**
 * The outcome of the research: the offers, and the text report handed to the advisor.
 */
public record ResearchResult(String report, List<DestinationOffer> offers) {

    public static ResearchResult of(String summary, List<DestinationOffer> offers) {
        StringBuilder report = new StringBuilder("Traveller preferences: ").append(summary).append("\n\n");
        offers.forEach(offer -> report.append(offer.describe()).append('\n'));
        return new ResearchResult(report.toString(), offers);
    }

}
