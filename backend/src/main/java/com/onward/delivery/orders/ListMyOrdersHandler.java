package com.onward.delivery.orders;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.onward.delivery.shared.ApiHandler;
import com.onward.delivery.shared.Aws;
import com.onward.delivery.shared.Caller;
import com.onward.delivery.shared.Env;
import com.onward.delivery.shared.Http;
import com.onward.delivery.shared.Items;
import com.onward.delivery.shared.Roles;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

import java.util.List;
import java.util.Map;

import static com.onward.delivery.shared.Items.s;

/**
 * GET /orders - the signed-in customer's own orders, newest first.
 *
 * Uses the byCustomer index, so it reads only this customer's orders. The
 * customer ID comes from the token, never from the request, so nobody can
 * ask for someone else's orders.
 */
public class ListMyOrdersHandler extends ApiHandler {

    private static final DynamoDbClient DYNAMO_DB = Aws.dynamoDb();
    private static final String ORDERS_TABLE = Env.required("ORDERS_TABLE");
    private static final List<String> FIELDS =
            List.of("orderId", "description", "deliveryAddress", "status", "createdAt", "deliveredAt");

    @Override
    protected String requiredGroup() {
        return Roles.CUSTOMERS;
    }

    @Override
    protected APIGatewayV2HTTPResponse handle(APIGatewayV2HTTPEvent event, Caller caller, Context context) {
        List<Map<String, String>> orders = DYNAMO_DB.query(QueryRequest.builder()
                        .tableName(ORDERS_TABLE)
                        .indexName("byCustomer")
                        .keyConditionExpression("customerId = :customerId")
                        .expressionAttributeValues(Map.of(":customerId", s(caller.userId())))
                        .scanIndexForward(false)   // newest first
                        .limit(50)
                        .build())
                .items().stream()
                .map(item -> Items.pick(item, FIELDS))
                .toList();

        return Http.json(200, Map.of("orders", orders));
    }
}
