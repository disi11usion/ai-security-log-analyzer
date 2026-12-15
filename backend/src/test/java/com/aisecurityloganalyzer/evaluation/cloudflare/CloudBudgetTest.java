package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class CloudBudgetTest {
    @Test void dotenvQuotesAreRemovedOnlyInMatchingPairs() {
        assertNull(WebCloud.credential(null));
        assertEquals("sample", WebCloud.credential("sample"));
        assertEquals("sample", WebCloud.credential(" 'sample' "));
        assertEquals("sample", WebCloud.credential("\"sample\""));
        assertEquals("\"sample'", WebCloud.credential("\"sample'"));
        assertEquals("'sample'", WebCloud.credential("\"'sample'\""));
    }

    @Test void tenFullRagJobsFitButEleventhIsDenied() {
        var chat = Scenario.ANALYSIS.neurons(CloudBudget.INPUT, CloudBudget.OUTPUT);
        var rerank = Scenario.BATCH.neurons(CloudBudget.INPUT,0);
        var full = chat.add(rerank);
        var nine = full.multiply(BigDecimal.valueOf(9));
        var month = full.multiply(BigDecimal.valueOf(309));
        assertTrue(new CloudBudget.Quota(9,nine,month,false).admits(rerank,false));
        var last = new CloudBudget.Quota(10,nine.add(rerank),month.add(rerank),false);
        assertTrue(last.admits(chat,true));
        assertFalse(last.admits(chat,false));
        assertFalse(last.admits(rerank,false));
    }

    @Test void dailyAndMonthlyCostAndProviderBlocksAreIndependent() {
        var zero = BigDecimal.ZERO;
        assertFalse(new CloudBudget.Quota(1,zero,zero,true).admits(BigDecimal.ONE,true));
        assertFalse(new CloudBudget.Quota(1,BigDecimal.valueOf(700),zero,false).admits(BigDecimal.ONE,true));
        assertFalse(new CloudBudget.Quota(1,zero,BigDecimal.valueOf(21700),false).admits(BigDecimal.ONE,false));
    }
}
