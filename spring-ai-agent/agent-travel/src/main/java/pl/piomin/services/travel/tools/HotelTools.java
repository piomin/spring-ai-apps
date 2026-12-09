package pl.piomin.services.travel.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import pl.piomin.services.travel.search.HotelOffer;
import pl.piomin.services.travel.search.HotelSearch;

public class HotelTools {

    private static final Logger log = LoggerFactory.getLogger(HotelTools.class);

    private final HotelSearch hotelSearch;

    public HotelTools(HotelSearch hotelSearch) {
        this.hotelSearch = hotelSearch;
    }

    @Tool(description = "Finds the best value hotel offer in a city")
    public HotelOffer findBestHotel(
            @ToolParam(description = "city") String city,
            @ToolParam(description = "check-in date, ISO yyyy-MM-dd") String startDate,
            @ToolParam(description = "check-out date, ISO yyyy-MM-dd") String endDate) {
        log.info("Searching hotels in {}, {} to {}", city, startDate, endDate);
        return hotelSearch.best(city, startDate, endDate);
    }

}
