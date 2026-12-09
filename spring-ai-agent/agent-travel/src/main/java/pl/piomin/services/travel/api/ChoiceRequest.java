package pl.piomin.services.travel.api;

import jakarta.validation.constraints.NotBlank;

/**
 * @param answer the position or the name of a destination from the ranking
 */
public record ChoiceRequest(@NotBlank String answer) {
}
