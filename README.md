# onward-delivery-app

Onward Logistics order-to-doorstep app: serverless and event driven, defined in one AWS SAM template.

Customers sign up and place orders. Every rider is emailed. A rider completes a delivery by
uploading a photo straight to private S3. The customer is emailed once when it is delivered.
Each part keeps its own data and hears about the others only through events, so one part
failing never stops the rest, and missed work is finished after recovery without duplicates.

Design decisions and the reasons for them are in [docs/DECISIONS.md](docs/DECISIONS.md).

**Discovery report:** [docs/DISCOVERY.md](docs/DISCOVERY.md) (also as a Word file from the template:
[docs/Discovery_Report_Week6_Effie_Njoki.docx](docs/Discovery_Report_Week6_Effie_Njoki.docx)). It compares
a server-based and a serverless event driven approach, lists every component with the options rejected,
traces a message from order to customer email including failures, and maps each stakeholder requirement
to the design.

**Architecture diagrams:** 14 draw.io diagrams, one per flow, linked to each other, each with an
"Open in draw.io" link: [docs/architecture/](docs/architecture/README.md). Start with
[00 Overview](https://app.diagrams.net/?lightbox=1&edit=_blank#Uhttps%3A%2F%2Fraw.githubusercontent.com%2Feffienjoki%2Fonward-delivery-app%2Fmain%2Fdocs%2Farchitecture%2F00-overview.drawio).

**Evidence:** screenshots of the deployed app working end to end (customer sign-up and orders, seeded
rider, photo upload, order delivered, customer emailed once after a DLQ redrive), each with what it
proves, are in [evidence/](evidence/README.md).

## Live environment (test)

| What | Where |
|---|---|
| **Website** | **https://main.d1kbvlteddknuz.amplifyapp.com** |
| API | https://ssqa8g8uo4.execute-api.eu-west-1.amazonaws.com |
| Region | Europe (Ireland) `eu-west-1` |
| App stack | CloudFormation `onward-test-delivery` (its **Outputs** tab lists every address above) |
| Pipeline | CodePipeline `onward-test-pipeline` (stack `onward-test-pipeline`) |
| Logs | CloudWatch log groups `/aws/lambda/onward-test-*`, one per function, JSON, kept 14 days |
| Alarms | CloudWatch alarms `onward-test-*-dlq-not-empty`, emailed through SNS `onward-test-ops-alerts` |
| Event bus | EventBridge `onward-test-events`, archive `onward-test-events-archive` |
| Photos | private S3 bucket `onward-test-delivery-photos-438465164038` |

Every resource is named `onward-test-<purpose>` and tagged `Project=onward`, `Owner=Effie Njoki`,
`Environment=test`. Prod (Frankfurt) is deployable from the same template and is not running.

## Project layout

| Path | Role |
|---|---|
| `template.yaml` | The app: every table, function, queue, topic and the Amplify app, for every environment |
| `samconfig.toml` | Everything that differs between test (Ireland) and prod (Frankfurt) |
| `backend/` | Java 21 Lambda functions (one Maven project, one package per part) |
| `frontend/` | The website (Vite + Amplify Auth), hosted on Amplify |
| `pipeline/pipeline.yaml` | The delivery pipeline: S3 source -> CloudFormation deploy (no build stage) |
| `pipeline/make_template_config.py` | Turns one environment's samconfig.toml settings into the pipeline's parameter file |
| `.github/workflows/pr-checks.yml` | Checks every pull request: templates, settings, backend tests, website build |
| `.github/workflows/deploy-test.yml` | Backend: test, build, package, upload `source.zip` to S3, which starts the pipeline |
| `.github/workflows/deploy-frontend-test.yml` | Website: build with the stack's settings and upload to Amplify |

## How an order moves

```
1 ORDERS           customer -> API -> PlaceOrder -> orders table
                   orders stream -> pipe -> event bus: OrderPlaced
2 RIDER ALERTS     OrderPlaced -> queue -> RiderAlert -> SNS -> every rider's inbox
3 DELIVERIES       OrderPlaced -> queue -> RecordDelivery -> deliveries table (AWAITING_PHOTO)
                   rider -> API -> CreatePhotoUploadUrl -> presigned URL
                   rider's browser -> PUT photo -> private S3 bucket
                   S3 -> queue -> CompleteDelivery -> deliveries table (DELIVERED)
                   deliveries stream -> pipe -> event bus: OrderDelivered
4 CUSTOMER ALERTS  OrderDelivered -> queue -> CustomerAlert -> SES -> customer's inbox
5 ORDERS           OrderDelivered -> queue -> MarkOrderDelivered -> orders table (DELIVERED)
```

Every queue has a dead-letter queue (DLQ) with an alarm; every consumer is idempotent.

## How a change reaches AWS

```
backend:  git push -> GitHub Actions (test + build + package) -> S3 source bucket -> EventBridge -> CodePipeline -> CloudFormation
frontend: git push -> GitHub Actions (build with stack outputs) -> Amplify
```

## One-time setup per environment

Run in PowerShell from the repo folder, signed in with `aws login`. Shown for **test**; for prod use `prod` and `eu-central-1`.

**1. Bootstrap** (SAM's pipeline tool): artifacts bucket, GitHub OIDC role, CloudFormation role, GitHub OIDC provider.

```powershell
sam pipeline bootstrap --stage test --region eu-west-1 --permissions-provider oidc --cicd-provider github-actions --oidc-provider github-actions --oidc-provider-url https://token.actions.githubusercontent.com --oidc-client-id sts.amazonaws.com --github-org effienjoki --github-repo onward-delivery-app --deployment-branch main --no-create-image-repository --no-interactive --no-confirm-changeset
```

**1b. Match GitHub's sign-in name.** GitHub now identifies this repo by its owner and repo IDs (`repo:effienjoki@330395797/onward-delivery-app@1490496343:ref:refs/heads/main`), but the bootstrap role expects the old name without IDs. Replace the role's trust policy (`<PipelineExecutionRole name>` from step 2):

```powershell
aws iam update-assume-role-policy --role-name <PipelineExecutionRole name> --policy-document file://pipeline/github-trust-policy.json
```

**2. Read the bootstrap outputs** (bucket and the two role ARNs):

```powershell
aws cloudformation describe-stacks --stack-name aws-sam-cli-managed-test-pipeline-resources --region eu-west-1 --query "Stacks[0].Outputs" --output table
```

**3. Deploy the pipeline stack**, pasting the two role ARNs from step 2. Run it again whenever `pipeline/pipeline.yaml` changes:

```powershell
aws cloudformation deploy --template-file pipeline/pipeline.yaml --stack-name onward-test-pipeline --region eu-west-1 --capabilities CAPABILITY_NAMED_IAM --parameter-overrides Env=test GitHubRoleArn=<PipelineExecutionRole> CloudFormationRoleArn=<CloudFormationExecutionRole> --tags Project=onward "Owner=Effie Njoki" Environment=test
```

**4. Add GitHub repository variables** (Settings -> Secrets and variables -> Actions -> Variables). These are names and ARNs, not secrets:

| Variable | Value |
|---|---|
| `TEST_PIPELINE_ROLE_ARN` | `PipelineExecutionRole` from step 2 |
| `TEST_ARTIFACTS_BUCKET` | `ArtifactsBucket` from step 2 (the bucket name, not the ARN) |
| `TEST_SOURCE_BUCKET` | `SourceBucketName` output of `onward-test-pipeline` |

After that, every push to `main` deploys to test.

## After the first full deploy

AWS sends confirmation emails that a person must click once:

| Email | To | Why |
|---|---|---|
| "AWS Notification - Subscription Confirmation" (x2) | each rider | lets SNS email them new orders |
| "AWS Notification - Subscription Confirmation" | `OpsAlertEmail` | lets alarms email when work lands in a DLQ |
| "Amazon Web Services - Email Address Verification Request" | `SenderEmail` | lets SES send from this address |
| "Your temporary password" | each rider | first sign-in; the site then asks for a new password |

Then run **Deploy frontend to test** once from the GitHub Actions tab. The site address is the
stack's `FrontendUrl` output.

While SES is in its sandbox (test), a new customer also gets an AWS verification email at sign-up
and must click it before the "delivered" email can reach them.

## Demo

1. Open `FrontendUrl`, create a customer account, confirm the code, click the SES verification email.
2. Place an order. Both rider inboxes get "new order ready for delivery".
3. Sign in as a rider, open the delivery, upload a JPEG. The delivery disappears from the list.
4. The customer gets "Your Onward order has been delivered" once, and the order shows **Delivered**.

## When something fails

- **A part is down** (for example SES): its queue holds the work for 7 days; the other parts carry on.
  Once it recovers, the queue drains by itself.
- **Work landed in a DLQ** (an alarm emails `OpsAlertEmail`): fix the cause, then in the SQS console
  open the `...-dlq` queue and choose **Start DLQ redrive** to send it back. Consumers are idempotent,
  so redriving never sends a second email.
- **An event never reached a queue** (`onward-test-events-dlq`): replay it from the event bus archive
  `onward-test-events-archive` (EventBridge console -> Archives -> Start replay).

## Prod

Prod (Frankfurt) uses the same template with the `prod` values in `samconfig.toml`. It is not deployed;
to deploy it from the laptop:

```powershell
sam build --config-env prod
```

```powershell
sam deploy --config-env prod
```

Before go-live, request SES production access in eu-central-1 (prod sets `VerifyCustomerEmailsInSes=false`).
