package dev.lsh.downlink;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DownlinkApplication {

    public static void main(String[] args) {
        SpringApplication.run(DownlinkApplication.class, args);
    }

}
