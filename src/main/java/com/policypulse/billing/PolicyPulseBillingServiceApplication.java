package com.policypulse.billing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableResilientMethods
@EnableScheduling
public class PolicyPulseBillingServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PolicyPulseBillingServiceApplication.class, args);
    }

}
