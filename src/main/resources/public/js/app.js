import {el, errorBox, replaceChildren} from './dom.js';
import * as search from './views/search.js';
import * as types from './views/types.js';

/** Views by hash route ("#types/diode" → types with "diode"). */
const VIEWS = {
    search: {view: search, label: 'Search'},
    types: {view: types, label: 'Types'},
};
const DEFAULT_ROUTE = 'search';

function route() {
    const hash = location.hash.slice(1);
    const [path, query = ''] = hash.split('?');
    const [name, argument] = path.split('/');
    return {name: VIEWS[name] ? name : DEFAULT_ROUTE, argument, parameters: new URLSearchParams(query)};
}

/** Replaces only the query of the current view (filters), without adding a history entry per change. */
export function replaceParameters(parameters) {
    const {name, argument} = route();
    const query = parameters.toString();
    history.replaceState(null, '', `#${[name, argument].filter(Boolean).join('/')}${query ? `?${query}` : ''}`);
}

function renderTabs(current) {
    replaceChildren(document.getElementById('tabs'), Object.entries(VIEWS).map(([name, {label}]) =>
        el('button', {class: name === current ? 'active' : undefined, onclick: () => { location.hash = name; }}, label)));
}

async function show() {
    const current = route();
    renderTabs(current.name);
    const content = document.getElementById('content');
    try {
        await VIEWS[current.name].view.render(content, current);
    } catch (error) {
        replaceChildren(content, errorBox(error));
    }
}

window.addEventListener('hashchange', show);
show();
