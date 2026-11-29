package com.snsecurity.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// Active @Async : les e-mails de notification partent en arriere-plan.
@Configuration
@EnableAsync
public class AsyncConfig {
}
