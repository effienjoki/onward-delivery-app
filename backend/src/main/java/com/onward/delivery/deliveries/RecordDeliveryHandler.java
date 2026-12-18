package com.onward.delivery.deliveries;

import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.SQSEvent.SQSMessage;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;
import com.fasterxml.jackson.databind.JsonNode;
import com.onward.delivery.shared.Aws;
import com.onward.delivery.shared.Env;
import com.onward.delivery.shared.Events;
import com.onward.delivery.shared.QueueHandler;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.util.Map;

import static com.onward.delivery.shared.Items.s;

/**
 * Step 3 (start): OrderPlaced event -> a delivery waiting for a photo.
 *
 * The deliveries part keeps its own copy of what riders need. It never reads
 * the orders table; everything comes from the event.
 *
 * Idempotent by its condition: a repeated event finds the delivery already
 * there and changes nothing.
 */
public class RecordDeliveryHandler extends QueueHandler {

    private static final DynamoDbClient DYNAMO_DB = Aws.dynamoDb();
    private static final String DELIVERIES_TABLE = Env.required("DELIVERIES_TABLE");

    @Override
    protected void handleMessage(SQSMessage message, LambdaLogger logger) throws Exception {
        JsonNode detail = Events.detail(message.getBody());
        String orderId = Events.text(detail, "orderId");

        try {
            DYNAMO_DB.putItem(PutItemRequest.builder()
                    .tableName(DELIVERIES_TABLE)
                    .item(Map.of(
                            "orderId", s(orderId),
                            "customerId", s(Events.text(detail, "customerId")),
                            "description", s(Events.text(detail, "description")),
                            "deliveryAddress", s(Events.text(detail, "deliveryAddress")),
                            "createdAt", s(Events.text(detail, "createdAt")),
                            "status", s(DeliveryStatus.AWAITING_PHOTO)))
                    .conditionExpression("attribute_not_exists(orderId)")
                    .build());
            logger.log("Delivery recorded for order " + orderId, LogLevel.INFO);
        } catch (ConditionalCheckFailedException e) {
            logger.log("Delivery for order " + orderId + " already recorded; skipped duplicate", LogLevel.INFO);
        }
    }
}
