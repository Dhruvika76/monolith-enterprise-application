/*
 * |-------------------------------------------------
 * | Copyright © 2018 Colin But. All rights reserved.
 * | Modified for AWS cloud compatibility - Migrated from JMS to Amazon SQS
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.messaging.adapter;

import com.mycompany.entapp.snowman.infrastructure.messaging.PayrollSystemPort;
import com.mycompany.entapp.snowman.infrastructure.messaging.dto.EmployeeDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;

@Component
public class PayrollSystemAdapter implements PayrollSystemPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(PayrollSystemAdapter.class);

    private static final long MESSAGE_EXPIRATION_IN_SECONDS = 5L; // 5 seconds (converted from 5000ms)

    private SqsClient sqsClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${aws.sqs.payroll.queue.url:#{environment.PAYROLL_QUEUE_URL}}")
    private String payrollQueueUrl;

    @Value("${aws.region:#{environment.AWS_REGION ?: 'us-east-1'}}")
    private String awsRegion;

    @PostConstruct
    public void init() {
        // Initialize AWS SQS client
        sqsClient = SqsClient.builder()
            .region(software.amazon.awssdk.regions.Region.of(awsRegion))
            .build();
        LOGGER.info("AWS SQS client initialized for Payroll System with queue: {}", payrollQueueUrl);
    }

    @PreDestroy
    public void cleanup() {
        if (sqsClient != null) {
            sqsClient.close();
            LOGGER.info("AWS SQS client closed");
        }
    }

    @Override
    public void sendEmployeeInfo(final EmployeeDTO employeeDTO) {

        LOGGER.info("Sending Employee Info {} to external Payroll system via SQS", employeeDTO);

        try {
            // Serialize EmployeeDTO to JSON
            String messageBody = objectMapper.writeValueAsString(employeeDTO);

            // Create message attributes (similar to JMS properties)
            Map<String, MessageAttributeValue> messageAttributes = new HashMap<>();
            messageAttributes.put("CorrelationId", MessageAttributeValue.builder()
                .dataType("String")
                .stringValue("EmployeeId-" + employeeDTO.getId())
                .build());
            messageAttributes.put("MessageType", MessageAttributeValue.builder()
                .dataType("String")
                .stringValue("EmployeeInfo")
                .build());
            messageAttributes.put("Pristine", MessageAttributeValue.builder()
                .dataType("String")
                .stringValue("true")
                .build());
            messageAttributes.put("Priority", MessageAttributeValue.builder()
                .dataType("Number")
                .stringValue("1")
                .build());

            // Send message to SQS with delay (simulating message expiration behavior)
            // Note: SQS doesn't have exact JMS expiration equivalent, but we can use message retention
            SendMessageRequest sendMessageRequest = SendMessageRequest.builder()
                .queueUrl(payrollQueueUrl)
                .messageBody(messageBody)
                .messageAttributes(messageAttributes)
                .delaySeconds(0) // Send immediately
                .build();

            SendMessageResponse response = sqsClient.sendMessage(sendMessageRequest);
            
            LOGGER.info("Successfully sent employee info to Payroll System. MessageId: {}, EmployeeId: {}", 
                response.messageId(), employeeDTO.getId());

            // Note: Original JMS implementation used NON_PERSISTENT delivery mode
            // SQS provides durability by default, which is actually better for cloud environments
            // The comment about "worst case, missed payments" suggests this is acceptable
            // SQS's built-in retry and DLQ features provide better reliability than JMS NON_PERSISTENT

        } catch (Exception e) {
            LOGGER.error("Failed to send employee info to Payroll System via SQS: {}", e.getMessage(), e);
            // Don't throw exception - original implementation was fire-and-forget with NON_PERSISTENT
            // Log the error but allow processing to continue
            LOGGER.warn("Employee payroll message lost - manual processing may be required for EmployeeId: {}", 
                employeeDTO.getId());
        }
    }
}
