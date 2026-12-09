package pl.piomin.services.travel;

import org.junit.jupiter.api.Test;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.checkpoint.InMemoryCheckpointStore;
import org.springframework.ai.agent.test.ScriptedChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.web.client.RestClient;
import pl.piomin.services.travel.agent.TravelAgent;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.model.Recommendation;
import pl.piomin.services.travel.search.MockFlightSearch;
import pl.piomin.services.travel.search.MockHotelSearch;
import pl.piomin.services.travel.tools.FlightTools;
import pl.piomin.services.travel.tools.HotelTools;
import pl.piomin.services.travel.tools.WeatherTools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class TravelAgentTests {

    private final ScriptedChatModel model = new ScriptedChatModel().usage(10, 5);

    private Agent<String, RankedDestination> agent() {
        model.replyWhen("analyse travel preferences", """
                        {"summary": "Warm, old towns, short flight", "departureCity": "Warsaw",
                         "startDate": "2027-05-10", "endDate": "2027-05-17",
                         "candidates": ["Lisbon", "Rome", "Athens"]}""")
                .replyWhen("travel advisor", """
                        {"ranking": [{"position": 1, "destination": "Rome", "reason": "Short flight, warm"},
                                     {"position": 2, "destination": "Lisbon", "reason": "Long flight"},
                                     {"position": 3, "destination": "Athens", "reason": "Expensive"}],
                         "summary": "Rome wins"}""");
        for (String city : new String[] {"Lisbon", "Rome", "Athens"}) {
            model.replyWhen("Flights from Warsaw to " + city, city + " flight 800 PLN")
                    .replyWhen("Hotels in " + city, city + " hotel 400 PLN")
                    .replyWhen("Weather in " + city, city + " 24 C");
        }
        ChatClient client = ChatClient.create(model);
        return TravelAgent.create(client, client, new FlightTools(new MockFlightSearch()),
                new HotelTools(new MockHotelSearch()), new WeatherTools(RestClient.builder()),
                new InMemoryCheckpointStore());
    }

    @Test
    void shouldWaitForUserAfterRankingAndResumeWithChoice() {
        Agent<String, RankedDestination> agent = agent();
        RunIdentification runId = RunIdentification.random();

        InteractionRequiredException interaction = catchThrowableOfType(InteractionRequiredException.class,
                () -> agent.result("# Preferences\n- warm, old towns", runId));

        assertThat(interaction).isNotNull();
        Recommendation recommendation = (Recommendation) interaction.getPayload();
        assertThat(recommendation.ranking()).hasSize(3);
        Prompt advisorPrompt = model.getPrompts().stream()
                .filter(p -> p.getContents().contains("travel advisor"))
                .findFirst().orElseThrow();
        assertThat(advisorPrompt.getContents())
                .contains("Lisbon-flights: Lisbon flight 800 PLN", "Rome-hotels: Rome hotel 400 PLN",
                        "Athens-weather: Athens 24 C");

        AgentRunResult<RankedDestination> result = agent.resumeResult(runId, "2");

        assertThat(result.output().destination()).isEqualTo("Lisbon");
        // analyst + 9 specialist calls + advisor, 15 tokens each
        assertThat(result.usage().getTotalTokens()).isEqualTo(11 * 15);
    }

    @Test
    void shouldAskAgainForUnknownChoice() {
        Agent<String, RankedDestination> agent = agent();
        RunIdentification runId = RunIdentification.random();
        catchThrowableOfType(InteractionRequiredException.class, () -> agent.result("# Preferences", runId));

        InteractionRequiredException again = catchThrowableOfType(InteractionRequiredException.class,
                () -> agent.resumeResult(runId, "Paris"));

        assertThat(again).isNotNull();
        assertThat(agent.resumeResult(again.getRunId(), "athens").output().destination()).isEqualTo("Athens");
    }

}
