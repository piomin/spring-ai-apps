package pl.piomin.services.travel.agent;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TravelMetricsTests {

    @Test
    void shouldNameAgentsByPath() {
        assertThat(TravelMetrics.agentName("")).isEqualTo("travel");
        assertThat(TravelMetrics.agentName("analyst/")).isEqualTo("analyst");
        assertThat(TravelMetrics.agentName("advisor/")).isEqualTo("advisor");
        assertThat(TravelMetrics.agentName("research[Rome-flights]/agent/")).isEqualTo("flights");
        assertThat(TravelMetrics.agentName("research[Rio-de-Janeiro-hotels]/agent/")).isEqualTo("hotels");
        assertThat(TravelMetrics.agentName("research[Cairo-weather]/agent/")).isEqualTo("weather");
    }

}
