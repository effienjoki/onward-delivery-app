package com.onward.delivery.deliveries;

import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.SQSEvent.SQSMessage;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;
import com.onward.delivery.shared.Aws;
import com.onward.delivery.shared.Env;
import com.onward.delivery.shared.QueueHandler;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static com.onward.delivery.shared.Items.s;

/**
 * Step 3 (end): a photo landed in S3 -> the delivery is delivered.
 *
 * The update only happens while the delivery is AWAITING_PHOTO. So the first
 * photo completes it, and a repeated S3 notification or a second upload
 * changes nothing. That one AWAITING_PHOTO -> DELIVERED change is what the
 * OrderDelivered pipe turns into an event, so the customer is told once.
 */
public class CompleteDeliveryHandler extends QueueHandler {

    private static final DynamoDbClient DYNAMO_DB = Aws.dynamoDb();
    private static final String DELIVERIES_TABLE = Env.required("DELIVERIES_TABLE");

    @Override
    protected void handleMessage(SQSMessage message, LambdaLogger logger) throws Exception {
        for (String key : S3Notifications.uploadedKeys(message.getBody())) {
            Optional<PhotoKey> photo = PhotoKey.parse(key);
            if (photo.isEmpty()) {
                logger.log("Ignoring object that is not a delivery photo: " + key, LogLevel.WARN);
                continue;
            }
            complete(photo.get(), logger);
        }
    }

    private static void complete(PhotoKey photo, LambdaLogger logger) {
        try {
            DYNAMO_DB.updateItem(UpdateItemRequest.builder()
                    .tableName(DELIVERIES_TABLE)
                    .key(Map.of("orderId", s(photo.orderId())))
                    .updateExpression("SET #status = :delivered, riderId = :riderId, photoKey = :photoKey, deliveredAt = :now")
                    .conditionExpression("#status = :awaiting")
                    .expressionAttributeNames(Map.of("#status", "status"))
                    .expressionAttributeValues(Map.of(
                            ":delivered", s(DeliveryStatus.DELIVERED),
                            ":awaiting", s(DeliveryStatus.AWAITING_PHOTO),
                            ":riderId", s(photo.riderId()),
                            ":photoKey", s(photo.value()),
                            ":now", s(Instant.now().toString())))
                    .build());
            logger.log("Order " + photo.orderId() + " delivered by rider " + photo.riderId(), LogLevel.INFO);
        } catch (ConditionalCheckFailedException e) {
            logger.log("Order " + photo.orderId() + " was already delivered or is unknown; nothing to do", LogLevel.WARN);
        }
    }
}
