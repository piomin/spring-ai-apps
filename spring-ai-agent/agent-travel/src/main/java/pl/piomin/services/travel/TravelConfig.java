package pl.piomin.services.travel;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import pl.piomin.services.travel.agent.TravelAgent;
import pl.piomin.services.travel.model.Recommendation;
import pl.piomin.services.travel.search.FlightSearch;
import pl.piomin.services.travel.search.HotelSearch;
import pl.piomin.services.travel.tools.FlightTools;
import pl.piomin.services.travel.tools.HotelTools;
import pl.piomin.services.travel.tools.WeatherTools;

@Configuration
public class TravelConfig {

    @Bean
    Agent<String, Recommendation> travelAgent(ChatModel chatModel, FlightSearch flightSearch,
                                              HotelSearch hotelSearch, RestClient.Builder restClientBuilder,
                                              @Value("${travel.model.reasoning}") String reasoningModel,
                                              @Value("${travel.model.fast}") String fastModel) {
        return TravelAgent.create(client(chatModel, reasoningModel), client(chatModel, fastModel),
                new FlightTools(flightSearch), new HotelTools(hotelSearch), new WeatherTools(restClientBuilder));
    }

    private static ChatClient client(ChatModel chatModel, String model) {
        return ChatClient.builder(chatModel)
                .defaultOptions(OpenAiChatOptions.builder().model(model))
                .build();
    }

}
