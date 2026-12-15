package com.aisecurityloganalyzer.analysis.model;

import org.junit.jupiter.api.Test;

import static com.aisecurityloganalyzer.detection.model.DetectionRule.*;
import static org.junit.jupiter.api.Assertions.*;

class AnalysisPolicyTest {
    @Test void disabledRejectsAllRules() {
        var off = new AnalysisPolicy(1,false,true,true,true,"MEDIUM",0,1,1,0,Provider.MOCK);
        for (var rule : values()) assertFalse(off.accepts(rule));
    }

    @Test void ruleAndMinimumSeverityAreBothRequired() {
        var high = new AnalysisPolicy(2,true,true,true,true,"HIGH",0,1,1,0,Provider.MOCK);
        assertTrue(high.accepts(SSH_FAILURES));
        assertFalse(high.accepts(HTTP_CLIENT_ERRORS));
        assertFalse(high.accepts(HTTP_REQUESTS));
        var errors = new AnalysisPolicy(3,true,false,false,true,"MEDIUM",300,5,10,100,Provider.MOCK);
        assertFalse(errors.accepts(SSH_FAILURES));
        assertFalse(errors.accepts(HTTP_REQUESTS));
        assertTrue(errors.accepts(HTTP_CLIENT_ERRORS));
    }
}
