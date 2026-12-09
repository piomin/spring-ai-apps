package pl.piomin.services.travel.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import pl.piomin.services.travel.data.HotelRepository;
import pl.piomin.services.travel.model.HotelOption;

import java.util.List;

public class HotelTools {

    private static final Logger log = LoggerFactory.getLogger(HotelTools.class);

    private final HotelRepository hotels;

    public HotelTools(HotelRepository hotels) {
        this.hotels = hotels;
    }

    @Tool(description = "Returns all the hotel options in a city, to choose from")
    public List<HotelOption> searchHotels(@ToolParam(description = "city") String city) {
        List<HotelOption> options = hotels.findByCity(city);
        log.info("Found {} hotels in {}", options.size(), city);
        return options;
    }

}
