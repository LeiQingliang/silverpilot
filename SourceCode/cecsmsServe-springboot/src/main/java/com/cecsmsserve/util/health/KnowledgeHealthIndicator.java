package com.cecsmsserve.util.health;

import com.cecsmsserve.service.KnowledgeBaseService;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;

/** Expired knowledge is excluded by the retriever. Keep unrelated services available. */
@Component("knowledge")
public class KnowledgeHealthIndicator extends AbstractHealthIndicator {
    private final KnowledgeBaseService knowledge;

    public KnowledgeHealthIndicator(KnowledgeBaseService knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        var status = knowledge.status();
        builder.status(status.ready() ? "UP" : "UNKNOWN")
                .withDetail("approvedDocuments", status.approvedDocuments());
    }
}
