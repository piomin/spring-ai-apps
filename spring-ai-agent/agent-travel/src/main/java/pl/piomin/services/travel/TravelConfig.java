package pl.piomin.services.travel;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.ai.agent.checkpoint.InMemoryCheckpointStore;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import pl.piomin.services.travel.agent.TravelAgent;
import pl.piomin.services.travel.agent.TravelMetrics;
import pl.piomin.services.travel.model.RankedDestination;
import pl.piomin.services.travel.search.FlightSearch;
import pl.piomin.services.travel.search.HotelSearch;
import pl.piomin.services.travel.tools.FlightTools;
import pl.piomin.services.travel.tools.HotelTools;
import pl.piomin.services.travel.tools.WeatherTools;

@Configuration
public class TravelConfig {

    @Bean
    CheckpointStore checkpointStore() {
        return new InMemoryCheckpointStore();
    }

    @Bean
    Agent<String, RankedDestination> travelAgent(ChatModel chatModel, FlightSearch flightSearch,
                                              HotelSearch hotelSearch, RestClient.Builder restClientBuilder,
                                              CheckpointStore checkpointStore, TravelMetrics metrics,
                                              @Value("${travel.model.reasoning}") String reasoningModel,
                                              @Value("${travel.model.fast}") String fastModel) {
        return TravelAgent.create(client(chatModel, reasoningModel), client(chatModel, fastModel),
                new FlightTools(flightSearch), new HotelTools(hotelSearch), new WeatherTools(restClientBuilder), checkpointStore, metrics);
    }

    private static ChatClient client(ChatModel chatModel, String model) {
        return ChatClient.builder(chatModel)
                .defaultOptions(OpenAiChatOptions.builder().model(model))
                .build();
    }

}
