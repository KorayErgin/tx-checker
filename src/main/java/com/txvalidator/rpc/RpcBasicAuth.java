package com.txvalidator.rpc;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Nested YAML block: {@code auth.basicAuth.username / password}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class RpcBasicAuth {

    private String username;
    private String password;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public boolean isSet() {
        return (username != null && !username.isBlank()) || (password != null && !password.isBlank());
    }
}
