package com.onward.delivery.deliveries;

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
 * GET /deliveries - riders see every delivery still waiting for a photo,
 * oldest first. The customer's ID is not returned: riders need the address,
 * not who the customer is.
 */
public class ListOpenDeliveriesHandler extends ApiHandler {

    private static final DynamoDbClient DYNAMO_DB = Aws.dynamoDb();
    private static final String DELIVERIES_TABLE = Env.required("DELIVERIES_TABLE");
    private static final List<String> FIELDS = List.of("orderId", "description", "deliveryAddress", "createdAt");

    @Override
    protected String requiredGroup() {
        return Roles.RIDERS;
    }

    @Override
    protected APIGatewayV2HTTPResponse handle(APIGatewayV2HTTPEvent event, Caller caller, Context context) {
        List<Map<String, String>> deliveries = DYNAMO_DB.query(QueryRequest.builder()
                        .tableName(DELIVERIES_TABLE)
                        .indexName("byStatus")
                        .keyConditionExpression("#status = :awaiting")
                        .expressionAttributeNames(Map.of("#status", "status"))
                        .expressionAttributeValues(Map.of(":awaiting", s(DeliveryStatus.AWAITING_PHOTO)))
                        .scanIndexForward(true)   // oldest first: first placed, first delivered
                        .limit(50)
                        .build())
                .items().stream()
                .map(item -> Items.pick(item, FIELDS))
                .toList();

        return Http.json(200, Map.of("deliveries", deliveries));
    }
}
