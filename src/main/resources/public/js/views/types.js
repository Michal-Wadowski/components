import {addFeature, createCategory, deleteCategory, deleteFeature, fetchCategories, renameFeature, searchComponents,
    updateCategory} from '../api.js';
import {combobox} from '../combobox.js';
import {el, errorBox, replaceChildren} from '../dom.js';
import {buildTree} from '../tree.js';

/**
 * Editing the type tree: kinds (top level), subtypes of any depth and the feature tags of each. The left side is the
 * tree, the right side edits the selected node.
 */
export async function render(container, {argument}) {
    let selectedId = argument ? decodeURIComponent(argument) : null;
    let tree;
    let counts = {};
    const treeCard = el('section', {class: 'card'});
    const editCard = el('section', {class: 'card'});
    replaceChildren(container, el('div', {class: 'types-layout'}, treeCard, editCard));

    const run = async action => {
        try {
            await action();
            await reload();
        } catch (error) {
            alert(error.message);
        }
    };

    const reload = async () => {
        const [categories, all] = await Promise.all([fetchCategories(), searchComponents('')]);
        tree = buildTree(categories);
        counts = all.categoryCounts;
        if (selectedId && !tree.get(selectedId)) {
            selectedId = null;
        }
        renderTree();
        renderEditor();
    };

    const select = id => {
        selectedId = id;
        history.replaceState(null, '', `#types${id ? `/${encodeURIComponent(id)}` : ''}`);
        renderTree();
        renderEditor();
    };

    const addInput = (placeholder, onAdd) => {
        const input = el('input', {type: 'text', placeholder});
        input.addEventListener('keydown', event => {
            if (event.key === 'Enter' && input.value.trim()) {
                const name = input.value.trim();
                input.value = '';
                onAdd(name);
            }
        });
        return input;
    };

    const branch = parentId => el('ul', {class: 'tree'}, tree.children(parentId).map(category => el('li', {},
        el('div', {class: `node${category.id === selectedId ? ' selected' : ''}`, tabindex: 0,
            onclick: () => select(category.id), onkeydown: e => e.key === 'Enter' && select(category.id)},
            el('span', {class: 'name'}, category.name),
            el('span', {class: 'count'}, counts[category.id] ?? 0),
            category.aliases.length ? el('span', {class: 'alias'}, category.aliases.join(', ')) : null,
            category.features.map(feature => el('span', {class: 'tag'}, feature.name))),
        tree.children(category.id).length ? branch(category.id) : null)));

    const renderTree = () => replaceChildren(treeCard,
        el('h2', {}, 'Types'),
        el('p', {class: 'hint'}, 'Kinds at the top level, subtypes below. Features apply to a type and everything under it.'),
        branch(null),
        el('div', {class: 'filter-row'}, addInput('+ New kind (Enter)', name => run(async () => {
            selectedId = (await createCategory(null, name)).id;
        }))));

    const move = async (category, step) => {
        const siblings = [...tree.children(category.parentId)];
        const index = siblings.findIndex(s => s.id === category.id);
        const target = index + step;
        if (target < 0 || target >= siblings.length) {
            return;
        }
        [siblings[index], siblings[target]] = [siblings[target], siblings[index]];
        // Renumbered 1..n: stored orders may tie, and a swap of tied numbers would change nothing
        await Promise.all(siblings.map((s, order) => updateCategory(s.id, {...s, order: order + 1})));
    };

    const renderEditor = () => {
        if (!selectedId) {
            replaceChildren(editCard, el('p', {class: 'empty'}, 'Select a type to edit it.'));
            return;
        }
        const category = tree.get(selectedId);
        const subtreeIds = new Set(tree.subtree(category.id).map(c => c.id));
        const nameInput = el('input', {type: 'text', value: category.name});
        const aliasesInput = el('input', {type: 'text', value: category.aliases.join(', '), placeholder: 'other names'});
        let parentId = category.parentId ?? null;
        let reassignTo = category.parentId ?? null;
        const ownCount = counts[category.id] ?? 0;
        const inherited = tree.inheritedFeatures(category.id).filter(f => !category.features.includes(f));

        // Each picker re-renders only itself, so the rest of the form keeps what was typed
        const pickOther = (placeholder, initial, onSelect, excluded) => {
            const holder = el('span');
            const draw = selected => replaceChildren(holder, combobox({
                placeholder,
                options: () => tree.all.filter(c => !excluded.has(c.id)).map(c => ({id: c.id, label: c.name,
                    texts: c.aliases, sub: tree.path(c.id).slice(0, -1).map(p => p.name).join(' › ')})),
                selected,
                onSelect: id => {
                    onSelect(id);
                    draw(id);
                },
            }));
            draw(initial);
            return holder;
        };

        const parentPicker = pickOther('(top level)', parentId, id => { parentId = id; }, subtreeIds);
        const save = () => run(() => updateCategory(category.id, {
            name: nameInput.value,
            aliases: aliasesInput.value.split(',').map(a => a.trim()).filter(Boolean),
            parentId,
            order: category.order,
        }));

        const featureRow = feature => {
            const input = el('input', {type: 'text', value: feature.name});
            return el('div', {class: 'filter-row'}, input,
                el('button', {type: 'button', class: 'secondary link-button',
                    onclick: () => run(() => renameFeature(category.id, feature.id, input.value))}, 'Rename'),
                el('button', {type: 'button', class: 'secondary link-button', onclick: () => {
                    if (confirm(`Delete feature “${feature.name}”? It is removed from all parts.`)) {
                        run(() => deleteFeature(category.id, feature.id));
                    }
                }}, 'Delete'));
        };

        replaceChildren(editCard,
            el('h2', {}, tree.pathLabel(category.id)),
            el('div', {class: 'form'},
                el('label', {}, 'Name'), nameInput,
                el('label', {}, 'Aliases'), aliasesInput,
                el('label', {}, 'Parent'), parentPicker,
                el('label', {}, 'Order'), el('div', {class: 'filter-row', style: 'margin:0'},
                    el('button', {type: 'button', class: 'secondary link-button', onclick: () => run(() => move(category, -1))}, '↑ Up'),
                    el('button', {type: 'button', class: 'secondary link-button', onclick: () => run(() => move(category, 1))}, '↓ Down'))),
            el('div', {class: 'actions'}, el('button', {type: 'button', onclick: save}, 'Save')),

            el('h3', {}, 'Features'),
            inherited.length ? el('p', {class: 'hint'}, 'Inherited: ', inherited.map(f => el('span', {class: 'tag'}, f.name))) : null,
            category.features.map(featureRow),
            el('div', {class: 'filter-row'}, addInput('+ New feature (Enter)', name => run(() => addFeature(category.id, name)))),

            el('h3', {}, 'Subtypes'),
            el('div', {class: 'filter-row'}, addInput(`+ New subtype of ${category.name} (Enter)`, name => run(async () => {
                selectedId = (await createCategory(category.id, name)).id;
            }))),

            el('h3', {}, 'Delete'),
            ownCount ? el('div', {class: 'filter-row'}, el('span', {class: 'hint'}, `${ownCount} part(s) move to`),
                pickOther('choose type', reassignTo, id => { reassignTo = id; }, subtreeIds)) : null,
            el('div', {class: 'actions'}, el('button', {type: 'button', class: 'danger', onclick: () => {
                if (confirm(`Delete ${category.name} and all its subtypes?`)) {
                    run(() => deleteCategory(category.id, ownCount ? reassignTo : null));
                }
            }}, `Delete ${category.name}`)));
    };

    try {
        await reload();
    } catch (error) {
        replaceChildren(container, errorBox(error));
    }
}
