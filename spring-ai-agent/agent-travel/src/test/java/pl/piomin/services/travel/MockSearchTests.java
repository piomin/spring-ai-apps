package pl.piomin.services.travel;

import org.junit.jupiter.api.Test;
import pl.piomin.services.travel.search.MockFlightSearch;
import pl.piomin.services.travel.search.MockHotelSearch;

import static org.assertj.core.api.Assertions.assertThat;

class MockSearchTests {

    @Test
    void shouldReturnSameFlightForSameQuery() {
        MockFlightSearch search = new MockFlightSearch();
        assertThat(search.cheapest("Warsaw", "Rome", "2027-05-10", "2027-05-17"))
                .isEqualTo(search.cheapest("Warsaw", "Rome", "2027-05-10", "2027-05-17"));
    }

    @Test
    void shouldReturnSameHotelForSameQuery() {
        MockHotelSearch search = new MockHotelSearch();
        assertThat(search.best("Rome", "2027-05-10", "2027-05-17"))
                .isEqualTo(search.best("Rome", "2027-05-10", "2027-05-17"));
    }

}
