package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class NbtParser extends UnsupportedParser {
    public NbtParser(@NonNull NodeResolver resolver) { super(resolver, "nbt"); }
}
