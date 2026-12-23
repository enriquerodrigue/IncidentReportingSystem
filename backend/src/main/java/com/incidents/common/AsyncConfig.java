package com.incidents.common;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Turns on @Async, so work like sending email can run in the background (Spring Boot provides the thread pool). */
@Configuration
@EnableAsync
public class AsyncConfig {
}
