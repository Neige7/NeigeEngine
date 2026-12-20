package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;
import lombok.NonNull;

public record WeightedAction(@NonNull Action action, double weight, int index) {
}
