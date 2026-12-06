package com.lexi.conversation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StartConversationRequest(
    @NotBlank(message = "scenario must not be blank")
    @Size(max = 200, message = "scenario must not exceed 200 characters")
    String scenario
) {
}
