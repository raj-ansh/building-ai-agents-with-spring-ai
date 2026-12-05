# Deploying OpsPilot on AWS (Chapter 22)

A guide. **These steps were not run for the book**: no AWS account was used, and nothing here was tested on AWS.
What was tested locally: the image build (x86 and ARM), the image running against the local compose stack, and the
`aws` profile against a fake Bedrock endpoint (`BedrockTest`). Check every command against the AWS documentation
for your CLI version before you run it, and expect to adjust names, IDs and subnets.

Placeholders: `ACCOUNT_ID`, `REGION` (the book uses `us-east-1`), `VPC_ID`, `PRIVATE_A`/`PRIVATE_B` (private
subnets), `PUBLIC_A`/`PUBLIC_B` (public subnets), `SG_ALB`, `SG_APP`, `SG_DB` (security groups), `CERT_ARN`,
`TG_ARN`, `ALB_ARN`.

Files: `task-definition.json`, `task-role-policy.json` (Bedrock), `execution-role-policy.json` (secrets),
`ecs-trust.json`, `scaling.json`.

## 0. Before you start

- Bedrock console, Model access: enable Anthropic Claude Sonnet 5.5 and Amazon Titan Text Embeddings V2 in REGION.
- Network: the tasks and the database go in private subnets. The tasks need to reach ECR, CloudWatch Logs,
  Secrets Manager and Bedrock: a NAT gateway, or VPC endpoints for each (interface endpoints for ecr.api, ecr.dkr,
  logs, secretsmanager, bedrock-runtime; a gateway endpoint for S3, where ECR keeps image layers).
- Security groups: SG_ALB allows 443 from the internet; SG_APP allows 8080 from SG_ALB; SG_DB allows 5432 from SG_APP.

## 1. The image, in ECR

```bash
mvn -pl opspilot-chat -am package -DskipTests
aws ecr create-repository --repository-name opspilot-chat
aws ecr get-login-password --region REGION | docker login --username AWS \
    --password-stdin ACCOUNT_ID.dkr.ecr.REGION.amazonaws.com
# Fargate runs the task on ARM (Graviton): build for linux/arm64.
docker buildx build --platform linux/arm64 \
    -t ACCOUNT_ID.dkr.ecr.REGION.amazonaws.com/opspilot-chat:1.0 --push opspilot-chat
```

## 2. The database

```bash
aws rds create-db-subnet-group --db-subnet-group-name opspilot \
    --db-subnet-group-description "OpsPilot" --subnet-ids PRIVATE_A PRIVATE_B
# Pick a 17.x version: aws rds describe-db-engine-versions --engine postgres \
#   --query "DBEngineVersions[].EngineVersion"
aws rds create-db-instance --db-instance-identifier opspilot \
    --engine postgres --engine-version 17.x --db-instance-class db.t4g.medium \
    --allocated-storage 20 --storage-type gp3 \
    --master-username opspilot_admin --manage-master-user-password \
    --db-subnet-group-name opspilot --vpc-security-group-ids SG_DB \
    --no-publicly-accessible --backup-retention-period 7
```

RDS keeps the admin password in Secrets Manager and rotates it every 7 days. Do not give that password to the
application: ECS reads a secret only when a task starts, so after a rotation the running tasks could no longer open
new connections. Instead, once, as `opspilot_admin` (from a machine inside the VPC):

```sql
CREATE ROLE opspilot_app LOGIN PASSWORD '...';   -- the password goes in step 3
CREATE DATABASE opspilot OWNER opspilot_app;
\c opspilot
CREATE EXTENSION IF NOT EXISTS vector;            -- Flyway's V9 then finds it
```

## 3. Secrets

```bash
aws secretsmanager create-secret --name opspilot/db \
    --secret-string '{"password": "THE_APP_PASSWORD"}'
aws secretsmanager create-secret --name opspilot/demo --secret-string 'THE_DEMO_PASSWORD'
```

Change a secret on purpose, then start new tasks: `aws ecs update-service ... --force-new-deployment`.

## 4. Roles

```bash
aws iam create-role --role-name opspilot-execution --assume-role-policy-document file://ecs-trust.json
aws iam attach-role-policy --role-name opspilot-execution \
    --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy
aws iam put-role-policy --role-name opspilot-execution --policy-name secrets \
    --policy-document file://execution-role-policy.json

aws iam create-role --role-name opspilot-task --assume-role-policy-document file://ecs-trust.json
aws iam put-role-policy --role-name opspilot-task --policy-name bedrock \
    --policy-document file://task-role-policy.json
```

The execution role is ECS's: it pulls the image, writes logs and reads the secrets. The task role is OpsPilot's:
the AWS SDK in the container uses it to call Bedrock. No access keys anywhere.

## 5. Load balancer

```bash
aws elbv2 create-target-group --name opspilot-chat --protocol HTTP --port 8080 \
    --vpc-id VPC_ID --target-type ip --health-check-path /actuator/health/readiness
# Draining waits for running answers (stream timeout 180 s) before ECS stops a task.
aws elbv2 modify-target-group-attributes --target-group-arn TG_ARN \
    --attributes Key=deregistration_delay.timeout_seconds,Value=200
aws elbv2 create-load-balancer --name opspilot --subnets PUBLIC_A PUBLIC_B \
    --security-groups SG_ALB
# A stream can be silent while a tool runs and the next model call starts.
aws elbv2 modify-load-balancer-attributes --load-balancer-arn ALB_ARN \
    --attributes Key=idle_timeout.timeout_seconds,Value=180
aws elbv2 create-listener --load-balancer-arn ALB_ARN --protocol HTTPS --port 443 \
    --certificates CertificateArn=CERT_ARN \
    --default-actions Type=forward,TargetGroupArn=TG_ARN
```

## 6. The service

```bash
aws logs create-log-group --log-group-name /ecs/opspilot-chat
aws ecs create-cluster --cluster-name opspilot
aws ecs register-task-definition --cli-input-json file://task-definition.json
aws ecs create-service --cluster opspilot --service-name opspilot-chat \
    --task-definition opspilot-chat --desired-count 2 --launch-type FARGATE \
    --network-configuration "awsvpcConfiguration={subnets=[PRIVATE_A,PRIVATE_B],securityGroups=[SG_APP],assignPublicIp=DISABLED}" \
    --load-balancers targetGroupArn=TG_ARN,containerName=opspilot-chat,containerPort=8080 \
    --health-check-grace-period-seconds 120 \
    --deployment-configuration "deploymentCircuitBreaker={enable=true,rollback=true},minimumHealthyPercent=100,maximumPercent=200"
```

## 7. Load the knowledge base

Titan's vectors cannot be compared with mxbai-embed-large's, so the policies are embedded again, on the new database:

```bash
curl -u admin@kartly.example:THE_DEMO_PASSWORD -X POST https://YOUR_DOMAIN/api/admin/policies/ingest
```

## 8. Scaling

OpsPilot waits for the model most of the time, so CPU says little. Each task takes 16 turns at once (Chapter 21).
`ALBRequestCountPerTarget` counts requests per task per minute; at about 10 s per turn, 16 at once is about 96 a
minute, so `scaling.json` aims at 60. That is an estimate: tune it with your own turn times (Chapter 20's dashboard).

```bash
aws application-autoscaling register-scalable-target --service-namespace ecs \
    --resource-id service/opspilot/opspilot-chat \
    --scalable-dimension ecs:service:DesiredCount --min-capacity 2 --max-capacity 6
aws application-autoscaling put-scaling-policy --service-namespace ecs \
    --resource-id service/opspilot/opspilot-chat \
    --scalable-dimension ecs:service:DesiredCount --policy-name requests \
    --policy-type TargetTrackingScaling \
    --target-tracking-scaling-policy-configuration file://scaling.json
```

## 9. Clean up (everything above costs money while it exists)

```bash
aws ecs update-service --cluster opspilot --service opspilot-chat --desired-count 0
aws ecs delete-service --cluster opspilot --service opspilot-chat
aws elbv2 delete-load-balancer --load-balancer-arn ALB_ARN
aws elbv2 delete-target-group --target-group-arn TG_ARN
aws rds delete-db-instance --db-instance-identifier opspilot --skip-final-snapshot
aws ecs delete-cluster --cluster opspilot
```

Also delete the NAT gateway or the VPC endpoints, the secrets, the ECR repository and the log group.
