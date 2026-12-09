package pl.piomin.services.travel;

import org.junit.jupiter.api.Test;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.test.ScriptedChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.web.client.RestClient;
import pl.piomin.services.travel.agent.TravelAgent;
import pl.piomin.services.travel.model.Recommendation;
import pl.piomin.services.travel.search.MockFlightSearch;
import pl.piomin.services.travel.search.MockHotelSearch;
import pl.piomin.services.travel.tools.FlightTools;
import pl.piomin.services.travel.tools.HotelTools;
import pl.piomin.services.travel.tools.WeatherTools;

import static org.assertj.core.api.Assertions.assertThat;

class TravelAgentTests {

    @Test
    void shouldRankCandidatesChecked() {
        ScriptedChatModel model = new ScriptedChatModel()
                .replyWhen("analyse travel preferences", """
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
        Agent<String, Recommendation> agent = TravelAgent.create(client, client,
                new FlightTools(new MockFlightSearch()), new HotelTools(new MockHotelSearch()),
                new WeatherTools(RestClient.builder()));

        Recommendation recommendation = agent.result("# Preferences\n- warm, old towns").output();

        assertThat(recommendation.ranking()).hasSize(3);
        assertThat(recommendation.ranking().getFirst().destination()).isEqualTo("Rome");
        Prompt advisorPrompt = model.getPrompts().stream()
                .filter(p -> p.getContents().contains("travel advisor"))
                .findFirst().orElseThrow();
        assertThat(advisorPrompt.getContents())
                .contains("Lisbon-flights: Lisbon flight 800 PLN", "Rome-hotels: Rome hotel 400 PLN",
                        "Athens-weather: Athens 24 C");
    }

}
