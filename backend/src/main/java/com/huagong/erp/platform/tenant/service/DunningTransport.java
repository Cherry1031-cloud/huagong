package com.huagong.erp.platform.tenant.service;

public interface DunningTransport {

    boolean emailEnabled();

    boolean smsEnabled();

    /** @return provider message id, or null when the channel has none */
    String sendEmail(String to, String subject, String html);

    /** @return provider message id, or null when the channel has none */
    String sendSms(String phone, String content);

    class DunningException extends RuntimeException {
        public DunningException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
