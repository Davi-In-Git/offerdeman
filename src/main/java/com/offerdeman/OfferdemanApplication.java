package com.offerdeman;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Sem o UserDetailsServiceAutoConfiguration o Spring não cria o usuário "user" com senha impressa no log
// (o login do site é só o JWT próprio; aquele usuário padrão não servia para nada e sujava os logs).
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
public class OfferdemanApplication {

    public static void main(String[] args) {
        SpringApplication.run(OfferdemanApplication.class, args);
    }
}
