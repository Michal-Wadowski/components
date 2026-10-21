package ddns.wadosm.components.catalog;

import ddns.wadosm.components.store.CategoryStore;
import ddns.wadosm.components.store.ComponentStore;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Editing the type tree and the parts, and searching. The tree is reloaded from the store per call: it is small, and
 * this keeps the app stateless.
 */
@Singleton
@RequiredArgsConstructor
public class CatalogService {

    private static final String NOTES_SEPARATOR = "; ";

    private final CategoryStore categoryStore;
    private final ComponentStore componentStore;
    private final Clock clock;

    public CategoryTree tree() {
        return new CategoryTree(categoryStore.findAll());
    }

    public Category createCategory(String parentId, String name, List<String> aliases) {
        CategoryTree tree = tree();
        Optional.ofNullable(parentId).ifPresent(tree::get);
        tree.checkName(parentId, name, null);
        int order = tree.children(parentId).stream().mapToInt(Category::order).max().orElse(0) + 1;
        Category category = new Category(tree.newId(parentId, name), name.trim(), parentId, trimmed(aliases), List.of(),
                order);
        categoryStore.save(category);
        return category;
    }

    /** Rename, change aliases or order, or move under another parent (null = top level). The id stays. */
    public Category updateCategory(String id, String name, List<String> aliases, String parentId, Integer order) {
        CategoryTree tree = tree();
        tree.checkMove(id, parentId);
        tree.checkName(parentId, name, id);
        Category updated = tree.get(id).withName(name.trim()).withAliases(trimmed(aliases)).withParentId(parentId)
                .withOrder(Optional.ofNullable(order).orElse(tree.get(id).order()));
        categoryStore.save(updated);
        return updated;
    }

    /**
     * Deletes the category and its subtree. Parts in it move to reassignTo; without one, deleting a non-empty subtree
     * is refused so nothing gets lost by a misclick.
     */
    public void deleteCategory(String id, String reassignTo) {
        CategoryTree tree = tree();
        Set<String> subtree = tree.subtreeIds(id);
        if (subtree.isEmpty()) {
            throw new NotFoundException("Category", id);
        }
        long parts = componentStore.countByCategory().entrySet().stream()
                .filter(entry -> subtree.contains(entry.getKey())).mapToLong(Map.Entry::getValue).sum();
        if (parts > 0) {
            String target = Optional.ofNullable(reassignTo).orElseThrow(() -> new CatalogException(
                    tree.get(id).name() + " has " + parts + " part(s); choose where to move them"));
            tree.get(target);
            if (subtree.contains(target)) {
                throw new CatalogException("Parts cannot move into the category being deleted");
            }
            componentStore.moveToCategory(subtree, target);
        }
        subtree.forEach(categoryStore::delete);
    }

    public Feature addFeature(String categoryId, String name) {
        CategoryTree tree = tree();
        Category category = tree.get(categoryId);
        if (Names.key(name).isEmpty()) {
            throw new CatalogException("Name must contain a letter or digit");
        }
        tree.findFeature(categoryId, name).ifPresent(existing -> {
            throw new CatalogException("\"" + existing.name() + "\" already exists for " + category.name());
        });
        Feature feature = new Feature(tree.featureIdFor(name), name.trim());
        List<Feature> features = new ArrayList<>(category.features());
        features.add(feature);
        categoryStore.save(category.withFeatures(features));
        return feature;
    }

    /** A feature is shared by every category that has it, so it is renamed in all of them. */
    public Feature renameFeature(String categoryId, String featureId, String name) {
        CategoryTree tree = tree();
        Feature renamed = new Feature(featureId, name.trim());
        if (tree.get(categoryId).features().stream().noneMatch(f -> f.id().equals(featureId))) {
            throw new NotFoundException("Feature", featureId);
        }
        tree.all().stream()
                .filter(category -> category.features().stream().anyMatch(f -> f.id().equals(featureId)))
                .forEach(category -> categoryStore.save(category.withFeatures(category.features().stream()
                        .map(f -> f.id().equals(featureId) ? renamed : f).toList())));
        return renamed;
    }

    /** Removes the feature from this category; other categories sharing it, and their parts, keep it. */
    public void deleteFeature(String categoryId, String featureId) {
        CategoryTree tree = tree();
        Category category = tree.get(categoryId);
        categoryStore.save(category.withFeatures(category.features().stream()
                .filter(f -> !f.id().equals(featureId)).toList()));
        componentStore.removeFeature(featureId, tree.subtreeIds(categoryId));
    }

    /**
     * Joins features that share a name but got separate ids (created before ids were shared): categories and parts
     * switch to one id, preferably the plain slug of the name. Idempotent, run on startup.
     */
    public void unifyFeatures() {
        CategoryTree tree = tree();
        Map<String, String> replacements = new LinkedHashMap<>();
        tree.allFeatures().stream()
                .collect(Collectors.groupingBy(feature -> Names.key(feature.name()), LinkedHashMap::new, Collectors.toList()))
                .values().stream()
                .filter(sameName -> sameName.size() > 1)
                .forEach(sameName -> {
                    Feature kept = sameName.stream().filter(f -> f.id().equals(Names.slug(f.name()))).findFirst()
                            .orElse(sameName.getFirst());
                    sameName.stream().filter(f -> !f.id().equals(kept.id()))
                            .forEach(f -> replacements.put(f.id(), kept.id()));
                });
        Map<String, Feature> keptById = tree.allFeatures().stream()
                .collect(Collectors.toMap(Feature::id, Function.identity(), (first, second) -> first));
        tree.all().stream()
                .filter(category -> category.features().stream().anyMatch(f -> replacements.containsKey(f.id())))
                .forEach(category -> categoryStore.save(category.withFeatures(category.features().stream()
                        .map(f -> Optional.ofNullable(replacements.get(f.id())).map(keptById::get).orElse(f))
                        .distinct().toList())));
        replacements.forEach(componentStore::replaceFeature);
    }

    public SearchResult search(ComponentQuery query) {
        CategoryTree tree = tree();
        Set<String> scope = Optional.ofNullable(query.categoryId()).map(tree::subtreeIds).orElse(null);
        List<Component> anyCategory = componentStore.find(query.withoutCategory(), null);
        List<Component> found = scope == null ? anyCategory
                : anyCategory.stream().filter(c -> scope.contains(c.categoryId())).toList();
        return new SearchResult(
                found.stream().map(c -> new ComponentView(c, tree.pathLabel(c.categoryId()))).toList(),
                found.size(),
                subtreeCounts(tree, anyCategory),
                countEach(found, Component::features),
                countEach(found, c -> Optional.ofNullable(c.packageType()).filter(p -> !p.isBlank()).stream().toList()),
                countEach(found, Component::labels));
    }

    public ComponentView get(String id) {
        Component component = componentStore.findById(id).orElseThrow(() -> new NotFoundException("Component", id));
        return new ComponentView(component, tree().pathLabel(component.categoryId()));
    }

    public Component create(Component component) {
        Component created = validated(component).withId(UUID.randomUUID().toString())
                .withCreatedAt(clock.instant()).withUpdatedAt(clock.instant());
        componentStore.save(created);
        return created;
    }

    public Component update(String id, Component component) {
        Component existing = componentStore.findById(id).orElseThrow(() -> new NotFoundException("Component", id));
        Component updated = validated(component).withId(id).withCreatedAt(existing.createdAt())
                .withUpdatedAt(clock.instant());
        componentStore.save(updated);
        return updated;
    }

    public void delete(String id) {
        componentStore.delete(id);
    }

    /**
     * Folds a duplicate into the part that stays: its part number and aliases become aliases, pieces add up, sources,
     * notes and specs are joined (the target's spec value wins). Features the target's category lacks are dropped.
     */
    public Component merge(String duplicateId, String targetId) {
        if (duplicateId.equals(targetId)) {
            throw new CatalogException("A part cannot be merged into itself");
        }
        Component duplicate = componentStore.findById(duplicateId)
                .orElseThrow(() -> new NotFoundException("Component", duplicateId));
        Component target = componentStore.findById(targetId).orElseThrow(() -> new NotFoundException("Component", targetId));
        Set<String> allowed = tree().inheritedFeatures(target.categoryId()).stream().map(Feature::id)
                .collect(Collectors.toSet());
        Map<String, String> specs = new LinkedHashMap<>(duplicate.specs());
        specs.putAll(target.specs());
        Component merged = target
                .withAliases(mergedAliases(target, duplicate))
                .withFeatures(Stream.concat(target.features().stream(), duplicate.features().stream())
                        .filter(allowed::contains).distinct().toList())
                .withLabels(Stream.concat(target.labels().stream(), duplicate.labels().stream()).toList())
                .withPackageType(Optional.ofNullable(target.packageType()).filter(p -> !p.isBlank())
                        .orElse(duplicate.packageType()))
                .withPieces(Stream.of(target.pieces(), duplicate.pieces()).filter(Objects::nonNull)
                        .reduce(Integer::sum).orElse(null))
                .withNotes(Stream.of(target.notes(), duplicate.notes()).filter(n -> n != null && !n.isBlank())
                        .distinct().reduce((a, b) -> a + NOTES_SEPARATOR + b).orElse(null))
                .withSpecs(specs)
                .withSources(Stream.concat(target.sources().stream(), duplicate.sources().stream()).toList())
                .withUpdatedAt(clock.instant());
        // Delete first: a source key may belong to one part only (unique index)
        componentStore.delete(duplicateId);
        componentStore.save(merged);
        return merged;
    }

    /**
     * Adds and/or removes one label on many parts at once (e.g. everything a search shows goes to one drawer).
     * Removal matches the label however it is spelled; an added label keeps the spelling a part already has.
     */
    public void label(List<String> ids, String add, String remove) {
        ids.forEach(id -> {
            Component part = componentStore.findById(id).orElseThrow(() -> new NotFoundException("Component", id));
            Stream<String> kept = part.labels().stream()
                    .filter(label -> remove == null || !Names.key(label).equals(Names.key(remove)));
            componentStore.save(part.withLabels(Stream.concat(kept, Stream.ofNullable(add)).toList())
                    .withUpdatedAt(clock.instant()));
        });
    }

    private static List<String> mergedAliases(Component target, Component duplicate) {
        Map<String, String> byKey = new LinkedHashMap<>();
        Stream.of(target.aliases().stream(), Stream.of(duplicate.partNumber()), duplicate.aliases().stream())
                .flatMap(s -> s)
                .filter(alias -> !Names.key(alias).equals(Names.key(target.partNumber())))
                .forEach(alias -> byKey.putIfAbsent(Names.key(alias), alias));
        return List.copyOf(byKey.values());
    }

    /** Part number required, category must exist, features must be ones the category has (own or inherited). */
    Component validated(Component component) {
        if (component.partNumber() == null || component.partNumber().isBlank()) {
            throw new CatalogException("Part number is required");
        }
        CategoryTree tree = tree();
        tree.find(component.categoryId())
                .orElseThrow(() -> new CatalogException("Unknown category: " + component.categoryId()));
        Set<String> allowed = tree.inheritedFeatures(component.categoryId()).stream().map(Feature::id)
                .collect(Collectors.toSet());
        component.features().stream().filter(f -> !allowed.contains(f)).findAny().ifPresent(f -> {
            throw new CatalogException("Feature " + f + " does not belong to " + tree.pathLabel(component.categoryId()));
        });
        return component.withPartNumber(component.partNumber().trim())
                .withFeatures(component.features().stream().distinct().toList());
    }

    private static Map<String, Integer> subtreeCounts(CategoryTree tree, List<Component> components) {
        Map<String, Integer> counts = new HashMap<>();
        components.forEach(c -> tree.path(c.categoryId()).forEach(category -> counts.merge(category.id(), 1, Integer::sum)));
        return counts;
    }

    private static Map<String, Integer> countEach(List<Component> components, Function<Component, List<String>> values) {
        return components.stream().flatMap(c -> values.apply(c).stream())
                .collect(Collectors.toMap(Function.identity(), value -> 1, Integer::sum));
    }

    private static List<String> trimmed(List<String> values) {
        return Optional.ofNullable(values).orElse(List.of()).stream().filter(Objects::nonNull).map(String::trim)
                .filter(v -> !v.isEmpty()).distinct().toList();
    }
}
