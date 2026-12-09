package pl.piomin.services.travel.data;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import pl.piomin.services.travel.TravelTestSupport.Database;
import pl.piomin.services.travel.model.FlightOption;
import pl.piomin.services.travel.model.HotelOption;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RepositoryTests {

    private final Database db = Database.create();

    @Test
    void shouldFindAllFlightsOfARouteIgnoringCase() {
        List<FlightOption> flights = db.flights().findByRoute("warsaw", "ROME");

        assertThat(flights).hasSize(5)
                .allSatisfy(f -> {
                    assertThat(f.fromCity()).isEqualTo("Warsaw");
                    assertThat(f.toCity()).isEqualTo("Rome");
                    assertThat(f.departureTime()).matches("\\d\\d:\\d\\d");
                })
                .isSortedAccordingTo((a, b) -> a.departureTime().compareTo(b.departureTime()));
    }

    @Test
    void shouldGiveRealChoiceBetweenFlights() {
        // the seed has early and late, direct and with a stop, cheap and expensive flights to choose from
        List<FlightOption> all = db.flights().findByRoute("Warsaw", "Lisbon");

        assertThat(all.stream().map(FlightOption::stops).distinct()).hasSizeGreaterThan(1);
        assertThat(all.stream().map(FlightOption::pricePln).distinct()).hasSizeGreaterThan(2);
    }

    @Test
    void shouldFindFlightAndHotelById() {
        FlightOption flight = db.flights().findByRoute("Krakow", "Prague").getFirst();
        HotelOption hotel = db.hotels().findByCity("Prague").getFirst();

        assertThat(db.flights().findById(flight.id())).contains(flight);
        assertThat(db.hotels().findById(hotel.id())).contains(hotel);
    }

    @Test
    void shouldFindNothingForUnknownRouteCityOrId() {
        assertThat(db.flights().findByRoute("Warsaw", "Atlantis")).isEmpty();
        assertThat(db.hotels().findByCity("Atlantis")).isEmpty();
        assertThat(db.flights().findById(-1)).isEmpty();
        assertThat(db.hotels().findById(-1)).isEmpty();
        assertThat(db.flights().findDestinations("Atlantis")).isEmpty();
    }

    @Test
    void shouldListDestinationsOfDepartureCity() {
        assertThat(db.flights().findDestinations("warsaw")).containsExactly("Athens", "Barcelona", "Budapest",
                "Lisbon", "Malaga", "Prague", "Rome", "Vienna");
    }

    @Test
    void shouldHaveSeveralHotelsInEveryCity() {
        for (String city : db.flights().findDestinations("Warsaw")) {
            assertThat(db.hotels().findByCity(city)).as(city).hasSize(6);
        }
    }

    @Test
    void shouldRejectInvalidRowsWithCheckConstraints() {
        assertThatThrownBy(() -> db.jdbc().sql("INSERT INTO flights (from_city, to_city, airline, departure_time, "
                        + "duration_minutes, stops, price_pln) VALUES ('A', 'B', 'X', '10:00', 60, 0, 0)").update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> db.jdbc().sql("INSERT INTO hotels (city, name, stars, rating, price_per_night_pln, "
                        + "distance_to_center_km, breakfast_included) VALUES ('A', 'H', 6, 8.0, 100, 1.0, TRUE)")
                .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

}
