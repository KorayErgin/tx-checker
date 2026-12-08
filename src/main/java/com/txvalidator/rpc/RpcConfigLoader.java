package com.txvalidator.rpc;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads {@link RpcConfig} from YAML. Supports {@code ${ENV}} / {@code ${ENV:default}} substitution.
 */
public final class RpcConfigLoader {

    private static final Pattern ENV = Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)(?::([^}]*))?}");
    private final ObjectMapper yamlMapper;

    public RpcConfigLoader() {
        this(defaultYamlMapper());
    }

    public RpcConfigLoader(ObjectMapper yamlMapper) {
        this.yamlMapper = Objects.requireNonNull(yamlMapper);
    }

    private static ObjectMapper defaultYamlMapper() {
        ObjectMapper mapper = new ObjectMapper(new YAMLFactory());
        mapper.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
        mapper.setVisibility(PropertyAccessor.GETTER, JsonAutoDetect.Visibility.NONE);
        mapper.setVisibility(PropertyAccessor.IS_GETTER, JsonAutoDetect.Visibility.NONE);
        mapper.setVisibility(PropertyAccessor.SETTER, JsonAutoDetect.Visibility.ANY);
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return mapper;
    }

    public RpcConfig load(Path path) {
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            return parse(raw);
        } catch (IOException e) {
            throw new RpcException("Failed to read RPC YAML: " + path, e);
        }
    }

    public RpcConfig loadClasspath(String resource) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new RpcException("RPC YAML classpath resource not found: " + resource);
            }
            String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return parse(raw);
        } catch (IOException e) {
            throw new RpcException("Failed to read RPC YAML resource: " + resource, e);
        }
    }

    public RpcConfig parse(String yaml) {
        try {
            String expanded = expandEnv(yaml, System.getenv());
            RpcYamlRoot root = yamlMapper.readValue(expanded, RpcYamlRoot.class);
            return RpcConfig.fromYamlRoot(root);
        } catch (IOException e) {
            throw new RpcException("Invalid RPC YAML", e);
        }
    }

    static String expandEnv(String input, Map<String, String> env) {
        Matcher matcher = ENV.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String defaultValue = matcher.group(2);
            String value = env.get(key);
            if (value == null || value.isEmpty()) {
                value = defaultValue != null ? defaultValue : "";
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
