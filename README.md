# tx-checker

Custody-oriented multi-chain inbound deposit checker for **Bitcoin**, **Ethereum**, **Solana**, **Avalanche**, and **Dogecoin**.

The library does **not** credit balances. It tells you whether N independent RPC views of a tx agree under a strict deposit policy; your ledger then CAS-credits once.

---

## End-to-end flow

```text
1. CONFIG     YAML RPC endpoints + auth + finality policy
       ↓
2. POLICY     ExpectedTransaction.securityDeposit (what must be true on-chain)
       ↓
3. FETCH      every configured provider → native JSON (+ auth headers)
       ↓
4. PARSE      chain parser + ParseContext → NormalizedTransaction
       ↓
5. VALIDATE   TransactionFieldValidator vs ExpectedTransaction (per provider)
       ↓
6. QUORUM     majority clique ≥ floor(n/2)+1; duplicate providerId rejected
       ↓
7. AUDIT      CONSENSUS_ACCEPT / REJECT (+ anomalies) to stderr / JDBC / SIEM
       ↓
8. CREDIT     only if quorumMet → CreditIdempotencyKey CAS on your ledger
```

### 1) Configure RPC nodes

Copy `src/main/resources/rpc-config.example.yaml` → `rpc-config.yaml`.  
`${ENV}` / `${ENV:default}` are expanded at load.

```yaml
chains:
  ethereum:
    network: mainnet
    minConfirmations: 12
    minConfirmationStatus: FINALIZED
    chainId: 1
    providers:
      - id: alchemy
        url: https://eth-mainnet.g.alchemy.com/v2/${ALCHEMY_API_KEY}
        auth: { type: none }
      - id: gateway
        url: https://gw.example/rpc
        auth:
          xAuthToken: ${QN_TOKEN}   # → X-Auth-Token
  bitcoin:
    minConfirmations: 6
    minConfirmationStatus: CONFIRMED
    url: https://btc-rpc.internal
    auth:
      basicAuth:                    # → Authorization: Basic ...
        username: u
        password: p
```

`JsonRpcClient` attaches auth on every call:

| YAML | Request header |
|------|----------------|
| `auth.xAuthToken` | `X-Auth-Token: <value>` |
| `auth.basicAuth` | `Authorization: Basic base64(user:pass)` |
| `type: bearer` + `token` | `Authorization: Bearer …` |
| `type: header` + `header`/`value` | custom |
| `type: none` | no auth |

Aliases: `x-auth-token`, `x_auth_token`, `basic_auth`.

### 2) Build the deposit policy

```java
RpcEndpoints endpoints = RpcEndpoints.fromYaml(Path.of("rpc-config.yaml"));
TxValidationService service = new TxValidationService(endpoints);

ExpectedTransaction expected = ExpectedTransaction.securityDeposit(
                Chain.ETHEREUM, txHash, endpoints.config())
        .assetType(AssetType.NATIVE)          // required
        .allowDepositAddress("0xDeposit...")
        .value("10")
        .build(); // minConfirmations / minConfirmationStatus / chainId from YAML
```

TOKEN deposits need your registry decimals — never trust provider JSON:

```java
ExpectedTransaction tokenExpected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, txHash, endpoints.config())
        .assetType(AssetType.TOKEN)
        .allowDepositAddress("0xDeposit...")
        .allowTokenAddress("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48")
        .tokenDecimals(6)
        .value("10")
        .build();
```

Strict mode also requires: deposit target, value, chainId/network on payloads, EVM receipt `status`, ERC-20 Transfer logs, max tx age (7d default).

**Finality policy (from YAML → `ChainRpcPolicy`):**

| Field | Role |
|-------|------|
| `minConfirmations` | Numeric floor — confirmations ≥ this |
| `minConfirmationStatus` | Semantic floor — status ≥ this |
| `network` / `chainId` | Expected network identity |
| `maxTxAgeSeconds` | Reject old deposits |

Status order: `UNCONFIRMED` → `PROCESSED` → `CONFIRMED` → `FINALIZED`.  
`FINALIZED` = irreversible (Solana `finalized`; EVM/UTXO at finalized confirmation threshold). Both floors can apply; either failure rejects.

### 3) Fetch from every provider

```java
List<ProviderResponse> responses = service.fetchAllProviderResponses(expected);
```

`ChainTxFetcherRegistry` picks EVM / Solana / UTXO fetchers, calls each YAML provider (with auth headers), returns `providerId` + native JSON. Settlement needs **≥ 2** providers.

### 4–5) Parse → per-provider validate

For each response, `validateProviderPayload`:

1. Unwrap JSON-RPC `result` if present  
2. Chain parser (`EvmNativeTxParser` / `SolanaNativeTxParser` / `UtxoNativeTxParser`) + `ParseContext` → `NormalizedTransaction`  
3. `TransactionFieldValidator` compares actual vs `ExpectedTransaction` (address, value, asset, confirmations, confirmationStatus, success, age, …)

Custody parser highlights:

| Area | Behavior |
|------|----------|
| EVM chainId/network | Required; network from `eth_chainId` only |
| EVM success | Receipt `status` required |
| ERC-20 | Logs first; matching Transfer + registry decimals |
| UTXO | Policy targets only; multi allowlisted dest → reject; 0-conf only if RBF=`no` |
| Solana | ATA owner from token balances; confirmations = slot delta |

Helper fields you may attach on native JSON:  
`_chainId`, `_network`, `_memo`, `_blockTime`, `_latestBlockNumber`, `_currentSlot`, `_tokenDecimals`, `_expectedTo`

### 6) Majority quorum

```java
ConsensusValidationResult consensus = service.multiProvider(audit)
        .validateAll(expected, responses, requestId);
```

- **N=2** → **2/2**  
- **N=3** → **2/3** (`floor(n/2)+1`)  
- Duplicate `providerId` → reject  
- Passing providers must form a **clique** on settlement fields (amount exact, `blockTime`, `confirmations`, `confirmationStatus`, …)  
- Failures: `InsufficientProvidersException` (N&lt;2) or `QuorumNotMetException`

Public `validate()` / `fetchAndValidate()` reject `strictSecurity` — they are inspection/debug only. Settlement API is **only** `validateAll`.

### 7) Audit

```java
JdbcProviderAuditLogger db = new JdbcProviderAuditLogger(dataSource);
db.ensureSchema();
CollectingProviderAuditLogger audit = new CollectingProviderAuditLogger(
        ProviderAuditLogger.composite(ProviderAuditLogger.jsonStderr(), db));
```

Each `ProviderAuditEvent`: `errorCode`, `severity`, `correlationId`, `chain`, `assetType`, `depositAddress`, `score`, `quorumMet`, `creditIdempotencyKey`, failures, `nativeJsonSha256`.  
`event.toJson()` → SIEM; JDBC → `tx_provider_audit`.

Reasons: `MISSING_OR_EMPTY`, `PARSE_OR_RUNTIME_ERROR`, `POLICY_FAIL`, `DIVERGENT_FROM_MAJORITY`, `INSUFFICIENT_PROVIDERS`, `CONSENSUS_ACCEPT`, `CONSENSUS_REJECT`, `CREDIT_CAS_APPLIED`, `CREDIT_CAS_DUPLICATE`.

### 8) Credit (your ledger)

```java
try {
    ConsensusValidationResult consensus = service.multiProvider(audit)
            .validateAll(expected, responses, requestId);

    CreditIdempotencyKey key = CreditIdempotencyKey.from(expected, consensus.getAgreedSnapshot());
    boolean applied = ledger.compareAndSet(key);   // your CAS
    multi.recordCreditCas(expected, key, applied, requestId);
} catch (InsufficientProvidersException e) {
    // errorCode=INSUFFICIENT_PROVIDERS; audit already emitted
} catch (QuorumNotMetException e) {
    // errorCode=QUORUM_NOT_MET; e.getResult() / e.getAuditEvents()
}
```

Key shape: `(chain, txHash, deposit, asset)`. Apply balance **only** after successful CAS so retries cannot double-credit.

---

## Run

```bash
mvn test
mvn -q exec:java
```
