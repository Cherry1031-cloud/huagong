package com.huagong.erp.common.recyclebin;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

public final class RecycleBinDtos {

    public record BatchRequest(java.util.List<Long> ids) {
    }


    private RecycleBinDtos() {
    }

    public record RecycleItem(
            String id, String name,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime deletedAt
    ) {
    }
}
