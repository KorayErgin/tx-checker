package com.txvalidator.rpc;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RpcAuthConfigTest {

    @Test
    void xAuthTokenGoesToRequestHeader() {
        Map<String, String> headers = RpcAuthConfig.xAuthToken("secret").toHeaders();
        assertEquals("secret", headers.get("X-Auth-Token"));
        assertFalse(headers.containsKey("Authorization"));
    }

    @Test
    void basicAuthGoesToAuthorizationBasicHeader() {
        Map<String, String> headers = RpcAuthConfig.basic("user", "pass").toHeaders();
        String expected = "Basic " + Base64.getEncoder()
                .encodeToString("user:pass".getBytes(StandardCharsets.UTF_8));
        assertEquals(expected, headers.get("Authorization"));
        assertFalse(headers.containsKey("X-Auth-Token"));
    }

    @Test
    void yamlConvenienceFieldsResolveWithoutExplicitType() {
        RpcAuthConfig x = new RpcAuthConfig();
        x.setXAuthToken("tok-1");
        assertEquals(RpcAuthType.X_AUTH_TOKEN, x.getType());
        assertEquals("tok-1", x.toHeaders().get("X-Auth-Token"));

        RpcAuthConfig basic = new RpcAuthConfig();
        RpcBasicAuth ba = new RpcBasicAuth();
        ba.setUsername("rpc");
        ba.setPassword("pw");
        basic.setBasicAuth(ba);
        assertEquals(RpcAuthType.BASIC, basic.getType());
        assertTrue(basic.toHeaders().get("Authorization").startsWith("Basic "));
    }

    @Test
    void buildsBearerAndCustomHeader() {
        RpcAuthConfig bearer = new RpcAuthConfig();
        bearer.setType(RpcAuthType.BEARER);
        bearer.setToken("abc");
        assertEquals("Bearer abc", bearer.toHeaders().get("Authorization"));

        RpcAuthConfig custom = new RpcAuthConfig();
        custom.setType(RpcAuthType.HEADER);
        custom.setHeader("X-Auth-Token");
        custom.setValue("tok");
        assertEquals("tok", custom.toHeaders().get("X-Auth-Token"));
    }

    @Test
    void parsesAuthTypeAliases() {
        assertEquals(RpcAuthType.X_AUTH_TOKEN, RpcAuthType.from("x-auth-token"));
        assertEquals(RpcAuthType.BASIC, RpcAuthType.from("basicAuth"));
        assertEquals(RpcAuthType.NONE, RpcAuthType.from("none"));
        assertThrows(IllegalArgumentException.class, () -> RpcAuthType.from("nope"));
    }

    @Test
    void providerResolvedHeadersIncludeAuthForHttpClient() {
        RpcProviderEndpoint ep = RpcProviderEndpoint.of(
                "qn", "https://example", "mainnet", RpcAuthConfig.xAuthToken("t1"));
        ep.setHeaders(Map.of("X-Tenant", "a"));
        Map<String, String> headers = ep.resolvedHeaders();
        assertEquals("t1", headers.get("X-Auth-Token"));
        assertEquals("a", headers.get("X-Tenant"));
    }

    @Test
    void yamlXAuthTokenAndBasicAuthProduceHttpHeaders() {
        String yaml = """
                chains:
                  ethereum:
                    providers:
                      - id: token-node
                        url: https://eth.example
                        auth:
                          xAuthToken: my-x-token
                      - id: basic-node
                        url: https://eth-basic.example
                        auth:
                          basicAuth:
                            username: rpcuser
                            password: rpcpass
                """;
        RpcConfig config = new RpcConfigLoader().parse(yaml);
        Map<String, String> tokenHeaders = config.providers(com.txvalidator.model.Chain.ETHEREUM)
                .get(0).resolvedHeaders();
        Map<String, String> basicHeaders = config.providers(com.txvalidator.model.Chain.ETHEREUM)
                .get(1).resolvedHeaders();

        assertEquals("my-x-token", tokenHeaders.get("X-Auth-Token"));
        String expectedBasic = "Basic " + Base64.getEncoder()
                .encodeToString("rpcuser:rpcpass".getBytes(StandardCharsets.UTF_8));
        assertEquals(expectedBasic, basicHeaders.get("Authorization"));
    }
}
