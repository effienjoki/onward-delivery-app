// Calls our HTTP API. Every call carries the user's Cognito ID token; the
// API checks it before any of our code runs, and the backend checks the
// user's group (customer or rider) before doing anything.

import { fetchAuthSession } from 'aws-amplify/auth';

let apiUrl = '';

export function setApiUrl(url) {
  apiUrl = url.replace(/\/$/, '');
}

async function call(method, path, body) {
  const { tokens } = await fetchAuthSession();
  if (!tokens?.idToken) throw new Error('Please sign in again.');

  const response = await fetch(apiUrl + path, {
    method,
    headers: {
      Authorization: `Bearer ${tokens.idToken.toString()}`,
      ...(body ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.message || `Request failed (${response.status})`);
  return data;
}

// ==================== CUSTOMERS ====================

export const placeOrder = (description, deliveryAddress) =>
  call('POST', '/orders', { description, deliveryAddress });

export const listMyOrders = () => call('GET', '/orders');

// ==================== RIDERS ====================

export const listOpenDeliveries = () => call('GET', '/deliveries');

/**
 * Gets a 5-minute upload link from the backend, then sends the photo straight
 * to the private S3 bucket. The photo never passes through our backend.
 */
export async function uploadDeliveryPhoto(orderId, file) {
  const { uploadUrl, contentType } = await call('POST', `/deliveries/${encodeURIComponent(orderId)}/photo-upload`);
  const response = await fetch(uploadUrl, {
    method: 'PUT',
    headers: { 'Content-Type': contentType },
    body: file,
  });
  if (!response.ok) throw new Error(`Photo upload failed (${response.status})`);
}
