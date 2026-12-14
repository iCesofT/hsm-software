package io.github.icesoft.hsm;

import io.github.icesoft.hsm.infrastructure.config.HsmProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(HsmProperties.class)
public class HsmApplication {

    public static void main(String[] args) {
        SpringApplication.run(HsmApplication.class, args);
    }
}
