package pl.piomin.services.travel.agent;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.ExecutionContextPropagation;
import org.springframework.ai.agent.ParallelExecution;
import org.springframework.ai.agent.SelectionPolicy;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import pl.piomin.services.travel.model.Recommendation;
import pl.piomin.services.travel.model.TripCriteria;

import java.util.ArrayList;
import java.util.List;

/**
 * Picks the best destination for a trip: an analyst turns the preferences into criteria and candidates, flights, hotels
 * and weather agents check every candidate in parallel, and an advisor ranks the results.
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

    private TravelAgent() {
    }

    /**
     * @param reasoning client for the analyst and the advisor, which need a stronger model
     * @param fast client for the flights, hotels and weather agents, which only call a tool
     */
    public static Agent<String, Recommendation> create(ChatClient reasoning, ChatClient fast, Object flightTools,
                                                       Object hotelTools, Object weatherTools) {
        Agent<String, TripCriteria> analyst = ChatClientAgent.of(
                reasoning.mutate().defaultSystem(ANALYST_PROMPT).build(), TripCriteria.class);
        Agent<String, String> flights = specialist(fast, FLIGHTS_PROMPT, flightTools);
        Agent<String, String> hotels = specialist(fast, HOTELS_PROMPT, hotelTools);
        Agent<String, String> weather = specialist(fast, WEATHER_PROMPT, weatherTools);
        Agent<String, Recommendation> advisor = ChatClientAgent.of(
                reasoning.mutate().defaultSystem(ADVISOR_PROMPT).build(), Recommendation.class);

        Graph<String, Recommendation> graph = Graph
                .sequence(AgentNodes.subAgent("analyst", analyst, ExecutionContextPropagation.ISOLATED))
                .then(researchNode(flights, hotels, weather))
                .then(AgentNodes.subAgent("advisor", advisor, ExecutionContextPropagation.ISOLATED))
                .build();
        return GraphAgent.builder(graph).build();
    }

    private static Agent<String, String> specialist(ChatClient fast, String prompt, Object tools) {
        return ChatClientAgent.of(fast.mutate().defaultSystem(prompt).defaultTools(tools).build());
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
