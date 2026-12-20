package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class CalcParser extends CalculationParser {
    public CalcParser(@NonNull NodeResolver resolver) { super(resolver, "calc"); }
}
