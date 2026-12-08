package com.huagong.erp.crm.followup;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public class WorkLogQuery {

    private int page = 1;
    private int size = 20;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;

    private Long ownerId;
    private String type;

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getSize() {
        return Math.min(Math.max(size, 1), 200);
    }

    public void setSize(int size) {
        this.size = size;
    }

    public int offset() {
        return (Math.max(page, 1) - 1) * getSize();
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(Long ownerId) {
        this.ownerId = ownerId;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }
}
