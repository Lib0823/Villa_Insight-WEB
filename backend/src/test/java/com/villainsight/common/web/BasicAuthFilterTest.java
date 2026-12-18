package com.villainsight.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.villainsight.common.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class BasicAuthFilterTest {

    private BasicAuthFilter filter() {
        AppProperties props = mock(AppProperties.class);
        when(props.web()).thenReturn(new AppProperties.Web("dist", "villa", "s3cret"));
        return new BasicAuthFilter(props);
    }

    private static String basic(String s) {
        return "Basic " + Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void acceptsOnlyTheConfiguredAccount() {
        BasicAuthFilter f = filter();
        assertThat(f.matches(basic("villa:s3cret"))).isTrue();
        assertThat(f.matches(basic("villa:wrong"))).isFalse();
        assertThat(f.matches("Bearer x")).isFalse();
        assertThat(f.matches("Basic %%%")).isFalse();
        assertThat(f.matches(null)).isFalse();
    }
}
