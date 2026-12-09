package pl.piomin.services.travel.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.ai.agent.test.ScriptedChatModel;
import pl.piomin.services.travel.TravelTestSupport;
import pl.piomin.services.travel.agent.TravelMetrics;
import pl.piomin.services.travel.api.TripRequest;
import pl.piomin.services.travel.api.TripResponse;
import pl.piomin.services.travel.api.TripStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TravelServiceTests {

    private final ScriptedChatModel model = TravelTestSupport.scriptedModel();
    private final TravelService service = new TravelService(
            TravelTestSupport.agent(model, new TravelMetrics(new SimpleMeterRegistry())),
            new PreferencesProfiles(new DefaultResourceLoader(), "classpath:preferences/"));

    @Test
    void shouldWaitForChoiceAndCompleteIt() {
        TripResponse waiting = service.start(new TripRequest("# Preferences\n- warm", null));

        assertThat(waiting.status()).isEqualTo(TripStatus.WAITING_FOR_CHOICE);
        assertThat(waiting.runId()).isNotBlank();
        assertThat(waiting.recommendation().ranking()).hasSize(3);
        assertThat(waiting.chosen()).isNull();

        TripResponse completed = service.choose(waiting.runId(), "2");

        assertThat(completed.status()).isEqualTo(TripStatus.COMPLETED);
        assertThat(completed.runId()).isEqualTo(waiting.runId());
        assertThat(completed.chosen().destination()).isEqualTo("Lisbon");
        assertThat(completed.usage().total()).isEqualTo(11 * 15);
    }

    @Test
    void shouldUseProfileByName() {
        TripResponse waiting = service.start(new TripRequest(null, "city-break"));

        assertThat(waiting.status()).isEqualTo(TripStatus.WAITING_FOR_CHOICE);
        assertThat(model.getPrompts().stream().anyMatch(p -> p.getContents().contains("Departing from Warsaw")))
                .isTrue();
    }

    @Test
    void shouldKeepWaitingAfterUnknownChoice() {
        TripResponse waiting = service.start(new TripRequest("# Preferences", null));

        assertThatThrownBy(() -> service.choose(waiting.runId(), "Paris"))
                .isInstanceOfSatisfying(TripException.class,
                        e -> assertThat(e.getStatus().value()).isEqualTo(422));

        assertThat(service.choose(waiting.runId(), "athens").chosen().destination()).isEqualTo("Athens");
    }

    @Test
    void shouldRejectUnknownAndCompletedRun() {
        assertThatThrownBy(() -> service.choose("no-such-run", "1"))
                .isInstanceOfSatisfying(TripException.class,
                        e -> assertThat(e.getStatus().value()).isEqualTo(404));

        TripResponse waiting = service.start(new TripRequest("# Preferences", null));
        service.choose(waiting.runId(), "1");

        assertThatThrownBy(() -> service.choose(waiting.runId(), "1"))
                .isInstanceOfSatisfying(TripException.class,
                        e -> assertThat(e.getStatus().value()).isEqualTo(404));
    }

    @Test
    void shouldRequireExactlyOneOfPreferencesAndProfile() {
        assertThatThrownBy(() -> service.start(new TripRequest(null, null)))
                .isInstanceOf(TripException.class);
        assertThatThrownBy(() -> service.start(new TripRequest("text", "city-break")))
                .isInstanceOf(TripException.class);
        assertThatThrownBy(() -> service.start(new TripRequest(" ", " ")))
                .isInstanceOf(TripException.class);
    }

    @Test
    void shouldRequireAnswer() {
        assertThatThrownBy(() -> service.choose("any", " ")).isInstanceOf(TripException.class);
    }

}
