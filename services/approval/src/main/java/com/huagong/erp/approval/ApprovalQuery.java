package com.huagong.erp.approval;

public class ApprovalQuery {

    private int page = 1;
    private int size = 10;
    private String status;
    private String keyword;
    private String bizType;
    private boolean mine;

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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getBizType() {
        return bizType;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public boolean isMine() {
        return mine;
    }

    public void setMine(boolean mine) {
        this.mine = mine;
    }
}
