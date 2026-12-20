package pers.neige.engine.client.evaluator.impl;

import pers.neige.engine.client.evaluator.Evaluator;
import lombok.NonNull;

public record WeightedValue<T>(@NonNull Evaluator<T> evaluator, double weight) {
}
