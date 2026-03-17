package com.openf1;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableCaching
@EnableScheduling
public class OpenF1Application {

    public static void main(String[] args) {
        SpringApplication.run(OpenF1Application.class, args);
    }
}
