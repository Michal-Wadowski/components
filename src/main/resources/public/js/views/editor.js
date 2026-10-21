import {addFeature, createComponent, deleteComponent, fetchCategories, fetchComponent, fetchLabels, updateComponent}
    from '../api.js';
import {combobox} from '../combobox.js';
import {el, errorBox, replaceChildren} from '../dom.js';
import {buildTree} from '../tree.js';
import {sourcesList} from './sources.js';

/**
 * Add or edit one part in a dialog. id null = new part, prefilled from the search (category, features).
 * Sources (order lines) are shown read-only: they come from imports.
 */
export async function openEditor(id, {categoryId = null, features = [], onSaved}) {
    const dialog = document.getElementById('editor-dialog');
    const body = document.getElementById('editor-dialog-body');
    let tree = buildTree(await fetchCategories());
    const [stored, knownLabels] = await Promise.all([id ? fetchComponent(id).then(view => view.component) : null,
        fetchLabels()]);
    const draft = {
        partNumber: stored?.partNumber ?? '',
        aliases: stored?.aliases ?? [],
        categoryId: stored?.categoryId ?? categoryId,
        features: stored?.features ?? [...features],
        labels: stored?.labels ?? [],
        packageType: stored?.packageType ?? '',
        pieces: stored?.pieces ?? null,
        notes: stored?.notes ?? '',
        specs: Object.entries(stored?.specs ?? {}),
        sources: stored?.sources ?? [],
    };
    const message = el('div');

    const partInput = el('input', {type: 'text', value: draft.partNumber, required: true});
    const aliasesInput = el('input', {type: 'text', value: draft.aliases.join(', '), placeholder: 'SA612, NE612AN'});
    const packageInput = el('input', {type: 'text', value: draft.packageType, placeholder: 'SOT-23, DIP-8, module…'});
    const piecesInput = el('input', {type: 'number', min: 0, value: draft.pieces ?? ''});
    const notesInput = el('textarea', {rows: 2}, draft.notes);
    const categoryCell = el('div');
    const featuresCell = el('div', {class: 'filter-row'});
    const labelsCell = el('div', {class: 'filter-row'});
    const specsCell = el('div', {class: 'specs'});

    const renderCategory = () => replaceChildren(categoryCell, combobox({
        placeholder: 'Type',
        options: () => tree.all.map(c => ({id: c.id, label: c.name, texts: c.aliases,
            sub: tree.path(c.id).slice(0, -1).map(p => p.name).join(' › ')})),
        selected: draft.categoryId,
        onSelect: picked => {
            draft.categoryId = picked;
            const valid = new Set(tree.inheritedFeatures(picked).map(f => f.id));
            draft.features = draft.features.filter(f => valid.has(f));
            renderCategory();
            renderFeatures();
        },
    }));

    const renderFeatures = () => {
        const available = draft.categoryId ? tree.inheritedFeatures(draft.categoryId) : [];
        replaceChildren(featuresCell,
            draft.features.map(featureId => el('span', {class: 'chip feature'}, tree.featureName(featureId),
                el('button', {type: 'button', 'aria-label': 'Remove', onclick: () => {
                    draft.features = draft.features.filter(f => f !== featureId);
                    renderFeatures();
                }}, '×'))),
            draft.categoryId ? combobox({
                placeholder: 'Add feature…',
                options: () => available.filter(f => !draft.features.includes(f.id)).map(f => ({id: f.id, label: f.name})),
                onSelect: picked => {
                    draft.features.push(picked);
                    renderFeatures();
                },
                onAdd: async name => {
                    try {
                        const created = await addFeature(draft.categoryId, name);
                        tree = buildTree(await fetchCategories());
                        draft.features.push(created.id);
                        renderFeatures();
                    } catch (error) {
                        replaceChildren(message, errorBox(error));
                    }
                },
                addLabel: name => `Add feature “${name}” to ${tree.get(draft.categoryId).name}`,
            }) : el('span', {class: 'hint'}, 'Choose a type first'));
    };

    const renderLabels = () => {
        const addLabel = label => {
            draft.labels.push(label);
            renderLabels();
        };
        replaceChildren(labelsCell,
            draft.labels.map(label => el('span', {class: 'chip label'}, label,
                el('button', {type: 'button', 'aria-label': 'Remove', onclick: () => {
                    draft.labels = draft.labels.filter(l => l !== label);
                    renderLabels();
                }}, '×'))),
            combobox({
                placeholder: 'Add label (drawer, box…)',
                options: () => Object.entries(knownLabels).filter(([label]) => !draft.labels.includes(label))
                    .sort(([a], [b]) => a.localeCompare(b)).map(([label, count]) => ({id: label, label, count})),
                onSelect: addLabel,
                onAdd: addLabel,
                addLabel: label => `New label “${label}”`,
                emptyLabel: 'Type a new label',
            }));
    };

    const renderSpecs = () => replaceChildren(specsCell,
        draft.specs.map((spec, index) => [
            el('input', {type: 'text', value: spec[0], placeholder: 'Vmax', oninput: e => { spec[0] = e.target.value; }}),
            el('input', {type: 'text', value: spec[1], placeholder: '36 V', oninput: e => { spec[1] = e.target.value; }}),
            el('button', {type: 'button', class: 'secondary', onclick: () => {
                draft.specs.splice(index, 1);
                renderSpecs();
            }}, '×')]),
        el('button', {type: 'button', class: 'secondary link-button', onclick: () => {
            draft.specs.push(['', '']);
            renderSpecs();
        }}, '+ Spec'));

    const collect = () => ({
        partNumber: partInput.value,
        aliases: aliasesInput.value.split(',').map(a => a.trim()).filter(Boolean),
        categoryId: draft.categoryId,
        features: draft.features,
        labels: draft.labels,
        packageType: packageInput.value.trim() || null,
        pieces: piecesInput.value === '' ? null : Number(piecesInput.value),
        notes: notesInput.value.trim() || null,
        specs: Object.fromEntries(draft.specs.filter(([k]) => k.trim()).map(([k, v]) => [k.trim(), v.trim()])),
        sources: draft.sources,
    });

    const save = async () => {
        try {
            if (id) {
                await updateComponent(id, collect());
            } else {
                await createComponent(collect());
            }
            dialog.close();
            onSaved?.();
        } catch (error) {
            replaceChildren(message, errorBox(error));
        }
    };

    const remove = async () => {
        if (!confirm(`Delete ${draft.partNumber}?`)) {
            return;
        }
        await deleteComponent(id);
        dialog.close();
        onSaved?.();
    };

    renderCategory();
    renderFeatures();
    renderLabels();
    renderSpecs();
    replaceChildren(body,
        el('h2', {}, id ? draft.partNumber : 'New part'),
        el('div', {class: 'form'},
            el('label', {}, 'Part number'), partInput,
            el('label', {}, 'Aliases'), aliasesInput,
            el('label', {}, 'Type'), categoryCell,
            el('label', {}, 'Features'), featuresCell,
            el('label', {}, 'Labels'), labelsCell,
            el('label', {}, 'Package'), packageInput,
            el('label', {}, 'Pieces'), piecesInput,
            el('label', {}, 'Notes'), notesInput,
            el('label', {}, 'Specs'), specsCell,
            draft.sources.length ? [el('label', {}, 'Sources'), sourcesList(draft.sources)] : null),
        message,
        el('div', {class: 'actions'},
            el('button', {type: 'button', onclick: save}, 'Save'),
            el('button', {type: 'button', class: 'secondary', onclick: () => dialog.close()}, 'Cancel'),
            id ? el('button', {type: 'button', class: 'danger', style: 'margin-left:auto', onclick: remove}, 'Delete') : null));
    // Opened from the detail view the dialog is already showing; showModal on an open dialog throws
    if (!dialog.open) {
        dialog.showModal();
    }
    partInput.focus();
}
