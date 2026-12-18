# API Production Deploy Setup

This guide defines the first production deployment path for the Sanctuary Java API.

## Deployment Model

- source: `apps/api`
- build: Maven + Docker
- image registry: `ECR`
- runtime: `Amazon ECS Express Mode`
- database: production `RDS PostgreSQL`

## Workflow

- `.github/workflows/api-prod-deploy.yml`

Current trigger:

- PRs into `dev`, `uat`, `prod`, and `main` run API tests
- pushes to `main` deploy production
- manual `workflow_dispatch` is available for controlled operations

Production deploys should run from `main` after the normal branch promotion flow.

## What The Workflow Does

1. check out the repo
2. set up Java 21
3. run `mvn -q test`
4. assume the AWS deploy role through GitHub OIDC
5. log in to ECR
6. build the API Docker image
7. push the image to ECR
8. deploy or update the API service through ECS Express Mode

## Required GitHub `prod` Environment Variables

- `AWS_REGION`
- `AWS_ACCOUNT_ID`
- `API_PROD_ECR_REPOSITORY`
- `API_PROD_ECS_SERVICE_NAME`
- `API_PROD_ECS_CLUSTER`

## Required GitHub `prod` Environment Secret

- `AWS_DEPLOY_ROLE_ARN`

The same deploy role can be reused if it is granted:

- ECR push permissions
- ECS deployment permissions

If you prefer tighter separation, create a second API-specific deploy role later.

## Required AWS Resources

### ECR

Create an ECR repository for the API image, for example:

- `sanctuary-api-prod`

### ECS Express Mode

Create an ECS Express Mode service that uses:

- the ECR image repository above
- container port `8080`

You will also need these IAM roles available in AWS:

- execution role:
  - typically `ecsTaskExecutionRole`
- infrastructure role:
  - typically `ecsInfrastructureRoleForExpressServices`
- task role:
  - for the first production deploy we intentionally reuse `ecsTaskExecutionRole` to keep the bootstrap simple
  - once the API needs AWS service access, split this into a dedicated app task role

Recommended ECS Express Mode environment variables:

- `SPRING_PROFILES_ACTIVE=prod`
- `SANCTUARY_API_PORT=8080`
- `SANCTUARY_DB_URL`
- `SANCTUARY_DB_USERNAME`
- `SANCTUARY_DB_PASSWORD`

Production has one database password source of truth:

- the RDS-managed AWS Secrets Manager secret for `sanctuary-prod-db`

The ECS task definition must inject:

- `SANCTUARY_DB_PASSWORD` from the RDS secret `password` JSON field

Do not use `/sanctuary/prod/db/password` or any other SSM copy for production API database credentials. Duplicate secret sources drift and can break the API after password changes.

The ECS execution role must be allowed to read that RDS secret with `secretsmanager:GetSecretValue`.

Automatic RDS secret rotation should stay disabled unless production also has automation that force-redeploys the API service immediately after every rotation. Without that redeploy, running ECS tasks keep the old injected password and eventually fail database authentication.

Manual rotation runbook:

1. rotate the RDS-managed database secret/password
2. force a production API deployment
3. verify `/health`
4. verify API logs show a successful PostgreSQL connection and Flyway validation

## Important ECS Express Mode Behavior

The workflow uses:

- `aws-actions/amazon-ecs-deploy-express-service@v1`

That action will deploy the image to the named ECS Express service and cluster.

## Current Bootstrap Assumption

The workflow now assumes the standard AWS-managed role names:

- `ecsTaskExecutionRole`
- `ecsInfrastructureRoleForExpressServices`

That keeps the GitHub configuration smaller and lets us bootstrap the first ECS deployment faster.

## Verification Checklist

After the first successful deploy:

1. hit `/health`
2. verify the service boots with the `prod` profile
3. verify database connectivity
4. verify Flyway runs successfully
5. verify a sample content endpoint returns data

## Preserve production alerts during mobile rollout

The production workflow resolves omitted `API_PROD_FIREBASE_NOTIFICATIONS_ENABLED`
and `API_PROD_FIREBASE_SERVICE_ACCOUNT_SECRET_ARN` variables from the exact
pre-deployment ECS task definition. Missing overrides preserve the running
production push flag and Firebase secret reference. Explicit overrides take
precedence; setting the flag to `false` intentionally disables server push.
Enabled push without a valid Secrets Manager reference stops before registering
or updating the service. The resolver never reads the secret value.

Run `ruby .github/scripts/test-production-push.rb` to exercise inheritance,
overrides, failure cases, and the real task-definition renderer. PR checks and
production deploys run these checks automatically.

This deployment fix requires no iOS or Android update. Existing Bearer-token,
content, account, reminder, and push-registration contracts remain available
while store review is pending. Keep compatibility after approval too, because
installed apps do not all update immediately. After deployment, verify API health
and alert delivery on the currently released iOS and Android versions before
relying on the new release. Local checks do not establish physical-device delivery.
