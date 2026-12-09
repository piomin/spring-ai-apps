package pl.piomin.services.travel;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.checkpoint.FileCheckpointStore;
import org.springframework.ai.agent.test.ScriptedChatModel;
import pl.piomin.services.travel.TravelTestSupport.Database;
import pl.piomin.services.travel.agent.TravelMetrics;
import pl.piomin.services.travel.model.TripOption;
import pl.piomin.services.travel.model.TripOptions;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class CheckpointRestartTests {

    @TempDir
    Path dir;

    @Test
    void shouldResumeRunWaitingForChoiceAfterRestart() {
        Database db = Database.create();
        RunIdentification runId = RunIdentification.random();
        Agent<String, TripOption> beforeRestart = TravelTestSupport.agent(TravelTestSupport.scriptedModel(db),
                new TravelMetrics(new SimpleMeterRegistry()), db, new FileCheckpointStore(dir.toFile()));
        InteractionRequiredException interaction = catchThrowableOfType(InteractionRequiredException.class,
                () -> beforeRestart.result("# Preferences", runId));
        assertThat(((TripOptions) interaction.getPayload()).ranking()).hasSize(3);
        assertThat(dir).isNotEmptyDirectory();

        // a restart: new agent, new store on the same directory, and a model that has nothing to say
        ScriptedChatModel idleModel = new ScriptedChatModel().usage(10, 5);
        Agent<String, TripOption> afterRestart = TravelTestSupport.agent(idleModel,
                new TravelMetrics(new SimpleMeterRegistry()), db, new FileCheckpointStore(dir.toFile()));
        AgentRunResult<TripOption> result = afterRestart.resumeResult(runId, "2");

        assertThat(result.output().destination()).isEqualTo("Lisbon");
        assertThat(result.output().flight()).as("the offers were restored from the checkpoint").isNotNull();
        assertThat(idleModel.getPrompts()).as("no model call after the restart").isEmpty();
        assertThat(result.usage().getTotalTokens()).as("usage restored from the checkpoint")
                .isEqualTo((2 + 3 * 5) * 15);
        assertThat(dir).as("the checkpoint is deleted once the run completes").isEmptyDirectory();
    }

}
