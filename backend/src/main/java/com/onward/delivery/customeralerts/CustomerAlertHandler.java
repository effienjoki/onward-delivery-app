package com.onward.delivery.customeralerts;

import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.SQSEvent.SQSMessage;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;
import com.fasterxml.jackson.databind.JsonNode;
import com.onward.delivery.shared.Aws;
import com.onward.delivery.shared.Env;
import com.onward.delivery.shared.Events;
import com.onward.delivery.shared.IdempotencyStore;
import com.onward.delivery.shared.QueueHandler;
import com.onward.delivery.shared.Validation;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

/**
 * Step 4: OrderDelivered event -> the customer gets one email.
 *
 * Events carry the customer's ID, not their email address: personal data
 * stays in Cognito, and this part looks the address up only when it needs
 * to send. The idempotency store (this part's own table) makes sure a
 * repeated event does not email the customer twice.
 */
public class CustomerAlertHandler extends QueueHandler {

    private static final CognitoIdentityProviderClient COGNITO = Aws.cognito();
    private static final SesV2Client SES = Aws.ses();
    private static final String USER_POOL_ID = Env.required("USER_POOL_ID");
    private static final String SENDER_EMAIL = Env.required("SENDER_EMAIL");
    private static final IdempotencyStore ALREADY_SENT =
            new IdempotencyStore(Aws.dynamoDb(), Env.required("IDEMPOTENCY_TABLE"));

    @Override
    protected void handleMessage(SQSMessage message, LambdaLogger logger) throws Exception {
        JsonNode detail = Events.detail(message.getBody());
        String orderId = Events.text(detail, "orderId");
        String customerId = Events.text(detail, "customerId");
        String description = Events.text(detail, "description");
        String deliveredAt = Events.text(detail, "deliveredAt");

        boolean sent = ALREADY_SENT.runOnce("OrderDelivered#" + orderId, () ->
                SES.sendEmail(SendEmailRequest.builder()
                        .fromEmailAddress(SENDER_EMAIL)
                        .destination(to -> to.toAddresses(emailOf(customerId)))
                        .content(content -> content.simple(email -> email
                                .subject(subject -> subject.data(DeliveredEmail.SUBJECT).charset("UTF-8"))
                                .body(body -> body.text(text -> text
                                        .data(DeliveredEmail.body(orderId, description, deliveredAt))
                                        .charset("UTF-8")))))
                        .build()));

        logger.log(sent
                ? "Customer emailed: order " + orderId + " delivered"
                : "Customer was already emailed about order " + orderId + "; skipped duplicate", LogLevel.INFO);
    }

    /** Finds the customer's email in Cognito by their user ID ("sub"). */
    private static String emailOf(String customerId) {
        // Checked first because the ID goes into a Cognito filter expression.
        if (!Validation.isUuid(customerId)) {
            throw new IllegalArgumentException("customerId is not a valid user ID");
        }
        UserType user = COGNITO.listUsers(ListUsersRequest.builder()
                        .userPoolId(USER_POOL_ID)
                        .filter("sub = \"" + customerId + "\"")
                        .limit(1)
                        .build())
                .users().stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No user found for customer " + customerId));
        return user.attributes().stream()
                .filter(attribute -> "email".equals(attribute.name()))
                .map(AttributeType::value)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Customer " + customerId + " has no email"));
    }
}
