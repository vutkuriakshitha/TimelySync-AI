package com.timelysync.config;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * Logs once at startup whether the AI service is reachable. If it isn't, every AI
 * feature silently uses the fallback (modelVersion "fallback-v1"), so a clear log
 * line saves a lot of guessing (for example when AI_SERVICE_URL has the wrong port).
 */
@Component
public class AiServiceStartupCheck {

    private static final Logger logger = LoggerFactory.getLogger(AiServiceStartupCheck.class);

    @Autowired
    private RestTemplate restTemplate;

    @Value("${timelysync.ai.serviceUrl:http://localhost:8010}")
    private String aiServiceUrl;

    @Async // don't hold up startup while a sleeping AI service wakes
    @EventListener(ApplicationReadyEvent.class)
    public void checkAiService() {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> health = restTemplate.getForObject(aiServiceUrl + "/health", Map.class);
            logger.info("AI service at {} is reachable: {}", aiServiceUrl, health);
        } catch (RuntimeException ex) {
            logger.warn("AI service at {} is NOT reachable ({}). AI features will use fallback estimates "
                    + "until it is up. Check AI_SERVICE_URL.", aiServiceUrl, ex.getMessage());
        }
    }
}
