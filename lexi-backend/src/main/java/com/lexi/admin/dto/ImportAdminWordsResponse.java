package com.lexi.admin.dto;

import java.util.List;

public record ImportAdminWordsResponse(
    List<CsvRowPreview> rows,
    int added,
    int skipped,
    boolean committed
) {
  public record CsvRowPreview(
      int line,
      String raw,
      String word,
      String meaning,
      String group,
      boolean ok,
      String err
  ) {
  }
}
