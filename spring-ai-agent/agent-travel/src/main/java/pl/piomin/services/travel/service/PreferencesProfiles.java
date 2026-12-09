package pl.piomin.services.travel.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Named sets of preferences, Markdown files {@code <name>.md} in the configured location.
 */
@Component
public class PreferencesProfiles {

    private static final Pattern NAME = Pattern.compile("[a-z0-9-]+");

    private final ResourceLoader resourceLoader;
    private final String location;

    public PreferencesProfiles(ResourceLoader resourceLoader,
                               @Value("${travel.profiles-location:classpath:preferences/}") String location) {
        this.resourceLoader = resourceLoader;
        this.location = location;
    }

    public String load(String name) {
        if (!NAME.matcher(name).matches()) {
            throw TripException.badRequest("Invalid profile name '%s', use lowercase letters, digits and '-'"
                    .formatted(name));
        }
        Resource resource = resourceLoader.getResource(location + name + ".md");
        if (!resource.exists()) {
            throw TripException.notFound("Unknown profile '%s'".formatted(name));
        }
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

}
