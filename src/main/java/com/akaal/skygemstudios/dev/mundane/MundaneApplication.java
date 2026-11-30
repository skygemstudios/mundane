package com.akaal.skygemstudios.dev.mundane;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MundaneApplication {

    public static void main(String[] args) {
        SpringApplication.run(MundaneApplication.class, args);
    }

}
