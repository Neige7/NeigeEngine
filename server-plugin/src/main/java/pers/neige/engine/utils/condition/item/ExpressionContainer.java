package pers.neige.engine.utils.condition.item;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Batch evaluator for named item-condition expressions.
 *
 * <p>Expressions are compiled and shared clauses are indexed during
 * construction. A test therefore computes the condition bit set once and
 * evaluates all configured expressions without reparsing them.</p>
 */
@Getter
public class ExpressionContainer<
    V extends ConditionContainer.InstanceOwner,
    W extends ExpressionContainer.ExpressionOwner
    > {
    private final @NonNull List<W> owners;
    private final @NonNull Map<W, Integer> ownersToIndex;
    private final @NonNull ConditionContainer<V> conditionContainer;
    private final @NonNull List<ExpressionParser.Clause> clauses;
    private final @NonNull List<BitSet> clauseToOwners;
    private final @NonNull BitSet[] positiveToClauses;
    private final @NonNull BitSet[] negativeToClauses;
    private final @NonNull BitSet referencedInstances;
    private final @NonNull BitSet allClauses;

    public ExpressionContainer(
        @NonNull Collection<W> owners,
        @NonNull Function<String, V> instanceParser,
        @NonNull ConditionContainer<V> conditionContainer
    ) {
        ExpressionParser.validateContainer(conditionContainer);
        this.owners = Collections.unmodifiableList(new ArrayList<>(owners));
        val ownerIndexes = new HashMap<W, Integer>();
        for (var i = 0; i < this.owners.size(); i++) {
            val owner = this.owners.get(i);
            if (owner == null) {
                throw new IllegalArgumentException("ExpressionContainer owner cannot be null at index " + i);
            }
            if (ownerIndexes.put(owner, i) != null) {
                throw new IllegalArgumentException("ExpressionContainer owners must be unique: " + owner);
            }
        }
        this.ownersToIndex = Collections.unmodifiableMap(ownerIndexes);
        this.conditionContainer = conditionContainer;

        val instanceCache = new HashMap<String, V>();
        val missingInstances = new HashSet<String>();
        Function<String, V> cachedParser = id -> {
            if (instanceCache.containsKey(id)) {
                return instanceCache.get(id);
            }
            if (missingInstances.contains(id)) {
                return null;
            }
            val instance = instanceParser.apply(id);
            if (instance == null) {
                missingInstances.add(id);
            } else {
                instanceCache.put(id, instance);
            }
            return instance;
        };

        val clauseToIndex = new HashMap<ExpressionParser.Clause, Integer>();
        val compiledClauses = new ArrayList<ExpressionParser.Clause>();
        val clauseOwners = new ArrayList<BitSet>();
        for (var ownerIndex = 0; ownerIndex < this.owners.size(); ownerIndex++) {
            val expression = this.owners.get(ownerIndex).getExpression();
            if (expression.trim().isEmpty()) {
                throw new IllegalArgumentException(
                    "Expression cannot be empty for owner at index " + ownerIndex
                );
            }
            val parser = new ExpressionParser<>(cachedParser, conditionContainer, expression, false);
            for (val clause : parser.getClauses()) {
                var clauseIndex = clauseToIndex.get(clause);
                if (clauseIndex == null) {
                    clauseIndex = compiledClauses.size();
                    clauseToIndex.put(clause, clauseIndex);
                    compiledClauses.add(clause);
                    clauseOwners.add(new BitSet(this.owners.size()));
                }
                clauseOwners.get(clauseIndex).set(ownerIndex);
            }
        }
        this.clauses = Collections.unmodifiableList(compiledClauses);
        this.clauseToOwners = Collections.unmodifiableList(clauseOwners);

        val instanceCount = conditionContainer.getOwners().size();
        this.positiveToClauses = new BitSet[instanceCount];
        this.negativeToClauses = new BitSet[instanceCount];
        for (var i = 0; i < instanceCount; i++) {
            this.positiveToClauses[i] = new BitSet(compiledClauses.size());
            this.negativeToClauses[i] = new BitSet(compiledClauses.size());
        }
        this.referencedInstances = new BitSet(instanceCount);
        this.allClauses = new BitSet(compiledClauses.size());
        this.allClauses.set(0, compiledClauses.size());
        for (var i = 0; i < compiledClauses.size(); i++) {
            compiledClauses.get(i).addToIndexes(
                i,
                this.positiveToClauses,
                this.negativeToClauses,
                this.referencedInstances
            );
        }
    }

    public static <V extends ConditionContainer.InstanceOwner>
    @NonNull ExpressionContainer<V, ExpressionWrapper> of(
        @NonNull Collection<String> expressions,
        @NonNull Function<String, V> instanceParser,
        @NonNull ConditionContainer<V> conditionContainer
    ) {
        return new ExpressionContainer<>(
            expressions.stream().map(ExpressionWrapper::new).collect(Collectors.toList()),
            instanceParser,
            conditionContainer
        );
    }

    public @NonNull List<W> test(@Nullable ItemStack itemStack) {
        return collect(testBitSet(itemStack));
    }

    public @NonNull List<W> test(@NonNull BitSet matchedInstances) {
        return collect(testBitSet(matchedInstances));
    }

    public @NonNull BitSet testBitSet(@Nullable ItemStack itemStack) {
        return testBitSet(this.conditionContainer.testBitSet(itemStack));
    }

    public @NonNull BitSet testBitSet(@NonNull BitSet matchedInstances) {
        val activeClauses = (BitSet) this.allClauses.clone();
        for (var i = this.referencedInstances.nextSetBit(0);
             i >= 0;
             i = this.referencedInstances.nextSetBit(i + 1)) {
            activeClauses.andNot(
                matchedInstances.get(i)
                    ? this.negativeToClauses[i]
                    : this.positiveToClauses[i]
            );
            if (activeClauses.isEmpty()) {
                return new BitSet();
            }
        }
        val result = new BitSet(this.owners.size());
        for (var i = activeClauses.nextSetBit(0);
             i >= 0;
             i = activeClauses.nextSetBit(i + 1)) {
            result.or(this.clauseToOwners.get(i));
        }
        return result;
    }

    public @NonNull List<W> collect(@NonNull BitSet active) {
        val result = new ArrayList<W>(active.cardinality());
        for (var i = active.nextSetBit(0); i >= 0; i = active.nextSetBit(i + 1)) {
            result.add(this.owners.get(i));
        }
        return result;
    }

    public interface ExpressionOwner {
        @NonNull String getExpression();
    }

    @Getter
    @AllArgsConstructor
    public static class ExpressionWrapper implements ExpressionOwner {
        private final @NonNull String expression;
    }
}
