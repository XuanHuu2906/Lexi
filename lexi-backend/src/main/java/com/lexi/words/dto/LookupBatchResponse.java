package com.lexi.words.dto;

import java.util.List;

public record LookupBatchResponse(
    List<BatchLookupItem> items
) {
}
