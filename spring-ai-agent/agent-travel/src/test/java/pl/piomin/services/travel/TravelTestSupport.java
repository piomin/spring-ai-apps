package pl.piomin.services.travel;

import org.flywaydb.core.Flyway;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.ai.agent.checkpoint.InMemoryCheckpointStore;
import org.springframework.ai.agent.test.ScriptedChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.client.RestClient;
import pl.piomin.services.travel.agent.TravelAgent;
import pl.piomin.services.travel.agent.TravelMetrics;
import pl.piomin.services.travel.data.FlightRepository;
import pl.piomin.services.travel.data.HotelRepository;
import pl.piomin.services.travel.model.TripOption;
import pl.piomin.services.travel.tools.WeatherTools;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * The travel agent on a scripted model and a real (in-memory H2) database: Lisbon, Rome and Athens are the candidates,
 * every flights and hotels agent calls its tool and chooses an id from the result, and Rome wins.
 */
public final class TravelTestSupport {

    private TravelTestSupport() {
    }

    /**
     * An empty-named H2 database of its own, migrated by Flyway like the application does.
     */
    public record Database(JdbcClient jdbc, FlightRepository flights, HotelRepository hotels) {

        public static Database create() {
            DriverManagerDataSource dataSource = new DriverManagerDataSource(
                    "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
            Flyway.configure().dataSource(dataSource).load().migrate();
            JdbcClient jdbc = JdbcClient.create(dataSource);
            return new Database(jdbc, new FlightRepository(jdbc), new HotelRepository(jdbc));
        }

    }

    /**
     * The flight a well-behaved model chooses for a city: the second one of the route.
     */
    public static Function<String, Long> secondFlight(Database db) {
        return city -> db.flights().findByRoute("Warsaw", city).get(1).id();
    }

    public static Function<String, Long> firstHotel(Database db) {
        return city -> db.hotels().findByCity(city).getFirst().id();
    }

    public static ScriptedChatModel scriptedModel(Database db) {
        return scriptedModel(secondFlight(db), firstHotel(db));
    }

    /**
     * Each reply is used once, so a model serves one run.
     * @param flightIds the id of the flight the model chooses for a city
     * @param hotelIds the id of the hotel the model chooses for a city
     */
    public static ScriptedChatModel scriptedModel(Function<String, Long> flightIds, Function<String, Long> hotelIds) {
        ScriptedChatModel model = new ScriptedChatModel().usage(10, 5)
                .replyWhen("analyse travel preferences", """
                        {"summary": "Warm, old towns, short flight", "departureCity": "Warsaw",
                         "startDate": "2027-05-10", "endDate": "2027-05-17",
                         "flights": {"maxPricePln": 1200, "maxStops": 1, "earliestDeparture": "08:00",
                                     "maxDurationHours": 5},
                         "hotels": {"maxPricePerNightPln": 500, "minRating": 8.0, "breakfastRequired": true},
                         "weather": {"minTempC": 20, "maxTempC": 28},
                         "candidates": ["Lisbon", "Rome", "Athens"]}""")
                .replyWhen("travel advisor", """
                        {"ranking": [{"position": 1, "destination": "Rome", "reason": "Short flight, warm"},
                                     {"position": 2, "destination": "Lisbon", "reason": "Long flight"},
                                     {"position": 3, "destination": "Athens", "reason": "Expensive"}],
                         "summary": "Rome wins"}""");
        for (String city : new String[] {"Lisbon", "Rome", "Athens"}) {
            // a tool call first, then the choice, once the model got the options
            model.replyWhen("Flights from Warsaw to " + city, toolCall("searchFlights",
                            "{\"from\": \"Warsaw\", \"to\": \"" + city + "\"}"))
                    .replyWhen("Flights from Warsaw to " + city,
                            "{\"flightId\": " + flightIds.apply(city) + ", \"reason\": \"direct, not too early\"}")
                    .replyWhen("Hotels in " + city, toolCall("searchHotels", "{\"city\": \"" + city + "\"}"))
                    .replyWhen("Hotels in " + city,
                            "{\"hotelId\": " + hotelIds.apply(city) + ", \"reason\": \"good rating\"}")
                    .replyWhen("Weather in " + city, city + " 24 C, fits");
        }
        return model;
    }

    private static java.util.function.Supplier<AssistantMessage> toolCall(String tool, String arguments) {
        AssistantMessage message = AssistantMessage.builder()
                .content("")
                .properties(Map.of())
                .toolCalls(List.of(new AssistantMessage.ToolCall("call-" + UUID.randomUUID(), "function", tool,
                        arguments)))
                .build();
        return () -> message;
    }

    public static Agent<String, TripOption> agent(ScriptedChatModel model, TravelMetrics metrics, Database db) {
        return agent(model, metrics, db, new InMemoryCheckpointStore());
    }

    public static Agent<String, TripOption> agent(ScriptedChatModel model, TravelMetrics metrics, Database db,
                                                  CheckpointStore checkpoints) {
        ChatClient client = ChatClient.create(model);
        return TravelAgent.create(client, client, db.flights(), db.hotels(),
                new WeatherTools(RestClient.builder()), checkpoints, metrics);
    }

}
