package com.dsavault.domain.enums;

public enum Difficulty {
    EASY,
    MEDIUM,
    HARD,
    UNKNOWN;

    public static Difficulty fromString(String value) {
        if (value == null || value.isBlank()) {
            return UNKNOWN;
        }
        return switch (value.trim().toUpperCase()) {
            case "EASY" -> EASY;
            case "MEDIUM" -> MEDIUM;
            case "HARD" -> HARD;
            default -> UNKNOWN;
        };
    }
}
