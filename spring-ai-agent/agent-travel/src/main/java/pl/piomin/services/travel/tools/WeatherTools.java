package pl.piomin.services.travel.tools;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;

/**
 * Typical weather for the given dates, taken from the same dates one year earlier, using the free Open-Meteo APIs.
 */
public class WeatherTools {

    private static final Logger log = LoggerFactory.getLogger(WeatherTools.class);

    private final RestClient geocoding;
    private final RestClient archive;

    public WeatherTools(RestClient.Builder builder) {
        this.geocoding = builder.clone().baseUrl("https://geocoding-api.open-meteo.com").build();
        this.archive = builder.clone().baseUrl("https://archive-api.open-meteo.com").build();
    }

    @Tool(description = "Returns the typical weather in a city for the given dates, based on the previous year")
    public String typicalWeather(
            @ToolParam(description = "city") String city,
            @ToolParam(description = "start date, ISO yyyy-MM-dd") String startDate,
            @ToolParam(description = "end date, ISO yyyy-MM-dd") String endDate) {
        log.info("Checking weather in {}, {} to {}", city, startDate, endDate);
        GeocodingResponse place = geocoding.get()
                .uri("/v1/search?name={name}&count=1", city)
                .retrieve()
                .body(GeocodingResponse.class);
        if (place == null || place.results() == null || place.results().isEmpty()) {
            return "No weather data: unknown city " + city;
        }
        Place found = place.results().getFirst();
        ArchiveResponse weather = archive.get()
                .uri("/v1/archive?latitude={lat}&longitude={lon}&start_date={start}&end_date={end}"
                        + "&daily=temperature_2m_max,precipitation_sum",
                        found.latitude(), found.longitude(),
                        LocalDate.parse(startDate).minusYears(1), LocalDate.parse(endDate).minusYears(1))
                .retrieve()
                .body(ArchiveResponse.class);
        if (weather == null || weather.daily() == null) {
            return "No weather data for " + city;
        }
        OptionalDouble avgTemp = weather.daily().temperature_2m_max().stream()
                .filter(t -> t != null).mapToDouble(Double::doubleValue).average();
        double rain = weather.daily().precipitation_sum().stream()
                .filter(p -> p != null).mapToDouble(Double::doubleValue).sum();
        return String.format(Locale.ROOT,
                "%s: average daytime max %.1f C, total precipitation %.0f mm (based on the same dates last year)",
                city, avgTemp.orElse(Double.NaN), rain);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GeocodingResponse(List<Place> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Place(double latitude, double longitude) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ArchiveResponse(Daily daily) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Daily(List<Double> temperature_2m_max, List<Double> precipitation_sum) {
    }

}
