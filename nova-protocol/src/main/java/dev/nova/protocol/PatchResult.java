package dev.nova.protocol;

public record PatchResult(PatchStatus status, String message) {
    public boolean applied() { return status == PatchStatus.APPLIED; }
}
