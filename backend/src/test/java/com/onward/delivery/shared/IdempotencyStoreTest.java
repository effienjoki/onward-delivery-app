package com.onward.delivery.shared;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdempotencyStoreTest {

    private final FakeTable table = new FakeTable();
    private final AtomicInteger emailsSent = new AtomicInteger();

    @Test
    void runsTheWorkTheFirstTime() {
        assertTrue(store(at(0)).runOnce("OrderPlaced#o-1", emailsSent::incrementAndGet));
        assertEquals(1, emailsSent.get());
    }

    @Test
    void skipsTheWorkWhenTheSameEventArrivesAgain() {
        store(at(0)).runOnce("OrderPlaced#o-1", emailsSent::incrementAndGet);

        assertFalse(store(at(5)).runOnce("OrderPlaced#o-1", emailsSent::incrementAndGet));
        assertEquals(1, emailsSent.get());
    }

    @Test
    void failedWorkCanBeRetried() {
        assertThrows(IllegalStateException.class, () -> store(at(0)).runOnce("OrderPlaced#o-1", () -> {
            throw new IllegalStateException("SNS is down");
        }));

        assertTrue(store(at(5)).runOnce("OrderPlaced#o-1", emailsSent::incrementAndGet));
        assertEquals(1, emailsSent.get());
    }

    @Test
    void aSecondCopyRunningAtTheSameTimeIsTurnedAway() {
        table.items.put("OrderPlaced#o-1", inProgressUntil(60));

        assertThrows(IllegalStateException.class,
                () -> store(at(10)).runOnce("OrderPlaced#o-1", emailsSent::incrementAndGet));
        assertEquals(0, emailsSent.get());
    }

    @Test
    void aClaimLeftByACrashedFunctionExpires() {
        table.items.put("OrderPlaced#o-1", inProgressUntil(60));

        assertTrue(store(at(61)).runOnce("OrderPlaced#o-1", emailsSent::incrementAndGet));
        assertEquals(1, emailsSent.get());
    }

    private IdempotencyStore store(Clock clock) {
        return new IdempotencyStore(table, "onward-test-rider-alerts", Duration.ofSeconds(60), Duration.ofDays(30), clock);
    }

    private static Clock at(long epochSecond) {
        return Clock.fixed(Instant.ofEpochSecond(epochSecond), ZoneOffset.UTC);
    }

    private static Map<String, AttributeValue> inProgressUntil(long epochSecond) {
        return new HashMap<>(Map.of(
                "status", AttributeValue.fromS("IN_PROGRESS"),
                "lockedUntil", AttributeValue.fromN(Long.toString(epochSecond))));
    }

    /** In-memory stand-in for the table that applies the store's condition. */
    private static final class FakeTable implements DynamoDbClient {

        final Map<String, Map<String, AttributeValue>> items = new HashMap<>();

        @Override
        public PutItemResponse putItem(PutItemRequest request) {
            String id = request.item().get("id").s();
            long now = Long.parseLong(request.expressionAttributeValues().get(":now").n());
            Map<String, AttributeValue> existing = items.get(id);
            boolean expiredClaim = existing != null
                    && "IN_PROGRESS".equals(existing.get("status").s())
                    && Long.parseLong(existing.get("lockedUntil").n()) < now;
            if (existing != null && !expiredClaim) {
                throw ConditionalCheckFailedException.builder().item(existing).message("condition failed").build();
            }
            items.put(id, new HashMap<>(request.item()));
            return PutItemResponse.builder().build();
        }

        @Override
        public UpdateItemResponse updateItem(UpdateItemRequest request) {
            Map<String, AttributeValue> item = items.get(request.key().get("id").s());
            item.put("status", request.expressionAttributeValues().get(":done"));
            item.remove("lockedUntil");
            return UpdateItemResponse.builder().build();
        }

        @Override
        public DeleteItemResponse deleteItem(DeleteItemRequest request) {
            items.remove(request.key().get("id").s());
            return DeleteItemResponse.builder().build();
        }

        @Override
        public String serviceName() {
            return "dynamodb";
        }

        @Override
        public void close() {
        }
    }
}
