package com.snapfind;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SnapFindApplication {
    public static void main(String[] args) {
        SpringApplication.run(SnapFindApplication.class, args);
    }
}
