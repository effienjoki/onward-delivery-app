# Evidence: the deployed app working end to end

Screenshots taken on 18 December 2026 against the live test environment
(**https://main.d1kbvlteddknuz.amplifyapp.com**, stack `onward-test-delivery`, eu-west-1).
Each one shows a requirement from the brief working in the deployed app, and what made it happen.

## ==================== 1. A customer signs up and places orders ====================

![Customer places orders](01-customer-places-orders.png)

- The customer created their own account and confirmed their email (Cognito self sign-up).
- The header shows the role **customers**: the post-confirmation trigger put them in that group.
- "Order placed" comes from `POST /orders`. The API checked the sign-in token, and the backend
  checked the caller is a customer before saving the order in `onward-test-orders`.
- "My orders" comes from `GET /orders`, which reads only this customer's orders (index `byCustomer`).
- Saving the order is all PlaceOrder does. The orders table's stream and the OrderPlaced pipe then
  announced it on the event bus (outbox), which emailed every rider and created the delivery.

## ==================== 2. Riders are seeded, not signed up ====================

![Rider temporary password email](02-rider-temporary-password-email.png)

- The rider account was created by the template (`AWS::Cognito::UserPoolUser`); riders cannot sign up.
- Cognito emailed a one-time temporary password, so no password is stored in the repo.
  (It is blacked out here; it stopped working at first sign-in.)

![Rider chooses own password](03-rider-chooses-own-password.png)

- On first sign-in the site asks the rider to replace the temporary password with their own.

## ==================== 3. The rider sees the delivery and uploads the photo ====================

![Rider sees open delivery](04-rider-sees-open-delivery.png)

- The header shows the role **riders**; the rider gets the rider screen, not the customer one.
- "Deliveries waiting for a photo" comes from `GET /deliveries`, served by the deliveries part's own
  table. That part learned about the order only from the OrderPlaced event.

![Rider uploads photo](05-rider-uploads-photo.png)

- The site asked the backend for a 5-minute presigned upload link, then sent the photo **straight to the
  private S3 bucket** `onward-test-delivery-photos-438465164038`. The photo never passed through backend code.
- S3 reported the upload to a queue, and CompleteDelivery marked the delivery DELIVERED.

## ==================== 4. The customer sees the order delivered ====================

![Customer sees delivered](06-customer-sees-delivered.png)

- The deliveries table's change to DELIVERED was published as an OrderDelivered event, and the orders
  part marked the customer's orders **Delivered**. The orders part never read the deliveries table:
  it learned about the delivery only through the event.

## ==================== 5. The customer is emailed once per delivery, after a failure ====================

![Customer delivered emails](07-customer-delivered-emails.png)

![Customer delivered email content](08-customer-delivered-email-content.png)

- The OrderDelivered event also reached the customer-alerts queue. That function looked the customer's
  email up in Cognito by their user ID and sent one email through SES. There was exactly one email per
  order (Desktop, Phones, laptop), with the order ID, item and delivery time.
- **This is also a real failure-and-recovery run.** At first SES refused these emails, because the sender
  address was unverified, and later because the function was still running an old version with the old
  sender. Each email was retried 5 times, then parked in the dead-letter queue
  `onward-test-customer-alerts-dlq`. Nothing was lost and no other part was affected: orders, rider
  alerts and deliveries carried on. After the fix, one redrive
  (`aws sqs start-message-move-task --source-arn <dlq arn>`) sent the missed emails. The idempotency
  table (`onward-test-customer-alerts`) records each order once, so each email went out only once.
- Gmail filed them under Spam: the From address is a gmail.com address sent through SES, which gmail.com's
  DMARC policy does not authorise. In production, sending from Onward's own domain, verified in SES
  with DKIM, fixes this.

## ==================== ALSO CONFIRMED ====================

- Both rider inboxes received "Onward: new order ready for delivery" for each order (SNS topic
  `onward-test-rider-alerts`), proving that every rider is emailed when an order is placed.
