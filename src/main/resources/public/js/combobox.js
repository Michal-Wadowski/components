import {el, replaceChildren} from './dom.js';
import {highlight, rank} from './match.js';

const MAX_OPTIONS = 60;
const LIST_GAP_PX = 4;
const LIST_MAX_HEIGHT_PX = 288;
const VIEWPORT_MARGIN_PX = 8;

/**
 * Text field with a filtered option list: type to narrow, arrows + Enter or click to pick.
 *
 * options(): [{id, label, texts?, sub?, count?, deep?}]; texts are extra names to match (aliases), sub a grey hint
 * (path), deep options (e.g. sub-subtypes) appear only once something is typed, so the untouched list stays short.
 * With "selected" the field shows that option and a clear button (single choice). Without it the field empties after
 * each pick (used to add chips). onAdd(text), when given, offers "+ addLabel(text)" if no option matches exactly.
 * Options with count 0 stay pickable but sink to the bottom, dimmed.
 */
export function combobox({placeholder, options, selected = null, onSelect, onAdd, addLabel, emptyLabel = 'No match'}) {
    const input = el('input', {type: 'text', placeholder, autocomplete: 'off', spellcheck: 'false', role: 'combobox',
        'aria-autocomplete': 'list', 'aria-expanded': 'false'});
    const list = el('ul', {class: 'combo-list', role: 'listbox', hidden: true});
    const root = el('div', {class: 'combo'}, input, list);
    let shown = [];
    let active = 0;
    let picking = false;

    const selectedOption = () => selected && options().find(option => option.id === selected);

    // While typing, × clears the typed text and keeps the list open; otherwise it clears the selection
    const clear = el('button', {class: 'clear', type: 'button', title: 'Clear', 'aria-label': 'Clear', hidden: true,
        onmousedown: event => event.preventDefault(), onclick: () => {
            if (document.activeElement === input && input.value) {
                input.value = '';
                active = 0;
                open();
                updateClear();
            } else {
                input.value = '';
                updateClear();
                if (selected) {
                    onSelect(null);
                }
            }
        }}, '×');
    root.append(clear);

    const updateClear = () => {
        clear.hidden = !input.value && !selectedOption();
    };

    const showSelection = () => {
        const option = selectedOption();
        input.value = option ? option.label : '';
        root.classList.toggle('selected', Boolean(option));
        updateClear();
    };

    const filtered = query => options()
        .filter(option => query.trim() || !option.deep)
        .map((option, index) => ({option, index, rank: rank(query, [option.label, ...(option.texts ?? [])])}))
        .filter(entry => entry.rank !== null)
        .sort((a, b) => (a.option.count === 0) - (b.option.count === 0) || a.rank - b.rank || a.index - b.index)
        .map(entry => entry.option)
        .slice(0, MAX_OPTIONS);

    const render = () => {
        const query = input.value;
        shown = filtered(query).map(option => ({...option, action: () => onSelect(option.id)}));
        const exact = shown.some(option => rank(query, [option.label, ...(option.texts ?? [])]) === 0);
        if (onAdd && query.trim() && !exact) {
            shown.push({add: true, label: addLabel ? addLabel(query.trim()) : `Add “${query.trim()}”`,
                action: () => onAdd(query.trim())});
        }
        active = Math.min(active, Math.max(shown.length - 1, 0));
        replaceChildren(list, shown.length === 0 ? el('li', {class: 'zero'}, emptyLabel) : shown.map((option, index) =>
            el('li', {
                class: [index === active && 'active', option.count === 0 && 'zero', option.add && 'add']
                    .filter(Boolean).join(' '),
                role: 'option',
                onmousedown: event => event.preventDefault(),
                onclick: () => pick(index),
            }, option.add ? `+ ${option.label}` : labelWithMatch(option.label, query),
                option.sub && el('span', {class: 'sub'}, option.sub),
                option.count !== undefined && !option.add && el('span', {class: 'count'}, option.count))));
        list.querySelector('.active')?.scrollIntoView({block: 'nearest'});
    };

    // Inside a dialog the list would be clipped by the dialog's scrolling box, so it floats over the page instead:
    // below the field, or above it when there is more room there
    const place = () => {
        if (list.hidden || !root.closest('dialog')) {
            return;
        }
        const box = input.getBoundingClientRect();
        const roomBelow = innerHeight - box.bottom - LIST_GAP_PX - VIEWPORT_MARGIN_PX;
        const roomAbove = box.top - LIST_GAP_PX - VIEWPORT_MARGIN_PX;
        const upward = roomBelow < LIST_MAX_HEIGHT_PX && roomAbove > roomBelow;
        list.classList.add('floating');
        Object.assign(list.style, {
            left: `${box.left}px`,
            width: `${box.width}px`,
            top: upward ? 'auto' : `${box.bottom + LIST_GAP_PX}px`,
            bottom: upward ? `${innerHeight - box.top + LIST_GAP_PX}px` : 'auto',
            maxHeight: `${Math.min(LIST_MAX_HEIGHT_PX, upward ? roomAbove : roomBelow)}px`,
        });
    };

    const open = () => {
        list.hidden = false;
        input.setAttribute('aria-expanded', 'true');
        render();
        place();
        addEventListener('scroll', place, true);
        addEventListener('resize', place);
    };

    const close = () => {
        list.hidden = true;
        input.setAttribute('aria-expanded', 'false');
        removeEventListener('scroll', place, true);
        removeEventListener('resize', place);
    };

    const pick = index => {
        const option = shown[index];
        if (!option) {
            return;
        }
        picking = true;
        close();
        input.value = '';
        option.action();
        picking = false;
    };

    input.addEventListener('focus', () => {
        if (selectedOption()) {
            input.placeholder = selectedOption().label;
            input.value = '';
        }
        active = 0;
        open();
    });
    input.addEventListener('blur', () => {
        close();
        input.placeholder = placeholder;
        // Text typed but not picked is dropped, so it cannot join the next typing (and become an accidental "Add")
        if (!picking) {
            showSelection();
        }
    });
    input.addEventListener('input', () => {
        active = 0;
        open();
        updateClear();
    });
    input.addEventListener('keydown', event => {
        if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
            event.preventDefault();
            if (list.hidden) {
                open();
                return;
            }
            const step = event.key === 'ArrowDown' ? 1 : -1;
            active = (active + step + shown.length) % Math.max(shown.length, 1);
            render();
        } else if (event.key === 'Enter') {
            event.preventDefault();
            pick(active);
        } else if (event.key === 'Escape') {
            close();
            input.blur();
        } else if (event.key === 'Backspace' && input.value === '' && selected) {
            onSelect(null);
        }
    });

    showSelection();
    root.focus = () => input.focus();
    return root;
}

function labelWithMatch(label, query) {
    const [before, match, after] = highlight(label, query);
    // One span: the option row is a flex box, and loose text pieces would get a gap between them
    return el('span', {}, match ? [before, el('mark', {}, match), after] : label);
}
