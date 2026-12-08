package com.txvalidator.rpc;

import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.ExpectedTransaction;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RpcConfigLoaderTest {

    @Test
    void loadsMultiProviderYamlWithAuthAndEnvDefaults() {
        String yaml = """
                chains:
                  ethereum:
                    network: mainnet
                    minConfirmations: 15
                    minConfirmationStatus: FINALIZED
                    chainId: 1
                    providers:
                      - id: alchemy
                        url: https://eth.example/${MISSING_KEY:demo}
                        auth:
                          type: none
                      - id: gateway
                        url: https://gw.example/rpc
                        auth:
                          type: x-auth-token
                          token: ${MISSING_TOKEN:tok-123}
                      - id: node
                        url: https://node.example
                        auth:
                          type: basic
                          username: rpc
                          password: secret
                  bitcoin:
                    network: mainnet
                    minConfirmations: 3
                    url: https://btc.example
                    auth:
                      type: basic
                      username: u
                      password: p
                  solana:
                    network: mainnet
                    minConfirmationStatus: FINALIZED
                    providers:
                      - id: sol
                        url: https://api.mainnet-beta.solana.com
                        auth:
                          type: none
                """;

        RpcConfig config = new RpcConfigLoader().parse(yaml);
        List<RpcProviderEndpoint> eth = config.providers(Chain.ETHEREUM);
        assertEquals(3, eth.size());
        assertEquals("https://eth.example/demo", eth.get(0).getUrl());
        assertEquals("tok-123", eth.get(1).getAuth().toHeaders().get("X-Auth-Token"));
        assertTrue(eth.get(2).getAuth().toHeaders().get("Authorization").startsWith("Basic "));
        assertEquals("mainnet", eth.get(0).getNetwork());
        assertEquals(15L, config.policy(Chain.ETHEREUM).getMinConfirmations());
        assertEquals(ConfirmationStatus.FINALIZED, config.policy(Chain.ETHEREUM).getMinConfirmationStatus());
        assertEquals(3L, config.policy(Chain.BITCOIN).getMinConfirmations());
        assertNull(config.policy(Chain.SOLANA).getMinConfirmations());

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.BITCOIN, "txid", config)
                .assetType(com.txvalidator.model.AssetType.NATIVE)
                .allowDepositAddress("bc1qar0srrr7xfkvy5l643lydnw9re59gjvdpy6n7h")
                .value("1")
                .build();
        assertEquals(3L, expected.getMinConfirmations());

        RpcProviderEndpoint btc = config.primary(Chain.BITCOIN);
        assertEquals("default", btc.getId());
        assertEquals(RpcAuthType.BASIC, btc.getAuth().getType());
    }

    @Test
    void expandsEnvPlaceholders() {
        String expanded = RpcConfigLoader.expandEnv(
                "https://x/${API_KEY}/v1 ${API_KEY:fallback}",
                Map.of("API_KEY", "abc"));
        assertEquals("https://x/abc/v1 abc", expanded);
    }

    @Test
    void loadsExampleClasspathResource() {
        RpcConfig config = new RpcConfigLoader().loadClasspath("rpc-config.example.yaml");
        assertTrue(config.asMap().containsKey(Chain.ETHEREUM));
        assertTrue(config.providers(Chain.ETHEREUM).size() >= 2);
        RpcProviderEndpoint quicknode = config.providers(Chain.ETHEREUM).stream()
                .filter(p -> "quicknode".equals(p.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(RpcAuthType.X_AUTH_TOKEN, quicknode.getAuth().getType());
        assertEquals("replace-me", quicknode.resolvedHeaders().get("X-Auth-Token"));

        RpcProviderEndpoint selfHosted = config.providers(Chain.ETHEREUM).stream()
                .filter(p -> "self-hosted".equals(p.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(RpcAuthType.BASIC, selfHosted.getAuth().getType());
        assertTrue(selfHosted.resolvedHeaders().get("Authorization").startsWith("Basic "));
    }
}
