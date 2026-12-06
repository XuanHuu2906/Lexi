package com.lexi.admin.dto;

import jakarta.validation.constraints.Size;

public record UpdateAdminWordRequest(
    @Size(max = 120)
    String word,

    @Size(max = 500)
    String meaning,

    @Size(max = 100)
    String group
) {
}
