# tx-checker

Generic multi-chain transaction field / security checker for **Bitcoin**, **Ethereum**, **Solana**, **Avalanche**, and **Dogecoin**.

Supports:
- Native transfers (`from` / `to` / `value` / confirmations)
- **ERC-20** / **SPL** token transfers
- Security policy checks (allowlists, chainId/network, amount `>=`, memo, tx age, address format)
- **Multi-provider consensus** (e.g. 3/3 node responses must pass)

## Flow

```
provider-1 JSON ─┐
provider-2 JSON ─┼→ each: parse → security validate → OK?
provider-3 JSON ─┘                    ↓
                         cross-check critical fields
                                      ↓
                              3/3 quorum → proceed
```

## Single-provider validate

```java
ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
        .allowDepositAddress("0xYourDepositWallet")
        .allowTokenAddress("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48") // USDC
        .value("10")
        .build();

ValidationResult result = service.validate(expected, nativeJson);
```

`securityDeposit(...)` enables strict mode: success required, amount `AT_LEAST`, chain defaults for confirmations / chainId / network, address format checks.

## 3/3 provider consensus

```java
ConsensusValidationResult consensus = service.multiProvider().validateAll(
        expected,
        List.of(
                new ProviderResponse("alchemy", json1),
                new ProviderResponse("infura", json2),
                new ProviderResponse("quicknode", json3)
        )
);

if (consensus.isQuorumMet()) {
    // safe to credit — score is 3/3 and critical fields agree
}
```

Each provider response is validated independently. Quorum requires all required providers to pass **and** agree on `from` / `to` / `value` / `token` / `success` / `chainId|network` / `memo`.

## Security fields

| Check | How |
|-------|-----|
| Deposit address | `to` and/or `allowedDepositAddresses` |
| Token allowlist | `tokenAddress` / `allowedTokenAddresses` |
| Amount | `EXACT` or `AT_LEAST` (`>=`) |
| Network | EVM `chainId`, others `network` |
| Finality | `minConfirmations` / `minConfirmationStatus` |
| Success | receipt / meta.err |
| Memo | optional exact match |
| Tx age | `maxTxAgeSeconds` + `_blockTime` |
| Address format | basic chain-specific shape check |

Helper fields on native JSON: `_chainId`, `_network`, `_memo`, `_blockTime`, `_latestBlockNumber`, `_currentSlot`, `_tokenDecimals`.

## Run

```bash
mvn test
mvn -q exec:java
```
