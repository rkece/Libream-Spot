package com.spot.model;

public enum ScanStatus {
    QUEUED,
    INITIALIZING,
    RUNNING,
    COLLECTING,
    ANALYZING,
    COMPLETED,
    FAILED,
    TIMEOUT,
    CANCELLED;

    public boolean isTerminal() {
        return this == COMPLETED || this == FAILED || this == TIMEOUT || this == CANCELLED;
    }
}
