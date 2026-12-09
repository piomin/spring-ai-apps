package pl.piomin.services.travel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.model.Recommendation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads the preferences Markdown file and runs the agent. The agent stops with the ranking and waits until the user
 * chooses a destination.
 */
@Component
public class TravelRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TravelRunner.class);

    private final Agent<String, RankedDestination> travelAgent;
    private final Path preferencesFile;
    private final BufferedReader in;
    private final PrintStream out;

    @Autowired
    public TravelRunner(Agent<String, RankedDestination> travelAgent,
                        @Value("${travel.preferences-file}") Path preferencesFile) {
        this(travelAgent, preferencesFile, new BufferedReader(new InputStreamReader(System.in)), System.out);
    }

    TravelRunner(Agent<String, RankedDestination> travelAgent, Path preferencesFile, BufferedReader in,
                 PrintStream out) {
        this.travelAgent = travelAgent;
        this.preferencesFile = preferencesFile;
        this.in = in;
        this.out = out;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        String preferences = Files.readString(preferencesFile);
        RunIdentification runId = RunIdentification.random();
        log.info("Planning a trip from {}, run {}", preferencesFile, runId.runId());

        AgentRunResult<RankedDestination> result;
        try {
            result = travelAgent.result(preferences, runId);
        }
        catch (InteractionRequiredException interaction) {
            result = askUser(interaction);
        }

        RankedDestination chosen = result.output();
        out.printf("%nYou chose %s: %s%n", chosen.destination(), chosen.reason());
        Usage usage = result.usage();
        log.info("Run {} finished, tokens: {} prompt + {} completion = {}", runId.runId(), usage.getPromptTokens(),
                usage.getCompletionTokens(), usage.getTotalTokens());
    }

    private AgentRunResult<RankedDestination> askUser(InteractionRequiredException interaction) throws IOException {
        while (true) {
            print((Recommendation) interaction.getPayload());
            out.print("Choose a destination (number or name): ");
            String answer = in.readLine();
            if (answer == null) {
                throw new IllegalStateException("No answer from the user");
            }
            try {
                return travelAgent.resumeResult(interaction.getRunId(), answer);
            }
            catch (InteractionRequiredException again) {
                out.println("Unknown choice: " + answer);
                interaction = again;
            }
        }
    }

    private void print(Recommendation recommendation) {
        out.println();
        for (RankedDestination destination : recommendation.ranking()) {
            out.printf("%d. %s - %s%n", destination.position(), destination.destination(), destination.reason());
        }
        out.println(recommendation.summary());
    }

}
