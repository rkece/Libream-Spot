package com.spot;

import com.spot.config.SpotProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(SpotProperties.class)
public class SpotApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpotApplication.class, args);
    }
}
