package com.hackcroma;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Cada módulo vive en su propio paquete, con `domain`, `application` e `infrastructure`. Algunos se apagan con
 * `modules.<nombre>.enabled`. Cómo está armado y cómo se cambia: apps/api/README.md.
 */
@SpringBootApplication
public class HackCromaApplication {

    public static void main(String[] args) {
        SpringApplication.run(HackCromaApplication.class, args);
    }
}
