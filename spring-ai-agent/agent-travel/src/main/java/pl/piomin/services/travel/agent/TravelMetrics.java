package pl.piomin.services.travel.agent;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.ai.agent.AgentLifecycleEvent;
import org.springframework.ai.agent.AgentLifecycleListener;
import org.springframework.ai.agent.model.ModelEvent;
import org.springframework.ai.agent.model.ModelListener;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Micrometer metrics of the agents, which the Spring AI Agent library does not provide: the agents started and the
 * model calls and tokens per agent. The tokens of all the model calls are also measured by Spring AI itself.
 * <ul>
 * <li>{@code travel.agent.started}, tag {@code agent}: top-level agent ({@code travel}) and sub-agents started</li>
 * <li>{@code travel.agent.resumed}, tag {@code agent}: agents resumed after waiting for the user</li>
 * <li>{@code travel.agent.failed}, tag {@code agent}</li>
 * <li>{@code travel.model.calls}, tag {@code agent}</li>
 * <li>{@code travel.model.tokens}, tags {@code agent} and {@code type} ({@code prompt} or {@code completion})</li>
 * </ul>
 * The city is not a tag, to keep the cardinality low.
 */
@Component
public class TravelMetrics {

    private static final Pattern RESEARCH_BRANCH = Pattern.compile("^research\\[.*-(flights|hotels|weather)]");

    private final MeterRegistry registry;

    public TravelMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public AgentLifecycleListener lifecycle() {
        return new AgentLifecycleListener() {

            @Override
            public void onAgentStarted(AgentLifecycleEvent.AgentStartedEvent event) {
                registry.counter("travel.agent.started", "agent", agentName(event.path())).increment();
            }

            @Override
            public void onAgentResumed(AgentLifecycleEvent.AgentResumedEvent event) {
                registry.counter("travel.agent.resumed", "agent", agentName(event.path())).increment();
            }

            @Override
            public void onAgentFailed(AgentLifecycleEvent.AgentFailedEvent event) {
                registry.counter("travel.agent.failed", "agent", agentName(event.path())).increment();
            }

        };
    }

    public ModelListener models() {
        return new ModelListener() {

            @Override
            public void onModelCallCompleted(ModelEvent.ModelCallCompletedEvent event) {
                String agent = agentName(event.path());
                Usage usage = event.response().getMetadata().getUsage();
                registry.counter("travel.model.calls", "agent", agent).increment();
                registry.counter("travel.model.tokens", "agent", agent, "type", "prompt")
                        .increment(tokens(usage.getPromptTokens()));
                registry.counter("travel.model.tokens", "agent", agent, "type", "completion")
                        .increment(tokens(usage.getCompletionTokens()));
            }

        };
    }

    /**
     * The name of the agent for the path of its context: the top-level agent has an empty path, the ones of the
     * parallel research are named by their kind, e.g. {@code research[Rome-flights]/agent/} is {@code flights}.
     */
    static String agentName(String path) {
        if (path.isEmpty()) {
            return "travel";
        }
        Matcher branch = RESEARCH_BRANCH.matcher(path);
        if (branch.find()) {
            return branch.group(1);
        }
        int slash = path.indexOf('/');
        return slash < 0 ? path : path.substring(0, slash);
    }

    private static double tokens(Integer tokens) {
        return tokens == null ? 0 : tokens;
    }

}
