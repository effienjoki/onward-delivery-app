# Architecture diagrams

Drawn in [draw.io](https://app.diagrams.net). There is one diagram per flow, so none of them is crowded. Each diagram draws everything that flow touches: every Lambda with its IAM role and log group, every queue with its dead-letter queue, alarm and redrive, and the permissions between them. Shared resources are drawn again in each diagram that uses them, so nothing is left implied.

## How the diagrams connect

- Every diagram has the same row of 14 boxes at the top. Click a box to open that diagram; the current one is dark.
- Yellow page shapes mark where a flow comes from or continues (for example "continues in 03 OrderPlaced event"). Click one to open that diagram. The order of the flow is 01 → 02 → 03 → 04 and 05 → 06 → 07 → 08 and 09, with 10 for event failures, and 11, 12 and 13 for deployment and environments.
- The overview (00) links each part to its own diagram.

Key: solid dark arrow = request or data flow. Dashed grey = permission (IAM role or resource policy) or logging. Red = failure path (retries used up → dead-letter queue → alarm → ops email). Dashed yellow = continues in another diagram.

## The diagrams

**00 Overview**: All parts and the events between them. Start here.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F00-overview.drawio) · [source file](00-overview.drawio)

**01 Sign-up / sign-in**: Customer self sign-up (PostConfirmation trigger adds them to `customers`), seeded riders and their first sign-in.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F01-sign-up-and-sign-in.drawio) · [source file](01-sign-up-and-sign-in.drawio)

**02 Place / list orders**: Customer places and lists orders through the HTTP API; group check in the Lambda; conditional write.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F02-place-and-list-orders.drawio) · [source file](02-place-and-list-orders.drawio)

**03 OrderPlaced event**: The orders table's stream becomes an `OrderPlaced` event (EventBridge Pipe, the outbox) and the rule fans it out to two queues.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F03-order-placed-event.drawio) · [source file](03-order-placed-event.drawio)

**04 Rider alerts**: Every rider is emailed once per order (idempotency table, SNS topic, two email subscriptions), with the queue's DLQ, alarm and redrive.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F04-rider-alerts.drawio) · [source file](04-rider-alerts.drawio)

**05 Deliveries**: Each order is recorded as a delivery waiting for a photo; riders list open deliveries.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F05-record-and-list-deliveries.drawio) · [source file](05-record-and-list-deliveries.drawio)

**06 Photo upload**: Rider gets a 5-minute upload link and puts the photo straight into private S3; S3 reports it through a queue and the delivery is completed once.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F06-photo-upload-and-completion.drawio) · [source file](06-photo-upload-and-completion.drawio)

**07 OrderDelivered event**: The change to DELIVERED becomes an `OrderDelivered` event and fans out to two queues.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F07-order-delivered-event.drawio) · [source file](07-order-delivered-event.drawio)

**08 Customer email**: The customer is emailed once through SES (address looked up in Cognito, idempotency table).  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F08-customer-delivered-email.drawio) · [source file](08-customer-delivered-email.drawio)

**09 Order status**: The orders part marks the order Delivered from the event, never reading the deliveries table.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F09-order-marked-delivered.drawio) · [source file](09-order-marked-delivered.drawio)

**10 Event failure / replay**: What happens when a pipe or rule cannot deliver an event: events DLQ, alarm, and replay from the archive.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F10-event-failure-and-replay.drawio) · [source file](10-event-failure-and-replay.drawio)

**11 Backend deploy**: Backend deployment: GitHub Actions (OIDC, no keys) builds and uploads `source.zip`; CodePipeline creates and executes the change set.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F11-backend-deployment-pipeline.drawio) · [source file](11-backend-deployment-pipeline.drawio)

**12 Website deploy**: Website deployment: GitHub Actions builds the site and uploads it to Amplify, no repository token.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F12-frontend-deployment.drawio) · [source file](12-frontend-deployment.drawio)

**13 Environments**: Test (eu-west-1, deployed) and prod (eu-central-1, deployable) from one template.  
[Open in draw.io](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F13-environments.drawio) · [source file](13-environments.drawio)

The links open each file from this repository in the draw.io viewer. To edit a diagram, use the pencil icon in the viewer, or open the `.drawio` file at app.diagrams.net (File → Open from → Device).

Names are shown for the test environment (`onward-test-*`, account 438465164038, eu-west-1). Prod uses the same resources named `onward-prod-*` in eu-central-1 (diagram 13).
