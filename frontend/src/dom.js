// Tiny helper for building the page.
// Text is always set with textContent, never innerHTML, so whatever a user
// typed (an order description, an address) can never run as code in the page.

export function h(tag, props = {}, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props)) {
    if (key.startsWith('on') && typeof value === 'function') {
      el.addEventListener(key.slice(2).toLowerCase(), value);
    } else if (key === 'class') {
      el.className = value;
    } else if (value !== undefined && value !== null && value !== false) {
      el.setAttribute(key, value === true ? '' : value);
    }
  }
  for (const child of children.flat()) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return el;
}

export function render(container, ...nodes) {
  container.replaceChildren(...nodes);
}

/** A form whose submit button shows progress and whose errors appear under it. */
export function form({ title, fields, submitLabel, onSubmit, footer }) {
  const message = h('p', { class: 'message', role: 'status' });
  const button = h('button', { type: 'submit' }, submitLabel);
  const el = h(
    'form',
    {
      class: 'card',
      onSubmit: async (event) => {
        event.preventDefault();
        message.textContent = '';
        message.className = 'message';
        button.disabled = true;
        try {
          await onSubmit(Object.fromEntries(new FormData(el)), message);
        } catch (error) {
          message.textContent = error.message || String(error);
          message.className = 'message error';
        } finally {
          button.disabled = false;
        }
      },
    },
    title ? h('h2', {}, title) : null,
    fields,
    button,
    message,
    footer,
  );
  return el;
}

export function field(label, props) {
  return h('label', { class: 'field' }, h('span', {}, label), h('input', props));
}
