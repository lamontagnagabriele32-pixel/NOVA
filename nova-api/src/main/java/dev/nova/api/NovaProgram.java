package dev.nova.api;

import java.util.List;
import java.util.Set;

/** Contract implemented by every class generated from a .nova file. */
public interface NovaProgram {
    String modId();
    /** Canonical text of everything that cannot be hot-swapped (mod metadata, items, blocks). */
    String structuralSignature();
    /** Human-readable declaration lines, e.g. "item:ruby name=Ruby stack_size=64". */
    List<String> declarations();
    Set<String> events();
    Set<String> commands();
    void dispatch(String event, Object[] args) throws Exception;
    boolean runCommand(String name, NovaPlayer player) throws Exception;
}
