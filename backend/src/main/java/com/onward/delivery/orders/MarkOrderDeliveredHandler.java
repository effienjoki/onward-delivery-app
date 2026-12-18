package com.onward.delivery.orders;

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
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

import java.util.Map;

import static com.onward.delivery.shared.Items.s;

/**
 * Step 5: OrderDelivered event -> the customer's order shows as delivered.
 *
 * Idempotent by its condition: the update only happens while the order is
 * still PLACED, so a repeated event changes nothing. The OrderPlaced pipe
 * only announces new orders (INSERT), so this update does not loop back.
 */
public class MarkOrderDeliveredHandler extends QueueHandler {

    private static final DynamoDbClient DYNAMO_DB = Aws.dynamoDb();
    private static final String ORDERS_TABLE = Env.required("ORDERS_TABLE");

    @Override
    protected void handleMessage(SQSMessage message, LambdaLogger logger) throws Exception {
        JsonNode detail = Events.detail(message.getBody());
        String orderId = Events.text(detail, "orderId");
        String deliveredAt = Events.text(detail, "deliveredAt");

        try {
            DYNAMO_DB.updateItem(UpdateItemRequest.builder()
                    .tableName(ORDERS_TABLE)
                    .key(Map.of("orderId", s(orderId)))
                    .updateExpression("SET #status = :delivered, deliveredAt = :deliveredAt")
                    .conditionExpression("#status = :placed")
                    .expressionAttributeNames(Map.of("#status", "status"))
                    .expressionAttributeValues(Map.of(
                            ":delivered", s(OrderStatus.DELIVERED),
                            ":placed", s(OrderStatus.PLACED),
                            ":deliveredAt", s(deliveredAt)))
                    .build());
            logger.log("Order " + orderId + " marked delivered", LogLevel.INFO);
        } catch (ConditionalCheckFailedException e) {
            logger.log("Order " + orderId + " was already delivered or does not exist; nothing to do", LogLevel.WARN);
        }
    }
}
