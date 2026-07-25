package com.netops.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class NetopsBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(NetopsBackendApplication.class, args);
    }

}
