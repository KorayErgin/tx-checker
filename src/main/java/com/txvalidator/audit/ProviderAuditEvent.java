package com.txvalidator.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.NormalizedTransaction;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Structured audit record for settlement / provider anomaly reporting.
 */
public final class ProviderAuditEvent {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int NATIVE_JSON_PREVIEW_CHARS = 256;

    private final Instant observedAt;
    private final String correlationId;
    private final String txHash;
    private final Chain chain;
    private final AssetType assetType;
    private final String depositAddress;
    private final String providerId;
    private final ProviderAuditReason reason;
    private final ValidationErrorCode errorCode;
    private final String severity;
    private final String detail;
    private final String nativeJson;
    private final String nativeJsonSha256;
    private final NormalizedTransaction actual;
    private final NormalizedTransaction majoritySnapshot;
    private final List<String> validationFailures;
    private final List<String> fieldMismatches;
    private final String score;
    private final boolean quorumMet;
    private final String creditIdempotencyKey;

    private ProviderAuditEvent(Builder builder) {
        this.observedAt = builder.observedAt != null ? builder.observedAt : Instant.now();
        this.correlationId = builder.correlationId;
        this.txHash = Objects.requireNonNull(builder.txHash, "txHash");
        this.chain = builder.chain;
        this.assetType = builder.assetType;
        this.depositAddress = builder.depositAddress;
        this.providerId = Objects.requireNonNull(builder.providerId, "providerId");
        this.reason = Objects.requireNonNull(builder.reason, "reason");
        this.errorCode = builder.errorCode != null ? builder.errorCode : mapErrorCode(builder.reason);
        this.severity = builder.severity != null ? builder.severity : defaultSeverity(builder.reason);
        this.detail = builder.detail;
        this.nativeJson = builder.nativeJson;
        this.nativeJsonSha256 = builder.nativeJson != null ? sha256(builder.nativeJson) : null;
        this.actual = builder.actual;
        this.majoritySnapshot = builder.majoritySnapshot;
        this.validationFailures = immutable(builder.validationFailures);
        this.fieldMismatches = immutable(builder.fieldMismatches);
        this.score = builder.score;
        this.quorumMet = builder.quorumMet;
        this.creditIdempotencyKey = builder.creditIdempotencyKey;
    }

    public static Builder builder(String txHash, String providerId, ProviderAuditReason reason) {
        return new Builder(txHash, providerId, reason);
    }

    public Instant getObservedAt() {
        return observedAt;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public String getTxHash() {
        return txHash;
    }

    public Chain getChain() {
        return chain;
    }

    public AssetType getAssetType() {
        return assetType;
    }

    public String getDepositAddress() {
        return depositAddress;
    }

    public String getProviderId() {
        return providerId;
    }

    public ProviderAuditReason getReason() {
        return reason;
    }

    public ValidationErrorCode getErrorCode() {
        return errorCode;
    }

    public String getSeverity() {
        return severity;
    }

    public String getDetail() {
        return detail;
    }

    public String getNativeJson() {
        return nativeJson;
    }

    public String getNativeJsonSha256() {
        return nativeJsonSha256;
    }

    public NormalizedTransaction getActual() {
        return actual;
    }

    public NormalizedTransaction getMajoritySnapshot() {
        return majoritySnapshot;
    }

    public List<String> getValidationFailures() {
        return validationFailures;
    }

    public List<String> getFieldMismatches() {
        return fieldMismatches;
    }

    public String getScore() {
        return score;
    }

    public boolean isQuorumMet() {
        return quorumMet;
    }

    public String getCreditIdempotencyKey() {
        return creditIdempotencyKey;
    }

    /** Single-line key=value for simple log backends (nativeJson truncated). */
    public String toAuditLogLine() {
        StringBuilder sb = new StringBuilder();
        sb.append("tx.provider.audit")
                .append(" observedAt=").append(observedAt)
                .append(" correlationId=").append(nullToDash(correlationId))
                .append(" errorCode=").append(errorCode)
                .append(" severity=").append(severity)
                .append(" chain=").append(chain != null ? chain.name() : "-")
                .append(" assetType=").append(assetType != null ? assetType.name() : "-")
                .append(" txHash=").append(txHash)
                .append(" deposit=").append(nullToDash(depositAddress))
                .append(" providerId=").append(providerId)
                .append(" reason=").append(reason)
                .append(" score=").append(nullToDash(score))
                .append(" quorumMet=").append(quorumMet);
        if (creditIdempotencyKey != null) {
            sb.append(" creditKey=").append(escape(creditIdempotencyKey));
        }
        if (detail != null) {
            sb.append(" detail=").append(escape(detail));
        }
        if (!validationFailures.isEmpty()) {
            sb.append(" validationFailures=").append(escape(validationFailures.toString()));
        }
        if (!fieldMismatches.isEmpty()) {
            sb.append(" fieldMismatches=").append(escape(fieldMismatches.toString()));
        }
        if (actual != null) {
            sb.append(" actual=").append(escape(actual.toString()));
        }
        if (majoritySnapshot != null) {
            sb.append(" majority=").append(escape(majoritySnapshot.toString()));
        }
        if (nativeJsonSha256 != null) {
            sb.append(" nativeJsonSha256=").append(nativeJsonSha256);
            sb.append(" nativeJsonPreview=").append(escape(preview(nativeJson)));
        }
        return sb.toString();
    }

    /** SIEM / ELK friendly JSON (full nativeJson omitted; hash + preview only). */
    public String toJson() {
        try {
            return MAPPER.writeValueAsString(toJsonNode());
        } catch (Exception e) {
            return "{\"errorCode\":\"" + errorCode + "\",\"txHash\":\"" + escapeJson(txHash) + "\"}";
        }
    }

    public ObjectNode toJsonNode() {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("type", "tx.provider.audit");
        node.put("observedAt", observedAt.toString());
        putText(node, "correlationId", correlationId);
        node.put("errorCode", errorCode.name());
        node.put("severity", severity);
        if (chain != null) {
            node.put("chain", chain.name());
        }
        if (assetType != null) {
            node.put("assetType", assetType.name());
        }
        node.put("txHash", txHash);
        putText(node, "depositAddress", depositAddress);
        node.put("providerId", providerId);
        node.put("reason", reason.name());
        putText(node, "score", score);
        node.put("quorumMet", quorumMet);
        putText(node, "creditIdempotencyKey", creditIdempotencyKey);
        putText(node, "detail", detail);
        ArrayNode fails = node.putArray("validationFailures");
        validationFailures.forEach(fails::add);
        ArrayNode mismatches = node.putArray("fieldMismatches");
        fieldMismatches.forEach(mismatches::add);
        putText(node, "nativeJsonSha256", nativeJsonSha256);
        putText(node, "nativeJsonPreview", nativeJson != null ? preview(nativeJson) : null);
        if (actual != null) {
            node.put("actualSummary", actual.toString());
        }
        if (majoritySnapshot != null) {
            node.put("majoritySummary", majoritySnapshot.toString());
        }
        return node;
    }

    /** Flat map for JDBC column binding / custom sinks. */
    public Map<String, Object> toRow() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("observed_at", observedAt.toString());
        row.put("correlation_id", correlationId);
        row.put("error_code", errorCode.name());
        row.put("severity", severity);
        row.put("chain", chain != null ? chain.name() : null);
        row.put("asset_type", assetType != null ? assetType.name() : null);
        row.put("tx_hash", txHash);
        row.put("deposit_address", depositAddress);
        row.put("provider_id", providerId);
        row.put("reason", reason.name());
        row.put("score", score);
        row.put("quorum_met", quorumMet);
        row.put("credit_idempotency_key", creditIdempotencyKey);
        row.put("detail", detail);
        row.put("validation_failures", String.join("|", validationFailures));
        row.put("field_mismatches", String.join("|", fieldMismatches));
        row.put("native_json_sha256", nativeJsonSha256);
        row.put("native_json", nativeJson);
        row.put("payload_json", toJson());
        return row;
    }

    static ValidationErrorCode mapErrorCode(ProviderAuditReason reason) {
        return switch (reason) {
            case MISSING_OR_EMPTY -> ValidationErrorCode.MISSING_OR_EMPTY;
            case PARSE_OR_RUNTIME_ERROR -> ValidationErrorCode.PARSE_OR_RUNTIME_ERROR;
            case POLICY_FAIL -> ValidationErrorCode.POLICY_FAIL;
            case DIVERGENT_FROM_MAJORITY -> ValidationErrorCode.DIVERGENT_FROM_MAJORITY;
            case INSUFFICIENT_PROVIDERS -> ValidationErrorCode.INSUFFICIENT_PROVIDERS;
            case CONSENSUS_ACCEPT -> ValidationErrorCode.OK;
            case CONSENSUS_REJECT -> ValidationErrorCode.QUORUM_NOT_MET;
            case CREDIT_CAS_APPLIED -> ValidationErrorCode.CREDIT_CAS_APPLIED;
            case CREDIT_CAS_DUPLICATE -> ValidationErrorCode.CREDIT_CAS_DUPLICATE;
        };
    }

    private static String defaultSeverity(ProviderAuditReason reason) {
        return switch (reason) {
            case CONSENSUS_ACCEPT, CREDIT_CAS_APPLIED -> "INFO";
            case CREDIT_CAS_DUPLICATE, DIVERGENT_FROM_MAJORITY, POLICY_FAIL -> "WARN";
            case CONSENSUS_REJECT, INSUFFICIENT_PROVIDERS, MISSING_OR_EMPTY,
                 PARSE_OR_RUNTIME_ERROR -> "ERROR";
        };
    }

    private static String preview(String value) {
        if (value.length() <= NATIVE_JSON_PREVIEW_CHARS) {
            return value;
        }
        return value.substring(0, NATIVE_JSON_PREVIEW_CHARS) + "...(truncated)";
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            return null;
        }
    }

    private static void putText(ObjectNode node, String field, String value) {
        if (value != null) {
            node.put(field, value);
        }
    }

    private static String nullToDash(String value) {
        return value != null ? value : "-";
    }

    private static String escape(String value) {
        return value.replace('\n', ' ').replace('\r', ' ');
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static List<String> immutable(List<String> source) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        return Collections.unmodifiableList(new ArrayList<>(source));
    }

    public static final class Builder {
        private Instant observedAt;
        private String correlationId;
        private final String txHash;
        private Chain chain;
        private AssetType assetType;
        private String depositAddress;
        private final String providerId;
        private final ProviderAuditReason reason;
        private ValidationErrorCode errorCode;
        private String severity;
        private String detail;
        private String nativeJson;
        private NormalizedTransaction actual;
        private NormalizedTransaction majoritySnapshot;
        private List<String> validationFailures = List.of();
        private List<String> fieldMismatches = List.of();
        private String score;
        private boolean quorumMet;
        private String creditIdempotencyKey;

        private Builder(String txHash, String providerId, ProviderAuditReason reason) {
            this.txHash = txHash;
            this.providerId = providerId;
            this.reason = reason;
        }

        public Builder observedAt(Instant observedAt) {
            this.observedAt = observedAt;
            return this;
        }

        public Builder correlationId(String correlationId) {
            this.correlationId = correlationId;
            return this;
        }

        public Builder chain(Chain chain) {
            this.chain = chain;
            return this;
        }

        public Builder assetType(AssetType assetType) {
            this.assetType = assetType;
            return this;
        }

        public Builder depositAddress(String depositAddress) {
            this.depositAddress = depositAddress;
            return this;
        }

        public Builder errorCode(ValidationErrorCode errorCode) {
            this.errorCode = errorCode;
            return this;
        }

        public Builder severity(String severity) {
            this.severity = severity;
            return this;
        }

        public Builder detail(String detail) {
            this.detail = detail;
            return this;
        }

        public Builder nativeJson(String nativeJson) {
            this.nativeJson = nativeJson;
            return this;
        }

        public Builder actual(NormalizedTransaction actual) {
            this.actual = actual;
            return this;
        }

        public Builder majoritySnapshot(NormalizedTransaction majoritySnapshot) {
            this.majoritySnapshot = majoritySnapshot;
            return this;
        }

        public Builder validationFailures(List<String> validationFailures) {
            this.validationFailures = validationFailures;
            return this;
        }

        public Builder fieldMismatches(List<String> fieldMismatches) {
            this.fieldMismatches = fieldMismatches;
            return this;
        }

        public Builder score(String score) {
            this.score = score;
            return this;
        }

        public Builder quorumMet(boolean quorumMet) {
            this.quorumMet = quorumMet;
            return this;
        }

        public Builder creditIdempotencyKey(String creditIdempotencyKey) {
            this.creditIdempotencyKey = creditIdempotencyKey;
            return this;
        }

        public ProviderAuditEvent build() {
            return new ProviderAuditEvent(this);
        }
    }
}
