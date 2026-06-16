# AWS Cloud Deployment Configuration Guide

## Overview
This application has been modernized for AWS cloud deployment with the following improvements:
- Externalized secrets using AWS Secrets Manager
- Connection pooling with HikariCP
- Migrated from JMS to Amazon SQS
- Environment-based configuration
- Resource leak prevention with try-with-resources
- Connection timeouts for cloud reliability
- Bounded thread pools for container environments

## Required AWS Services

### 1. AWS Secrets Manager
Store database credentials securely:

```json
{
  "username": "your-db-username",
  "password": "your-db-password"
}
```

Secret Name: `snowman/db/credentials` (or set via `DB_SECRET_NAME` env var)

### 2. Amazon RDS
- MySQL 8.0+ compatible database
- Enable RDS Proxy for connection pooling optimization
- Configure security groups for application access

### 3. Amazon SQS
Create two queues:
- Invoice Queue: For client/invoice system integration
- Payroll Queue: For employee/payroll system integration

### 4. AWS Systems Manager Parameter Store (Optional)
Store non-sensitive configuration parameters

## Environment Variables

### Required for Production
```bash
# Database Configuration
DB_HOST=your-rds-endpoint.region.rds.amazonaws.com
DB_PORT=3306
DB_NAME=snowman
DB_SECRET_NAME=snowman/db/credentials

# AWS Configuration
AWS_REGION=us-east-1

# SQS Queue URLs
INVOICE_QUEUE_URL=https://sqs.us-east-1.amazonaws.com/account-id/invoice-queue
PAYROLL_QUEUE_URL=https://sqs.us-east-1.amazonaws.com/account-id/payroll-queue

# Application Configuration
PORT=8080
APP_THREAD_POOL_SIZE=20
```

### Optional Configuration
```bash
# Connection Pool Settings
DB_POOL_SIZE=20
DB_MIN_IDLE=5
DB_CONNECTION_TIMEOUT=30000
DB_IDLE_TIMEOUT=600000
DB_MAX_LIFETIME=1800000

# Timeouts
HEALTH_CHECK_TIMEOUT_SECONDS=5
DB_QUERY_TIMEOUT_SECONDS=30

# Hibernate
HIBERNATE_SHOW_SQL=false
HIBERNATE_DDL_AUTO=validate
```

### Local Development Mode
```bash
# Bypass AWS Secrets Manager for local development
LOCAL_DEV_MODE=true
DB_USERNAME=root
DB_PASSWORD=password
DB_HOST=localhost
```

## IAM Permissions Required

The application requires the following IAM permissions:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": [
        "secretsmanager:GetSecretValue"
      ],
      "Resource": "arn:aws:secretsmanager:region:account-id:secret:snowman/db/credentials-*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "sqs:SendMessage",
        "sqs:GetQueueUrl"
      ],
      "Resource": [
        "arn:aws:sqs:region:account-id:invoice-queue",
        "arn:aws:sqs:region:account-id:payroll-queue"
      ]
    },
    {
      "Effect": "Allow",
      "Action": [
        "ssm:GetParameter",
        "ssm:GetParameters"
      ],
      "Resource": "arn:aws:ssm:region:account-id:parameter/snowman/*"
    }
  ]
}
```

## Deployment Options

### Option 1: AWS Elastic Beanstalk
1. Package application: `mvn clean package`
2. Upload `target/Snowman.jar` to Elastic Beanstalk
3. Configure environment variables in EB console
4. Attach IAM role with required permissions

### Option 2: Amazon ECS (Fargate)
1. Build container image (Dockerfile required - separate workflow)
2. Push to Amazon ECR
3. Create ECS task definition with environment variables
4. Attach task role with required IAM permissions
5. Deploy to ECS cluster

### Option 3: Amazon EKS
1. Build container image
2. Create Kubernetes deployment with ConfigMap and Secrets
3. Use IAM Roles for Service Accounts (IRSA)
4. Deploy to EKS cluster

## Database Migration

### Using AWS Database Migration Service (DMS)
1. Set up source database connection
2. Configure target RDS instance
3. Create migration task
4. Validate data after migration

### Manual Migration
1. Export data from existing database
2. Import to RDS instance
3. Run Liquibase migrations: `mvn liquibase:update`

## Monitoring and Logging

### CloudWatch Integration
- Application logs automatically sent to CloudWatch Logs
- Configure log retention policies
- Set up CloudWatch alarms for:
  - Database connection pool exhaustion
  - SQS message failures
  - Application errors

### X-Ray Integration (Optional)
Add AWS X-Ray SDK for distributed tracing:
```xml
<dependency>
    <groupId>com.amazonaws</groupId>
    <artifactId>aws-xray-recorder-sdk-core</artifactId>
    <version>2.11.0</version>
</dependency>
```

## Health Checks

The application provides health check endpoints:
- Database health: Validates database connectivity
- Configure load balancer health checks to use these endpoints

## Security Best Practices

1. **Never commit credentials** to version control
2. **Rotate secrets regularly** using AWS Secrets Manager rotation
3. **Use VPC endpoints** for AWS service access (no internet gateway required)
4. **Enable encryption** at rest and in transit
5. **Use security groups** to restrict network access
6. **Enable AWS WAF** for web application firewall protection

## Troubleshooting

### Connection Issues
- Verify security group rules allow traffic from application to RDS
- Check VPC configuration and subnet routing
- Validate IAM permissions for Secrets Manager access

### SQS Message Failures
- Check queue URLs are correct
- Verify IAM permissions for SQS SendMessage
- Review CloudWatch Logs for error messages

### Performance Issues
- Adjust HikariCP pool size based on load
- Enable RDS Proxy for better connection management
- Monitor CloudWatch metrics for bottlenecks

## Migration Checklist

- [ ] Create AWS Secrets Manager secret for database credentials
- [ ] Provision RDS MySQL instance
- [ ] Create SQS queues (invoice and payroll)
- [ ] Configure IAM roles and policies
- [ ] Set up environment variables
- [ ] Test database connectivity
- [ ] Test SQS message sending
- [ ] Configure monitoring and alarms
- [ ] Perform load testing
- [ ] Document runbook for operations team

## Support

For issues or questions:
1. Check CloudWatch Logs for error messages
2. Review AWS service health dashboard
3. Consult AWS documentation for specific services
