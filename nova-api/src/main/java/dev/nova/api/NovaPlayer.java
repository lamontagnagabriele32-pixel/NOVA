package dev.nova.api;

/** Public, stable view of a player as seen by Nova programs. */
public interface NovaPlayer {
    String name();
    double health();
    void sendMessage(String message);
    void heal(double amount);
}
