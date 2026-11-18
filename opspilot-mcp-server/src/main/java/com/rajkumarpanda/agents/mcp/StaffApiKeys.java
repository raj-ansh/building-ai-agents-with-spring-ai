package com.rajkumarpanda.agents.mcp;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springaicommunity.mcp.security.server.apikey.ApiKeyEntity;
import org.springaicommunity.mcp.security.server.apikey.ApiKeyEntityRepository;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * The API keys this server accepts, built from configuration. Each key
 * is "id.secret"; only a bcrypt hash of the secret is kept in memory.
 */
public class StaffApiKeys
        implements ApiKeyEntityRepository<StaffApiKeys.StaffApiKey> {

    /** One configured key; a blank secret switches the key off. */
    public record KeyConfig(String id, String name, String secret,
            List<String> authorities) {
    }

    private final Map<String, StaffApiKey> keys;

    public StaffApiKeys(List<KeyConfig> configured) {
        PasswordEncoder encoder =
                PasswordEncoderFactories.createDelegatingPasswordEncoder();
        this.keys = configured.stream()
                .filter(k -> k.secret() != null && !k.secret().isBlank())
                .map(k -> new StaffApiKey(k.id(), k.name(),
                        encoder.encode(k.secret()),
                        AuthorityUtils.createAuthorityList(k.authorities())))
                .collect(Collectors.toMap(StaffApiKey::getId,
                        Function.identity()));
    }

    @Override
    public @Nullable StaffApiKey findByKeyId(String keyId) {
        StaffApiKey key = keys.get(keyId);
        // Spring Security erases credentials after login: hand out copies.
        return key == null ? null : key.copy();
    }

    public int size() {
        return keys.size();
    }

    /** An API key holder: a client of this server, with its rights. */
    public static final class StaffApiKey implements ApiKeyEntity {

        private final String id;
        private final String name;
        private @Nullable String secretHash;
        private final List<GrantedAuthority> authorities;

        StaffApiKey(String id, String name, @Nullable String secretHash,
                List<GrantedAuthority> authorities) {
            this.id = id;
            this.name = name;
            this.secretHash = secretHash;
            this.authorities = authorities;
        }

        @Override
        public String getId() {
            return id;
        }

        @Override
        public @Nullable String getSecret() {
            return secretHash;
        }

        public String getName() {
            return name;
        }

        @Override
        public List<GrantedAuthority> getAuthorities() {
            return authorities;
        }

        @Override
        public void eraseCredentials() {
            this.secretHash = null;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends ApiKeyEntity> T copy() {
            return (T) new StaffApiKey(id, name, secretHash, authorities);
        }
    }
}
