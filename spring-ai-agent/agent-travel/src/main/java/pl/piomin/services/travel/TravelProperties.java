package pl.piomin.services.travel;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.io.File;

/**
 * @param model the models of the agents
 * @param checkpointDir where the state of the trips waiting for a choice is kept
 * @param profilesLocation where the named preference profiles are
 */
@ConfigurationProperties("travel")
public record TravelProperties(Model model, File checkpointDir,
                               @DefaultValue("classpath:preferences/") String profilesLocation) {

    /**
     * @param reasoning model of the analyst and the advisor
     * @param fast model of the flights, hotels and weather agents
     */
    public record Model(String reasoning, String fast) {
    }

}
