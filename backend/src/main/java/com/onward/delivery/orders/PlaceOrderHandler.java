package com.onward.delivery.orders;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;
import com.fasterxml.jackson.databind.JsonNode;
import com.onward.delivery.shared.ApiHandler;
import com.onward.delivery.shared.Aws;
import com.onward.delivery.shared.Caller;
import com.onward.delivery.shared.Env;
import com.onward.delivery.shared.Http;
import com.onward.delivery.shared.Roles;
import com.onward.delivery.shared.Validation;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static com.onward.delivery.shared.Items.s;

/**
 * POST /orders - a customer places an order.
 *
 * This function only saves the order. It does not tell riders or create the
 * delivery: the orders table's stream and the OrderPlaced pipe announce the
 * order once it is safely saved, so "saved" and "announced" can never
 * disagree (the outbox pattern).
 */
public class PlaceOrderHandler extends ApiHandler {

    private static final DynamoDbClient DYNAMO_DB = Aws.dynamoDb();
    private static final String ORDERS_TABLE = Env.required("ORDERS_TABLE");

    @Override
    protected String requiredGroup() {
        return Roles.CUSTOMERS;
    }

    @Override
    protected APIGatewayV2HTTPResponse handle(APIGatewayV2HTTPEvent event, Caller caller, Context context) {
        JsonNode body = Http.jsonBody(event);
        String description = Validation.text(body, "description", 200);
        String deliveryAddress = Validation.text(body, "deliveryAddress", 300);

        String orderId = UUID.randomUUID().toString();
        String createdAt = Instant.now().toString();

        DYNAMO_DB.putItem(PutItemRequest.builder()
                .tableName(ORDERS_TABLE)
                .item(Map.of(
                        "orderId", s(orderId),
                        "customerId", s(caller.userId()),
                        "description", s(description),
                        "deliveryAddress", s(deliveryAddress),
                        "status", s(OrderStatus.PLACED),
                        "createdAt", s(createdAt)))
                .conditionExpression("attribute_not_exists(orderId)")   // never overwrite an existing order
                .build());

        context.getLogger().log("Order " + orderId + " placed by customer " + caller.userId(), LogLevel.INFO);
        return Http.json(201, Map.of(
                "orderId", orderId,
                "status", OrderStatus.PLACED,
                "createdAt", createdAt));
    }
}
