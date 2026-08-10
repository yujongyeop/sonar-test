package dev.prguard.model;

public record Issue(String file, int startLine, String rule, Severity severity, String message, String engine) {}
