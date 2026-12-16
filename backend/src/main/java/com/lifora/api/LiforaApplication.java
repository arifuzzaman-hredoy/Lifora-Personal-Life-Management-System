package com.lifora.api;

import com.lifora.api.config.LiforaProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(LiforaProperties.class)
public class LiforaApplication {
    public static void main(String[] args) {
        SpringApplication.run(LiforaApplication.class, args);
    }
}
