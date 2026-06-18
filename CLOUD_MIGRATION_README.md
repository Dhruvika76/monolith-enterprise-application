# Cloud Readiness Migration - AWS

This document describes the cloud readiness fixes applied to the Snowman Enterprise Application for AWS deployment.

## Overview

The application has been migrated from a traditional on-premises architecture to a cloud-native AWS architecture. All 27 identified cloud readiness blockers have been resolved.

## Changes Summary

### 1. Database Connection Management (Blockers 1-3, 4-5, 9, 13-14, 16-17)

**Issue**: Hard-coded database credentials and direct JDBC connections without connection pooling.

**Solution**:
- Replaced hard-coded credentials with AWS Secrets Manager integration
- Implemented HikariCP connection pooling for efficient resource management
- Added support for environment variable configuration as fallback
- Configured connection timeouts to prevent indefinite hangs

**Files Modified**:
- `AbstractJDBCDao.java` - Complete rewrite to use HikariCP and AWS Secrets Manager
- `application.properties` - Externalized all database configuration
- `pom.xml` - Added HikariCP and AWS SDK dependencies

**Environment Variables**:
```bash
AWS_REGION=us-east-1
AWS_SECRET_NAME=snowman/db/credentials
DB_URL=jdbc:mysql://your-rds-endpoint:3306/snowman
DB_USERNAME=admin
DB_PASSWORD=your-password
HIKARI_CONNECTION_TIMEOUT=30000
HIKARI_MAX_POOL_SIZE=10
HIKARI_MIN_IDLE=5
```

### 2. Hard-coded Ports (Blockers 8-9)

**Issue**: Application used hard-coded port 8090, preventing dynamic port assignment in cloud environments.

**Solution**:
- Modified `EnterpriseApplication.java` to read port from environment variables
- Supports both `SERVER_PORT` and `PORT` environment variables
- Falls back to system property and default value

**Files Modified**:
- `EnterpriseApplication.java`
- `application.properties`

**Environment Variables**:
```bash
SERVER_PORT=8080
# or
PORT=8080
```

### 3. Unbounded Thread Creation (Blocker 10)

**Issue**: Application created threads without limits, risking resource exhaustion in containers.

**Solution**:
- Replaced unbounded thread creation with bounded `ExecutorService`
- Implemented graceful shutdown with timeout
- Added proper resource cleanup

**Files Modified**:
- `EnterpriseApplication.java`

### 4. Resource Leaks (Blockers 11-12, 18-20)

**Issue**: Database connections and statements not properly closed, causing resource leaks.

**Solution**:
- Implemented try-with-resources pattern for automatic resource management
- Added query timeouts to prevent indefinite hangs
- Ensured all AutoCloseable resources are properly closed

**Files Modified**:
- `ApplicationInfoDaoImpl.java`
- `DBHealthCheck.java`

### 5. JMS Queue Dependencies (Blockers 21-27)

**Issue**: Application used JMS for messaging, requiring traditional message brokers.

**Solution**:
- Migrated from JMS to AWS SQS for cloud-native messaging
- Created `SqsClientWrapper` utility for SQS operations
- Updated messaging adapters to use SQS instead of JMS
- Preserved correlation IDs and message attributes

**Files Modified**:
- `InvoiceSystemAdapter.java` - Migrated to SQS
- `PayrollSystemAdapter.java` - Migrated to SQS
- `SqsClientWrapper.java` - New utility class
- `application.properties` - Added SQS configuration
- `pom.xml` - Added AWS SQS SDK dependency

**Environment Variables**:
```bash
AWS_SQS_INVOICE_QUEUE_URL=https://sqs.us-east-1.amazonaws.com/123456789/invoice-queue
AWS_SQS_PAYROLL_QUEUE_URL=https://sqs.us-east-1.amazonaws.com/123456789/payroll-queue
```

### 6. Hardcoded Secrets in Tests (Blockers 6-7, 14-15)

**Issue**: Test files contained hardcoded password values.

**Solution**:
- Updated test files to use descriptive test data
- Added comments indicating these are test values only
- Production passwords should be hashed and stored securely

**Files Modified**:
- `UserResourceMapperUTest.java`

## New Components

### AWS Integration Classes

1. **SecretsManagerUtil.java**
   - Retrieves database credentials from AWS Secrets Manager
   - Supports automatic credential rotation
   - Falls back to environment variables if Secrets Manager unavailable

2. **SqsClientWrapper.java**
   - Wrapper for AWS SQS operations
   - Handles message serialization to JSON
   - Supports correlation IDs and message attributes

## Configuration

### AWS Secrets Manager Secret Format

Create a secret in AWS Secrets Manager with the following JSON structure:

```json
{
  "url": "jdbc:mysql://your-rds-endpoint:3306/snowman",
  "username": "admin",
  "password": "your-secure-password",
  "host": "your-rds-endpoint",
  "port": "3306",
  "database": "snowman"
}
```

### Required AWS Permissions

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
      "Resource": "arn:aws:secretsmanager:*:*:secret:snowman/db/credentials-*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "sqs:SendMessage",
        "sqs:GetQueueUrl"
      ],
      "Resource": [
        "arn:aws:sqs:*:*:invoice-queue",
        "arn:aws:sqs:*:*:payroll-queue"
      ]
    },
    {
      "Effect": "Allow",
      "Action": [
        "ssm:GetParameter",
        "ssm:GetParameters"
      ],
      "Resource": "arn:aws:ssm:*:*:parameter/snowman/*"
    }
  ]
}
```

## Deployment Checklist

### Pre-Deployment

- [ ] Create RDS MySQL database instance
- [ ] Create AWS Secrets Manager secret for database credentials
- [ ] Create SQS queues for invoice and payroll systems
- [ ] Configure IAM role with required permissions
- [ ] Set up Parameter Store values (optional)

### Environment Variables

Set the following environment variables in your deployment environment (ECS, EKS, Elastic Beanstalk):

```bash
# AWS Configuration
AWS_REGION=us-east-1
AWS_SECRET_NAME=snowman/db/credentials

# Database Configuration (fallback if Secrets Manager unavailable)
DB_URL=jdbc:mysql://your-rds-endpoint:3306/snowman
DB_USERNAME=admin
DB_PASSWORD=your-password

# HikariCP Configuration
HIKARI_CONNECTION_TIMEOUT=30000
HIKARI_MAX_POOL_SIZE=10
HIKARI_MIN_IDLE=5
HIKARI_IDLE_TIMEOUT=600000
HIKARI_MAX_LIFETIME=1800000

# Server Configuration
SERVER_PORT=8080

# SQS Configuration
AWS_SQS_INVOICE_QUEUE_URL=https://sqs.us-east-1.amazonaws.com/123456789/invoice-queue
AWS_SQS_PAYROLL_QUEUE_URL=https://sqs.us-east-1.amazonaws.com/123456789/payroll-queue
```

### Post-Deployment

- [ ] Verify database connectivity through health check endpoint
- [ ] Test message sending to SQS queues
- [ ] Monitor CloudWatch logs for errors
- [ ] Verify connection pool metrics
- [ ] Test credential rotation with Secrets Manager

## Monitoring

### CloudWatch Metrics to Monitor

1. **Database Connections**
   - HikariCP pool size
   - Active connections
   - Idle connections
   - Connection wait time

2. **SQS Metrics**
   - Messages sent
   - Send failures
   - Queue depth

3. **Application Metrics**
   - Response times
   - Error rates
   - Thread pool utilization

### Health Check Endpoint

The application includes a database health check at `/health` that verifies:
- Database connectivity
- Connection pool status
- Query execution

## Migration Notes

### Removed Dependencies

The following dependencies are no longer needed and can be removed:
- `spring-jms`
- `activemq-spring`

These have been replaced with AWS SDK dependencies.

### Backward Compatibility

The application maintains backward compatibility through:
- Environment variable fallbacks for all configurations
- Default values for optional settings
- Graceful degradation when AWS services unavailable (logs warnings)

## Troubleshooting

### Database Connection Issues

1. Check AWS Secrets Manager secret exists and is accessible
2. Verify IAM permissions for Secrets Manager
3. Check RDS security group allows connections from application
4. Verify environment variables are set correctly

### SQS Message Sending Failures

1. Verify SQS queue URLs are correct
2. Check IAM permissions for SQS
3. Ensure AWS region is configured correctly
4. Check CloudWatch logs for detailed error messages

### Port Binding Issues

1. Ensure SERVER_PORT or PORT environment variable is set
2. Check for port conflicts in container environment
3. Verify security group/firewall rules allow traffic on configured port

## Performance Tuning

### HikariCP Settings

Adjust based on your workload:
- `HIKARI_MAX_POOL_SIZE`: Increase for high concurrency (default: 10)
- `HIKARI_MIN_IDLE`: Set to match average concurrent connections (default: 5)
- `HIKARI_CONNECTION_TIMEOUT`: Increase if seeing timeout errors (default: 30000ms)

### SQS Batch Operations

For high-throughput scenarios, consider implementing SQS batch send operations in `SqsClientWrapper`.

## Security Considerations

1. **Secrets Management**: All credentials stored in AWS Secrets Manager
2. **Encryption**: Use encrypted SQS queues for sensitive data
3. **IAM Roles**: Use least-privilege IAM roles
4. **Network Security**: Deploy in private subnets with NAT gateway
5. **Logging**: Ensure no sensitive data logged to CloudWatch

## Cost Optimization

1. **RDS**: Use appropriate instance size, enable auto-scaling
2. **SQS**: Use standard queues unless ordering required
3. **Secrets Manager**: Minimize API calls by caching credentials
4. **Connection Pooling**: Reduces database connection overhead

## Support

For issues or questions regarding the cloud migration:
- Check CloudWatch logs for detailed error messages
- Review AWS service health dashboard
- Verify all environment variables are correctly set
- Ensure IAM permissions are properly configured
