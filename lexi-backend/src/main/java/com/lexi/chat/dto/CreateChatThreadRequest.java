package com.lexi.chat.dto;

import com.lexi.chat.domain.ChatKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateChatThreadRequest(
    @NotNull(message = "kind is required")
    ChatKind kind,

    @NotBlank(message = "title must not be blank")
    @Size(max = 200, message = "title must not exceed 200 characters")
    String title,

    @NotNull(message = "messages must not be null")
    @Size(max = 200, message = "messages must not exceed 200 items")
    List<Object> messages
) {
}
