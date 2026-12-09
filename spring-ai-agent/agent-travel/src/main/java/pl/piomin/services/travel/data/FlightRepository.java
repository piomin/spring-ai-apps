package pl.piomin.services.travel.data;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pl.piomin.services.travel.model.FlightOption;

import java.util.List;
import java.util.Optional;

@Repository
public class FlightRepository {

    private static final String COLUMNS =
            "id, from_city, to_city, airline, departure_time, duration_minutes, stops, price_pln";

    private final JdbcClient jdbc;

    public FlightRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * All the flights of a route, ordered by the time of the departure.
     */
    public List<FlightOption> findByRoute(String from, String to) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM flights WHERE LOWER(from_city) = LOWER(:from) "
                        + "AND LOWER(to_city) = LOWER(:to) ORDER BY departure_time, id")
                .param("from", from)
                .param("to", to)
                .query(FlightOption.class)
                .list();
    }

    public Optional<FlightOption> findById(long id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM flights WHERE id = :id")
                .param("id", id)
                .query(FlightOption.class)
                .optional();
    }

    public List<String> findDestinations(String from) {
        return jdbc.sql("SELECT DISTINCT to_city FROM flights WHERE LOWER(from_city) = LOWER(:from) ORDER BY to_city")
                .param("from", from)
                .query(String.class)
                .list();
    }

}
