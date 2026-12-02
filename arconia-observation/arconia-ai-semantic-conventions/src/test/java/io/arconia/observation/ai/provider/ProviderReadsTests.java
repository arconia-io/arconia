package io.arconia.observation.ai.provider;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link ProviderReads}.
 */
class ProviderReadsTests {

    @Test
    void shouldReturnTheValueRead() {
        assertThat(ProviderReads.<String, Integer>read("reader", String::length)).isEqualTo(6);
    }

    @Test
    void shouldReturnNullWhenReadingFails() {
        assertThat(ProviderReads.<String, Integer>read("reader", reader -> {
            throw new IllegalStateException("Unexpected data");
        })).isNull();
    }

    @Test
    void shouldReturnNullWhenAClassIsMissing() {
        assertThat(ProviderReads.<String, Integer>read("reader", reader -> {
            throw new NoClassDefFoundError("com/openai/models/decisions/Decision$Usage");
        })).isNull();
    }

    @Test
    void shouldConvertTokenCounts() {
        assertThat(ProviderReads.toInt(42L)).isEqualTo(42);
    }

    @Test
    void shouldCapTokenCountsThatOverflow() {
        assertThat(ProviderReads.toInt(Long.MAX_VALUE)).isEqualTo(Integer.MAX_VALUE);
    }

}
