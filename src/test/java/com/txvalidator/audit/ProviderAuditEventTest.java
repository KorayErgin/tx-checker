package com.txvalidator.audit;

import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProviderAuditEventTest {

    @Test
    void jsonContainsErrorReportingFieldsAndTruncatesNativeJson() {
        String bulky = "x".repeat(500);
        ProviderAuditEvent event = ProviderAuditEvent.builder("0xabc", "alchemy", ProviderAuditReason.CONSENSUS_REJECT)
                .correlationId("req-1")
                .chain(Chain.ETHEREUM)
                .assetType(AssetType.NATIVE)
                .depositAddress("0xdeposit")
                .score("1/3")
                .quorumMet(false)
                .detail("quorum fail")
                .nativeJson(bulky)
                .build();

        String json = event.toJson();
        assertTrue(json.contains("\"errorCode\":\"QUORUM_NOT_MET\""));
        assertTrue(json.contains("\"correlationId\":\"req-1\""));
        assertTrue(json.contains("\"chain\":\"ETHEREUM\""));
        assertTrue(json.contains("\"severity\":\"ERROR\""));
        assertTrue(json.contains("nativeJsonSha256"));
        assertFalse(json.contains(bulky)); // full payload not in SIEM json
        assertTrue(event.toAuditLogLine().contains("nativeJsonPreview="));
        assertEquals(ValidationErrorCode.QUORUM_NOT_MET, event.getErrorCode());
        assertTrue(event.getNativeJsonSha256() != null && event.getNativeJsonSha256().length() == 64);
    }
}
