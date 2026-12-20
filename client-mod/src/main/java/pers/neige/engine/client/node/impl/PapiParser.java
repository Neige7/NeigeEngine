package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class PapiParser extends UnsupportedParser {
    public PapiParser(@NonNull NodeResolver resolver) { super(resolver, "papi"); }
}
