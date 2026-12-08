package com.txvalidator.audit;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;

/**
 * Persists audit events to a JDBC table for error reporting / forensics.
 * Call {@link #ensureSchema()} once at startup (or apply {@link #SCHEMA_DDL} via migration).
 */
public final class JdbcProviderAuditLogger implements ProviderAuditLogger {

    public static final String SCHEMA_DDL = """
            CREATE TABLE IF NOT EXISTS tx_provider_audit (
              id BIGSERIAL PRIMARY KEY,
              observed_at TIMESTAMPTZ NOT NULL,
              correlation_id VARCHAR(128),
              error_code VARCHAR(64) NOT NULL,
              severity VARCHAR(16) NOT NULL,
              chain VARCHAR(32),
              asset_type VARCHAR(16),
              tx_hash VARCHAR(128) NOT NULL,
              deposit_address VARCHAR(256),
              provider_id VARCHAR(128) NOT NULL,
              reason VARCHAR(64) NOT NULL,
              score VARCHAR(32),
              quorum_met BOOLEAN NOT NULL,
              credit_idempotency_key VARCHAR(512),
              detail TEXT,
              validation_failures TEXT,
              field_mismatches TEXT,
              native_json_sha256 CHAR(64),
              native_json TEXT,
              payload_json TEXT NOT NULL
            )
            """;

    private static final String INSERT_SQL = """
            INSERT INTO tx_provider_audit (
              observed_at, correlation_id, error_code, severity, chain, asset_type,
              tx_hash, deposit_address, provider_id, reason, score, quorum_met,
              credit_idempotency_key, detail, validation_failures, field_mismatches,
              native_json_sha256, native_json, payload_json
            ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """;

    private final DataSource dataSource;
    private final boolean storeFullNativeJson;

    /** Defaults to hash-only native payload retention (privacy-safe). */
    public JdbcProviderAuditLogger(DataSource dataSource) {
        this(dataSource, false);
    }

    /**
     * @param storeFullNativeJson when true, persists full provider JSON (break-glass forensics only)
     */
    public JdbcProviderAuditLogger(DataSource dataSource, boolean storeFullNativeJson) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.storeFullNativeJson = storeFullNativeJson;
    }

    public void ensureSchema() {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(SCHEMA_DDL);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to ensure tx_provider_audit schema", e);
        }
    }

    @Override
    public void log(ProviderAuditEvent event) {
        Objects.requireNonNull(event, "event");
        try (Connection connection = dataSource.getConnection();
             PreparedStatement ps = connection.prepareStatement(INSERT_SQL)) {
            int i = 1;
            ps.setTimestamp(i++, Timestamp.from(event.getObservedAt() != null
                    ? event.getObservedAt() : Instant.now()));
            ps.setString(i++, event.getCorrelationId());
            ps.setString(i++, event.getErrorCode().name());
            ps.setString(i++, event.getSeverity());
            ps.setString(i++, event.getChain() != null ? event.getChain().name() : null);
            ps.setString(i++, event.getAssetType() != null ? event.getAssetType().name() : null);
            ps.setString(i++, event.getTxHash());
            ps.setString(i++, event.getDepositAddress());
            ps.setString(i++, event.getProviderId());
            ps.setString(i++, event.getReason().name());
            ps.setString(i++, event.getScore());
            ps.setBoolean(i++, event.isQuorumMet());
            ps.setString(i++, event.getCreditIdempotencyKey());
            ps.setString(i++, event.getDetail());
            ps.setString(i++, String.join("|", event.getValidationFailures()));
            ps.setString(i++, String.join("|", event.getFieldMismatches()));
            ps.setString(i++, event.getNativeJsonSha256());
            ps.setString(i++, storeFullNativeJson ? event.getNativeJson() : null);
            ps.setString(i, event.toJson());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to persist audit event txHash=" + event.getTxHash()
                            + " reason=" + event.getReason(), e);
        }
    }
}
