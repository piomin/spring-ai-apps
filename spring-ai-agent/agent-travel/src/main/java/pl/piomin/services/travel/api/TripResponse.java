package pl.piomin.services.travel.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import pl.piomin.services.travel.model.TripOption;
import pl.piomin.services.travel.model.TripOptions;

/**
 * @param runId identifies the trip in the next request
 * @param recommendation the ranking with the flight and the hotel of every option, while {@link TripStatus#WAITING_FOR_CHOICE waiting}
 * @param chosen the destination chosen by the user, when {@link TripStatus#COMPLETED completed}
 * @param usage the tokens used by the whole run, when completed
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TripResponse(String runId, TripStatus status, TripOptions recommendation,
                           TripOption chosen, TokenUsage usage) {

    public static TripResponse waiting(String runId, TripOptions recommendation) {
        return new TripResponse(runId, TripStatus.WAITING_FOR_CHOICE, recommendation, null, null);
    }

    public static TripResponse completed(String runId, TripOption chosen, TokenUsage usage) {
        return new TripResponse(runId, TripStatus.COMPLETED, null, chosen, usage);
    }

}
