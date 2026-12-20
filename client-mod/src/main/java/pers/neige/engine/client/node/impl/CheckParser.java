package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class CheckParser extends UnsupportedParser {
    public CheckParser(@NonNull NodeResolver resolver) { super(resolver, "check"); }
}
