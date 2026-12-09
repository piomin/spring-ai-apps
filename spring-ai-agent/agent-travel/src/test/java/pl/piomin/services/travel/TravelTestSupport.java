package pl.piomin.services.travel;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.checkpoint.InMemoryCheckpointStore;
import org.springframework.ai.agent.test.ScriptedChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.client.RestClient;
import pl.piomin.services.travel.agent.TravelAgent;
import pl.piomin.services.travel.agent.TravelMetrics;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.search.MockFlightSearch;
import pl.piomin.services.travel.search.MockHotelSearch;
import pl.piomin.services.travel.tools.FlightTools;
import pl.piomin.services.travel.tools.HotelTools;
import pl.piomin.services.travel.tools.WeatherTools;

/**
 * The travel agent on a scripted model: Lisbon, Rome and Athens are the candidates, and Rome wins.
 */
public final class TravelTestSupport {

    private TravelTestSupport() {
    }

    /**
     * Each reply is used once, so a model serves one run.
     */
    public static ScriptedChatModel scriptedModel() {
        ScriptedChatModel model = new ScriptedChatModel().usage(10, 5)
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
        return model;
    }

    public static Agent<String, RankedDestination> agent(ScriptedChatModel model, TravelMetrics metrics) {
        ChatClient client = ChatClient.create(model);
        return TravelAgent.create(client, client, new FlightTools(new MockFlightSearch()),
                new HotelTools(new MockHotelSearch()), new WeatherTools(RestClient.builder()),
                new InMemoryCheckpointStore(), metrics);
    }

}
