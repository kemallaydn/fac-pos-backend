package com.fac.pos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * FAC POS is the only application root. The reusable identity-login
 * starter supplies its own JPA repositories and entity scanning.
 */
@SpringBootApplication
@EntityScan(basePackages = {"com.fac.pos", "com.aes.identitylogin.jpa.entity"})
@EnableJpaRepositories(basePackages = "com.fac.pos")
public class FacPosApplication {
    public static void main(String[] args) {
        SpringApplication.run(FacPosApplication.class, args);
    }
}
