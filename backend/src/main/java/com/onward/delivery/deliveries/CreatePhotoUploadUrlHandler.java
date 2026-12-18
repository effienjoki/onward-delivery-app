package com.onward.delivery.deliveries;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;
import com.onward.delivery.shared.ApiHandler;
import com.onward.delivery.shared.Aws;
import com.onward.delivery.shared.BadRequestException;
import com.onward.delivery.shared.Caller;
import com.onward.delivery.shared.Env;
import com.onward.delivery.shared.Http;
import com.onward.delivery.shared.Roles;
import com.onward.delivery.shared.Validation;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

import java.time.Duration;
import java.util.Map;

import static com.onward.delivery.shared.Items.s;

/**
 * POST /deliveries/{orderId}/photo-upload - a rider asks to upload the photo.
 *
 * Returns a presigned URL: a link, signed with this function's permission,
 * that allows exactly one thing - a PUT of a JPEG to one key in the private
 * bucket - for 5 minutes. The rider's browser uploads straight to S3, so the
 * photo never passes through our code. S3 then reports the upload, and
 * CompleteDeliveryHandler marks the delivery delivered.
 */
public class CreatePhotoUploadUrlHandler extends ApiHandler {

    private static final Duration LINK_LIFETIME = Duration.ofMinutes(5);
    private static final String CONTENT_TYPE = "image/jpeg";

    private static final DynamoDbClient DYNAMO_DB = Aws.dynamoDb();
    private static final S3Presigner PRESIGNER = Aws.s3Presigner();
    private static final String DELIVERIES_TABLE = Env.required("DELIVERIES_TABLE");
    private static final String PHOTO_BUCKET = Env.required("PHOTO_BUCKET");

    @Override
    protected String requiredGroup() {
        return Roles.RIDERS;
    }

    @Override
    protected APIGatewayV2HTTPResponse handle(APIGatewayV2HTTPEvent event, Caller caller, Context context) {
        String orderId = event.getPathParameters() == null ? null : event.getPathParameters().get("orderId");
        if (!Validation.isUuid(orderId)) {
            throw new BadRequestException("orderId must be a valid order ID");
        }

        Map<String, AttributeValue> delivery = DYNAMO_DB.getItem(GetItemRequest.builder()
                .tableName(DELIVERIES_TABLE)
                .key(Map.of("orderId", s(orderId)))
                .consistentRead(true)
                .build()).item();
        if (delivery == null || delivery.isEmpty()) {
            return Http.error(404, "No delivery found for this order");
        }
        if (!DeliveryStatus.AWAITING_PHOTO.equals(delivery.get("status").s())) {
            return Http.error(409, "This order has already been delivered");
        }

        PhotoKey key = new PhotoKey(orderId, caller.userId());
        PresignedPutObjectRequest upload = PRESIGNER.presignPutObject(presign -> presign
                .signatureDuration(LINK_LIFETIME)
                .putObjectRequest(put -> put
                        .bucket(PHOTO_BUCKET)
                        .key(key.value())
                        .contentType(CONTENT_TYPE)));

        context.getLogger().log("Upload link issued to rider " + caller.userId() + " for order " + orderId, LogLevel.INFO);
        return Http.json(200, Map.of(
                "uploadUrl", upload.url().toString(),
                "method", "PUT",
                "contentType", CONTENT_TYPE,
                "expiresInSeconds", LINK_LIFETIME.toSeconds()));
    }
}
