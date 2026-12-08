# tx-checker

Custody-oriented multi-chain inbound tx checker for **Bitcoin**, **Ethereum**, **Solana**, **Avalanche**, and **Dogecoin**.

## Settlement path (inbound deposits)

```text
N provider JSON → parse(ParseContext) → security validate
        → unique providers + majority clique (≥ floor(n/2)+1)
        → audit (anomaly + CONSENSUS_ACCEPT/REJECT)
        → if quorumMet: CAS CreditIdempotencyKey then credit
```

- **N=2** → requires **2/2**
- **N=3** → **2/3**
- Duplicate `providerId` rejected
- Finality fields (`confirmations`, `confirmationStatus`) are part of consensus

## Security deposit policy

```java
ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, txHash)
        .assetType(AssetType.NATIVE) // required
        .allowDepositAddress("0xDeposit...")
        .value("10")
        .build();

// TOKEN example — decimals MUST come from your registry, never from provider JSON:
ExpectedTransaction tokenExpected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, txHash)
        .assetType(AssetType.TOKEN)
        .allowDepositAddress("0xDeposit...")
        .allowTokenAddress("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48")
        .tokenDecimals(6)
        .value("10")
        .build();
```

Strict mode requires: `assetType`, deposit target, value, trusted `tokenDecimals` (TOKEN), chainId/network on payloads, receipt `status` (EVM), Transfer **logs** for TOKEN, max tx age (7d default).

## Multi-provider + audit / error reporting

```java
JdbcProviderAuditLogger db = new JdbcProviderAuditLogger(dataSource);
db.ensureSchema(); // or migrate SCHEMA_DDL
CollectingProviderAuditLogger audit = new CollectingProviderAuditLogger(
        ProviderAuditLogger.composite(ProviderAuditLogger.jsonStderr(), db));

try {
    ConsensusValidationResult consensus = service.multiProvider(audit)
            .validateAll(expected, responses, requestId);
    CreditIdempotencyKey key = CreditIdempotencyKey.from(expected, consensus.getAgreedSnapshot());
    boolean applied = ledger.compareAndSet(key);
    multi.recordCreditCas(expected, key, applied, requestId);
} catch (InsufficientProvidersException e) {
    // errorCode=INSUFFICIENT_PROVIDERS; e.getAuditEvents() already logged/persisted
} catch (QuorumNotMetException e) {
    // errorCode=QUORUM_NOT_MET; e.getAuditEvents() / e.getResult()
}
```

Each `ProviderAuditEvent` carries: `errorCode`, `severity`, `correlationId`, `chain`, `assetType`, `depositAddress`, `score`, `quorumMet`, `creditIdempotencyKey`, failures, `nativeJsonSha256` (+ preview in logs; full JSON off by default in DB).

Use `event.toJson()` for SIEM and `JdbcProviderAuditLogger` / `tx_provider_audit` for durable error reports.
`validate()` rejects `securityDeposit` / strict policies — settlement is only `validateAll`; inspection needs `validateForInspection(..., SettlementDebug)`.

Audit reasons: `MISSING_OR_EMPTY`, `PARSE_OR_RUNTIME_ERROR`, `POLICY_FAIL`, `DIVERGENT_FROM_MAJORITY`, `INSUFFICIENT_PROVIDERS`, `CONSENSUS_ACCEPT`, `CONSENSUS_REJECT`, `CREDIT_CAS_APPLIED`, `CREDIT_CAS_DUPLICATE`.

## Custody parser rules

| Area | Behavior |
|------|----------|
| EVM chainId/network | Required in custody; network derived from `eth_chainId` only |
| EVM success | Receipt `status` required; missing → fail |
| ERC-20 | **Logs first**; custody TOKEN requires matching Transfer log + registry decimals |
| UTXO | Policy-only targets; multi allowlisted destinations → reject; 0-conf only if RBF=`no` |
| ERC-20 multi-log | Same token+to summed; divergent token/to in custody → reject |
| Solana | ATA owner from token balances only; multi-leg same dest summed; confirmations = slot delta |
| Providers / quorum | ≥2 providers + `strictSecurity`; majority (`floor(n/2)+1`) or throw |
| Settlement API | Only `validateAll` + CAS; public `validate` blocks strictSecurity |
| Amount consensus | Exact (`BigDecimal.ZERO` tolerance); `blockTime` in consensus |
| Single-provider fetch | Blocked for settlement (`fetchAndValidate` throws) |

## Helper fields on native JSON

`_chainId`, `_network`, `_memo`, `_blockTime`, `_latestBlockNumber`, `_currentSlot`, `_tokenDecimals`, `_expectedTo`

## Run

```bash
mvn test
mvn -q exec:java
```

Single-provider `fetchAndValidate` is for debug only — not a settlement signal.
