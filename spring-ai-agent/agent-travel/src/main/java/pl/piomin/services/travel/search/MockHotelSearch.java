package pl.piomin.services.travel.search;

import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Deterministic stand-in for a real hotel search API. The prices are NOT real.
 */
@Component
public class MockHotelSearch implements HotelSearch {

    @Override
    public HotelOffer best(String city, String startDate, String endDate) {
        int seed = Math.abs(Objects.hash(city, startDate, endDate));
        return new HotelOffer(city, 200 + seed % 600, 3.5 + (seed % 15) / 10.0);
    }

}
