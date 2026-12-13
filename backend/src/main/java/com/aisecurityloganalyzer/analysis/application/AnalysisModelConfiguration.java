package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.common.LoopbackFixture;
import com.aisecurityloganalyzer.model.FixtureLedger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class AnalysisModelConfiguration {
    @Bean
    AnalysisModel analysisModel(JsonMapper json, @Value("${analysis.chat.fixture-port:0}") int port, FixtureLedger ledger) {
        if (port == 0) {
            return new MockAnalysisModel(json);
        }
        return new ChatAnalysisModel(new CompatibleChatModel(LoopbackFixture.CHAT.client(port, ledger)), json);
    }
}
