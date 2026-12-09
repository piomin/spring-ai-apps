package pl.piomin.services.travel.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.graph.NodeEvent;
import org.springframework.ai.agent.graph.NodeListener;
import org.springframework.ai.agent.model.ModelEvent;
import org.springframework.ai.agent.model.ModelListener;
import org.springframework.ai.chat.metadata.Usage;

/**
 * Logs the progress of a run: the graph nodes and the model calls with their token usage.
 */
public final class TravelLogging {

    private static final Logger log = LoggerFactory.getLogger(TravelLogging.class);

    private TravelLogging() {
    }

    public static NodeListener nodes() {
        return new NodeListener() {

            @Override
            public void onNodeStarted(NodeEvent.NodeStartedEvent event) {
                log.info("Node '{}' started", event.node());
            }

            @Override
            public void onNodeCompleted(NodeEvent.NodeCompletedEvent event) {
                log.info("Node '{}' completed", event.node());
            }

            @Override
            public void onNodeFailed(NodeEvent.NodeFailedEvent event) {
                if (event.error() instanceof InteractionRequiredException) {
                    log.info("Node '{}' is waiting for the user", event.node());
                }
                else {
                    log.error("Node '{}' failed: {}", event.node(), event.error().toString());
                }
            }

        };
    }

    public static ModelListener models() {
        return new ModelListener() {

            @Override
            public void onModelCallCompleted(ModelEvent.ModelCallCompletedEvent event) {
                Usage usage = event.response().getMetadata().getUsage();
                log.debug("Model call {}: {} prompt + {} completion tokens", event.path(),
                        usage.getPromptTokens(), usage.getCompletionTokens());
            }

            @Override
            public void onModelCallFailed(ModelEvent.ModelCallFailedEvent event) {
                log.error("Model call {} failed: {}", event.path(), event.error().toString());
            }

        };
    }

}
