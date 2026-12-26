package com.jobprocessor;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
    "spring.rabbitmq.listener.simple.auto-startup=false",
    "spring.task.scheduling.enabled=false"
})
class JobProcessorApplicationTests {

    @Test
    void contextLoads() {
    }
}