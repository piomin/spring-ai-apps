package pl.piomin.services.travel.model;

import java.util.List;

public record Recommendation(List<RankedDestination> ranking, String summary) {
}
