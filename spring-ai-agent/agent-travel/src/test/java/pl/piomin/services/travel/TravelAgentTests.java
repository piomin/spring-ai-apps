package pl.piomin.services.travel;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.test.ScriptedChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import pl.piomin.services.travel.TravelTestSupport.Database;
import pl.piomin.services.travel.agent.TravelMetrics;
import pl.piomin.services.travel.model.TripOption;
import pl.piomin.services.travel.model.TripOptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class TravelAgentTests {

    private final Database db = Database.create();
    private final MeterRegistry registry = new SimpleMeterRegistry();

    private TripOptions waitingOptions(Agent<String, TripOption> agent, RunIdentification runId) {
        InteractionRequiredException interaction = catchThrowableOfType(InteractionRequiredException.class,
                () -> agent.result("# Preferences\n- warm, old towns", runId));
        assertThat(interaction).isNotNull();
        return (TripOptions) interaction.getPayload();
    }

    @Test
    void shouldChooseFlightAndHotelFromTheListsAndWaitForUser() {
        ScriptedChatModel model = TravelTestSupport.scriptedModel(db);
        Agent<String, TripOption> agent = TravelTestSupport.agent(model, new TravelMetrics(registry), db);
        RunIdentification runId = RunIdentification.random();

        TripOptions options = waitingOptions(agent, runId);

        assertThat(options.ranking()).hasSize(3);
        TripOption rome = options.ranking().getFirst();
        assertThat(rome.destination()).isEqualTo("Rome");
        // the offers are the rows of the database, the ones whose ids the model chose
        assertThat(rome.flight()).isEqualTo(db.flights().findByRoute("Warsaw", "Rome").get(1));
        assertThat(rome.hotel()).isEqualTo(db.hotels().findByCity("Rome").getFirst());
        // the specialists got the options from the tools, with the criteria taken from the preferences
        Prompt romeFlights = model.getPrompts().stream()
                .filter(p -> p.getContents().contains("Flights from Warsaw to Rome")).findFirst().orElseThrow();
        assertThat(romeFlights.getContents()).contains("return price up to 1200 PLN", "at most 1 stop(s)",
                "no departure before 08:00", "duration up to 5 h");
        Prompt romeHotels = model.getPrompts().stream()
                .filter(p -> p.getContents().contains("Hotels in Rome")).findFirst().orElseThrow();
        assertThat(romeHotels.getContents()).contains("price up to 500 PLN per night", "rating at least 8.0",
                "breakfast included");
        // the advisor got the real flight and hotel, not what a model says about them
        Prompt advisorPrompt = model.getPrompts().stream()
                .filter(p -> p.getContents().contains("travel advisor")).findFirst().orElseThrow();
        assertThat(advisorPrompt.getContents()).contains("Flight: " + rome.flight().describe(),
                "Hotel: " + rome.hotel().describe(), "Weather: Athens 24 C, fits");

        AgentRunResult<TripOption> result = agent.resumeResult(runId, "2");

        assertThat(result.output().destination()).isEqualTo("Lisbon");
        assertThat(result.output().flight()).isEqualTo(db.flights().findByRoute("Warsaw", "Lisbon").get(1));
        // analyst, advisor and per city: flights 2 calls (tool, choice), hotels 2, weather 1; 15 tokens each
        assertThat(result.usage().getTotalTokens()).isEqualTo((2 + 3 * 5) * 15);
        assertThat(count("travel.agent.started", "agent", "travel")).isEqualTo(1);
        assertThat(count("travel.agent.resumed", "agent", "travel")).isEqualTo(1);
        assertThat(count("travel.agent.started", "agent", "flights")).isEqualTo(3);
        assertThat(count("travel.agent.started", "agent", "hotels")).isEqualTo(3);
        assertThat(count("travel.agent.started", "agent", "weather")).isEqualTo(3);
        assertThat(count("travel.model.calls", "agent", "flights")).isEqualTo(6);
        assertThat(count("travel.model.calls", "agent", "weather")).isEqualTo(3);
        assertThat(count("travel.model.tokens", "agent", "flights", "type", "prompt")).isEqualTo(60);
        assertThat(count("travel.model.tokens", "agent", "advisor", "type", "completion")).isEqualTo(5);
    }

    @Test
    void shouldAskAgainForUnknownChoice() {
        Agent<String, TripOption> agent = TravelTestSupport.agent(TravelTestSupport.scriptedModel(db),
                new TravelMetrics(registry), db);
        RunIdentification runId = RunIdentification.random();
        waitingOptions(agent, runId);

        InteractionRequiredException again = catchThrowableOfType(InteractionRequiredException.class,
                () -> agent.resumeResult(runId, "Paris"));

        assertThat(again).isNotNull();
        assertThat(agent.resumeResult(again.getRunId(), "athens").output().destination()).isEqualTo("Athens");
    }

    @Test
    void shouldNotTrustFlightIdOfAnotherRoute() {
        // for Rome the model picks a flight to Lisbon
        long lisbonFlight = db.flights().findByRoute("Warsaw", "Lisbon").getFirst().id();
        ScriptedChatModel model = TravelTestSupport.scriptedModel(
                city -> city.equals("Rome") ? lisbonFlight : TravelTestSupport.secondFlight(db).apply(city),
                TravelTestSupport.firstHotel(db));
        Agent<String, TripOption> agent = TravelTestSupport.agent(model, new TravelMetrics(registry), db);

        TripOptions options = waitingOptions(agent, RunIdentification.random());

        TripOption rome = options.ranking().getFirst();
        assertThat(rome.destination()).isEqualTo("Rome");
        assertThat(rome.flight()).as("a flight of another route is not an offer").isNull();
        assertThat(rome.hotel()).isNotNull();
        assertThat(options.ranking().get(1).flight()).isNotNull();
    }

    @Test
    void shouldNotTrustMadeUpHotelId() {
        ScriptedChatModel model = TravelTestSupport.scriptedModel(TravelTestSupport.secondFlight(db),
                city -> city.equals("Athens") ? 987_654L : TravelTestSupport.firstHotel(db).apply(city));
        Agent<String, TripOption> agent = TravelTestSupport.agent(model, new TravelMetrics(registry), db);

        TripOptions options = waitingOptions(agent, RunIdentification.random());

        TripOption athens = options.ranking().getLast();
        assertThat(athens.destination()).isEqualTo("Athens");
        assertThat(athens.hotel()).isNull();
        assertThat(athens.flight()).isNotNull();
    }

    private double count(String name, String... tags) {
        return registry.get(name).tags(tags).counter().count();
    }

}
