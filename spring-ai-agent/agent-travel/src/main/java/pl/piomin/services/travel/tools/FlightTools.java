package pl.piomin.services.travel.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import pl.piomin.services.travel.search.FlightOffer;
import pl.piomin.services.travel.search.FlightSearch;

public class FlightTools {

    private final FlightSearch flightSearch;

    public FlightTools(FlightSearch flightSearch) {
        this.flightSearch = flightSearch;
    }

    @Tool(description = "Finds the cheapest return flight offer between two cities")
    public FlightOffer findCheapestFlight(
            @ToolParam(description = "departure city") String from,
            @ToolParam(description = "destination city") String to,
            @ToolParam(description = "departure date, ISO yyyy-MM-dd") String startDate,
            @ToolParam(description = "return date, ISO yyyy-MM-dd") String endDate) {
        return flightSearch.cheapest(from, to, startDate, endDate);
    }

}
