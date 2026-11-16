package com.tmdc.agsol.config;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.sql.DataSource;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class SlowRequestLogFilterTests {

    @SuppressWarnings("unchecked")
    private static SlowRequestLogFilter filter(Duration threshold, DataSource dataSource) {
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(dataSource);
        return new SlowRequestLogFilter(threshold, provider);
    }

    private static HikariDataSource poolWith(int active, int idle, int waiting) {
        HikariDataSource hikari = mock(HikariDataSource.class);
        HikariPoolMXBean pool = mock(HikariPoolMXBean.class);
        when(hikari.getHikariPoolMXBean()).thenReturn(pool);
        when(hikari.getMaximumPoolSize()).thenReturn(3);
        when(pool.getActiveConnections()).thenReturn(active);
        when(pool.getIdleConnections()).thenReturn(idle);
        when(pool.getThreadsAwaitingConnection()).thenReturn(waiting);
        return hikari;
    }

    @Test
    void slowRequestsAreLoggedWithThePoolButWithoutTheQueryString(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/confirm-email");
        request.setQueryString("token=secret-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(302);

        filter(Duration.ZERO, poolWith(3, 0, 2)).doFilter(request, response, new MockFilterChain());

        assertThat(output).contains("Slow request: GET /api/v1/auth/confirm-email took")
                .contains("status 302")
                .contains("database pool: 3 active, 0 idle, 2 waiting, 3 max")
                .doesNotContain("secret-token");
    }

    @Test
    void fastRequestsAreNotLogged(CapturedOutput output) throws Exception {
        filter(Duration.ofSeconds(10), poolWith(0, 1, 0)).doFilter(
                new MockHttpServletRequest("GET", "/api/v1/auth/me"), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(output).doesNotContain("Slow request");
    }

    @Test
    void aPoolThatHasNotStartedIsSaidSo() {
        HikariDataSource unstarted = mock(HikariDataSource.class);

        assertThat(filter(Duration.ZERO, unstarted).poolState()).isEqualTo("not started");
        assertThat(filter(Duration.ZERO, mock(DataSource.class)).poolState()).isEqualTo("not started");
        assertThat(filter(Duration.ZERO, null).poolState()).isEqualTo("not started");
    }
}
