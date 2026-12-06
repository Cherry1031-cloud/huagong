package com.huagong.erp.manufacturing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.huagong.erp")
public class ManufacturingApplication {

    public static void main(String[] args) {
        SpringApplication.run(ManufacturingApplication.class, args);
    }
}
