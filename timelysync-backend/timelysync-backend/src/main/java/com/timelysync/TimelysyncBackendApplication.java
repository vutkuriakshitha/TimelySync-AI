package com.timelysync;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
@EnableScheduling
public class TimelysyncBackendApplication {

    public static void main(String[] args) {
        // Run the JVM in UTC so dates are stored and compared the same way on any
        // machine (Spring Data converts LocalDateTime using the JVM's time zone).
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(TimelysyncBackendApplication.class, args);
    }
}
