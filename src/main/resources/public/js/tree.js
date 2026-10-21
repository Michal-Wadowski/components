// The type tree in the browser, built from the flat list GET api/categories returns (tree order). Mirrors
// CategoryTree.java for what the pickers need.

export function buildTree(categories) {
    const byId = new Map(categories.map(category => [category.id, category]));
    const childrenOf = new Map();
    for (const category of categories) {
        const parent = category.parentId ?? null;
        if (!childrenOf.has(parent)) {
            childrenOf.set(parent, []);
        }
        childrenOf.get(parent).push(category);
    }
    const children = parentId => childrenOf.get(parentId ?? null) ?? [];
    const get = id => byId.get(id);
    const path = id => {
        const result = [];
        for (let current = byId.get(id); current; current = byId.get(current.parentId)) {
            result.unshift(current);
        }
        return result;
    };
    const subtree = id => {
        const root = byId.get(id);
        return root ? [root, ...children(id).flatMap(child => subtree(child.id))] : [];
    };
    const inheritedFeatures = id => path(id).flatMap(category => category.features);
    const uniqueById = features => [...new Map(features.map(feature => [feature.id, feature])).values()];
    return {
        all: categories,
        get,
        children,
        path,
        subtree,
        inheritedFeatures,
        pathLabel: id => path(id).map(category => category.name).join(' › '),
        /** Features usable in the subtree: inherited plus defined below; every feature when no category is given. */
        availableFeatures: id => uniqueById(id
            ? [...inheritedFeatures(id), ...subtree(id).slice(1).flatMap(category => category.features)]
            : categories.flatMap(category => category.features)),
        featureName: featureId => categories.flatMap(c => c.features).find(f => f.id === featureId)?.name ?? featureId,
    };
}
