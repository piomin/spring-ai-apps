package pl.piomin.services.travel;

import org.springframework.ai.agent.Agent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.model.Recommendation;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads the preferences Markdown file, runs the agent and prints the ranking.
 */
@Component
public class TravelRunner implements ApplicationRunner {

    private final Agent<String, Recommendation> travelAgent;
    private final Path preferencesFile;

    public TravelRunner(Agent<String, Recommendation> travelAgent,
                        @Value("${travel.preferences-file}") Path preferencesFile) {
        this.travelAgent = travelAgent;
        this.preferencesFile = preferencesFile;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Recommendation recommendation = travelAgent.result(Files.readString(preferencesFile)).output();
        for (RankedDestination destination : recommendation.ranking()) {
            System.out.printf("%d. %s - %s%n", destination.position(), destination.destination(),
                    destination.reason());
        }
        System.out.println(recommendation.summary());
    }

}
