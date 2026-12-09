package pl.piomin.services.travel;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.test.ScriptedChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import pl.piomin.services.travel.agent.TravelMetrics;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.model.Recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class TravelAgentTests {

    private final MeterRegistry registry = new SimpleMeterRegistry();
    private final ScriptedChatModel model = TravelTestSupport.scriptedModel();

    private Agent<String, RankedDestination> agent() {
        return TravelTestSupport.agent(model, new TravelMetrics(registry));
    }

    @Test
    void shouldWaitForUserAfterRankingAndResumeWithChoice() {
        Agent<String, RankedDestination> agent = agent();
        RunIdentification runId = RunIdentification.random();

        InteractionRequiredException interaction = catchThrowableOfType(InteractionRequiredException.class,
                () -> agent.result("# Preferences\n- warm, old towns", runId));

        assertThat(interaction).isNotNull();
        Recommendation recommendation = (Recommendation) interaction.getPayload();
        assertThat(recommendation.ranking()).hasSize(3);
        Prompt advisorPrompt = model.getPrompts().stream()
                .filter(p -> p.getContents().contains("travel advisor"))
                .findFirst().orElseThrow();
        assertThat(advisorPrompt.getContents())
                .contains("Lisbon-flights: Lisbon flight 800 PLN", "Rome-hotels: Rome hotel 400 PLN",
                        "Athens-weather: Athens 24 C");

        AgentRunResult<RankedDestination> result = agent.resumeResult(runId, "2");

        assertThat(result.output().destination()).isEqualTo("Lisbon");
        // analyst + 9 specialist calls + advisor, 15 tokens each
        assertThat(result.usage().getTotalTokens()).isEqualTo(11 * 15);
        assertThat(count("travel.agent.started", "agent", "travel")).isEqualTo(1);
        assertThat(count("travel.agent.resumed", "agent", "travel")).isEqualTo(1);
        assertThat(count("travel.agent.started", "agent", "analyst")).isEqualTo(1);
        assertThat(count("travel.agent.started", "agent", "flights")).isEqualTo(3);
        assertThat(count("travel.agent.started", "agent", "hotels")).isEqualTo(3);
        assertThat(count("travel.agent.started", "agent", "weather")).isEqualTo(3);
        assertThat(count("travel.agent.started", "agent", "advisor")).isEqualTo(1);
        assertThat(count("travel.model.calls", "agent", "flights")).isEqualTo(3);
        assertThat(count("travel.model.tokens", "agent", "flights", "type", "prompt")).isEqualTo(30);
        assertThat(count("travel.model.tokens", "agent", "advisor", "type", "completion")).isEqualTo(5);
    }

    @Test
    void shouldAskAgainForUnknownChoice() {
        Agent<String, RankedDestination> agent = agent();
        RunIdentification runId = RunIdentification.random();
        catchThrowableOfType(InteractionRequiredException.class, () -> agent.result("# Preferences", runId));

        InteractionRequiredException again = catchThrowableOfType(InteractionRequiredException.class,
                () -> agent.resumeResult(runId, "Paris"));

        assertThat(again).isNotNull();
        assertThat(agent.resumeResult(again.getRunId(), "athens").output().destination()).isEqualTo("Athens");
    }

    private double count(String name, String... tags) {
        return registry.get(name).tags(tags).counter().count();
    }

}
