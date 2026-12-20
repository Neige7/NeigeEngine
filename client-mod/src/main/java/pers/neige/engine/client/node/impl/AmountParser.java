package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class AmountParser extends ComponentValueParser {
    public AmountParser(@NonNull NodeResolver resolver) { super(resolver, "amount", "count"); }
}
