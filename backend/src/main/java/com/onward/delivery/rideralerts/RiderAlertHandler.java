package com.onward.delivery.rideralerts;

import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.SQSEvent.SQSMessage;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;
import com.fasterxml.jackson.databind.JsonNode;
import com.onward.delivery.shared.Aws;
import com.onward.delivery.shared.Env;
import com.onward.delivery.shared.Events;
import com.onward.delivery.shared.IdempotencyStore;
import com.onward.delivery.shared.QueueHandler;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

/**
 * Step 2: OrderPlaced event -> every rider gets one email.
 *
 * One publish to the riders topic reaches every subscribed rider. The
 * idempotency store (this part's own table) makes sure a repeated
 * OrderPlaced event does not email the riders twice.
 */
public class RiderAlertHandler extends QueueHandler {

    private static final SnsClient SNS = Aws.sns();
    private static final String RIDERS_TOPIC_ARN = Env.required("RIDERS_TOPIC_ARN");
    private static final IdempotencyStore ALREADY_SENT =
            new IdempotencyStore(Aws.dynamoDb(), Env.required("IDEMPOTENCY_TABLE"));

    @Override
    protected void handleMessage(SQSMessage message, LambdaLogger logger) throws Exception {
        JsonNode detail = Events.detail(message.getBody());
        String orderId = Events.text(detail, "orderId");
        String description = Events.text(detail, "description");
        String deliveryAddress = Events.text(detail, "deliveryAddress");

        boolean sent = ALREADY_SENT.runOnce("OrderPlaced#" + orderId, () ->
                SNS.publish(PublishRequest.builder()
                        .topicArn(RIDERS_TOPIC_ARN)
                        .subject(RiderAlertMessage.SUBJECT)
                        .message(RiderAlertMessage.body(orderId, description, deliveryAddress))
                        .build()));

        logger.log(sent
                ? "Riders alerted about order " + orderId
                : "Riders were already alerted about order " + orderId + "; skipped duplicate", LogLevel.INFO);
    }
}
