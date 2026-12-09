package pl.piomin.services.travel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.chat.metadata.DefaultUsage;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.model.Recommendation;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TravelRunnerTests {

    @TempDir
    Path dir;

    @Test
    @SuppressWarnings("unchecked")
    void shouldAskAgainUntilUserChoosesKnownDestination() throws Exception {
        Path preferences = Files.writeString(dir.resolve("preferences.md"), "# Preferences");
        Recommendation recommendation = new Recommendation(
                List.of(new RankedDestination(1, "Rome", "Warm")), "Rome wins");
        RankedDestination rome = recommendation.ranking().getFirst();
        Agent<String, RankedDestination> agent = mock(Agent.class);
        RunIdentification runId = RunIdentification.random();
        InteractionRequiredException interaction = new InteractionRequiredException(recommendation, runId, "choose");
        when(agent.result(any(String.class), any(RunIdentification.class))).thenThrow(interaction);
        when(agent.resumeResult(runId, "Paris")).thenThrow(interaction);
        when(agent.resumeResult(runId, "1")).thenReturn(
                new AgentRunResult<>(runId, rome, List.of(), new DefaultUsage(10, 5)));
        ByteArrayOutputStream captured = new ByteArrayOutputStream();

        new TravelRunner(agent, preferences, new BufferedReader(new StringReader("Paris\n1\n")),
                new PrintStream(captured)).run(null);

        assertThat(captured.toString()).contains("1. Rome - Warm", "Unknown choice: Paris", "You chose Rome");
    }

}
