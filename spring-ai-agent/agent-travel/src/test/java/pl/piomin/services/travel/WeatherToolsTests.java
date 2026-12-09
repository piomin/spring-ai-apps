package pl.piomin.services.travel;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import pl.piomin.services.travel.tools.WeatherTools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WeatherToolsTests {

    @Test
    void shouldSummariseWeatherFromPreviousYear() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString("geocoding-api.open-meteo.com/v1/search")))
                .andRespond(withSuccess("""
                        {"results": [{"latitude": 41.9, "longitude": 12.5, "name": "Rome"}]}""",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("start_date=2026-05-10")))
                .andRespond(withSuccess("""
                        {"daily": {"temperature_2m_max": [22.0, 26.0], "precipitation_sum": [0.0, 4.0]}}""",
                        MediaType.APPLICATION_JSON));

        String weather = new WeatherTools(builder).typicalWeather("Rome", "2027-05-10", "2027-05-11");

        assertThat(weather).contains("24.0 C", "4 mm");
        server.verify();
    }

}
