package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class TypeParser extends ComponentValueParser {
    public TypeParser(@NonNull NodeResolver resolver) { super(resolver, "type", "item"); }
}
