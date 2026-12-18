# Design decisions

Each decision: what was chosen, why, and what was considered instead.

## ==================== SHAPE OF THE APP ====================

**Four parts, each with its own data, talking only through events.**
Orders (orders table), rider alerts (rider-alerts table), deliveries (deliveries table and photo
bucket), customer alerts (customer-alerts table). No part reads another part's table. The deliveries
part keeps its own copy of what riders need, taken from the OrderPlaced event.
*Why:* the brief requires that one part failing does not stop the others, and that each part owns
its data. *Instead:* one shared table was rejected because a schema change or outage in one part
would reach every part.

**One SAM template.** The brief asks for it. SAM's `AWS::Serverless::*` types keep the functions,
their API routes and their queue triggers short.

## ==================== EVENTS AND RELIABILITY ====================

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

## ==================== SIGN-IN AND ROLES ====================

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

## ==================== PHOTOS ====================

**Presigned PUT to a private bucket.** The rider gets a link valid for 5 minutes that allows one JPEG
at one key. The photo goes from the browser to S3 and never through Lambda (no 6 MB payload limit,
no compute time paid for moving bytes). The key `deliveries/{orderId}/{riderId}.jpg` records which
order and which rider, so completing the delivery needs no extra lookup.

**Separate bucket for photos.** Photos are kept (Retain) as proof of delivery even if the stack is
deleted; pipeline buckets are build scratch space and expire after 30 days. Photos move to Glacier
Instant Retrieval after 90 days: same instant access, lower storage price.

## ==================== COMPUTE ====================

**Java 21 managed runtime (Amazon Corretto) on arm64, with SnapStart.**
Java was assigned. arm64 (Graviton) is about 20% cheaper per millisecond. SnapStart restores a
snapshot of the started JVM, so cold starts are well under a second, at no extra cost for Java.
*Instead:* a GraalVM native image starts even faster but needs a custom runtime and a much more
complex build; not worth it at this traffic.

**One Maven project, one package per part.** SAM builds it once for all ten functions. The AWS SDK's
Apache and Netty HTTP clients are excluded in favour of the small URL-connection client.

**Log groups created by the template, 14-day retention, JSON logs.** Lambda's default log groups
keep logs forever, which slowly costs money.

## ==================== COST (nothing billed when idle) ====================

Every compute and messaging service bills per use: Lambda, HTTP API, SQS, SNS, SES, EventBridge,
Pipes, DynamoDB on-demand, Cognito (free up to 10,000 active users). There is no VPC, NAT gateway,
load balancer or database server. What remains when idle is storage, which is cents: table data and
backups (PITR on the two business tables only), photos, logs for 14 days, the event archive, and the
Amplify site. The six DLQ alarms fit inside CloudWatch's 10 free alarms. The HTTP API is throttled
(20 requests/s, bursts of 50) so a runaway client cannot run up the bill.

## ==================== ENVIRONMENTS AND DELIVERY ====================

**Test in Ireland (deployed), prod in Frankfurt (deployable).** Same template; only `samconfig.toml`
values differ. Differences are parameters (deletion protection, rider emails, SES sandbox), not
`Conditions`, so the template reads the same for both.

**Pipeline: GitHub Actions builds, S3 is the source, CodePipeline deploys with change sets.** No build
stage in CodePipeline. GitHub signs in to AWS with OIDC, so no AWS keys are stored in GitHub.

**Amplify app with manual deploys.** GitHub Actions uploads the built site. Amplify never connects to
the repository, so there is no GitHub token to create, store or leak. The website reads its settings
from `config.json`, written from the stack outputs at deploy time.

**CORS allows only the Amplify site** on both the API and the photo bucket.

## ==================== KNOWN LIMITS ====================

- SES starts in sandbox: test customers must click an AWS verification email before the "delivered"
  email can reach them. Prod needs SES production access before go-live.
- The customer-alert function may call `ses:SendEmail` only with the configured sender as the From
  address (`ses:FromAddress` condition), on identities in its own account and Region.
- Every function sets `AutoPublishAliasAllProperties: true`. Without it SAM publishes a new version
  only when the code changes, so a settings-only change (found in testing: a new sender address)
  reached `$LATEST` while the `live` alias that events call kept running the old version.
- The test sender is a personal Gmail address, so Gmail files the "delivered" email as spam (gmail.com's
  DMARC policy does not authorise SES to send for it). Prod should send from Onward's own domain,
  verified in SES with DKIM.
- SNS email subscriptions must be confirmed by each rider once.
- A presigned PUT cannot cap file size; the site refuses files over 10 MB and the link lasts 5 minutes.
- The CloudFormation role from `sam pipeline bootstrap` is broad (it can create anything). It is only
  usable by CloudFormation through the pipeline; tightening it is a possible next step.
- IAM roles are named by CloudFormation (they start with the stack name `onward-<env>-delivery`),
  which avoids needing the CAPABILITY_NAMED_IAM permission for the app stack.
