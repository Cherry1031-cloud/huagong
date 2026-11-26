package com.huagong.erp.platform.dataimport.dto;

import java.util.List;

public record ImportResult(int total, int success, List<ImportError> errors) {
}
