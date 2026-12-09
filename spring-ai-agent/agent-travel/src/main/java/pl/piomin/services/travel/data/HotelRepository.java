package pl.piomin.services.travel.data;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pl.piomin.services.travel.model.HotelOption;

import java.util.List;
import java.util.Optional;

@Repository
public class HotelRepository {

    private static final String COLUMNS =
            "id, city, name, stars, rating, price_per_night_pln, distance_to_center_km, breakfast_included";

    private final JdbcClient jdbc;

    public HotelRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<HotelOption> findByCity(String city) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM hotels WHERE LOWER(city) = LOWER(:city) ORDER BY id")
                .param("city", city)
                .query(HotelOption.class)
                .list();
    }

    public Optional<HotelOption> findById(long id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM hotels WHERE id = :id")
                .param("id", id)
                .query(HotelOption.class)
                .optional();
    }

}
