package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class DataParser extends UnsupportedParser {
    public DataParser(@NonNull NodeResolver resolver) { super(resolver, "data"); }
}
