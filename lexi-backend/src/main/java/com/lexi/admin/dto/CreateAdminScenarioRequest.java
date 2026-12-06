package com.lexi.admin.dto;

import com.lexi.conversation.domain.ScenarioDifficulty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateAdminScenarioRequest(
    @NotBlank(message = "name must not be blank")
    @Size(max = 150)
    String name,

    @NotBlank(message = "description must not be blank")
    @Size(max = 1000)
    String description,

    @NotBlank(message = "roleHint must not be blank")
    @Size(max = 500)
    String roleHint,

    @NotNull(message = "difficulty is required")
    ScenarioDifficulty difficulty
) {
}
