package pl.piomin.services.travel.search;

import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Deterministic stand-in for a real flight search API (e.g. Amadeus). The prices are NOT real.
 */
@Component
public class MockFlightSearch implements FlightSearch {

    @Override
    public FlightOffer cheapest(String from, String to, String startDate, String endDate) {
        int seed = Math.abs(Objects.hash(from, to, startDate, endDate));
        return new FlightOffer(from, to, 300 + seed % 1200, 2 + seed % 9);
    }

}
