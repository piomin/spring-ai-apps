package pl.piomin.services.travel.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import pl.piomin.services.travel.api.TokenUsage;
import pl.piomin.services.travel.api.TripRequest;
import pl.piomin.services.travel.api.TripResponse;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.model.Recommendation;

import java.util.UUID;

/**
 * Runs the travel agent. A run stops with the ranking and waits, in the checkpoint store, until the user chooses a
 * destination.
 */
@Service
public class TravelService {

    private static final Logger log = LoggerFactory.getLogger(TravelService.class);

    private final Agent<String, RankedDestination> travelAgent;
    private final PreferencesProfiles profiles;

    public TravelService(Agent<String, RankedDestination> travelAgent, PreferencesProfiles profiles) {
        this.travelAgent = travelAgent;
        this.profiles = profiles;
    }

    public TripResponse start(TripRequest request) {
        String preferences = preferences(request);
        String id = UUID.randomUUID().toString();
        log.info("Planning a trip, run {}", id);
        try {
            return completed(id, travelAgent.result(preferences, identification(id)));
        }
        catch (InteractionRequiredException interaction) {
            log.info("Run {} is waiting for the user to choose a destination", id);
            return TripResponse.waiting(id, (Recommendation) interaction.getPayload());
        }
    }

    public TripResponse choose(String id, String answer) {
        if (!StringUtils.hasText(answer)) {
            throw TripException.badRequest("The answer is required");
        }
        try {
            return completed(id, travelAgent.resumeResult(identification(id), answer));
        }
        catch (InteractionRequiredException again) {
            log.info("Unknown choice '{}' in run {}, still waiting", answer, id);
            throw TripException.unprocessable(
                    "Unknown choice '%s', answer with a position or a destination name from the ranking"
                            .formatted(answer));
        }
        catch (RunException e) {
            throw TripException.notFound("No trip waiting for a choice with id '%s'".formatted(id));
        }
    }

    private String preferences(TripRequest request) {
        boolean hasText = StringUtils.hasText(request.preferences());
        boolean hasProfile = StringUtils.hasText(request.profile());
        if (hasText == hasProfile) {
            throw TripException.badRequest("Provide either 'preferences' or 'profile'");
        }
        return hasText ? request.preferences() : profiles.load(request.profile());
    }

    private static RunIdentification identification(String id) {
        return new RunIdentification(id, id);
    }

    private static TripResponse completed(String id, AgentRunResult<RankedDestination> result) {
        Usage usage = result.usage();
        TokenUsage tokens = new TokenUsage(usage.getPromptTokens(), usage.getCompletionTokens(),
                usage.getTotalTokens());
        log.info("Run {} finished with {}, tokens: {} prompt + {} completion = {}", id,
                result.output().destination(), tokens.prompt(), tokens.completion(), tokens.total());
        return TripResponse.completed(id, result.output(), tokens);
    }

}
