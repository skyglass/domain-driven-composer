package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ParameterMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLClientInfoException;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Every abstract method of the java.sql interfaces the driver implements is either implemented by the driver's class or
 * refused by a default of its {@code Unsupported...Methods} interface, with E-JDBC-1 and SQLSTATE 0A000.
 */
class JavaSqlCompletenessTest {
    private static final Map<Class<?>, Class<?>> IMPLEMENTATIONS = Map.of(Connection.class, DdcConnection.class,
            Statement.class, DdcStatement.class, PreparedStatement.class, DdcPreparedStatement.class, ResultSet.class,
            DdcResultSet.class, DatabaseMetaData.class, DdcDatabaseMetaData.class, ResultSetMetaData.class,
            DdcResultSetMetaData.class, ParameterMetaData.class, DdcParameterMetaData.class);

    @Test
    void decidesEveryAbstractMethodOfJavaSql() throws NoSuchMethodException {
        final List<String> undecided = new ArrayList<>();
        for (final Map.Entry<Class<?>, Class<?>> entry : IMPLEMENTATIONS.entrySet()) {
            for (final Method method : entry.getKey().getMethods()) {
                if (Modifier.isAbstract(method.getModifiers())) {
                    final Method decided = entry.getValue().getMethod(method.getName(), method.getParameterTypes());
                    if (Modifier.isAbstract(decided.getModifiers())) {
                        undecided.add(entry.getKey().getSimpleName() + "." + method.getName());
                    }
                }
            }
        }
        assertThat(undecided).isEmpty();
    }

    @Test
    void refusesEveryUnsupportedMethodWithItsErrorCode() throws ReflectiveOperationException {
        final Object[] targets = { new ScriptedConnection(), new UnsupportedStatementMethods() { },
            new UnsupportedPreparedStatementMethods() { }, new UnsupportedResultSetMethods() { },
            new UnsupportedDatabaseMetaDataMethods() { }, new UnsupportedResultSetMetaDataMethods() { },
            new UnsupportedParameterMetaDataMethods() { } };
        int refused = 0;
        for (final Object target : targets) {
            for (final Class<?> type : target.getClass().getInterfaces()) {
                for (final Method method : type.getDeclaredMethods()) {
                    if (method.isDefault()) {
                        assertRefused(target, method);
                        refused++;
                    }
                }
            }
        }
        assertThat(refused).isGreaterThan(300);
    }

    private static void assertRefused(final Object target, final Method method) throws ReflectiveOperationException {
        final Object[] arguments = new Object[method.getParameterCount()];
        final Class<?>[] types = method.getParameterTypes();
        for (int index = 0; index < arguments.length; index++) {
            arguments[index] = defaultValue(types[index]);
        }
        assertThatThrownBy(() -> {
            try {
                method.invoke(target, arguments);
            } catch (final java.lang.reflect.InvocationTargetException exception) {
                throw exception.getCause();
            }
        }).as(method.toString()).satisfies(thrown -> {
            if (thrown instanceof SQLException sql) {
                assertThat((Object) sql).isInstanceOfAny(SQLFeatureNotSupportedException.class, SQLClientInfoException.class);
                assertThat(sql.getSQLState()).isEqualTo("0A000");
            } else {
                assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
            }
            assertThat(thrown.getMessage()).startsWith("E-JDBC-1");
        });
    }

    private static Object defaultValue(final Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return 'a';
        }
        final Map<Class<?>, Object> zeros = Map.of(int.class, 0, long.class, 0L, double.class, 0d, float.class, 0f,
                short.class, (short) 0, byte.class, (byte) 0);
        return zeros.get(type);
    }

    /** A target of the connection's refusals, without a gateway behind it. */
    private static final class ScriptedConnection implements UnsupportedConnectionMethods {
    }
}
