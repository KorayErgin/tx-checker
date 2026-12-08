package com.txvalidator.rpc;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.LinkedHashMap;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public final class RpcYamlRoot {

    private Map<String, RpcChainYaml> chains = new LinkedHashMap<>();

    public Map<String, RpcChainYaml> getChains() {
        return chains;
    }

    public void setChains(Map<String, RpcChainYaml> chains) {
        this.chains = chains != null ? chains : new LinkedHashMap<>();
    }
}
