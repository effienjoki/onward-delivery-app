package com.onward.delivery.shared;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;

/**
 * Base for every API function. It does the parts every route needs, so no
 * route can forget them:
 *
 *   1. reads who is calling from the token,
 *   2. enforces the role: a route for riders refuses customers and the
 *      other way round (403),
 *   3. turns bad input into 400 and unexpected errors into 500, without
 *      leaking internal details to the caller.
 */
public abstract class ApiHandler implements RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse> {

    /** The Cognito group allowed to call this route (see {@link Roles}). */
    protected abstract String requiredGroup();

    protected abstract APIGatewayV2HTTPResponse handle(APIGatewayV2HTTPEvent event, Caller caller, Context context)
            throws Exception;

    @Override
    public final APIGatewayV2HTTPResponse handleRequest(APIGatewayV2HTTPEvent event, Context context) {
        try {
            Caller caller = Caller.from(event);
            if (!caller.isIn(requiredGroup())) {
                context.getLogger().log("Refused user " + caller.userId() + ": not in " + requiredGroup(), LogLevel.WARN);
                return Http.error(403, "Only " + requiredGroup() + " can do this");
            }
            return handle(event, caller, context);
        } catch (BadRequestException e) {
            return Http.error(400, e.getMessage());
        } catch (Exception e) {
            context.getLogger().log("Request failed: " + Errors.describe(e), LogLevel.ERROR);
            return Http.error(500, "Something went wrong. Please try again.");
        }
    }
}
