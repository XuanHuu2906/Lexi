package com.lexi.ai.adapter.deepseek.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DeepSeekChatResponse(
    @JsonProperty("choices") List<Choice> choices) {
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Choice(
      @JsonProperty("message") DeepSeekMessage message,
      @JsonProperty("finish_reason") String finishReason) {
  }

  public boolean isContentFiltered() {
    if (choices == null || choices.isEmpty()) {
      return false;
    }
    return "content_filter".equalsIgnoreCase(choices.get(0).finishReason());
  }

  public String extractContent() {
    if (choices == null || choices.isEmpty()) {
      return "";
    }
    DeepSeekMessage msg = choices.get(0).message();
    return msg != null && msg.content() != null ? msg.content() : "";
  }
}
