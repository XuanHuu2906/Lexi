package com.lexi.ai.adapter.deepseek.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DeepSeekChatRequest(
    @JsonProperty("model") String model,
    @JsonProperty("messages") List<DeepSeekMessage> messages,
    @JsonProperty("response_format") Map<String, String> responseFormat,
    @JsonProperty("temperature") Double temperature,
    @JsonProperty("max_tokens") Integer maxTokens) {
  public static DeepSeekChatRequest jsonRequest(String model, String systemPrompt, String userPrompt) {
    return new DeepSeekChatRequest(
        model,
        List.of(
            new DeepSeekMessage("system", systemPrompt),
            new DeepSeekMessage("user", userPrompt)),
        Map.of("type", "json_object"),
        0.3,
        4096);
  }

  public static DeepSeekChatRequest textRequest(String model, String systemPrompt, String userPrompt) {
    return new DeepSeekChatRequest(
        model,
        List.of(
            new DeepSeekMessage("system", systemPrompt),
            new DeepSeekMessage("user", userPrompt)),
        null,
        0.7,
        2048);
  }
}