package pl.piomin.services.travel.agent;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.ExecutionContextPropagation;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.ParallelExecution;
import org.springframework.ai.agent.SelectionPolicy;
import org.springframework.ai.agent.checkpoint.CheckpointFeature;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.core.ParameterizedTypeReference;
import pl.piomin.services.travel.data.FlightRepository;
import pl.piomin.services.travel.data.HotelRepository;
import pl.piomin.services.travel.model.DestinationOffer;
import pl.piomin.services.travel.model.FlightChoice;
import pl.piomin.services.travel.model.FlightOption;
import pl.piomin.services.travel.model.HotelChoice;
import pl.piomin.services.travel.model.HotelOption;
import pl.piomin.services.travel.model.Recommendation;
import pl.piomin.services.travel.model.ResearchResult;
import pl.piomin.services.travel.model.TripCriteria;
import pl.piomin.services.travel.model.TripOption;
import pl.piomin.services.travel.model.TripOptions;
import pl.piomin.services.travel.tools.DestinationTools;
import pl.piomin.services.travel.tools.FlightTools;
import pl.piomin.services.travel.tools.HotelTools;
import pl.piomin.services.travel.tools.WeatherTools;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Picks the best trip for a traveller. An analyst takes the preferences apart into criteria for the flight, the hotel
 * and the weather, and proposes candidate destinations. For every candidate a flights, a hotels and a weather agent
 * work in parallel: the first two get all the options from the database and choose the one that fits the criteria. An
 * advisor ranks the destinations, and finally the run waits for the user to choose one. The run is interrupted there,
 * and resumed with the answer of the user.
 */
public final class TravelAgent {

    private static final String ANALYST_PROMPT = """
            You analyse travel preferences written in Markdown and take them apart for the agents that search for
            flights, hotels and weather.
            - Extract the departure city, the trip dates (ISO yyyy-MM-dd) and a two-sentence summary.
            - Fill a criterion only if the traveller said it, otherwise leave it out. Times are 24h HH:mm. Put anything
              else that matters for the choice into 'notes'.
            - If the budget is given as a total, split it: about 40% for the flight (return price), the rest divided
              by the number of nights for the hotel (price per night).
            - Call listDestinations for the departure city, then propose exactly three candidate destinations that
              fit the preferences. Use only cities returned by the tool, spelled the same way.""";

    private static final String FLIGHTS_PROMPT = """
            You choose a flight for a traveller. Call searchFlights once, it returns ALL the options of the route.
            Compare them with the criteria: price, number of stops, departure time and duration. Choose the best one
            and answer with its id and a one-sentence reason. If no option meets every criterion, choose the closest
            one and say what it misses. Use only ids returned by the tool.""";

    private static final String HOTELS_PROMPT = """
            You choose a hotel for a traveller. Call searchHotels once, it returns ALL the hotels of the city.
            Compare them with the criteria: price per night, rating, stars, distance to the center and breakfast.
            Choose the best one and answer with its id and a one-sentence reason. If no hotel meets every criterion,
            choose the closest one and say what it misses. Use only ids returned by the tool.""";

    private static final String WEATHER_PROMPT = """
            You check the weather. Use the tool and answer with one short line containing the temperature and the
            precipitation, and whether it fits the temperature the traveller prefers.""";

    private static final String ADVISOR_PROMPT = """
            You are a travel advisor. For every destination you get the flight and the hotel that were already chosen,
            and the weather. Rank the destinations from the best to the worst for the traveller, weighing their
            preferences, the total cost (the flight plus the nights in the hotel), the comfort and the weather. Give a
            one-sentence reason for each destination and a short summary. Write the destinations exactly as given.""";

    private static final ParameterizedTypeReference<String> ANSWER = ParameterizedTypeReference.forType(String.class);

    private TravelAgent() {
    }

    /**
     * @param reasoning client for the analyst and the advisor, which need a stronger model
     * @param fast client for the flights, hotels and weather agents, which choose from a list or call a tool
     * @param checkpoints keeps the state of the run interrupted while waiting for the user
     * @param metrics counts the agents started and the model calls and tokens
     */
    public static Agent<String, TripOption> create(ChatClient reasoning, ChatClient fast, FlightRepository flights,
                                                   HotelRepository hotels, WeatherTools weatherTools,
                                                   CheckpointStore checkpoints, TravelMetrics metrics) {
        Agent<String, TripCriteria> analyst = ChatClientAgent.of(reasoning.mutate().defaultSystem(ANALYST_PROMPT)
                .defaultTools(new DestinationTools(flights)).build(), TripCriteria.class);
        Agent<String, FlightChoice> flightsAgent = ChatClientAgent.of(fast.mutate().defaultSystem(FLIGHTS_PROMPT)
                .defaultTools(new FlightTools(flights)).build(), FlightChoice.class);
        Agent<String, HotelChoice> hotelsAgent = ChatClientAgent.of(fast.mutate().defaultSystem(HOTELS_PROMPT)
                .defaultTools(new HotelTools(hotels)).build(), HotelChoice.class);
        Agent<String, String> weatherAgent = ChatClientAgent.of(fast.mutate().defaultSystem(WEATHER_PROMPT)
                .defaultTools(weatherTools).build());
        Agent<String, Recommendation> advisor = ChatClientAgent.of(
                reasoning.mutate().defaultSystem(ADVISOR_PROMPT).build(), Recommendation.class);

        Graph<String, TripOption> graph = Graph
                .sequence(AgentNodes.subAgent("analyst", analyst, ExecutionContextPropagation.ISOLATED))
                .then(researchNode(flightsAgent, hotelsAgent, weatherAgent, flights, hotels))
                .then(advisorNode(advisor))
                .then(chooseNode())
                .build();
        return GraphAgent.builder(graph)
                .enable(new CheckpointFeature(checkpoints))
                .listener(TravelLogging.nodes())
                .listener(TravelLogging.models())
                .listener(metrics.lifecycle())
                .listener(metrics.models())
                .build();
    }

    /**
     * The number of candidates is known only after the analyst ran, so the branches are created here and not with
     * {@link AgentNodes#parallel}, which takes a fixed list of nodes. The agents answer with the id of the option they
     * chose, and the option itself is read back from the database, so a made-up id gives no offer instead of a wrong
     * one.
     */
    private static Node<TripCriteria, ResearchResult> researchNode(Agent<String, FlightChoice> flightsAgent,
                                                                   Agent<String, HotelChoice> hotelsAgent,
                                                                   Agent<String, String> weatherAgent,
                                                                   FlightRepository flights, HotelRepository hotels) {
        return AgentNodes.builder("research")
                .inputType(TripCriteria.class)
                .outputType(ResearchResult.class)
                .action((criteria, ctx) -> {
                    List<String> cities = criteria.candidates().stream().map(String::strip).distinct().toList();
                    String dates = "%s to %s".formatted(criteria.startDate(), criteria.endDate());
                    List<ParallelExecution.Branch<Object>> branches = new ArrayList<>();
                    for (String city : cities) {
                        branches.add(branch(city + "-flights", flightsAgent, "Flights from %s to %s, %s. Criteria: %s"
                                .formatted(criteria.departureCity(), city, dates, criteria.flights().describe())));
                        branches.add(branch(city + "-hotels", hotelsAgent, "Hotels in %s, %s. Criteria: %s"
                                .formatted(city, dates, criteria.hotels().describe())));
                        branches.add(branch(city + "-weather", weatherAgent, "Weather in %s, %s. Preferred: %s"
                                .formatted(city, dates, criteria.weather().describe())));
                    }
                    List<Object> results = ParallelExecution.execute(ctx, "research", branches,
                            SelectionPolicy.all(), ExecutionContextPropagation.ISOLATED);
                    List<DestinationOffer> offers = new ArrayList<>();
                    for (int i = 0; i < cities.size(); i++) {
                        String city = cities.get(i);
                        FlightChoice flightChoice = (FlightChoice) results.get(3 * i);
                        HotelChoice hotelChoice = (HotelChoice) results.get(3 * i + 1);
                        FlightOption flight = flights.findById(flightChoice.flightId())
                                .filter(f -> f.fromCity().equalsIgnoreCase(criteria.departureCity())
                                        && f.toCity().equalsIgnoreCase(city))
                                .orElse(null);
                        HotelOption hotel = hotels.findById(hotelChoice.hotelId())
                                .filter(h -> h.city().equalsIgnoreCase(city))
                                .orElse(null);
                        offers.add(new DestinationOffer(city, flight, flightChoice.reason(), hotel,
                                hotelChoice.reason(), (String) results.get(3 * i + 2)));
                    }
                    return ResearchResult.of(criteria.summary(), offers);
                })
                .build();
    }

    private static <O> ParallelExecution.Branch<Object> branch(String name, Agent<String, O> agent, String input) {
        return new ParallelExecution.Branch<>(name,
                ctx -> agent.nestedResult(input, ctx, "agent", ExecutionContextPropagation.ISOLATED).output());
    }

    /**
     * Runs the advisor on the report and joins its ranking with the offers, so the options carry the real flight and
     * hotel and not what the model says about them.
     */
    private static Node<ResearchResult, TripOptions> advisorNode(Agent<String, Recommendation> advisor) {
        return AgentNodes.builder("advisor")
                .inputType(ResearchResult.class)
                .outputType(TripOptions.class)
                .action((research, ctx) -> {
                    Recommendation recommendation = advisor
                            .nestedResult(research.report(), ctx, "advisor", ExecutionContextPropagation.ISOLATED)
                            .output();
                    return TripOptions.of(recommendation, research.offers());
                })
                .build();
    }

    /**
     * Interrupts the run with the options, until resumed with the choice of the user: the position or the name of a
     * destination. An answer matching none of them interrupts the run again.
     */
    private static Node<TripOptions, TripOption> chooseNode() {
        return AgentNodes.builder("choose")
                .inputType(TripOptions.class)
                .outputType(TripOption.class)
                .action((options, ctx) -> {
                    String answer = ctx.consumeResumeValue(ANSWER);
                    return Optional.ofNullable(answer)
                            .flatMap(options::find)
                            .orElseThrow(() -> new InteractionRequiredException(options, ctx.getRunId(),
                                    ctx.getPath() + "choose"));
                })
                .build();
    }

}
