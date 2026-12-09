package pl.piomin.services.travel.agent;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.checkpoint.CheckpointFeature;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.ai.agent.ExecutionContextPropagation;
import org.springframework.ai.agent.ParallelExecution;
import org.springframework.ai.agent.SelectionPolicy;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.model.Recommendation;
import pl.piomin.services.travel.model.TripCriteria;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Picks the best destination for a trip: an analyst turns the preferences into criteria and candidates, flights, hotels
 * and weather agents check every candidate in parallel, an advisor ranks the results, and finally the run waits for
 * the user to choose one of them. The run is interrupted there, and resumed with the answer of the user.
 */
public final class TravelAgent {

    private static final String ANALYST_PROMPT = """
            You analyse travel preferences written in Markdown. Extract the departure city and the trip dates
            (ISO yyyy-MM-dd), summarise the preferences in two sentences, and propose exactly three candidate
            destination cities that fit them. Candidates are city names only.""";

    private static final String FLIGHTS_PROMPT = """
            You check flights. Use the tool to find the cheapest return flight and answer with one short line
            containing the price in PLN and the duration.""";

    private static final String HOTELS_PROMPT = """
            You check hotels. Use the tool to find the best hotel and answer with one short line containing the
            price per night in PLN and the rating.""";

    private static final String WEATHER_PROMPT = """
            You check the weather. Use the tool and answer with one short line containing the temperature and
            the precipitation.""";

    private static final String ADVISOR_PROMPT = """
            You are a travel advisor. Rank the destinations from the best to the worst for the traveller,
            weighing their preferences against flight price, hotel price and weather. Give a one-sentence reason
            for each destination and a short summary.""";

    private static final ParameterizedTypeReference<String> ANSWER = ParameterizedTypeReference.forType(String.class);

    private TravelAgent() {
    }

    /**
     * @param reasoning client for the analyst and the advisor, which need a stronger model
     * @param fast client for the flights, hotels and weather agents, which only call a tool
     * @param checkpoints keeps the state of the run interrupted while waiting for the user
     * @param metrics counts the agents started and the model calls and tokens
     */
    public static Agent<String, RankedDestination> create(ChatClient reasoning, ChatClient fast, Object flightTools,
                                                          Object hotelTools, Object weatherTools,
                                                          CheckpointStore checkpoints, TravelMetrics metrics) {
        Agent<String, TripCriteria> analyst = ChatClientAgent.of(
                reasoning.mutate().defaultSystem(ANALYST_PROMPT).build(), TripCriteria.class);
        Agent<String, String> flights = specialist(fast, FLIGHTS_PROMPT, flightTools);
        Agent<String, String> hotels = specialist(fast, HOTELS_PROMPT, hotelTools);
        Agent<String, String> weather = specialist(fast, WEATHER_PROMPT, weatherTools);
        Agent<String, Recommendation> advisor = ChatClientAgent.of(
                reasoning.mutate().defaultSystem(ADVISOR_PROMPT).build(), Recommendation.class);

        Graph<String, RankedDestination> graph = Graph
                .sequence(AgentNodes.subAgent("analyst", analyst, ExecutionContextPropagation.ISOLATED))
                .then(researchNode(flights, hotels, weather))
                .then(AgentNodes.subAgent("advisor", advisor, ExecutionContextPropagation.ISOLATED))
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

    private static Agent<String, String> specialist(ChatClient fast, String prompt, Object tools) {
        return ChatClientAgent.of(fast.mutate().defaultSystem(prompt).defaultTools(tools).build());
    }

    /**
     * Interrupts the run with the recommendation, until resumed with the choice of the user: the position or the name
     * of a destination. An answer matching none of them interrupts the run again.
     */
    private static Node<Recommendation, RankedDestination> chooseNode() {
        return AgentNodes.builder("choose")
                .inputType(Recommendation.class)
                .outputType(RankedDestination.class)
                .action((recommendation, ctx) -> {
                    String answer = ctx.consumeResumeValue(ANSWER);
                    return Optional.ofNullable(answer)
                            .flatMap(a -> find(recommendation, a))
                            .orElseThrow(() -> new InteractionRequiredException(recommendation, ctx.getRunId(),
                                    ctx.getPath() + "choose"));
                })
                .build();
    }

    static Optional<RankedDestination> find(Recommendation recommendation, String answer) {
        String text = answer.strip();
        return recommendation.ranking().stream()
                .filter(d -> text.equals(String.valueOf(d.position())) || text.equalsIgnoreCase(d.destination()))
                .findFirst();
    }

    /**
     * The number of candidates is known only after the analyst ran, so the branches are created here and not with
     * {@link AgentNodes#parallel}, which takes a fixed list of nodes.
     */
    private static Node<TripCriteria, String> researchNode(Agent<String, String> flights,
                                                           Agent<String, String> hotels,
                                                           Agent<String, String> weather) {
        return AgentNodes.builder("research")
                .inputType(TripCriteria.class)
                .outputType(String.class)
                .action((criteria, ctx) -> {
                    List<ParallelExecution.Branch<String>> branches = new ArrayList<>();
                    for (String city : criteria.candidates()) {
                        String dates = "%s to %s".formatted(criteria.startDate(), criteria.endDate());
                        String route = "from %s to %s, %s".formatted(criteria.departureCity(), city, dates);
                        branches.add(branch(city + "-flights", flights, "Flights " + route));
                        branches.add(branch(city + "-hotels", hotels, "Hotels in %s, %s".formatted(city, dates)));
                        branches.add(branch(city + "-weather", weather, "Weather in %s, %s".formatted(city, dates)));
                    }
                    List<String> results = ParallelExecution.execute(ctx, "research", branches,
                            SelectionPolicy.all(), ExecutionContextPropagation.ISOLATED);
                    StringBuilder report = new StringBuilder("Traveller preferences: ")
                            .append(criteria.summary()).append("\n");
                    for (int i = 0; i < branches.size(); i++) {
                        report.append("- ").append(branches.get(i).name()).append(": ")
                                .append(results.get(i)).append("\n");
                    }
                    return report.toString();
                })
                .build();
    }

    private static ParallelExecution.Branch<String> branch(String name, Agent<String, String> agent, String input) {
        return new ParallelExecution.Branch<>(name,
                ctx -> agent.nestedResult(input, ctx, "agent", ExecutionContextPropagation.ISOLATED).output());
    }

}
