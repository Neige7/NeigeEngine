package pers.neige.engine.common.entity;

import lombok.NonNull;

/** A candidate's properties, read only when a matching branch needs them. */
public interface EntityView {
    /** Legacy display name with formatting removed. */
    @NonNull String name();
    default @NonNull String name(boolean ignoreColor) { return name(); }
    @NonNull String entityType();
    boolean hostile();
    default @NonNull String category() { return hostile() ? "monster" : ""; }
    double health();
    double maxHealth();
}
