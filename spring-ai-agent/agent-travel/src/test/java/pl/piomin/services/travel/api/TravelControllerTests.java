package pl.piomin.services.travel.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pl.piomin.services.travel.model.FlightOption;
import pl.piomin.services.travel.model.HotelOption;
import pl.piomin.services.travel.model.TripOption;
import pl.piomin.services.travel.model.TripOptions;
import pl.piomin.services.travel.service.TravelService;
import pl.piomin.services.travel.service.TripException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TravelControllerTests {

    private final TravelService service = mock(TravelService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TravelController(service))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void shouldReturnRankingWaitingForChoice() throws Exception {
        when(service.start(any())).thenReturn(TripResponse.waiting("run-1",
                new TripOptions(List.of(rome()), "Rome wins")));

        mvc.perform(post("/trips").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"profile\": \"city-break\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runId").value("run-1"))
                .andExpect(jsonPath("$.status").value("WAITING_FOR_CHOICE"))
                .andExpect(jsonPath("$.recommendation.ranking[0].destination").value("Rome"))
                .andExpect(jsonPath("$.recommendation.ranking[0].flight.pricePln").value(780))
                .andExpect(jsonPath("$.recommendation.ranking[0].hotel.name").value("Casa Aurora"))
                .andExpect(jsonPath("$.chosen").doesNotExist());
    }

    @Test
    void shouldReturnChosenDestination() throws Exception {
        when(service.choose("run-1", "1")).thenReturn(TripResponse.completed("run-1",
                rome(), new TokenUsage(100, 50, 150)));

        mvc.perform(post("/trips/run-1/choice").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\": \"1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.chosen.destination").value("Rome"))
                .andExpect(jsonPath("$.usage.total").value(150));
    }

    @Test
    void shouldReturnProblemDetailsForUnknownChoice() throws Exception {
        when(service.choose("run-1", "Paris")).thenThrow(TripException.unprocessable("Unknown choice 'Paris'"));

        mvc.perform(post("/trips/run-1/choice").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\": \"Paris\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value("Unknown choice 'Paris'"));
    }

    @Test
    void shouldReturnNotFoundForUnknownRun() throws Exception {
        when(service.choose("nope", "1")).thenThrow(TripException.notFound("No trip waiting"));

        mvc.perform(post("/trips/nope/choice").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\": \"1\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectBlankAnswer() throws Exception {
        mvc.perform(post("/trips/run-1/choice").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\": \" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"));
    }

    @Test
    void shouldHideTheMessageOfUnexpectedError() throws Exception {
        when(service.start(any())).thenThrow(new IllegalStateException("secret: jdbc:h2:mem:travel"));

        mvc.perform(post("/trips").contentType(MediaType.APPLICATION_JSON).content("{\"profile\": \"city-break\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.detail").value("Unexpected error"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    private static TripOption rome() {
        return new TripOption(1, "Rome", "Warm",
                new FlightOption(7, "Warsaw", "Rome", "LOT", "09:30", 150, 0, 780),
                new HotelOption(3, "Rome", "Casa Aurora", 4, 8.6, 420, 1.2, true), "24 C");
    }

}
