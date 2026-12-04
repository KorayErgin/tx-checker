# tx-validator

Generic multi-chain transaction field checker for **Bitcoin**, **Ethereum**, **Solana**, **Avalanche**, and **Dogecoin**.

Supports:
- Native transfers (`from` / `to` / `value` / confirmations)
- **ERC-20** (`transfer` / `transferFrom` calldata + Transfer logs)
- **SPL** (`transfer` / `transferChecked`, including inner instructions)
- Optional **JSON-RPC HTTP fetch** layer

## Flow

```
RPC fetch (optional) → native JSON → NativeTxParser → NormalizedTransaction
                                                          ↓
                              ExpectedTransaction → Validator → ValidationResult
```

## Offline validation

```java
TxValidationService service = new TxValidationService();

ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0xabc")
        .from("0xsender")
        .to("0xreceiver")
        .value("1.5")
        .assetType(AssetType.TOKEN)
        .tokenAddress("0xTokenContract")
        .minConfirmations(12)
        .build();

ValidationResult result = service.validate(expected, nativeJsonString);
```

## Live RPC fetch

```java
RpcEndpoints endpoints = RpcEndpoints.defaults()
        .with(Chain.ETHEREUM, "https://your-eth-rpc")
        .with(Chain.BITCOIN, "https://your-btc-rpc");

TxValidationService service = new TxValidationService(endpoints);

ValidationResult result = service.fetchAndValidate(
        ExpectedTransaction.builder(Chain.ETHEREUM, "0xabc")
                .from("0xsender")
                .to("0xreceiver")
                .value("10")
                .tokenAddress("0xToken")
                .minConfirmations(12)
                .build()
);
```

EVM fetch merges `eth_getTransactionByHash` + receipt logs/status + `eth_blockNumber`.  
Solana fetch uses `getTransaction` (jsonParsed) + `getSlot`.  
UTXO fetch uses `getrawtransaction` (verbose).

## Token notes

| Type | Detection | `tokenAddress` | `to` |
|------|-----------|----------------|------|
| ERC-20 | `input` selector `a9059cbb` / `23b872dd`, or Transfer logs | contract | recipient |
| SPL | parsed `transfer` / `transferChecked` with mint/amount | mint | destination token account |

Optional helper fields on native JSON: `_tokenDecimals`, `_tokenSymbol`, `_latestBlockNumber`, `_currentSlot`.

## Run

```bash
mvn test
mvn -q exec:java
```
