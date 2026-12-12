package io.github.dshelemonchak.markupresume.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class McpSecurityTest {

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8080/mcp", "http://127.0.0.1:3001/mcp", "http://[::1]/mcp"})
    void loopbackHttpIsLocal(String mcpUrl) {
        assertThat(McpSecurity.isLocal(mcpUrl)).isTrue();
    }

    @Test
    void httpsIsHosted() {
        assertThat(McpSecurity.isLocal("https://markup.example/mcp")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://markup.example/mcp", "ftp://localhost/mcp"})
    void anythingElseRefusesToStart(String mcpUrl) {
        assertThatThrownBy(() -> McpSecurity.isLocal(mcpUrl)).isInstanceOf(IllegalStateException.class);
    }
}
