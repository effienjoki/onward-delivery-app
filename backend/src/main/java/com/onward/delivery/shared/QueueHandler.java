package com.onward.delivery.shared;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.amazonaws.services.lambda.runtime.events.SQSEvent.SQSMessage;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * Base for every function fed by an SQS queue.
 *
 * Lambda hands over up to 10 messages at once. Each message is handled on its
 * own: if one fails, only that one is reported back (ReportBatchItemFailures
 * in the template), so SQS retries just that message and the others are not
 * repeated. After 5 failed tries SQS moves it to the dead-letter queue.
 */
public abstract class QueueHandler implements RequestHandler<SQSEvent, SQSBatchResponse> {

    protected abstract void handleMessage(SQSMessage message, LambdaLogger logger) throws Exception;

    @Override
    public final SQSBatchResponse handleRequest(SQSEvent event, Context context) {
        LambdaLogger logger = context.getLogger();
        return processEach(event, logger, message -> handleMessage(message, logger));
    }

    /** Runs the handler for every message and collects the IDs of the ones that failed. */
    static SQSBatchResponse processEach(SQSEvent event, LambdaLogger logger, MessageHandler handler) {
        List<SQSBatchResponse.BatchItemFailure> failures = new ArrayList<>();
        for (SQSMessage message : event.getRecords()) {
            try {
                handler.handle(message);
            } catch (Exception e) {
                logger.log("Message " + message.getMessageId() + " failed, SQS will retry it: "
                        + Errors.describe(e), LogLevel.ERROR);
                failures.add(new SQSBatchResponse.BatchItemFailure(message.getMessageId()));
            }
        }
        return new SQSBatchResponse(failures);
    }

    @FunctionalInterface
    interface MessageHandler {
        void handle(SQSMessage message) throws Exception;
    }
}
