package ddns.wadosm.components.catalog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The whole type tree in memory (it is small) with the rules that need more than one node: paths, subtrees, inherited
 * features and the checks before a move or a new name. Pure logic, no storage.
 */
public class CategoryTree {

    private static final Comparator<Category> SIBLING_ORDER = Comparator.comparingInt(Category::order)
            .thenComparing(category -> Names.key(category.name()));

    private final Map<String, Category> byId;
    private final Map<Optional<String>, List<Category>> childrenByParent;

    public CategoryTree(Collection<Category> categories) {
        this.byId = categories.stream().collect(Collectors.toMap(Category::id, Function.identity()));
        this.childrenByParent = categories.stream()
                .collect(Collectors.groupingBy(Category::parent, Collectors.collectingAndThen(Collectors.toList(),
                        siblings -> siblings.stream().sorted(SIBLING_ORDER).toList())));
    }

    public Optional<Category> find(String id) {
        return Optional.ofNullable(id).map(byId::get);
    }

    public Category get(String id) {
        return find(id).orElseThrow(() -> new NotFoundException("Category", id));
    }

    public List<Category> all() {
        return roots().stream().flatMap(this::subtree).toList();
    }

    public List<Category> roots() {
        return children(null);
    }

    public List<Category> children(String parentId) {
        return childrenByParent.getOrDefault(Optional.ofNullable(parentId), List.of());
    }

    /** Root first, the category itself last. */
    public List<Category> path(String id) {
        List<Category> path = new ArrayList<>();
        Optional<Category> current = find(id);
        while (current.isPresent()) {
            path.addFirst(current.get());
            current = current.get().parent().flatMap(this::find);
        }
        return path;
    }

    public String pathLabel(String id) {
        return path(id).stream().map(Category::name).collect(Collectors.joining(" › "));
    }

    /** Ids of the category and everything below it. */
    public Set<String> subtreeIds(String id) {
        return find(id).stream().flatMap(this::subtree).map(Category::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Features of the category and its ancestors, ancestors first. */
    public List<Feature> inheritedFeatures(String id) {
        return path(id).stream().flatMap(category -> category.features().stream()).toList();
    }

    /** Features usable somewhere in the subtree: inherited ones plus those defined below. */
    public List<Feature> availableFeatures(String id) {
        Stream<Feature> below = subtreeIds(id).stream().skip(1).map(byId::get).flatMap(c -> c.features().stream());
        return Stream.concat(inheritedFeatures(id).stream(), below).distinct().toList();
    }

    public List<Feature> allFeatures() {
        return all().stream().flatMap(category -> category.features().stream()).distinct().toList();
    }

    public void checkMove(String id, String newParentId) {
        get(id);
        if (newParentId == null) {
            return;
        }
        get(newParentId);
        if (subtreeIds(id).contains(newParentId)) {
            throw new CatalogException("Cannot move " + get(id).name() + " under itself or its own subtype");
        }
    }

    /** Sibling names must differ, otherwise pickers would show two identical options. */
    public void checkName(String parentId, String name, String ignoredId) {
        if (Names.key(name).isEmpty()) {
            throw new CatalogException("Name must contain a letter or digit");
        }
        children(parentId).stream()
                .filter(sibling -> !sibling.id().equals(ignoredId))
                .filter(sibling -> Names.key(sibling.name()).equals(Names.key(name)))
                .findAny()
                .ifPresent(sibling -> {
                    throw new CatalogException("\"" + sibling.name() + "\" already exists here");
                });
    }

    /** A feature name must not repeat what the category already has, inherited or defined below. */
    public Optional<Feature> findFeature(String categoryId, String name) {
        return availableFeatures(categoryId).stream()
                .filter(feature -> Names.key(feature.name()).equals(Names.key(name)))
                .findFirst();
    }

    /** Child matched by name or alias, the way an import names categories. */
    public Optional<Category> findChild(String parentId, String name) {
        return children(parentId).stream()
                .filter(child -> Stream.concat(Stream.of(child.name()), child.aliases().stream())
                        .anyMatch(candidate -> Names.key(candidate).equals(Names.key(name))))
                .findFirst();
    }

    public String newId(String parentId, String name) {
        String base = find(parentId).map(parent -> parent.id() + "-").orElse("") + Names.slug(name);
        return Stream.iterate(1, n -> n + 1)
                .map(n -> n == 1 ? base : base + "-" + n)
                .filter(candidate -> !byId.containsKey(candidate))
                .findFirst()
                .orElseThrow();
    }

    /**
     * One id per feature name across the whole tree: "RF" on diodes and on transistors is the same feature, so one
     * filter finds both and pickers list it once.
     */
    public String featureIdFor(String name) {
        Optional<Feature> sameName = allFeatures().stream()
                .filter(feature -> Names.key(feature.name()).equals(Names.key(name)))
                .findFirst();
        if (sameName.isPresent()) {
            return sameName.get().id();
        }
        Set<String> taken = allFeatures().stream().map(Feature::id).collect(Collectors.toSet());
        String base = Names.slug(name);
        return Stream.iterate(1, n -> n + 1)
                .map(n -> n == 1 ? base : base + "-" + n)
                .filter(candidate -> !taken.contains(candidate))
                .findFirst()
                .orElseThrow();
    }

    private Stream<Category> subtree(Category category) {
        return Stream.concat(Stream.of(category), children(category.id()).stream().flatMap(this::subtree));
    }
}
