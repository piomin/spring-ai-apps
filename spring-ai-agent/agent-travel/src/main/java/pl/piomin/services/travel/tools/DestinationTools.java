package pl.piomin.services.travel.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import pl.piomin.services.travel.data.FlightRepository;

import java.util.List;

public class DestinationTools {

    private static final Logger log = LoggerFactory.getLogger(DestinationTools.class);

    private final FlightRepository flights;

    public DestinationTools(FlightRepository flights) {
        this.flights = flights;
    }

    @Tool(description = "Returns the destination cities that can be flown to from the departure city")
    public List<String> listDestinations(@ToolParam(description = "departure city") String departureCity) {
        List<String> destinations = flights.findDestinations(departureCity);
        log.info("{} destinations from {}", destinations.size(), departureCity);
        return destinations;
    }

}
