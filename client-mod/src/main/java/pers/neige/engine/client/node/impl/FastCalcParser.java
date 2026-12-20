package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class FastCalcParser extends CalculationParser {
    public FastCalcParser(@NonNull NodeResolver resolver) { super(resolver, "fastcalc"); }
}
