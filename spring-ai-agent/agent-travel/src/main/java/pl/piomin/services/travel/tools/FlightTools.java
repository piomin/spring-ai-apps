package pl.piomin.services.travel.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import pl.piomin.services.travel.data.FlightRepository;
import pl.piomin.services.travel.model.FlightOption;

import java.util.List;

public class FlightTools {

    private static final Logger log = LoggerFactory.getLogger(FlightTools.class);

    private final FlightRepository flights;

    public FlightTools(FlightRepository flights) {
        this.flights = flights;
    }

    @Tool(description = "Returns all the return flight options between two cities, to choose from")
    public List<FlightOption> searchFlights(
            @ToolParam(description = "departure city") String from,
            @ToolParam(description = "destination city") String to) {
        List<FlightOption> options = flights.findByRoute(from, to);
        log.info("Found {} flights {} -> {}", options.size(), from, to);
        return options;
    }

}
