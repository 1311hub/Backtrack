package com.backtrack.exception;

/**
 * Custom checked exception thrown for invalid version control or repository operations
 * in BACKTRACK.
 */
public class BacktrackException extends Exception {

    /**
     * Categorizes the cause of a BACKTRACK error for clear user and UI handling.
     */
    public enum ErrorCode {
        INVALID_REPOSITORY,
        REPOSITORY_ALREADY_EXISTS,
        FILE_NOT_FOUND,
        FILE_OUTSIDE_REPOSITORY,
        NOTHING_TO_COMMIT,
        BRANCH_NOT_FOUND,
        BRANCH_ALREADY_EXISTS,
        CANNOT_DELETE_CURRENT_BRANCH,
        COMMIT_NOT_FOUND,
        MERGE_CONFLICT,
        INVALID_OPERATION,
        IO_ERROR
    }

    private final ErrorCode errorCode;

    public BacktrackException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BacktrackException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    @Override
    public String toString() {
        return "[" + errorCode + "] " + getMessage();
    }
}
