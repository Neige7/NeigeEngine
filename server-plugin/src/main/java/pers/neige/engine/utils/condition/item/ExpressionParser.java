package pers.neige.engine.utils.condition.item;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Bounded boolean parser for named item conditions.
 *
 * <p>The parser converts the expression to a reduced disjunctive normal form
 * once, so repeated evaluations only operate on bit sets. This keeps the
 * public API compatible with NeigeUtils while making malformed or explosive
 * expressions fail during configuration loading.</p>
 */
public class ExpressionParser<V extends ConditionContainer.InstanceOwner> {
    private static final int MAX_DEPTH = 256;
    private static final int MAX_CLAUSES = 10000;
    private static final int MAX_LITERALS = 100000;

    @Getter
    private final @NonNull String expression;
    private final @NonNull ConditionContainer<V> container;
    private final @NonNull List<Clause> clauses;

    public ExpressionParser(
        @NonNull Function<String, V> instanceParser,
        @NonNull ConditionContainer<V> container,
        @NonNull String expression
    ) {
        this(instanceParser, container, expression, true);
    }

    ExpressionParser(
        @NonNull Function<String, V> instanceParser,
        @NonNull ConditionContainer<V> container,
        @NonNull String expression,
        boolean validateContainer
    ) {
        if (expression.trim().isEmpty()) {
            throw new IllegalArgumentException("Expression cannot be empty");
        }
        if (validateContainer) {
            validateContainer(container);
        }
        this.expression = expression;
        this.container = container;
        val parser = new Parser<>(instanceParser, container, expression);
        val root = parser.parse();
        this.clauses = Collections.unmodifiableList(toDnf(root, false, 0, expression));
    }

    static <V extends ConditionContainer.InstanceOwner> void validateContainer(
        @NonNull ConditionContainer<V> container
    ) {
        val owners = container.getOwners();
        val ownersToIndex = container.getOwnersToIndex();
        if (owners.size() != ownersToIndex.size()) {
            throw new IllegalArgumentException("ConditionContainer owners must be unique");
        }
        for (var i = 0; i < owners.size(); i++) {
            val index = ownersToIndex.get(owners.get(i));
            if (index == null || index != i) {
                throw new IllegalArgumentException(
                    "ConditionContainer owners must have a stable one-to-one index mapping"
                );
            }
        }
    }

    private static @NonNull List<Clause> toDnf(
        @NonNull Node node,
        boolean negated,
        int depth,
        @NonNull String expression
    ) {
        if (depth > MAX_DEPTH) {
            throw limit(expression, "nesting depth", MAX_DEPTH);
        }
        if (node instanceof ConstantNode constant) {
            return constant.value != negated ? trueDnf() : falseDnf();
        }
        if (node instanceof LiteralNode literal) {
            return Collections.singletonList(new Clause(literal.index, !negated));
        }
        if (node instanceof NotNode not) {
            return toDnf(not.child, !negated, depth + 1, expression);
        }
        val composite = (CompositeNode) node;
        val and = composite.and != negated;
        var result = and ? trueDnf() : falseDnf();
        for (val child : composite.children) {
            val childDnf = toDnf(child, negated, depth + 1, expression);
            result = and ? and(result, childDnf, expression) : or(result, childDnf, expression);
        }
        return result;
    }

    private static @NonNull List<Clause> and(
        @NonNull List<Clause> left,
        @NonNull List<Clause> right,
        @NonNull String expression
    ) {
        if (left.isEmpty() || right.isEmpty()) {
            return falseDnf();
        }
        if ((long) left.size() * right.size() > MAX_CLAUSES) {
            throw limit(expression, "DNF clause count", MAX_CLAUSES);
        }
        val result = new ArrayList<Clause>();
        var literalCount = 0;
        for (val leftClause : left) {
            for (val rightClause : right) {
                val merged = leftClause.merge(rightClause);
                if (merged != null) {
                    literalCount = addClause(result, literalCount, merged, expression);
                }
            }
        }
        return result;
    }

    private static @NonNull List<Clause> or(
        @NonNull List<Clause> left,
        @NonNull List<Clause> right,
        @NonNull String expression
    ) {
        if (left.isEmpty()) {
            return right;
        }
        if (right.isEmpty()) {
            return left;
        }
        val candidates = new ArrayList<Clause>(left.size() + right.size());
        candidates.addAll(left);
        candidates.addAll(right);
        candidates.sort(Comparator.comparingInt(Clause::literalCount));
        val result = new ArrayList<Clause>();
        var literalCount = 0;
        for (val candidate : candidates) {
            literalCount = addClause(result, literalCount, candidate, expression);
        }
        return result;
    }

    private static int addClause(
        @NonNull List<Clause> clauses,
        int literalCount,
        @NonNull Clause candidate,
        @NonNull String expression
    ) {
        for (val existing : clauses) {
            if (existing.subsumes(candidate)) {
                return literalCount;
            }
        }
        var result = literalCount;
        for (var i = clauses.size() - 1; i >= 0; i--) {
            if (candidate.subsumes(clauses.get(i))) {
                result -= clauses.remove(i).literalCount();
            }
        }
        clauses.add(candidate);
        result += candidate.literalCount();
        if (clauses.size() > MAX_CLAUSES) {
            throw limit(expression, "DNF clause count", MAX_CLAUSES);
        }
        if (result > MAX_LITERALS) {
            throw limit(expression, "DNF literal count", MAX_LITERALS);
        }
        return result;
    }

    private static @NonNull List<Clause> trueDnf() {
        return Collections.singletonList(Clause.EMPTY);
    }

    private static @NonNull List<Clause> falseDnf() {
        return Collections.emptyList();
    }

    private static @NonNull IllegalArgumentException limit(
        @NonNull String expression,
        @NonNull String type,
        int limit
    ) {
        return new IllegalArgumentException(
            "Expression exceeds " + type + " limit " + limit + ": " + expression
        );
    }

    /**
     * Evaluates the expression against a previously computed condition bit set.
     */
    public boolean test(@NonNull BitSet matchedInstances) {
        for (val clause : this.clauses) {
            if (clause.test(matchedInstances)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Compatibility overload for callers that still pass an item directly.
     */
    public boolean test(@Nullable ItemStack itemStack) {
        return test(this.container.testBitSet(itemStack));
    }

    @NonNull
    List<Clause> getClauses() {
        return this.clauses;
    }

    private interface Node {
    }

    static final class Clause {
        private static final @NonNull Clause EMPTY = new Clause(new BitSet(), new BitSet());
        private final @NonNull BitSet positive;
        private final @NonNull BitSet negative;
        private final int hashCode;
        private final int literalCount;

        private Clause(int index, boolean positive) {
            this.positive = new BitSet(index + 1);
            this.negative = new BitSet(index + 1);
            (positive ? this.positive : this.negative).set(index);
            this.hashCode = calculateHashCode();
            this.literalCount = calculateLiteralCount();
        }

        private Clause(@NonNull BitSet positive, @NonNull BitSet negative) {
            this.positive = positive;
            this.negative = negative;
            this.hashCode = calculateHashCode();
            this.literalCount = calculateLiteralCount();
        }

        private static boolean intersects(@NonNull BitSet left, @NonNull BitSet right) {
            for (var i = left.nextSetBit(0); i >= 0; i = left.nextSetBit(i + 1)) {
                if (right.get(i)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean containsAll(@NonNull BitSet superset, @NonNull BitSet subset) {
            for (var i = subset.nextSetBit(0); i >= 0; i = subset.nextSetBit(i + 1)) {
                if (!superset.get(i)) {
                    return false;
                }
            }
            return true;
        }

        private @Nullable Clause merge(@NonNull Clause other) {
            if (intersects(this.positive, other.negative)
                || intersects(this.negative, other.positive)) {
                return null;
            }
            val positive = (BitSet) this.positive.clone();
            val negative = (BitSet) this.negative.clone();
            positive.or(other.positive);
            negative.or(other.negative);
            return new Clause(positive, negative);
        }

        private boolean test(@NonNull BitSet matchedInstances) {
            for (var i = this.positive.nextSetBit(0); i >= 0; i = this.positive.nextSetBit(i + 1)) {
                if (!matchedInstances.get(i)) {
                    return false;
                }
            }
            for (var i = this.negative.nextSetBit(0); i >= 0; i = this.negative.nextSetBit(i + 1)) {
                if (matchedInstances.get(i)) {
                    return false;
                }
            }
            return true;
        }

        private boolean subsumes(@NonNull Clause other) {
            return containsAll(other.positive, this.positive)
                && containsAll(other.negative, this.negative);
        }

        private int literalCount() {
            return this.literalCount;
        }

        void addToIndexes(
            int clauseIndex,
            @NonNull BitSet[] positiveToClauses,
            @NonNull BitSet[] negativeToClauses,
            @NonNull BitSet referencedInstances
        ) {
            for (var i = this.positive.nextSetBit(0); i >= 0; i = this.positive.nextSetBit(i + 1)) {
                positiveToClauses[i].set(clauseIndex);
                referencedInstances.set(i);
            }
            for (var i = this.negative.nextSetBit(0); i >= 0; i = this.negative.nextSetBit(i + 1)) {
                negativeToClauses[i].set(clauseIndex);
                referencedInstances.set(i);
            }
        }

        @Override
        public boolean equals(@Nullable Object object) {
            if (this == object) {
                return true;
            }
            if (!(object instanceof Clause clause)) {
                return false;
            }
            return this.positive.equals(clause.positive) && this.negative.equals(clause.negative);
        }

        @Override
        public int hashCode() {
            return this.hashCode;
        }

        private int calculateHashCode() {
            return 31 * this.positive.hashCode() + this.negative.hashCode();
        }

        private int calculateLiteralCount() {
            return this.positive.cardinality() + this.negative.cardinality();
        }
    }

    private static final class ConstantNode implements Node {
        private static final @NonNull ConstantNode TRUE = new ConstantNode(true);
        private static final @NonNull ConstantNode FALSE = new ConstantNode(false);
        private final boolean value;

        private ConstantNode(boolean value) {
            this.value = value;
        }
    }

    private static final class LiteralNode implements Node {
        private final int index;

        private LiteralNode(int index) {
            this.index = index;
        }
    }

    private static final class NotNode implements Node {
        private final @NonNull Node child;

        private NotNode(@NonNull Node child) {
            this.child = child;
        }
    }

    private static final class CompositeNode implements Node {
        private final boolean and;
        private final @NonNull List<Node> children;

        private CompositeNode(boolean and, @NonNull List<Node> children) {
            this.and = and;
            this.children = children;
        }
    }

    private static final class Parser<V extends ConditionContainer.InstanceOwner> {
        private final @NonNull Function<String, V> instanceParser;
        private final @NonNull ConditionContainer<V> container;
        private final @NonNull String expression;
        private final @NonNull Map<String, V> instances = new HashMap<>();
        private int index;
        private int depth;

        private Parser(
            @NonNull Function<String, V> instanceParser,
            @NonNull ConditionContainer<V> container,
            @NonNull String expression
        ) {
            this.instanceParser = instanceParser;
            this.container = container;
            this.expression = expression;
        }

        private static boolean isIdCharacter(char character) {
            return !Character.isWhitespace(character)
                && character != '('
                && character != ')'
                && character != '!'
                && character != '&'
                && character != '|';
        }

        private @NonNull Node parse() {
            val result = parseOr();
            skipWhitespace();
            if (this.index != this.expression.length()) {
                throw error("Unexpected token");
            }
            return result;
        }

        private @NonNull Node parseOr() {
            val children = new ArrayList<Node>();
            children.add(parseAnd());
            while (match("|")) {
                if (match("|")) {
                    children.add(parseAnd());
                } else {
                    children.add(parseAnd());
                }
            }
            return children.size() == 1 ? children.get(0) : new CompositeNode(false, children);
        }

        private @NonNull Node parseAnd() {
            val children = new ArrayList<Node>();
            children.add(parseUnary());
            while (match("&")) {
                if (match("&")) {
                    children.add(parseUnary());
                } else {
                    children.add(parseUnary());
                }
            }
            return children.size() == 1 ? children.get(0) : new CompositeNode(true, children);
        }

        private @NonNull Node parseUnary() {
            skipWhitespace();
            if (this.index < this.expression.length() && this.expression.charAt(this.index) == '!') {
                this.index++;
                enter();
                val result = new NotNode(parseUnary());
                leave();
                return result;
            }
            return parsePrimary();
        }

        private @NonNull Node parsePrimary() {
            skipWhitespace();
            if (this.index >= this.expression.length()) {
                throw error("Expected an ID or '('");
            }
            if (this.expression.charAt(this.index) == '(') {
                this.index++;
                enter();
                val result = parseOr();
                skipWhitespace();
                if (this.index >= this.expression.length() || this.expression.charAt(this.index) != ')') {
                    throw error("Expected ')'");
                }
                this.index++;
                leave();
                return result;
            }
            val start = this.index;
            while (this.index < this.expression.length()
                && isIdCharacter(this.expression.charAt(this.index))) {
                this.index++;
            }
            if (start == this.index) {
                throw error("Expected an ID or '('");
            }
            val id = this.expression.substring(start, this.index);
            val instance = resolve(id);
            if (instance == null) {
                return ConstantNode.FALSE;
            }
            val ownerIndex = this.container.getOwnersToIndex().get(instance);
            if (ownerIndex == null) {
                throw new IllegalArgumentException(
                    "ID '" + id + "' resolved to an instance outside ConditionContainer at offset "
                        + start + " in expression: " + this.expression
                );
            }
            return new LiteralNode(ownerIndex);
        }

        private @Nullable V resolve(@NonNull String id) {
            if (this.instances.containsKey(id)) {
                return this.instances.get(id);
            }
            val instance = this.instanceParser.apply(id);
            this.instances.put(id, instance);
            return instance;
        }

        private boolean match(@NonNull String token) {
            skipWhitespace();
            if (!this.expression.startsWith(token, this.index)) {
                return false;
            }
            this.index += token.length();
            return true;
        }

        private void skipWhitespace() {
            while (this.index < this.expression.length()
                && Character.isWhitespace(this.expression.charAt(this.index))) {
                this.index++;
            }
        }

        private void enter() {
            this.depth++;
            if (this.depth > MAX_DEPTH) {
                throw limit(this.expression, "nesting depth", MAX_DEPTH);
            }
        }

        private void leave() {
            this.depth--;
        }

        private @NonNull IllegalArgumentException error(@NonNull String message) {
            return new IllegalArgumentException(
                message + " at offset " + this.index + " in expression: " + this.expression
            );
        }
    }
}
