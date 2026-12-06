package com.lexi.admin.dto;

import com.lexi.words.domain.ToeicWord;

import java.time.Instant;
import java.time.ZoneOffset;

public record AdminWordResponse(
    String id,
    String term,
    String display,
    String pos,
    String ipa,
    String meaning,
    String group,
    Instant createdAt,
    Instant updatedAt
) {
  public static AdminWordResponse from(ToeicWord w) {
    return new AdminWordResponse(
        w.getId(),
        w.getTerm(),
        w.getDisplay(),
        w.getPos(),
        w.getIpa(),
        w.getMeaning(),
        w.getGroup(),
        w.getCreatedAt().toInstant(ZoneOffset.UTC),
        w.getUpdatedAt().toInstant(ZoneOffset.UTC));
  }
}
