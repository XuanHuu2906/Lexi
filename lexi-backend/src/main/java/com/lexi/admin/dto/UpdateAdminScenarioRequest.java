package com.lexi.admin.dto;

import com.lexi.conversation.domain.ScenarioDifficulty;
import jakarta.validation.constraints.Size;

public record UpdateAdminScenarioRequest(
    @Size(max = 150)
    String name,

    @Size(max = 1000)
    String description,

    @Size(max = 500)
    String roleHint,

    ScenarioDifficulty difficulty
) {
}
