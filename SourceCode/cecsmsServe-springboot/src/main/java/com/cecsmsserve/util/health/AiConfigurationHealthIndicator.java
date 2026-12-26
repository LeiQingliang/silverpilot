package com.cecsmsserve.util.health;

import com.cecsmsserve.service.DeepSeekClient;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;

/** Configuration check only. Public health probes must never trigger a billed model request. */
@Component("aiConfiguration")
public class AiConfigurationHealthIndicator extends AbstractHealthIndicator {
    private final DeepSeekClient deepSeek;

    public AiConfigurationHealthIndicator(DeepSeekClient deepSeek) {
        this.deepSeek = deepSeek;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        builder.status(deepSeek.isConfigured() ? "UP" : "UNKNOWN");
    }
}
