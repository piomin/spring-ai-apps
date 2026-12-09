package pl.piomin.services.travel;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.ai.agent.checkpoint.FileCheckpointStore;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;
import org.springframework.web.client.RestClient;
import pl.piomin.services.travel.agent.TravelAgent;
import pl.piomin.services.travel.agent.TravelMetrics;
import pl.piomin.services.travel.data.FlightRepository;
import pl.piomin.services.travel.data.HotelRepository;
import pl.piomin.services.travel.model.TripOption;
import pl.piomin.services.travel.service.PreferencesProfiles;
import pl.piomin.services.travel.tools.WeatherTools;

@Configuration
@EnableConfigurationProperties(TravelProperties.class)
public class TravelConfig {

    @Bean
    CheckpointStore checkpointStore(TravelProperties properties) {
        return new FileCheckpointStore(properties.checkpointDir());
    }

    @Bean
    PreferencesProfiles preferencesProfiles(ResourceLoader resourceLoader, TravelProperties properties) {
        return new PreferencesProfiles(resourceLoader, properties.profilesLocation());
    }

    @Bean
    Agent<String, TripOption> travelAgent(ChatModel chatModel, FlightRepository flights, HotelRepository hotels,
                                          RestClient.Builder restClientBuilder, CheckpointStore checkpointStore,
                                          TravelMetrics metrics, TravelProperties properties) {
        return TravelAgent.create(client(chatModel, properties.model().reasoning()),
                client(chatModel, properties.model().fast()), flights, hotels,
                new WeatherTools(restClientBuilder), checkpointStore, metrics);
    }

    private static ChatClient client(ChatModel chatModel, String model) {
        return ChatClient.builder(chatModel)
                .defaultOptions(OpenAiChatOptions.builder().model(model))
                .build();
    }

}
