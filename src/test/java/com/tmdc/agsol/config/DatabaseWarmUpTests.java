package com.tmdc.agsol.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatabaseWarmUpTests {

    @Test
    void opensAndReturnsOneConnection() throws SQLException {
        HikariDataSource dataSource = mock(HikariDataSource.class);
        Connection connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);

        DatabaseWarmUp.warmUp(dataSource);

        verify(connection).close();
    }

    @Test
    void anUnreachableDatabaseIsLeftForTheFirstRequest() throws SQLException {
        HikariDataSource dataSource = mock(HikariDataSource.class);
        when(dataSource.getConnection()).thenThrow(new SQLException("connection refused"));

        assertThatCode(() -> DatabaseWarmUp.warmUp(dataSource)).doesNotThrowAnyException();
    }

    @Test
    void otherBeansPassThroughUntouched() {
        Object bean = new Object();
        assertThat(new DatabaseWarmUp().postProcessAfterInitialization(bean, "other")).isSameAs(bean);
    }
}
