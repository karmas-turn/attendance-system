package com.university.attendance.domain;

public enum CheckpointType {
    START('S'), END('E');

    private final char code;

    CheckpointType(char code) {
        this.code = code;
    }

    public char code() {
        return code;
    }

    public static CheckpointType fromCode(char c) {
        for (CheckpointType t : values()) {
            if (t.code == c) return t;
        }
        throw new IllegalArgumentException("Unknown checkpoint code " + c);
    }
}
