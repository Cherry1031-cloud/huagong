package com.huagong.erp.platform.dataimport.dto;

import java.util.List;

public record ImportResult(int total, int success, List<ImportError> errors, int skipped) {

    public ImportResult(int total, int success, List<ImportError> errors) {
        this(total, success, errors, 0);
    }
}
