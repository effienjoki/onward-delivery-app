# Discovery Report: From Order to Doorstep Without Dropping a Parcel

| | |
|---|---|
| Lab | From Order to Doorstep Without Dropping a Parcel (Week 6, Serverless and Event Driven Applications on AWS) |
| Name | Effie Njoki |
| Date | 18 December 2026 |
| Client | Onward Logistics (see the Client Profile) |

## 1. What you found

### The client's need

Onward Logistics needs customers to order and riders to deliver through one app, where a fault in any one step never stops the others, every order reaches the riders, every customer hears about their delivery exactly once, private photos stay private, and the company pays nothing when nobody is using it.

### Solutions that exist

| Solution | How it works | Trade off for this client |
|---|---|---|
| Traditional server-based application | One application on servers (or containers) behind a load balancer, with one database. Placing an order saves it and then calls the email and alert code in the same request. | Strength: one codebase that most teams know how to build. Weakness: the parts are tied together, so a slow email service makes ordering slow or fail (the exact fault Onward had on a sales day), and the servers are paid for all night when nobody orders. |
| Serverless, parts calling each other directly | The same steps as functions, but the order function calls the alert and email functions itself. | Strength: no servers to run and nothing billed when idle. Weakness: the parts are still chained; if the alert function is down the order function must fail or drop the alert, and nothing remembers the missed work. |
| Serverless and event driven (chosen) | Each part saves its own data and announces what happened as an event. Other parts receive the event through their own queue and react in their own time. | Strength: a broken part only builds up a queue; the others carry on, and the queue is worked through when it recovers. Pay per use. Weakness: more pieces to wire and monitor, and every consumer must cope with receiving the same message twice. |

### Two approaches compared

| | Traditional server-based | Serverless event driven |
|---|---|---|
| Failure behaviour | Parts share servers and calls. If sending email fails or hangs, the order request fails or hangs with it. Work that failed is lost unless someone built retries. | Parts only share events. A failing part's messages wait in its queue for up to 7 days, are retried, and after 5 failures are set aside in a dead-letter queue with an alarm. Other parts are not affected. |
| Cost when idle | Servers, load balancer and database run 24 hours a day, so the bill is the same at 3 a.m. as at peak. | No compute runs and nothing is billed for compute. Only storage remains (tables, photos, 14 days of logs), which is cents. |
| Cost under load | Must be sized for the peak, so most of the paid capacity sits unused most of the time. | Grows with use: billed per request, per message and per millisecond of code. |
| Scaling | Add servers or configure auto scaling; a surge faster than scaling can react takes the site down. | Each service scales on its own per request. Queues absorb a burst so slower parts catch up without dropping work. |
| Work of running it | Patch operating systems, size servers, manage database failover, renew certificates. | AWS runs the servers. The team maintains code, the template and alarms. |

### What happens with no solution

If Onward keeps a system where parts depend on each other, three business risks stay open.

**Lost sales on the busiest days.** Onward already lost orders when an email fault blocked ordering on a sales day. Systems sized in advance fail the same way under a surge: on Prime Day 2018, Amazon did not have enough servers for the traffic, had to switch to a scaled-down front page and turn off international traffic, and the downtime was estimated to cost $72 million to $99 million in lost sales.

**One fault stopping everything.** When parts are tied together, a small fault spreads. In June 2021 one Fastly customer made a valid settings change that triggered a hidden bug; 85% of Fastly's network returned errors and sites such as Amazon, eBay, PayPal and the Guardian went down. Two months later, Fastly's CEO said some customers had still not moved their traffic back.

**Customers losing trust in notifications.** The Head of Operations warned that a customer who gets the same confirmation three times stops trusting the company. Canada Post had exactly this: a technical issue sent customers up to 50 emails about one delivery, long after it was complete, and the company had to switch notifications off and apologise. Sending none is as bad: a rider who is never told about an order means a parcel that never moves.

### Sources

- CNBC, Amazon internal documents show what caused the Prime Day crash: https://www.cnbc.com/2018/07/19/amazon-internal-documents-what-caused-prime-day-crash-company-scramble.html
- Fortune, Amazon's Prime Day crash: https://fortune.com/2018/07/20/amazon-crash-prime-day/
- NPR, Fastly outage was caused by one customer changing a setting: https://www.npr.org/2021/06/09/1004684932/fastly-tuesday-internet-outage-down-was-caused-by-one-customer-changing-setting
- The Register, Fastly CEO on customers not returning after the outage: https://www.theregister.com/2021/08/05/fastly_ceo_outage/
- Daily Hive, Canada Post delivery notifications technical issue: https://dailyhive.com/canada/canada-post-delivery-notifications-technical-issue
- AWS Prescriptive Guidance, Transactional outbox pattern: https://docs.aws.amazon.com/prescriptive-guidance/latest/cloud-design-patterns/transactional-outbox.html
- Chris Richardson, Pattern: Transaction log tailing: https://microservices.io/patterns/data/transaction-log-tailing.html
- AWS, Using dead-letter queues in Amazon SQS: https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/sqs-dead-letter-queues.html
- AWS, Handling errors for an SQS event source in Lambda (partial batch responses): https://docs.aws.amazon.com/lambda/latest/dg/services-sqs-errorhandling.html
- AWS, Uploading objects with presigned URLs: https://docs.aws.amazon.com/AmazonS3/latest/userguide/PresignedUrlUploadObject.html
- AWS, Amazon EventBridge Pipes: https://docs.aws.amazon.com/eventbridge/latest/userguide/eb-pipes.html
- AWS Lambda pricing: https://aws.amazon.com/lambda/pricing/

## 2. The business value of your solution

### Your chosen approach

I chose a serverless, event driven design split into four parts: orders, rider alerts, deliveries and customer alerts. Each part keeps its own table, and no part reads another part's data. When something happens, such as an order being saved or a delivery being completed, it becomes an event on a central event bus, and every part that cares about it receives a copy in its own queue.

This suits Onward better than the alternatives because it meets each leader's demand directly. A broken part only stops its own queue from emptying, so customers can still order when rider alerts are broken, and riders can still deliver when customer emails are broken (CTO). Queued messages are kept for 7 days and retried, and each email is sent only after the part has recorded that it is sending it, so a retried message never sends a second email (Head of Operations). Sign-in and roles are checked by the backend on every request, and photos go from the rider's browser straight to a private bucket (Head of Security). Every service is billed per use, so nothing is billed for compute when nobody is using the app (Finance Lead).

For the stretch objective, I compared three ways of making sure a saved order is always announced. Saving the order and then sending the event from the same function leaves a gap: if the function stops between the two, the order exists but nobody is told. A polling publisher (an outbox table read on a timer) closes the gap but runs, and costs, even when idle. I chose transaction log tailing: the orders table's own change stream (DynamoDB Streams) is read by an EventBridge Pipe, which publishes the event. An order is announced if and only if it was saved, and nothing runs when there are no orders.

Everything is defined in one AWS SAM template in Git. The test environment runs in eu-west-1 (Ireland); production deploys to eu-central-1 (Frankfurt) from the same template with different settings in `samconfig.toml` and no edits.

### Services you will use

| Capability needed | AWS service chosen | Options rejected, and why |
|---|---|---|
| Knowing who a user is and their role | Amazon Cognito user pool (Lite plan), groups `customers` and `riders`. A sign-up trigger puts every self sign-up in `customers`; riders are created by the template and emailed a temporary password. | IAM users: meant for staff using AWS, not app customers. A home-made login: Onward would have to store passwords. Cognito Essentials plan: adds features this app does not use at about three times the price per user. |
| Accepting requests from the web app | Amazon API Gateway HTTP API with a JWT authorizer (refuses any request without a valid token from our user pool), CORS limited to the Amplify site, throttled to 20 requests per second. | REST API: more features than needed at a higher price per request. Lambda function URLs: no built-in token check, so every function would have to check tokens itself. |
| Running code | AWS Lambda, ten small functions in Java 21 on arm64 with SnapStart. Each function checks the caller's group and returns 403 for the wrong role. | EC2 or ECS containers: servers to run and pay for at night, which the brief forbids. arm64 is about 20% cheaper than x86; SnapStart keeps Java cold starts under a second at no extra cost. |
| Holding each part's data | Amazon DynamoDB, on-demand, one table per part (orders, deliveries, and a record table each for rider and customer alerts). Point-in-time recovery on the orders and deliveries tables. | Amazon RDS or Aurora: a database server billed when idle. One shared table: a change or outage in one part would reach every part. |
| Telling other parts what happened | DynamoDB Streams read by EventBridge Pipes (filter: new orders; deliveries changing from awaiting a photo to delivered), into a custom EventBridge event bus with a 14-day archive. Rules copy each event to the right queues. | Publishing from the function: leaves the gap described above. SNS as the bus: no archive to replay missed events and less flexible filtering. Kinesis: billed per hour even when idle. |
| Holding messages until a part can process them | Amazon SQS, one queue per consumer, kept 7 days, retried, moved to a dead-letter queue after 5 failures (kept 14 days). Lambda reads them with partial batch responses so one bad message does not hold back the good ones. | EventBridge calling Lambda directly: retries for a limited time, then the work is dropped or needs a separate DLQ; no backlog to work through after an outage. |
| Emailing every rider | Amazon SNS topic with one email subscription per rider; each rider confirms once. | SES to each rider: the code would need the rider list. SNS sends one message to every subscriber. |
| Emailing one customer | Amazon SES, sending only from Onward's verified sender address. The address is looked up in Cognito when sending, so events carry IDs, never email addresses. | SNS email: cannot send to one chosen person without a subscription per customer. |
| Storing delivery photos | Amazon S3, private bucket (all public access blocked, HTTPS only, encrypted). The rider gets a 5-minute presigned upload link for one JPEG; S3 reports each upload to a queue. Photos kept on stack deletion and moved to Glacier Instant Retrieval after 90 days. | Uploading through Lambda: a 6 MB limit, and Onward would pay compute time to move large files, which the Head of Security ruled out. Public bucket: anyone with the link could view photos. |
| Hosting the web app | AWS Amplify Hosting, deployed by GitHub Actions. Amplify never connects to the repository, so no GitHub token exists. | S3 website plus CloudFront: more pieces to configure. Amplify Git connection: needs a repository token to create and store. |
| Knowing when something is stuck | Amazon CloudWatch: an alarm on every dead-letter queue emails the ops address; logs kept 14 days. | Leaving Lambda's default log groups: logs are kept forever and slowly cost money. |
| Deploying safely | AWS SAM, AWS CodePipeline (change sets) and GitHub Actions signing in with OIDC. | Storing AWS keys in GitHub: long-lived credentials, against the company standard. |

### How it fits together

1. A signed-in customer places an order. The API checks the token, and the order function checks the caller is a customer, then saves the order in the orders table with status PLACED. A save is only accepted if that order ID does not already exist.
2. The table's change stream passes the new order to the order-placed pipe, which publishes an OrderPlaced event on the event bus. A copy is kept in the archive.
3. A rule copies the event into two queues: rider alerts and deliveries intake.
4. The rider alert function records "sending" for this order in its own table, publishes one message to the SNS topic, and every rider receives an email. If the record already says done, it sends nothing.
5. The record delivery function saves a delivery waiting for a photo in the deliveries table. Riders see it in their list, which shows the item, address and order ID, and never the customer's email.
6. The rider asks for an upload link and puts the photo straight into the private bucket. S3 reports the upload to the photo uploads queue, and the complete delivery function marks the delivery DELIVERED, but only if it was still waiting for a photo.
7. That change is passed by the deliveries stream to the order-delivered pipe, which publishes OrderDelivered. A rule copies it into the customer alerts queue and the order status queue.
8. The customer alert function looks up the customer's email in Cognito and sends one email through SES, using the same record-first method as step 4. The mark order delivered function changes the order to DELIVERED, only if it was PLACED, so the customer sees Delivered.

What happens when a step fails:

- **A part is broken.** Its messages stay in its queue and are retried. After 5 failed attempts a message moves to that queue's dead-letter queue and an alarm emails the ops team. The other parts keep working, because they have their own queues. After the fix, an operator moves the messages back to the queue and they are processed.
- **A part is slow.** Messages wait in the queue (90 seconds before a message is retried, 7 days in total), so nothing is lost and nothing upstream is slowed down.
- **A message arrives twice.** Saves only succeed if the item is in the expected state, so a repeat changes nothing. Emails are sent only after a record for that order has been claimed, so a repeat sees "done" and sends nothing.
- **A message can never be processed.** Only that message fails (partial batch response); it ends in the dead-letter queue where it can be read, and the good messages carry on.
- **The event bus cannot deliver.** Pipes retry 10 times and rules retry, then the event goes to an events dead-letter queue with its own alarm, and events can be replayed from the 14-day archive.

### How each stakeholder requirement is met

| Requirement | How the design meets it | Key technical settings |
|---|---|---|
| CTO: a fault in one part never stops the others, and nothing missed is forgotten | Parts share only events. Each consumer has its own queue, so a broken consumer only fills its own queue. | One SQS queue per consumer; 7-day retention; DLQ after 5 receives; 14-day event archive; outbox through DynamoDB Streams and EventBridge Pipes. |
| Head of Operations: every order reaches the riders; every delivery confirmed once | Every order is announced from the table's stream, so none is skipped. Emails use a claim-then-send record per order. | Pipe starts from the oldest record (TRIM_HORIZON), 10 retries; idempotency key `OrderPlaced#<orderId>` and `OrderDelivered#<orderId>`; record locked 60 seconds, kept 30 days. |
| Head of Security: nobody becomes a rider by signing up; roles cannot be swapped; riders see no customer details; photos private and not through our systems | Sign-ups always go to `customers`. Riders exist only in the template. Every request is checked by the API and again by the function. Riders' list carries no personal details. Photos upload straight to a private bucket. | JWT authorizer; group check returning 403; riders' list returns only order ID, item, address, time; S3 public access blocked, HTTPS only; presigned PUT for 5 minutes, JPEG only. |
| Finance Lead: nothing billed for compute when idle; known cost per thousand orders | Every compute and messaging service is billed per use; no servers, NAT gateway or load balancer. | Lambda, HTTP API, SQS, SNS, SES, EventBridge, Pipes, DynamoDB on-demand. Idle cost and cost per 1,000 orders are worked out in the cost report. |

### Who benefits, and how you will know

| Stakeholder | Benefit | How you would know |
|---|---|---|
| Chief Technology Officer | A fault in one part no longer stops the business. | With rider alerts broken, customers still place orders; after the fix the queued alerts go out with nothing lost. |
| Head of Operations | Every order is seen by riders and every customer is told once. | Every order produces one rider email and one delivered email; redriving a dead-letter queue sends no second email. |
| Head of Security | Roles and photos are protected by the backend, not the web page. | A direct API call with a rider's token to a customer route returns 403; a direct request for a photo is refused; the repository contains no credentials. |
| Finance Lead | Pays only for real use. | The monthly bill shows no compute charges for idle days; cost per 1,000 orders matches the cost report. |
| Customers | Can order any time, even when another part is down, and get one clear email when the parcel arrives. | Orders are accepted during a fault in another part; one delivered email per order. |
| Riders | Told about every new order and can prove delivery with a photo from their phone. | Every rider receives the new order email; the delivery shows as delivered after the photo upload. |

### Limits and risks of your design

**Emails in the SES sandbox.** Until Onward gets SES production access, each customer must confirm an AWS verification email before they can receive the delivered email. Production needs production access, and should send from Onward's own domain with DKIM so mail is not filed as spam.

**Riders confirm their email once.** SNS needs each rider to confirm their subscription before they receive alerts.

**Photo size is not enforced by S3.** A presigned upload link cannot cap the file size; the web app refuses files over 10 MB and the link lasts only 5 minutes.

**More moving parts to watch.** An event driven design has many small pieces. Every dead-letter queue has an alarm, but someone must act on the ops email and redrive the messages after a fix.

**The deployment role is broad.** The role CloudFormation uses to build the app can create any resource. Only the pipeline can use it; tightening it is a next step.

**Production is deployable, not deployed.** The brief asks for one environment to be deployed. Production in Frankfurt is ready to deploy from the same template with no edits once SES production access is granted.

## 3. Design decisions

Each decision: what was chosen, why, and what was considered instead.

### Shape of the app

**Four parts, each with its own data, talking only through events.**
Orders (orders table), rider alerts (rider-alerts table), deliveries (deliveries table and photo
bucket), customer alerts (customer-alerts table). No part reads another part's table. The deliveries
part keeps its own copy of what riders need, taken from the OrderPlaced event.
*Why:* the brief requires that one part failing does not stop the others, and that each part owns
its data. *Instead:* one shared table was rejected because a schema change or outage in one part
would reach every part.

**One SAM template.** The brief asks for it. SAM's `AWS::Serverless::*` types keep the functions,
their API routes and their queue triggers short.

### Events and reliability

**Outbox through DynamoDB Streams and EventBridge Pipes (stretch goal).**
PlaceOrder only saves the order. The table's change stream feeds a pipe that publishes OrderPlaced.
*Why:* the order is announced if and only if it was saved; there is no moment where the order is
saved but the announcement is lost (or the other way round). *Instead:* writing to the table and
then calling EventBridge from the function leaves that gap if the function fails between the two.

**A custom event bus with an archive.** `onward-<env>-events` keeps app events apart from AWS's own
events. The archive keeps 14 days of events so missed work can be replayed after an outage.

**Each consumer gets its own SQS queue with a DLQ.** Rules deliver to queues, not straight to
functions. *Why:* if a consumer is down, its messages wait (7 days) instead of being retried for a
short time and dropped; after 5 failed tries a message moves to the DLQ (kept 14 days) and an alarm
fires. Partial batch responses mean only the failed message of a batch is retried.

**Idempotency, two ways.**
State changes use conditional writes: an order becomes DELIVERED only if it was PLACED, a delivery
only if it was AWAITING_PHOTO, a delivery is recorded only if it does not exist. A repeat changes
nothing. Emails cannot be undone, so they use a run-once record (claim -> send -> done) in the
part's own table, keyed by the order ID. *Instead:* AWS Lambda Powertools idempotency does the same;
a small class was written so the behaviour is visible and testable in this repo.

**OrderDelivered fires once.** The deliveries pipe only matches the one change from AWAITING_PHOTO
to DELIVERED, so a second photo upload or a repeated S3 notification creates no second event.

**Event payloads carry IDs, not email addresses.** Customer alerts looks the email up in Cognito
when it sends. Personal data stays in one place.

**Text is limited to letters, numbers and address punctuation.** The pipes place the text into JSON
events and the functions place it into emails; refusing quotes, backslashes and line breaks at the
API means no later step can be broken by it.

### Sign-in and roles

**Cognito user pool, Lite plan.** Email sign-in, email confirmation, groups and a post-confirmation
trigger are all in Lite. Essentials adds passwordless and a hosted login page, which this app does
not use, at about three times the price per active user above the free 10,000.

**Customers sign themselves up; riders are created by the template.** The post-confirmation trigger
puts self sign-ups in `customers`. Riders are `AWS::Cognito::UserPoolUser` resources in `riders`;
Cognito emails them a temporary password, so no password is stored anywhere.

**Roles are enforced twice.** The API's JWT authorizer rejects any request without a valid token
from our user pool and app client (401) before our code runs. Inside the code, every API function
declares the one group it serves, and a shared base class refuses everyone else (403).

**The post-confirmation role names `userpool/*` (this account and Region).** The pool points at the
function, so the function's role pointing back at the pool would be a circular dependency
CloudFormation cannot create.

### Photos

**Presigned PUT to a private bucket.** The rider gets a link valid for 5 minutes that allows one JPEG
at one key. The photo goes from the browser to S3 and never through Lambda (no 6 MB payload limit,
no compute time paid for moving bytes). The key `deliveries/{orderId}/{riderId}.jpg` records which
order and which rider, so completing the delivery needs no extra lookup.

**Separate bucket for photos.** Photos are kept (Retain) as proof of delivery even if the stack is
deleted; pipeline buckets are build scratch space and expire after 30 days. Photos move to Glacier
Instant Retrieval after 90 days: same instant access, lower storage price.

### Compute

**Java 21 managed runtime (Amazon Corretto) on arm64, with SnapStart.**
Java was assigned. arm64 (Graviton) is about 20% cheaper per millisecond. SnapStart restores a
snapshot of the started JVM, so cold starts are well under a second, at no extra cost for Java.
*Instead:* a GraalVM native image starts even faster but needs a custom runtime and a much more
complex build; not worth it at this traffic.

**One Maven project, one package per part.** SAM builds it once for all ten functions. The AWS SDK's
Apache and Netty HTTP clients are excluded in favour of the small URL-connection client.

**Log groups created by the template, 14-day retention, JSON logs.** Lambda's default log groups
keep logs forever, which slowly costs money.

### Cost (nothing billed when idle)

Every compute and messaging service bills per use: Lambda, HTTP API, SQS, SNS, SES, EventBridge,
Pipes, DynamoDB on-demand, Cognito (free up to 10,000 active users). There is no VPC, NAT gateway,
load balancer or database server. What remains when idle is storage, which is cents: table data and
backups (PITR on the two business tables only), photos, logs for 14 days, the event archive, and the
Amplify site. The six DLQ alarms fit inside CloudWatch's 10 free alarms. The HTTP API is throttled
(20 requests/s, bursts of 50) so a runaway client cannot run up the bill.

### Environments and delivery

**Test in Ireland (deployed), prod in Frankfurt (deployable).** Same template; only `samconfig.toml`
values differ. Differences are parameters (deletion protection, rider emails, SES sandbox), not
`Conditions`, so the template reads the same for both.

**Pipeline: GitHub Actions builds, S3 is the source, CodePipeline deploys with change sets.** No build
stage in CodePipeline. GitHub signs in to AWS with OIDC, so no AWS keys are stored in GitHub.

**Amplify app with manual deploys.** GitHub Actions uploads the built site. Amplify never connects to
the repository, so there is no GitHub token to create, store or leak. The website reads its settings
from `config.json`, written from the stack outputs at deploy time.

**CORS allows only the Amplify site** on both the API and the photo bucket.

### Settings found in testing

**The customer-alert function may send email only from the configured sender.** Its `ses:SendEmail`
permission has a `ses:FromAddress` condition and covers only identities in its own account and Region.

**Every function sets `AutoPublishAliasAllProperties: true`.** Without it SAM publishes a new version
only when the code changes. Testing found that a settings-only change (a new sender address) reached
`$LATEST` while the `live` alias that events call kept running the old version.

**IAM roles are named by CloudFormation** (they start with the stack name `onward-<env>-delivery`),
which avoids needing the CAPABILITY_NAMED_IAM permission for the app stack.
