package com.aisecurityloganalyzer.analysis.model;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

public enum Provider {
    MOCK, CLOUDFLARE, CLOUDFLARE_RAG;

    public static final String PROMPT = "glm-alert-v1";
    public static final String RAG_PROMPT = "glm-alert-bge-v1";

    public boolean cloud() { return this != MOCK; }
    public String model(String local) { return cloud() ? Scenario.GLM : local; }
    public String prompt(String local) {
        return switch (this) {
            case MOCK -> local;
            case CLOUDFLARE -> PROMPT;
            case CLOUDFLARE_RAG -> RAG_PROMPT;
        };
    }
}
