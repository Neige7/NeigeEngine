package pers.neige.engine.utils.condition.item;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.neosearch.stringsearcher.Emit;
import org.neosearch.stringsearcher.StringSearcher;
import pers.neige.engine.utils.condition.string.StringCondition;

/**
 * Batch item matcher adapted from NeigeUtils for the modern Paper/Folia API.
 *
 * <p>The public condition model remains the same as the 1.12.2 utility. The
 * item view is isolated behind {@link ItemSource}; only that adapter knows
 * about modern Bukkit item metadata and NBT.</p>
 */
@Getter
public class ConditionContainer<V extends ConditionContainer.InstanceOwner> {
    private final @NonNull List<V> owners;
    private final @NonNull Map<V, Integer> ownersToIndex;
    private final boolean needCheckName;
    private final boolean needCheckNameOrLore;
    private final boolean needCheckLoreLine;
    private final boolean needCheckAllLore;
    private final boolean needCheckIndexLore;
    private final boolean needCheckWholeLore;
    private final boolean needCheckLineLore;
    private final boolean needCheckLore;
    private final boolean needCheckMaterial;
    private final boolean needCheckDamage;
    private final boolean needCheckAmount;
    private final boolean empty;
    private final @NonNull Searcher nameSearcher;
    private final @NonNull Searcher loreSearcher;
    private final @NonNull Map<String, Searcher> nbtSearcher = new HashMap<>();
    private final @NonNull Searcher materialSearcher;
    private final @NonNull Searcher damageSearcher;
    private final @NonNull Searcher amountSearcher;
    private final @NonNull FragmentIndex nameIndex = new FragmentIndex();
    private final @NonNull FragmentIndex nameOrLoreIndex = new FragmentIndex();
    private final @NonNull FragmentIndex loreLineIndex = new FragmentIndex();
    private final @NonNull FragmentIndex allLoreIndex = new FragmentIndex();
    private final @NonNull FragmentIndex wholeLoreIndex = new FragmentIndex();
    private final @NonNull Map<Integer, FragmentIndex> indexLoreIndexes = new HashMap<>();
    private final @NonNull Map<String, FragmentIndex> nbtConditionIndexes = new HashMap<>();
    private final @NonNull FragmentIndex materialIndex = new FragmentIndex();
    private final @NonNull FragmentIndex damageIndex = new FragmentIndex();
    private final @NonNull FragmentIndex amountIndex = new FragmentIndex();

    /** Conditions that are valid for a null item. */
    @Getter(AccessLevel.NONE)
    private final @NonNull BitSet unconditionalOwners = new BitSet();
    /** Conditions that require at least one lore line. */
    @Getter(AccessLevel.NONE)
    private final @NonNull BitSet nonEmptyLoreCheckers = new BitSet();
    /** Conditions that need per-line lore search results. */
    @Getter(AccessLevel.NONE)
    private final @NonNull BitSet lineLoreCheckers = new BitSet();
    /** Conditions that read any lore field. */
    @Getter(AccessLevel.NONE)
    private final @NonNull BitSet loreCheckers = new BitSet();
    /** Conditions that read any NBT path. */
    @Getter(AccessLevel.NONE)
    private final @NonNull BitSet nbtCheckers = new BitSet();
    @Getter(AccessLevel.NONE)
    private final @NonNull BitSet plainCheckers = new BitSet();
    @Getter(AccessLevel.NONE)
    private final @NonNull BitSet componentCheckers = new BitSet();
    @Getter(AccessLevel.NONE)
    private final @NonNull Map<String, BitSet> presenceCheckers = new HashMap<>();
    @Getter(AccessLevel.NONE)
    private final @NonNull Map<String, FragmentIndex> componentIndexes = new HashMap<>();
    @Getter(AccessLevel.NONE)
    private final @NonNull Map<String, Searcher> componentSearchers = new HashMap<>();

    public ConditionContainer(@NonNull Collection<V> owners) {
        this.owners = Collections.unmodifiableList(new ArrayList<>(owners));
        val ownersToIndex = new ConcurrentHashMap<V, Integer>();
        for (var index = 0; index < this.owners.size(); index++) {
            if (ownersToIndex.put(this.owners.get(index), index) != null) {
                throw new IllegalArgumentException("ConditionContainer owners must be unique");
            }
        }
        this.ownersToIndex = Collections.unmodifiableMap(ownersToIndex);
        this.needCheckName = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckName());
        this.needCheckNameOrLore = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckNameOrLore());
        this.needCheckLoreLine = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckLoreLine());
        this.needCheckAllLore = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckAllLore());
        this.needCheckIndexLore = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckIndexLore());
        this.needCheckWholeLore = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckWholeLore());
        this.needCheckLineLore = this.needCheckLoreLine
            || this.needCheckNameOrLore
            || this.needCheckAllLore
            || this.needCheckIndexLore;
        this.needCheckLore = this.needCheckLineLore || this.needCheckWholeLore;
        this.needCheckMaterial = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckMaterial());
        this.needCheckDamage = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckDamage());
        this.needCheckAmount = owners.stream()
            .anyMatch(owner -> owner.getConditionInstance().isNeedCheckAmount());
        this.empty = owners.isEmpty();
        if (this.empty) {
            this.nameSearcher = EmptySearcher.INSTANCE;
            this.loreSearcher = EmptySearcher.INSTANCE;
            this.materialSearcher = EmptySearcher.INSTANCE;
            this.damageSearcher = EmptySearcher.INSTANCE;
            this.amountSearcher = EmptySearcher.INSTANCE;
            return;
        }

        val nameFragments = new HashSet<String>();
        val loreFragments = new HashSet<String>();
        val nbtFragments = new HashMap<String, Set<String>>();
        val componentFragments = new HashMap<String, Set<String>>();
        val materialFragments = new HashSet<String>();
        val damageFragments = new HashSet<String>();
        val amountFragments = new HashSet<String>();
        for (var i = 0; i < this.owners.size(); i++) {
            val instance = this.owners.get(i).getConditionInstance();
            if (instance.isIgnoreColor() && (instance.isNeedCheckName() || instance.isNeedCheckLore())) {
                plainCheckers.set(i);
            }
            if (!instance.getComponentCondition().isEmpty() || !instance.getComponentPresence().isEmpty()) {
                componentCheckers.set(i);
            }
            for (val key : instance.getComponentPresence().keySet()) {
                presenceCheckers.computeIfAbsent(key, ignored -> new BitSet()).set(i);
            }
            for (val entry : instance.getComponentCondition().entrySet()) {
                val key = entry.getKey();
                entry.getValue().loadFragments(componentFragments.computeIfAbsent(key, ignored -> new HashSet<>()));
                componentIndexes.computeIfAbsent(key, ignored -> new FragmentIndex())
                    .add(i, true, entry.getValue().getRequiredFragments());
            }
            if (instance.isEmpty()) {
                this.unconditionalOwners.set(i);
            }
            if (instance.isRequiresNonEmptyLore()) {
                this.nonEmptyLoreCheckers.set(i);
            }
            if (instance.isNeedCheckLoreLine()
                || instance.isNeedCheckNameOrLore()
                || instance.isNeedCheckAllLore()
                || instance.isNeedCheckIndexLore()) {
                this.lineLoreCheckers.set(i);
            }
            if (instance.isNeedCheckLore()) {
                this.loreCheckers.set(i);
            }
            if (instance.isNeedCheckNbt()) {
                this.nbtCheckers.set(i);
            }

            this.nameIndex.add(
                i,
                instance.isNeedCheckName(),
                instance.getNameCondition().getRequiredFragments()
            );
            this.nameOrLoreIndex.add(
                i,
                instance.isNeedCheckNameOrLore(),
                instance.getNameOrLoreCondition().getRequiredFragments()
            );
            this.loreLineIndex.add(
                i,
                instance.isNeedCheckLoreLine(),
                instance.getLoreCondition().getRequiredFragments()
            );
            this.allLoreIndex.add(
                i,
                instance.isNeedCheckAllLore(),
                instance.getAllLoreCondition().getRequiredFragments()
            );
            this.wholeLoreIndex.add(
                i,
                instance.isNeedCheckWholeLore(),
                instance.getWholeLoreCondition().getRequiredFragments()
            );

            instance.getNameCondition().loadFragments(nameFragments);
            instance.getNameOrLoreCondition().loadFragments(nameFragments);
            instance.getNameOrLoreCondition().loadFragments(loreFragments);
            instance.getLoreCondition().loadFragments(loreFragments);
            instance.getAllLoreCondition().loadFragments(loreFragments);
            for (val entry : instance.getIndexLoreCondition().entrySet()) {
                entry.getValue().loadFragments(loreFragments);
                this.indexLoreIndexes
                    .computeIfAbsent(entry.getKey(), ignored -> new FragmentIndex())
                    .add(i, true, entry.getValue().getRequiredFragments());
            }
            instance.getWholeLoreCondition().loadFragments(loreFragments);
            for (val entry : instance.getNbtCondition().entrySet()) {
                val fragments = nbtFragments.computeIfAbsent(
                    entry.getKey(),
                    ignored -> new HashSet<>()
                );
                entry.getValue().loadFragments(fragments);
                this.nbtConditionIndexes
                    .computeIfAbsent(entry.getKey(), ignored -> new FragmentIndex())
                    .add(i, true, entry.getValue().getRequiredFragments());
            }

            this.materialIndex.add(
                i,
                instance.isNeedCheckMaterial(),
                instance.getMaterialCondition().getRequiredFragments()
            );
            this.damageIndex.add(
                i,
                instance.isNeedCheckDamage(),
                instance.getDamageCondition().getRequiredFragments()
            );
            this.amountIndex.add(
                i,
                instance.isNeedCheckAmount(),
                instance.getAmountCondition().getRequiredFragments()
            );
            instance.getMaterialCondition().loadFragments(materialFragments);
            instance.getDamageCondition().loadFragments(damageFragments);
            instance.getAmountCondition().loadFragments(amountFragments);
        }

        for (val index : this.indexLoreIndexes.values()) {
            index.complete(this.owners.size());
        }
        for (val index : this.nbtConditionIndexes.values()) {
            index.complete(this.owners.size());
        }
        for (val entry : componentFragments.entrySet()) {
            componentIndexes.get(entry.getKey()).complete(this.owners.size());
            componentSearchers.put(entry.getKey(), entry.getValue().isEmpty()
                ? EmptySearcher.INSTANCE
                : new CacheSearcher(StringSearcher.builder().addSearchStrings(entry.getValue()).build()));
        }
        this.nameSearcher = nameFragments.isEmpty()
            ? EmptySearcher.INSTANCE
            : new CacheSearcher(StringSearcher.builder().addSearchStrings(nameFragments).build());
        this.loreSearcher = loreFragments.isEmpty()
            ? EmptySearcher.INSTANCE
            : new CacheSearcher(StringSearcher.builder().addSearchStrings(loreFragments).build());
        for (val entry : nbtFragments.entrySet()) {
            this.nbtSearcher.put(
                entry.getKey(),
                entry.getValue().isEmpty()
                    ? EmptySearcher.INSTANCE
                    : new CacheSearcher(
                        StringSearcher.builder().addSearchStrings(entry.getValue()).build()
                    )
            );
        }
        this.materialSearcher = materialFragments.isEmpty()
            ? EmptySearcher.INSTANCE
            : new CacheSearcher(StringSearcher.builder().addSearchStrings(materialFragments).build());
        this.damageSearcher = damageFragments.isEmpty()
            ? EmptySearcher.INSTANCE
            : new CacheSearcher(StringSearcher.builder().addSearchStrings(damageFragments).build());
        this.amountSearcher = amountFragments.isEmpty()
            ? EmptySearcher.INSTANCE
            : new CacheSearcher(StringSearcher.builder().addSearchStrings(amountFragments).build());
    }

    public static @NonNull ConditionContainer<InstanceWrapper> of(
        @NonNull Collection<ConditionInstance> instances
    ) {
        return new ConditionContainer<>(
            instances.stream().map(InstanceWrapper::new).collect(Collectors.toList())
        );
    }

    int candidateCountForName(@NonNull Set<String> fragments) {
        return this.nameIndex.match(fragments).cardinality();
    }

    int candidateCountForAmount(@NonNull Set<String> fragments) {
        return this.amountIndex.match(fragments).cardinality();
    }

    public @NonNull List<V> test(@Nullable ItemStack itemStack) {
        return collect(testBitSet(itemStack));
    }

    public @NonNull BitSet testBitSet(@Nullable ItemStack itemStack) {
        return testBitSetSource(
            itemStack == null ? null : new ItemSource.ItemStackSource(itemStack)
        );
    }

    @NonNull
    BitSet testBitSetSource(@Nullable ItemSource source) {
        if (this.empty) {
            return new BitSet();
        }
        val active = new BitSet(this.owners.size());
        active.set(0, this.owners.size());
        if (source == null) {
            active.and(this.unconditionalOwners);
            return active;
        }

        // Cheap scalar fields are checked before metadata and NBT.
        val material = prune(active, this.materialIndex, this.materialSearcher, source::getMaterial);
        if (active.isEmpty()) {
            return new BitSet();
        }
        val damage = prune(active, this.damageIndex, this.damageSearcher, source::getDamage);
        if (active.isEmpty()) {
            return new BitSet();
        }
        val amount = prune(active, this.amountIndex, this.amountSearcher, source::getAmount);
        if (active.isEmpty()) {
            return new BitSet();
        }

        // Exact predicates remove false positives left by the fragment indexes.
        if (material != null) {
            removeIf(active, this.materialIndex.checkers,
                instance -> !material.test(instance.getMaterialCondition()));
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        if (damage != null) {
            removeIf(active, this.damageIndex.checkers,
                instance -> !damage.test(instance.getDamageCondition()));
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        if (amount != null) {
            removeIf(active, this.amountIndex.checkers,
                instance -> !amount.test(instance.getAmountCondition()));
            if (active.isEmpty()) {
                return new BitSet();
            }
        }

        if (active.intersects(plainCheckers)) {
            val plain = (BitSet) active.clone();
            plain.and(plainCheckers);
            active.andNot(plainCheckers);
            if (!active.isEmpty()) filterText(source, active, false);
            active.or(filterText(source, plain, true));
        } else {
            filterText(source, active, false);
        }
        if (!active.intersects(componentCheckers) && !active.intersects(nbtCheckers)) return active;

        // Root existence checks avoid encoding component payloads.
        for (val entry : presenceCheckers.entrySet()) {
            if (!active.intersects(entry.getValue())) continue;
            val key = entry.getKey();
            val present = source.hasComponent(key);
            removeIf(active, entry.getValue(), owner -> !owner.getComponentPresence().get(key).equals(present));
            if (active.isEmpty()) return active;
        }

        // Only surviving candidates read NBT and component values.
        val nbtTexts = new LinkedHashMap<String, TextInfo>();
        if (active.intersects(this.nbtCheckers)) {
            for (val entry : this.nbtSearcher.entrySet()) {
                val key = entry.getKey();
                val index = this.nbtConditionIndexes.get(key);
                if (!active.intersects(index.checkers)) {
                    continue;
                }
                val value = source.getNbt(key);
                if (value == null) {
                    active.andNot(index.checkers);
                } else {
                    val info = new TextInfo(value, entry.getValue());
                    nbtTexts.put(key, info);
                    active.and(index.match(info.emitMap));
                }
                if (active.isEmpty()) {
                    return new BitSet();
                }
            }
        }

        for (val entry : nbtTexts.entrySet()) {
            val key = entry.getKey();
            val info = entry.getValue();
            removeIf(
                active,
                this.nbtConditionIndexes.get(key).checkers,
                instance -> !info.test(instance.getNbtCondition().get(key))
            );
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        for (val entry : componentIndexes.entrySet()) {
            val index = entry.getValue();
            if (!active.intersects(index.checkers)) continue;
            val key = entry.getKey();
            val value = source.getComponent(key);
            if (value == null) {
                active.andNot(index.checkers);
            } else {
                val info = new TextInfo(value, componentSearchers.get(key));
                active.and(index.match(info.emitMap));
                removeIf(active, index.checkers, owner -> !info.test(owner.getComponentCondition().get(key)));
            }
            if (active.isEmpty()) return active;
        }
        return active;
    }

    private @NonNull BitSet filterText(@NonNull ItemSource source, @NonNull BitSet active, boolean ignoreColor) {
        TextInfo name = null;
        if (active.intersects(this.nameIndex.checkers)
            || active.intersects(this.nameOrLoreIndex.checkers)) {
            val text = source.getName(ignoreColor);
            if (text != null) {
                name = new TextInfo(text, this.nameSearcher);
            }
        }
        if (active.intersects(this.nameIndex.checkers)) {
            if (name == null) {
                active.andNot(this.nameIndex.checkers);
            } else {
                active.and(this.nameIndex.match(name.emitMap));
            }
            if (active.isEmpty()) {
                return new BitSet();
            }
        }

        val lore = active.intersects(this.loreCheckers)
            ? source.getLore(ignoreColor)
            : Collections.<String>emptyList();
        if (lore.isEmpty()) {
            active.andNot(this.nonEmptyLoreCheckers);
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        val lines = new LinkedHashMap<String, TextInfo>();
        if (!lore.isEmpty() && active.intersects(this.lineLoreCheckers)) {
            for (val line : lore) {
                if (!lines.containsKey(line)) {
                    lines.put(line, new TextInfo(line, this.loreSearcher));
                }
            }
        }

        if (active.intersects(this.nameOrLoreIndex.checkers)) {
            active.and(this.nameOrLoreIndex.matchAny(name, lines.values()));
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        if (active.intersects(this.loreLineIndex.checkers)) {
            active.and(this.loreLineIndex.matchAny(null, lines.values()));
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        if (active.intersects(this.allLoreIndex.checkers)) {
            for (val line : lines.values()) {
                active.and(this.allLoreIndex.match(line.emitMap));
                if (active.isEmpty()) {
                    return new BitSet();
                }
            }
        }

        for (val entry : this.indexLoreIndexes.entrySet()) {
            val index = entry.getValue();
            if (!active.intersects(index.checkers)) {
                continue;
            }
            val line = lineAt(lore, entry.getKey());
            if (line == null) {
                active.andNot(index.checkers);
            } else {
                active.and(index.match(lines.get(line).emitMap));
            }
            if (active.isEmpty()) {
                return new BitSet();
            }
        }

        TextInfo wholeLore = null;
        if (!lore.isEmpty() && active.intersects(this.wholeLoreIndex.checkers)) {
            wholeLore = new TextInfo(String.join("\n", lore), this.loreSearcher);
            active.and(this.wholeLoreIndex.match(wholeLore.emitMap));
            if (active.isEmpty()) {
                return new BitSet();
            }
        }

        val finalName = name;
        if (finalName != null) {
            removeIf(active, this.nameIndex.checkers,
                instance -> !finalName.test(instance.getNameCondition()));
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        removeIf(active, this.nameOrLoreIndex.checkers, instance -> {
            val condition = instance.getNameOrLoreCondition();
            if (finalName != null && finalName.test(condition)) {
                return false;
            }
            for (val line : lines.values()) {
                if (line.test(condition)) {
                    return false;
                }
            }
            return true;
        });
        if (active.isEmpty()) {
            return new BitSet();
        }
        removeIf(active, this.loreLineIndex.checkers, instance -> {
            val condition = instance.getLoreCondition();
            for (val line : lines.values()) {
                if (line.test(condition)) {
                    return false;
                }
            }
            return true;
        });
        if (active.isEmpty()) {
            return new BitSet();
        }
        removeIf(active, this.allLoreIndex.checkers, instance -> {
            val condition = instance.getAllLoreCondition();
            for (val line : lines.values()) {
                if (!line.test(condition)) {
                    return true;
                }
            }
            return false;
        });
        if (active.isEmpty()) {
            return new BitSet();
        }
        for (val entry : this.indexLoreIndexes.entrySet()) {
            val index = entry.getValue();
            if (!active.intersects(index.checkers)) {
                continue;
            }
            val line = lineAt(lore, entry.getKey());
            if (line == null) {
                active.andNot(index.checkers);
            } else {
                val info = lines.get(line);
                val loreIndex = entry.getKey();
                removeIf(
                    active,
                    index.checkers,
                    instance -> !info.test(instance.getIndexLoreCondition().get(loreIndex))
                );
            }
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        if (wholeLore != null) {
            val finalWholeLore = wholeLore;
            removeIf(active, this.wholeLoreIndex.checkers,
                instance -> !finalWholeLore.test(instance.getWholeLoreCondition()));
            if (active.isEmpty()) {
                return new BitSet();
            }
        }
        return active;
    }

    /**
     * Reads and indexes one scalar field only when an active condition uses it.
     */
    private @Nullable TextInfo prune(
        @NonNull BitSet active,
        @NonNull FragmentIndex index,
        @NonNull Searcher searcher,
        @NonNull Supplier<String> text
    ) {
        if (!active.intersects(index.checkers)) {
            return null;
        }
        val info = new TextInfo(text.get(), searcher);
        active.and(index.match(info.emitMap));
        return info;
    }

    /**
     * Uses the NeigeUtils index-lore convention: negative indices count from
     * the end and out-of-range indices do not match.
     */
    private @Nullable String lineAt(@NonNull List<String> lore, int index) {
        var resolved = index;
        if (resolved < 0) {
            resolved = lore.size() + resolved;
        }
        return resolved < 0 || resolved >= lore.size() ? null : lore.get(resolved);
    }

    private void removeIf(
        @NonNull BitSet active,
        @NonNull BitSet checkers,
        @NonNull Predicate<ConditionInstance> predicate
    ) {
        if (!active.intersects(checkers)) {
            return;
        }
        for (var i = active.nextSetBit(0); i >= 0; i = active.nextSetBit(i + 1)) {
            if (checkers.get(i)
                && predicate.test(this.owners.get(i).getConditionInstance())) {
                active.clear(i);
            }
        }
    }

    public @NonNull List<V> collect(@NonNull BitSet active) {
        val result = new ArrayList<V>(active.cardinality());
        for (var i = active.nextSetBit(0); i >= 0; i = active.nextSetBit(i + 1)) {
            result.add(this.owners.get(i));
        }
        return result;
    }

    public interface InstanceOwner {
        @NonNull ConditionInstance getConditionInstance();
    }

    private interface Searcher {
        @NonNull Map<String, Set<Emit<String>>> parse(@NonNull String text);
    }

    @Getter
    @AllArgsConstructor
    public static class InstanceWrapper implements InstanceOwner {
        private final @NonNull ConditionInstance conditionInstance;
    }

    /**
     * One text value and the search hits used to narrow the candidates.
     */
    private static final class TextInfo {
        private final @NonNull String text;
        private final @NonNull Map<String, Set<Emit<String>>> emitMap;

        private TextInfo(@NonNull String text, @NonNull Searcher searcher) {
            this.text = text;
            this.emitMap = searcher.parse(text);
        }

        private boolean test(@NonNull StringCondition condition) {
            return condition.test(this.text, this.emitMap);
        }
    }

    private static final class FragmentIndex {
        private final @NonNull BitSet checkers = new BitSet();
        private final @NonNull BitSet classified = new BitSet();
        private final @NonNull BitSet unrestricted = new BitSet();
        private final @NonNull Map<String, OwnerIndexes> fragmentToOwners = new HashMap<>();

        private void add(
            int ownerIndex,
            boolean needCheck,
            @Nullable Set<String> fragments
        ) {
            this.classified.set(ownerIndex);
            if (needCheck) {
                this.checkers.set(ownerIndex);
            }
            if (fragments == null) {
                this.unrestricted.set(ownerIndex);
            } else {
                for (val fragment : fragments) {
                    this.fragmentToOwners
                        .computeIfAbsent(fragment, ignored -> new OwnerIndexes())
                        .add(ownerIndex);
                }
            }
        }

        private void complete(int ownerCount) {
            val missing = new BitSet(ownerCount);
            missing.set(0, ownerCount);
            missing.andNot(this.classified);
            this.unrestricted.or(missing);
        }

        private @NonNull BitSet match(@NonNull Set<String> fragments) {
            val result = (BitSet) this.unrestricted.clone();
            addCandidates(result, fragments);
            return result;
        }

        private @NonNull BitSet match(
            @NonNull Map<String, Set<Emit<String>>> emitMap
        ) {
            return match(emitMap.keySet());
        }

        private @NonNull BitSet matchAny(
            @Nullable TextInfo extra,
            @NonNull Collection<TextInfo> infos
        ) {
            val result = (BitSet) this.unrestricted.clone();
            if (extra != null) {
                addCandidates(result, extra.emitMap.keySet());
            }
            for (val info : infos) {
                addCandidates(result, info.emitMap.keySet());
            }
            return result;
        }

        private void addCandidates(@NonNull BitSet result, @NonNull Set<String> fragments) {
            for (val fragment : fragments) {
                val owners = this.fragmentToOwners.get(fragment);
                if (owners != null) {
                    owners.addTo(result);
                }
            }
        }
    }

    private static final class OwnerIndexes {
        private @NonNull int[] values = new int[1];
        private int size;

        private void add(int value) {
            if (this.size == this.values.length) {
                this.values = Arrays.copyOf(this.values, this.size << 1);
            }
            this.values[this.size++] = value;
        }

        private void addTo(@NonNull BitSet result) {
            for (var i = 0; i < this.size; i++) {
                result.set(this.values[i]);
            }
        }
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class EmptySearcher implements Searcher {
        private static final @NonNull EmptySearcher INSTANCE = new EmptySearcher();
        private final @NonNull Map<String, Set<Emit<String>>> emitMap = Collections.emptyMap();

        @Override
        public @NonNull Map<String, Set<Emit<String>>> parse(@NonNull String text) {
            return this.emitMap;
        }
    }

    @RequiredArgsConstructor
    private static final class CacheSearcher implements Searcher {
        private final @NonNull StringSearcher<String> searcher;
        private final @NonNull LoadingCache<String, Map<String, Set<Emit<String>>>> cache =
            CacheBuilder.newBuilder()
                .expireAfterAccess(5, TimeUnit.MINUTES)
                .maximumSize(100000)
                .build(new CacheLoader<>() {
                    @Override
                    public @NonNull Map<String, Set<Emit<String>>> load(@NonNull String text) {
                        val emitMap = new HashMap<String, Set<Emit<String>>>();
                        searcher.parseText(text, emit -> {
                            emitMap
                                .computeIfAbsent(emit.getSearchString(), ignored -> new HashSet<>())
                                .add(emit);
                            return false;
                        });
                        return emitMap;
                    }
                });

        @Override
        public @NonNull Map<String, Set<Emit<String>>> parse(@NonNull String text) {
            return this.cache.getUnchecked(text);
        }
    }
}
