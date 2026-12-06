package com.lexi.ai.adapter.deepseek.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record DeepSeekMessage(
    @JsonProperty("role") String role,
    @JsonProperty("content") String content) {
}