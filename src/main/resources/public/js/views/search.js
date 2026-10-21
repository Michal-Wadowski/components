import {addFeature, createCategory, fetchCategories, fetchLabels, labelComponents, searchComponents} from '../api.js';
import {replaceParameters} from '../app.js';
import {combobox} from '../combobox.js';
import {clearable, el, empty, errorBox, replaceChildren} from '../dom.js';
import {buildTree} from '../tree.js';
import {openDetail} from './detail.js';
import {openEditor} from './editor.js';

const TEXT_DEBOUNCE_MS = 250;
const MAX_SPEC_COLUMNS = 4;

/**
 * Drill-down search: one picker per tree level (each lists the subtypes of the level before, typing also finds deeper
 * ones), feature chips valid for the chosen type, package and free text. Filters live in the URL, so a search can be
 * bookmarked. Counts next to options say how many parts each choice leads to.
 */
export async function render(container, {parameters}) {
    const state = {
        category: parameters.get('c') || null,
        features: parameters.getAll('f'),
        labels: parameters.getAll('l'),
        text: parameters.get('q') ?? '',
        packageType: parameters.get('p') || null,
    };
    let tree = buildTree(await fetchCategories());
    let result = null;
    let allLabels = {};
    let focusDrill = false;
    let textTimer = null;

    const text = el('input', {type: 'search', placeholder: 'Part number, notes, title…', value: state.text});
    text.addEventListener('input', () => {
        clearTimeout(textTimer);
        textTimer = setTimeout(() => {
            state.text = text.value;
            refresh();
        }, TEXT_DEBOUNCE_MS);
    });
    const textField = clearable(text, {class: 'text'});

    const filtersCard = el('section', {class: 'card'});
    const resultsCard = el('section', {class: 'card'});
    replaceChildren(container, filtersCard, resultsCard);

    const saveState = () => {
        const query = new URLSearchParams();
        if (state.category) query.set('c', state.category);
        state.features.forEach(feature => query.append('f', feature));
        state.labels.forEach(label => query.append('l', label));
        if (state.text) query.set('q', state.text);
        if (state.packageType) query.set('p', state.packageType);
        replaceParameters(query);
        return query;
    };

    const refresh = async () => {
        const query = saveState();
        query.delete('c');
        query.delete('f');
        query.delete('p');
        query.delete('l');
        if (state.category) query.set('category', state.category);
        state.features.forEach(feature => query.append('feature', feature));
        state.labels.forEach(label => query.append('label', label));
        if (state.packageType) query.set('package', state.packageType);
        try {
            [result, allLabels] = await Promise.all([searchComponents(query), fetchLabels()]);
        } catch (error) {
            replaceChildren(resultsCard, errorBox(error));
            return;
        }
        renderFilters();
        renderResults();
    };

    const reloadTree = async () => {
        tree = buildTree(await fetchCategories());
    };

    const setCategory = id => {
        state.category = id;
        // Features that do not apply to the new type would silently empty the result
        const valid = new Set(tree.availableFeatures(id).map(feature => feature.id));
        state.features = state.features.filter(feature => valid.has(feature));
        focusDrill = true;
        refresh();
    };

    const levelOptions = parentId => {
        const counts = result?.categoryCounts ?? {};
        const direct = tree.children(parentId);
        const deeper = direct.flatMap(child => tree.subtree(child.id).slice(1));
        const option = (category, deep) => ({
            id: category.id, label: category.name, texts: category.aliases, count: counts[category.id] ?? 0, deep,
            sub: deep ? tree.path(category.id).slice(tree.path(parentId).length, -1).map(c => c.name).join(' › ') : undefined,
        });
        return [...direct.map(c => option(c, false)), ...deeper.map(c => option(c, true))];
    };

    const levelPicker = (parentId, selected) => combobox({
        placeholder: parentId ? `${tree.get(parentId).name} type…` : 'Kind (diode, op-amp…)',
        options: () => levelOptions(parentId),
        selected,
        onSelect: id => setCategory(id ?? parentId),
        onAdd: async name => {
            try {
                const created = await createCategory(parentId, name);
                await reloadTree();
                setCategory(created.id);
            } catch (error) {
                alert(error.message);
            }
        },
        addLabel: name => parentId ? `Add “${name}” under ${tree.get(parentId).name}` : `Add kind “${name}”`,
    });

    const renderFilters = () => {
        const path = state.category ? tree.path(state.category) : [];
        const pickers = path.map((category, index) => levelPicker(index === 0 ? null : path[index - 1].id, category.id));
        const trailing = levelPicker(state.category, null);
        pickers.push(trailing);

        const available = tree.availableFeatures(state.category);
        const featureCounts = result?.featureCounts ?? {};
        const featurePicker = combobox({
            placeholder: state.category ? `${tree.get(state.category).name} feature…` : 'Feature (rail-to-rail…)',
            options: () => available.filter(f => !state.features.includes(f.id))
                .map(f => ({id: f.id, label: f.name, count: featureCounts[f.id] ?? 0})),
            onSelect: id => {
                state.features = [...state.features, id];
                refresh();
            },
            onAdd: state.category ? async name => {
                try {
                    const created = await addFeature(state.category, name);
                    await reloadTree();
                    state.features = [...state.features, created.id];
                    refresh();
                } catch (error) {
                    alert(error.message);
                }
            } : undefined,
            addLabel: name => `Add feature “${name}” to ${tree.get(state.category)?.name}`,
            emptyLabel: state.category ? 'No features yet: type to add one' : 'No features defined',
        });

        const packagePicker = combobox({
            placeholder: 'Package',
            options: () => Object.entries(result?.packageCounts ?? {})
                .sort(([a], [b]) => a.localeCompare(b))
                .map(([name, count]) => ({id: name, label: name, count})),
            selected: state.packageType,
            onSelect: id => {
                state.packageType = id;
                refresh();
            },
        });

        const labelPicker = combobox({
            placeholder: 'Label (drawer, box…)',
            options: () => Object.entries(result?.labelCounts ?? {})
                .filter(([label]) => !state.labels.includes(label))
                .sort(([a], [b]) => a.localeCompare(b))
                .map(([label, count]) => ({id: label, label, count})),
            onSelect: label => {
                state.labels = [...state.labels, label];
                refresh();
            },
            emptyLabel: 'No labels on these parts',
        });

        // The text field outlives re-renders (results refresh while typing): moving it would drop focus and the cursor
        const typing = document.activeElement === text;
        const cursor = text.selectionStart;
        replaceChildren(filtersCard,
            el('div', {class: 'drill'}, el('span', {class: 'filter-label'}, 'Type'),
                pickers.flatMap((picker, index) => index ? [el('span', {class: 'sep'}, '›'), picker] : [picker])),
            el('div', {class: 'filter-row'}, el('span', {class: 'filter-label'}, 'Features'),
                state.features.map(id => el('span', {class: 'chip feature'}, tree.featureName(id),
                    el('button', {type: 'button', 'aria-label': 'Remove', onclick: () => {
                        state.features = state.features.filter(f => f !== id);
                        refresh();
                    }}, '×'))),
                featurePicker),
            el('div', {class: 'filter-row'}, el('span', {class: 'filter-label'}, 'Labels'),
                state.labels.map(label => el('span', {class: 'chip label'}, label,
                    el('button', {type: 'button', 'aria-label': 'Remove', onclick: () => {
                        state.labels = state.labels.filter(l => l !== label);
                        refresh();
                    }}, '×'))),
                labelPicker),
            el('div', {class: 'filter-row'}, el('span', {class: 'filter-label'}, 'Search'),
                textField, packagePicker));
        if (typing) {
            text.focus();
            text.setSelectionRange(cursor, cursor);
        }

        if (focusDrill) {
            focusDrill = false;
            if (tree.children(state.category).length) {
                trailing.focus();
            }
        }
    };

    const renderResults = () => {
        const newPart = el('button', {type: 'button', onclick: () => openEditor(null, {
            categoryId: state.category, features: state.features, onSaved: refresh})}, '+ New part');
        const head = el('div', {class: 'result-head'},
            el('h2', {}, `${result.total} part${result.total === 1 ? '' : 's'}`),
            el('span', {class: 'grow'}), result.items.length ? bulkLabelPickers() : null, newPart);
        if (result.items.length === 0) {
            replaceChildren(resultsCard, head, empty('No parts match these filters.'));
            return;
        }
        // Spec keys of the listed parts become columns, most common first (e.g. Slew rate when op-amps are listed)
        const specCounts = {};
        result.items.forEach(({component}) => Object.keys(component.specs)
            .forEach(spec => { specCounts[spec] = (specCounts[spec] ?? 0) + 1; }));
        const specColumns = Object.keys(specCounts).sort((a, b) => specCounts[b] - specCounts[a] || a.localeCompare(b))
            .slice(0, MAX_SPEC_COLUMNS);
        const showLabels = result.items.some(({component}) => component.labels.length);
        const headers = ['Part', 'Type', 'Features', ...(showLabels ? ['Labels'] : []), 'Package', 'Pcs', ...specColumns,
            'Notes', ''];
        const numeric = new Set(['Pcs', ...specColumns]);
        replaceChildren(resultsCard, head, el('div', {class: 'table-scroll'}, el('table', {class: 'parts'},
            el('thead', {}, el('tr', {}, headers.map(h => el('th', {class: numeric.has(h) ? 'num' : undefined}, h)))),
            el('tbody', {}, result.items.map(({component, categoryPath}) => el('tr', {
                class: 'row', onclick: () => openDetail(component.id, {onSaved: refresh}),
            },
                el('td', {}, el('div', {class: 'part'}, component.partNumber),
                    component.aliases.length ? el('div', {class: 'aliases'}, component.aliases.join(', ')) : null),
                el('td', {class: 'path'}, categoryPath),
                el('td', {}, component.features.map(id => el('span', {class: 'tag'}, tree.featureName(id)))),
                showLabels ? el('td', {}, component.labels.map(label => el('span', {class: 'tag label'}, label))) : null,
                el('td', {}, component.packageType ?? ''),
                el('td', {class: 'num'}, component.pieces ?? ''),
                specColumns.map(spec => el('td', {class: 'num spec'}, component.specs[spec] ?? '')),
                el('td', {}, component.notes ?? ''),
                el('td', {}, el('button', {type: 'button', class: 'secondary link-button', onclick: event => {
                    event.stopPropagation();
                    openEditor(component.id, {onSaved: refresh});
                }}, 'Edit'))))))));
    };

    // Sorting into drawers: filter down to what goes together, then label everything shown in one go
    const bulkLabelPickers = () => {
        const ids = result.items.map(({component}) => component.id);
        const count = `${ids.length} part${ids.length === 1 ? '' : 's'}`;
        const apply = async (change, question) => {
            if (!confirm(question)) {
                return;
            }
            try {
                await labelComponents(ids, change);
                refresh();
            } catch (error) {
                alert(error.message);
            }
        };
        const add = label => apply({add: label}, `Add label “${label}” to the ${count} shown?`);
        return [
            combobox({
                placeholder: 'Label all shown…',
                options: () => Object.entries(allLabels).sort(([a], [b]) => a.localeCompare(b))
                    .map(([label, used]) => ({id: label, label, count: used})),
                onSelect: add,
                onAdd: add,
                addLabel: label => `New label “${label}” for the ${count} shown`,
                emptyLabel: 'Type a new label',
            }),
            Object.keys(result.labelCounts).length ? combobox({
                placeholder: 'Unlabel all shown…',
                options: () => Object.entries(result.labelCounts).sort(([a], [b]) => a.localeCompare(b))
                    .map(([label, used]) => ({id: label, label, count: used})),
                onSelect: label => apply({remove: label}, `Remove label “${label}” from the ${count} shown?`),
            }) : null,
        ];
    };

    await refresh();
}
