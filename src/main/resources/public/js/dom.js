// Small DOM helpers. Text is always set as text, never as HTML, so imported titles cannot inject markup.

export function el(tag, attributes = {}, ...children) {
    const element = document.createElement(tag);
    for (const [name, value] of Object.entries(attributes)) {
        if (value === undefined || value === null || value === false) {
            continue;
        }
        if (name.startsWith('on') && typeof value === 'function') {
            element.addEventListener(name.slice(2).toLowerCase(), value);
        } else if (name === 'class') {
            element.className = value;
        } else if (name === 'value') {
            element.value = value;
        } else {
            element.setAttribute(name, value === true ? '' : value);
        }
    }
    append(element, children);
    return element;
}

// Children may be nested arrays (e.g. pairs of elements built by map), so they are flattened fully
function append(parent, children) {
    for (const child of children.flat(Infinity)) {
        if (child === undefined || child === null || child === false) {
            continue;
        }
        parent.append(child instanceof Node ? child : document.createTextNode(String(child)));
    }
}

export function replaceChildren(parent, ...children) {
    parent.replaceChildren();
    append(parent, children);
}

export function empty(message = 'Nothing here') {
    return el('p', {class: 'empty'}, message);
}

export function errorBox(error) {
    return el('p', {class: 'error-box'}, `Error: ${error.message ?? error}`);
}

/** Wraps a text input with a × button that empties it and fires "input", so listeners react as to typing. */
export function clearable(input, attributes = {}) {
    const button = el('button', {class: 'clear', type: 'button', title: 'Clear', 'aria-label': 'Clear',
        hidden: !input.value, onclick: () => {
            input.value = '';
            input.dispatchEvent(new Event('input'));
            input.focus();
        }}, '×');
    input.addEventListener('input', () => { button.hidden = !input.value; });
    return el('div', {...attributes, class: ['clearable', attributes.class].filter(Boolean).join(' ')}, input, button);
}
