package com.backtrack.diff;

import java.util.Objects;

/**
 * Represents a single line entry in a file comparison.
 */
public final class DiffLine {

    public enum Type {
        CONTEXT(" "),
        ADDED("+"),
        REMOVED("-");

        private final String prefix;

        Type(String prefix) {
            this.prefix = prefix;
        }

        public String getPrefix() {
            return prefix;
        }
    }

    private final Type type;
    private final int oldLineNumber;
    private final int newLineNumber;
    private final String content;

    public DiffLine(Type type, int oldLineNumber, int newLineNumber, String content) {
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.oldLineNumber = oldLineNumber;
        this.newLineNumber = newLineNumber;
        this.content = Objects.requireNonNull(content, "content must not be null");
    }

    public Type getType() {
        return type;
    }

    public int getOldLineNumber() {
        return oldLineNumber;
    }

    public int getNewLineNumber() {
        return newLineNumber;
    }

    public String getContent() {
        return content;
    }

    public String formatLine() {
        String oldNum = oldLineNumber > 0 ? String.format("%4d", oldLineNumber) : "    ";
        String newNum = newLineNumber > 0 ? String.format("%4d", newLineNumber) : "    ";
        return oldNum + " " + newNum + " " + type.getPrefix() + " " + content;
    }

    @Override
    public String toString() {
        return type.getPrefix() + " " + content;
    }
}
