package ca.algonquin.courtside.dao;

/**
 * Thrown when a database call fails or a rule is broken.
 * The message is written so the UI can show it to the user as is.
 */
public class DataException extends RuntimeException {
    public DataException(String message) {
        super(message);
    }

    public DataException(String message, Throwable cause) {
        super(message, cause);
    }
}
