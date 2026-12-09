package pl.piomin.services.travel.api;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.piomin.services.travel.service.TravelService;

@RestController
@RequestMapping("/trips")
public class TravelController {

    private final TravelService travelService;

    public TravelController(TravelService travelService) {
        this.travelService = travelService;
    }

    /**
     * Plans a trip for the given preferences. Responds when the ranking is ready, waiting for the choice of the user.
     */
    @PostMapping
    public TripResponse start(@RequestBody TripRequest request) {
        return travelService.start(request);
    }

    /**
     * Resumes a trip waiting for a choice.
     */
    @PostMapping("/{runId}/choice")
    public TripResponse choose(@PathVariable String runId, @Valid @RequestBody ChoiceRequest request) {
        return travelService.choose(runId, request.answer());
    }

}
