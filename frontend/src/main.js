// The Onward website: one page that shows the right screen for who is signed in.
//
//   signed out  -> sign in / create account (customers only; riders are seeded)
//   customer    -> place an order, see my orders
//   rider       -> see deliveries waiting, upload the proof-of-delivery photo
//
// The settings (API address, user pool) come from /config.json, which the
// frontend workflow writes from the stack's outputs at deploy time, so the
// same code works for test and prod with no edits.

import './style.css';
import { Amplify } from 'aws-amplify';
import {
  confirmSignIn,
  confirmSignUp,
  fetchAuthSession,
  signIn,
  signOut,
  signUp,
} from 'aws-amplify/auth';
import { listMyOrders, listOpenDeliveries, placeOrder, setApiUrl, uploadDeliveryPhoto } from './api.js';
import { field, form, h, render } from './dom.js';

const app = document.getElementById('app');
const who = document.getElementById('who');

const MAX_PHOTO_BYTES = 10 * 1024 * 1024;

// ==================== START-UP ====================

async function start() {
  try {
    const response = await fetch('/config.json', { cache: 'no-store' });
    if (!response.ok) throw new Error('config.json is missing');
    const config = await response.json();

    Amplify.configure({
      Auth: {
        Cognito: {
          userPoolId: config.userPoolId,
          userPoolClientId: config.userPoolClientId,
          loginWith: { email: true },
          signUpVerificationMethod: 'code',
        },
      },
    });
    setApiUrl(config.apiUrl);
    await showHome();
  } catch (error) {
    render(app, h('p', { class: 'message error' }, `The site is not configured: ${error.message}`));
  }
}

/** Shows the screen for whoever is signed in, based on their Cognito group. */
async function showHome() {
  const session = await fetchAuthSession().catch(() => null);
  const idToken = session?.tokens?.idToken;
  if (!idToken) {
    who.replaceChildren();
    return showSignIn();
  }

  const groups = idToken.payload['cognito:groups'] ?? [];
  who.replaceChildren(
    h('span', {}, `${idToken.payload.email} · ${groups.join(', ') || 'no role'}`),
    h('button', { class: 'link', onClick: async () => { await signOut(); await showHome(); } }, 'Sign out'),
  );

  if (groups.includes('riders')) return showRider();
  if (groups.includes('customers')) return showCustomer();
  render(app, h('p', { class: 'message error' }, 'Your account has no role yet. Please sign out and sign in again.'));
}

// ==================== SIGNED OUT ====================

function showSignIn(notice) {
  render(
    app,
    form({
      title: 'Sign in',
      fields: [
        notice ? h('p', { class: 'message ok' }, notice) : null,
        field('Email', { name: 'email', type: 'email', required: true, autocomplete: 'username' }),
        field('Password', { name: 'password', type: 'password', required: true, autocomplete: 'current-password' }),
      ],
      submitLabel: 'Sign in',
      onSubmit: async ({ email, password }) => {
        const { nextStep } = await signIn({ username: email, password });
        if (nextStep.signInStep === 'CONFIRM_SIGN_IN_WITH_NEW_PASSWORD_REQUIRED') return showNewPassword();
        if (nextStep.signInStep === 'CONFIRM_SIGN_UP') return showConfirm(email);
        await showHome();
      },
      footer: h('p', { class: 'muted' }, 'New customer? ', h('button', { type: 'button', class: 'link', onClick: () => showSignUp() }, 'Create an account')),
    }),
  );
}

function showSignUp() {
  render(
    app,
    form({
      title: 'Create a customer account',
      fields: [
        field('Email', { name: 'email', type: 'email', required: true, autocomplete: 'username' }),
        field('Password', { name: 'password', type: 'password', required: true, minlength: 8, autocomplete: 'new-password' }),
        h('p', { class: 'muted' }, 'At least 8 characters, with an uppercase letter, a lowercase letter and a number.'),
      ],
      submitLabel: 'Create account',
      onSubmit: async ({ email, password }) => {
        await signUp({ username: email, password, options: { userAttributes: { email } } });
        showConfirm(email);
      },
      footer: h('p', { class: 'muted' }, h('button', { type: 'button', class: 'link', onClick: () => showSignIn() }, 'Back to sign in')),
    }),
  );
}

function showConfirm(email) {
  render(
    app,
    form({
      title: 'Confirm your email',
      fields: [
        h('p', { class: 'muted' }, `We emailed a code to ${email}.`),
        field('Code', { name: 'code', required: true, inputmode: 'numeric', autocomplete: 'one-time-code' }),
      ],
      submitLabel: 'Confirm',
      onSubmit: async ({ code }) => {
        await confirmSignUp({ username: email, confirmationCode: code.trim() });
        showSignIn('Email confirmed. You may also get an email from AWS asking you to verify your address - click it so we can email you when your order arrives. Now sign in.');
      },
    }),
  );
}

// Riders are created by the template with a temporary password; the first
// sign-in asks them to choose their own.
function showNewPassword() {
  render(
    app,
    form({
      title: 'Choose your password',
      fields: [
        h('p', { class: 'muted' }, 'This is your first sign-in. Replace the temporary password from your email.'),
        field('New password', { name: 'password', type: 'password', required: true, minlength: 8, autocomplete: 'new-password' }),
      ],
      submitLabel: 'Save password',
      onSubmit: async ({ password }) => {
        await confirmSignIn({ challengeResponse: password });
        await showHome();
      },
    }),
  );
}

// ==================== CUSTOMER ====================

function showCustomer() {
  const list = h('div', { class: 'list' }, h('p', { class: 'muted' }, 'Loading your orders…'));

  const orderForm = form({
    title: 'Place an order',
    fields: [
      field('What are we delivering?', { name: 'description', required: true, maxlength: 200 }),
      field('Delivery address', { name: 'deliveryAddress', required: true, maxlength: 300, autocomplete: 'street-address' }),
    ],
    submitLabel: 'Place order',
    onSubmit: async ({ description, deliveryAddress }, message) => {
      const order = await placeOrder(description, deliveryAddress);
      orderForm.reset();
      message.textContent = `Order placed (${order.orderId.slice(0, 8)}). Riders are being notified.`;
      message.className = 'message ok';
      await refresh();
    },
  });

  async function refresh() {
    try {
      const { orders } = await listMyOrders();
      if (orders.length === 0) return render(list, h('p', { class: 'muted' }, 'No orders yet.'));
      render(
        list,
        ...orders.map((order) =>
          h(
            'article',
            { class: 'item' },
            h('div', {}, h('strong', {}, order.description), h('div', { class: 'muted' }, order.deliveryAddress)),
            h('span', { class: `badge ${order.status.toLowerCase()}` }, order.status === 'DELIVERED' ? 'Delivered' : 'On its way'),
          ),
        ),
      );
    } catch (error) {
      render(list, h('p', { class: 'message error' }, error.message));
    }
  }

  render(
    app,
    orderForm,
    h('section', { class: 'card' }, h('div', { class: 'row' }, h('h2', {}, 'My orders'), h('button', { class: 'link', onClick: refresh }, 'Refresh')), list),
  );
  refresh();
}

// ==================== RIDER ====================

function showRider() {
  const list = h('div', { class: 'list' }, h('p', { class: 'muted' }, 'Loading deliveries…'));

  async function refresh() {
    try {
      const { deliveries } = await listOpenDeliveries();
      if (deliveries.length === 0) return render(list, h('p', { class: 'muted' }, 'Nothing waiting. You will get an email when a new order comes in.'));
      render(list, ...deliveries.map(deliveryCard));
    } catch (error) {
      render(list, h('p', { class: 'message error' }, error.message));
    }
  }

  function deliveryCard(delivery) {
    const message = h('p', { class: 'message', role: 'status' });
    const input = h('input', { type: 'file', accept: 'image/jpeg', capture: 'environment' });
    const button = h('button', {
      onClick: async () => {
        const file = input.files[0];
        message.className = 'message';
        if (!file) return (message.textContent = 'Choose or take a photo first.');
        if (file.type !== 'image/jpeg') return (message.textContent = 'The photo must be a JPEG.');
        if (file.size > MAX_PHOTO_BYTES) return (message.textContent = 'The photo must be under 10 MB.');
        button.disabled = true;
        message.textContent = 'Uploading…';
        try {
          await uploadDeliveryPhoto(delivery.orderId, file);
          message.textContent = 'Delivered. The customer will be emailed.';
          message.className = 'message ok';
          setTimeout(refresh, 3000);
        } catch (error) {
          message.textContent = error.message;
          message.className = 'message error';
          button.disabled = false;
        }
      },
    }, 'Upload photo and complete');

    return h(
      'article',
      { class: 'item column' },
      h('div', {}, h('strong', {}, delivery.description), h('div', { class: 'muted' }, delivery.deliveryAddress)),
      h('div', { class: 'row' }, input, button),
      message,
    );
  }

  render(
    app,
    h('section', { class: 'card' }, h('div', { class: 'row' }, h('h2', {}, 'Deliveries waiting for a photo'), h('button', { class: 'link', onClick: refresh }, 'Refresh')), list),
  );
  refresh();
}

start();
