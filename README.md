# onward-delivery-app

Onward Logistics order-to-doorstep app: serverless and event driven, defined in one AWS SAM template.

## ==================== PROJECT LAYOUT ====================

| Path | Role |
|---|---|
| `template.yaml` | The app: every table, function, queue and topic, for every environment |
| `samconfig.toml` | Everything that differs between test (Ireland) and prod (Frankfurt) |
| `pipeline/pipeline.yaml` | The delivery pipeline: S3 source -> CloudFormation deploy (no build stage) |
| `pipeline/make_template_config.py` | Turns one environment's samconfig.toml settings into the pipeline's parameter file |
| `.github/workflows/pr-checks.yml` | Checks every pull request (templates and settings) |
| `.github/workflows/deploy-test.yml` | On push to main: build, package, upload `source.zip` to S3, which starts the pipeline |

## ==================== HOW A CHANGE REACHES AWS ====================

```
git push -> GitHub Actions (build + package) -> S3 source bucket -> EventBridge -> CodePipeline -> CloudFormation -> stack onward-test-delivery
```

## ==================== ONE-TIME SETUP PER ENVIRONMENT ====================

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

**3. Deploy the pipeline stack**, pasting the two role ARNs from step 2:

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
