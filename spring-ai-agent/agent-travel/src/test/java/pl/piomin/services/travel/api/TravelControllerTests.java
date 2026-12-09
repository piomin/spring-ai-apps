package pl.piomin.services.travel.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.model.Recommendation;
import pl.piomin.services.travel.service.TravelService;
import pl.piomin.services.travel.service.TripException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TravelControllerTests {

    private final TravelService service = mock(TravelService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TravelController(service))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void shouldReturnRankingWaitingForChoice() throws Exception {
        Recommendation recommendation = new Recommendation(
                List.of(new RankedDestination(1, "Rome", "Warm")), "Rome wins");
        when(service.start(any())).thenReturn(TripResponse.waiting("run-1", recommendation));

        mvc.perform(post("/trips").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"profile\": \"city-break\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runId").value("run-1"))
                .andExpect(jsonPath("$.status").value("WAITING_FOR_CHOICE"))
                .andExpect(jsonPath("$.recommendation.ranking[0].destination").value("Rome"))
                .andExpect(jsonPath("$.chosen").doesNotExist());
    }

    @Test
    void shouldReturnChosenDestination() throws Exception {
        when(service.choose("run-1", "1")).thenReturn(TripResponse.completed("run-1",
                new RankedDestination(1, "Rome", "Warm"), new TokenUsage(100, 50, 150)));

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

}
