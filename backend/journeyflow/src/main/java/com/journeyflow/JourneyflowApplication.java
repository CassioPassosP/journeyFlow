package com.journeyflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class JourneyflowApplication {

	public static void main(String[] args) {
		SpringApplication.run(JourneyflowApplication.class, args);
	}

}
