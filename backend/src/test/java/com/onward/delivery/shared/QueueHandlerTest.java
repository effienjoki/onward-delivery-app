package com.onward.delivery.shared;

import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QueueHandlerTest {

    private static final LambdaLogger SILENT = new LambdaLogger() {
        @Override
        public void log(String message) {
        }

        @Override
        public void log(byte[] message) {
        }
    };

    @Test
    void reportsOnlyTheFailedMessagesSoOnlyThoseAreRetried() {
        SQSEvent event = eventWith("m1", "m2", "m3");
        List<String> handled = new ArrayList<>();

        SQSBatchResponse response = QueueHandler.processEach(event, SILENT, message -> {
            if (message.getMessageId().equals("m2")) {
                throw new IllegalStateException("SES is down");
            }
            handled.add(message.getMessageId());
        });

        assertEquals(List.of("m1", "m3"), handled);
        assertEquals(1, response.getBatchItemFailures().size());
        assertEquals("m2", response.getBatchItemFailures().get(0).getItemIdentifier());
    }

    @Test
    void reportsNoFailuresWhenEverythingWorks() {
        SQSBatchResponse response = QueueHandler.processEach(eventWith("m1", "m2"), SILENT, message -> {
        });
        assertEquals(0, response.getBatchItemFailures().size());
    }

    private static SQSEvent eventWith(String... ids) {
        List<SQSEvent.SQSMessage> messages = new ArrayList<>();
        for (String id : ids) {
            SQSEvent.SQSMessage message = new SQSEvent.SQSMessage();
            message.setMessageId(id);
            message.setBody("{}");
            messages.add(message);
        }
        SQSEvent event = new SQSEvent();
        event.setRecords(messages);
        return event;
    }
}
