package com.lexi.conversation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TranscriptEntry(
    String role,
    String content,
    String feedback,
    String suggestion
) {
  public static TranscriptEntry user(String content) {
    return new TranscriptEntry("user", content, null, null);
  }

  public static TranscriptEntry assistant(String content) {
    return new TranscriptEntry("assistant", content, null, null);
  }

  public static TranscriptEntry assistant(String content, String feedback, String suggestion) {
    return new TranscriptEntry("assistant", content, feedback, suggestion);
  }
}
