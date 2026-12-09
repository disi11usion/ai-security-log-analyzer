package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.*;

import java.util.UUID;

public interface KnowledgeRetrieval {
    default Result search(Subject subject, Purpose purpose, String query, Category category, int topK) {
        return search(subject, purpose, query, category, topK, SearchOptions.BASELINE);
    }

    Result search(Subject subject, Purpose purpose, String query, Category category, int topK, SearchOptions options);

    record Subject(Audience audience, UUID accountId, long authorizationVersion) {
        public static Subject user(AccountPrincipal account) {
            boolean admin = account.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
            return new Subject(admin ? Audience.ADMIN : Audience.ANALYST, account.id(), account.version());
        }

        public static Subject automation() {
            return new Subject(Audience.AUTOMATION, null, 0);
        }
    }
}
