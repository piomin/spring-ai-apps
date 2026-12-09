package pl.piomin.services.travel.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PreferencesProfilesTests {

    private final PreferencesProfiles profiles = new PreferencesProfiles(new DefaultResourceLoader(),
            "classpath:preferences/");

    @Test
    void shouldLoadProfile() {
        assertThat(profiles.load("beach-family")).contains("kids club");
        assertThat(profiles.load("adventure-budget")).contains("hiking");
    }

    @Test
    void shouldRejectUnknownProfile() {
        assertThatThrownBy(() -> profiles.load("nope")).isInstanceOfSatisfying(TripException.class,
                e -> assertThat(e.getStatus().value()).isEqualTo(404));
    }

    @Test
    void shouldRejectInvalidName() {
        assertThatThrownBy(() -> profiles.load("../application")).isInstanceOfSatisfying(TripException.class,
                e -> assertThat(e.getStatus().value()).isEqualTo(400));
    }

}
