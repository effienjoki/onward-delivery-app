package com.onward.delivery.shared;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;

import static com.onward.delivery.shared.Items.n;
import static com.onward.delivery.shared.Items.s;

/**
 * Makes sure a piece of work with side effects (sending an email) runs once,
 * even though SQS and EventBridge may deliver the same event more than once.
 *
 * Each key moves through:
 *   (none) --claim--> IN_PROGRESS --complete--> DONE
 *                          |
 *                          +--release (work failed)--> (none), so a retry can run it again
 *
 * The claim is a conditional write, so two copies of the same event running
 * at the same moment cannot both win. An IN_PROGRESS claim expires after
 * {@code lockFor}, so a function that crashed mid-way does not block the
 * work forever. Records delete themselves via the table's TTL after
 * {@code keepFor}.
 */
public final class IdempotencyStore {

    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String DONE = "DONE";

    private final DynamoDbClient dynamoDb;
    private final String tableName;
    private final Duration lockFor;
    private final Duration keepFor;
    private final Clock clock;

    public IdempotencyStore(DynamoDbClient dynamoDb, String tableName) {
        this(dynamoDb, tableName, Duration.ofSeconds(60), Duration.ofDays(30), Clock.systemUTC());
    }

    IdempotencyStore(DynamoDbClient dynamoDb, String tableName, Duration lockFor, Duration keepFor, Clock clock) {
        this.dynamoDb = dynamoDb;
        this.tableName = tableName;
        this.lockFor = lockFor;
        this.keepFor = keepFor;
        this.clock = clock;
    }

    /**
     * Runs the work unless it already ran for this key.
     *
     * @return true if the work ran now, false if it had already been done
     * @throws IllegalStateException if another copy is running it right now (SQS retries later)
     */
    public boolean runOnce(String key, Runnable work) {
        if (!claim(key)) {
            return false;
        }
        try {
            work.run();
        } catch (RuntimeException e) {
            release(key);
            throw e;
        }
        complete(key);
        return true;
    }

    private boolean claim(String key) {
        long now = clock.instant().getEpochSecond();
        try {
            dynamoDb.putItem(PutItemRequest.builder()
                    .tableName(tableName)
                    .item(Map.of(
                            "id", s(key),
                            "status", s(IN_PROGRESS),
                            "lockedUntil", n(now + lockFor.toSeconds()),
                            "expiresAt", n(now + keepFor.toSeconds())))
                    .conditionExpression("attribute_not_exists(id) OR (#status = :inProgress AND lockedUntil < :now)")
                    .expressionAttributeNames(Map.of("#status", "status"))
                    .expressionAttributeValues(Map.of(":inProgress", s(IN_PROGRESS), ":now", n(now)))
                    .returnValuesOnConditionCheckFailure(ReturnValuesOnConditionCheckFailure.ALL_OLD)
                    .build());
            return true;
        } catch (ConditionalCheckFailedException e) {
            Map<String, AttributeValue> existing = e.hasItem() ? e.item() : Map.of();
            AttributeValue status = existing.get("status");
            if (status != null && DONE.equals(status.s())) {
                return false;
            }
            throw new IllegalStateException("Work for " + key + " is already in progress", e);
        }
    }

    private void complete(String key) {
        dynamoDb.updateItem(UpdateItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("id", s(key)))
                .updateExpression("SET #status = :done REMOVE lockedUntil")
                .expressionAttributeNames(Map.of("#status", "status"))
                .expressionAttributeValues(Map.of(":done", s(DONE)))
                .build());
    }

    private void release(String key) {
        dynamoDb.deleteItem(DeleteItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("id", s(key)))
                .build());
    }
}
