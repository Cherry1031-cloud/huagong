package com.huagong.erp.quality;

public class QualityQuery {

    private int page = 1;
    private int size = 10;
    private String keyword;
    private String status;
    private Integer expiringDays;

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

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getExpiringDays() {
        return expiringDays;
    }

    public void setExpiringDays(Integer expiringDays) {
        this.expiringDays = expiringDays;
    }
}
