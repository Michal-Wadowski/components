import {fetchCategories, fetchComponent, mergeComponent, searchComponents} from '../api.js';
import {combobox} from '../combobox.js';
import {el, errorBox, replaceChildren} from '../dom.js';
import {buildTree} from '../tree.js';
import {openEditor} from './editor.js';
import {sourcesList} from './sources.js';

/**
 * Read-only view of one part; editing starts only from its Edit button. "Merge into" folds this part into another one
 * (a duplicate bought under another name) and shows the result.
 */
export async function openDetail(id, {onSaved}) {
    const dialog = document.getElementById('editor-dialog');
    const body = document.getElementById('editor-dialog-body');
    const [categories, {component, categoryPath}] = await Promise.all([fetchCategories(), fetchComponent(id)]);
    const tree = buildTree(categories);
    const field = (label, value) => value === null || value === undefined || value === '' || value.length === 0
        ? null : [el('label', {}, label), el('div', {class: 'value'}, value)];
    const specs = Object.entries(component.specs);
    // Same type first: that is where duplicates usually are
    const others = (await searchComponents('')).items.filter(other => other.component.id !== id)
        .sort((a, b) => (b.component.categoryId === component.categoryId) - (a.component.categoryId === component.categoryId));
    const message = el('div');
    const mergePicker = combobox({
        placeholder: 'Merge into part…',
        options: () => others.map(({component: other, categoryPath: path}) => ({id: other.id, label: other.partNumber,
            texts: other.aliases, sub: path})),
        onSelect: async targetId => {
            const target = others.find(other => other.component.id === targetId).component;
            if (!confirm(`Merge ${component.partNumber} into ${target.partNumber}? ${component.partNumber} becomes its alias, `
                + 'pieces add up, and this part is deleted.')) {
                return;
            }
            try {
                await mergeComponent(id, targetId);
                onSaved?.();
                await openDetail(targetId, {onSaved});
            } catch (error) {
                replaceChildren(message, errorBox(error));
            }
        },
    });

    replaceChildren(body,
        el('h2', {}, component.partNumber),
        el('div', {class: 'form detail'},
            field('Aliases', component.aliases.join(', ')),
            field('Type', categoryPath),
            field('Features', component.features.map(featureId => el('span', {class: 'tag'}, tree.featureName(featureId)))),
            field('Labels', component.labels.map(label => el('span', {class: 'tag label'}, label))),
            field('Package', component.packageType),
            field('Pieces', component.pieces),
            field('Notes', component.notes),
            field('Specs', specs.length ? el('table', {class: 'specs-view'}, specs.map(([name, value]) =>
                el('tr', {}, el('th', {}, name), el('td', {}, value)))) : null),
            field('Sources', component.sources.length ? sourcesList(component.sources) : null),
            el('label', {}, 'Duplicate of'), mergePicker),
        message,
        el('div', {class: 'actions'},
            // autofocus: showModal would otherwise focus the merge field and open its list
            el('button', {type: 'button', autofocus: true, onclick: () => openEditor(id, {onSaved})}, 'Edit'),
            el('button', {type: 'button', class: 'secondary', onclick: () => dialog.close()}, 'Close')));
    if (!dialog.open) {
        dialog.showModal();
    }
}
