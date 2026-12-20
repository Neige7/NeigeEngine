package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class DamageParser extends ComponentValueParser {
    public DamageParser(@NonNull NodeResolver resolver) { super(resolver, "damage", "damage"); }
}
