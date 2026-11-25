package ca.algonquin.courtside.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;

/** Keeps writes spanning several tables atomic, including inside a caller's transaction. */
final class SqlTransaction {
    private SqlTransaction() {}

    @FunctionalInterface
    interface Work<T> { T run() throws SQLException; }

    static <T> T run(Connection connection, Work<T> work) throws SQLException {
        boolean ownsTransaction = connection.getAutoCommit();
        if (ownsTransaction) connection.setAutoCommit(false);
        Savepoint savepoint = ownsTransaction ? null : connection.setSavepoint();
        try {
            T result = work.run();
            if (ownsTransaction) connection.commit();
            else connection.releaseSavepoint(savepoint);
            return result;
        } catch (SQLException | RuntimeException e) {
            try {
                if (ownsTransaction) connection.rollback();
                else {
                    connection.rollback(savepoint);
                    connection.releaseSavepoint(savepoint);
                }
            } catch (SQLException rollbackError) { e.addSuppressed(rollbackError); }
            throw e;
        } finally {
            if (ownsTransaction) connection.setAutoCommit(true);
        }
    }
}
