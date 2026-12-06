package com.lexi.admin.dto;

public record ExportAdminWordsResponse(
    String csv,
    int count
) {
}
