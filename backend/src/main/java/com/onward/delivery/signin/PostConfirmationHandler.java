package com.onward.delivery.signin;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.logging.LogLevel;
import com.onward.delivery.shared.Aws;
import com.onward.delivery.shared.Env;
import com.onward.delivery.shared.Errors;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminAddUserToGroupRequest;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.AlreadyExistsException;
import software.amazon.awssdk.services.sesv2.model.CreateEmailIdentityRequest;

import java.util.Map;

/**
 * Cognito calls this right after someone confirms their sign-up email.
 *
 * Only customers sign themselves up (riders are created by the template), so
 * everyone arriving here is put in the "customers" group. That group is what
 * the API checks before letting someone place an order.
 *
 * The event is read as a plain map and returned unchanged, which is what
 * Cognito expects from a post-confirmation trigger.
 */
public class PostConfirmationHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {

    private static final String CONFIRM_SIGN_UP = "PostConfirmation_ConfirmSignUp";

    private static final CognitoIdentityProviderClient COGNITO = Aws.cognito();
    private static final SesV2Client SES = Aws.ses();
    private static final String CUSTOMERS_GROUP = Env.required("CUSTOMERS_GROUP");
    private static final boolean VERIFY_IN_SES = Boolean.parseBoolean(Env.required("VERIFY_CUSTOMER_EMAILS_IN_SES"));

    @Override
    public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
        LambdaLogger logger = context.getLogger();

        // The same trigger also fires after "forgot password"; only new sign-ups matter here.
        if (!CONFIRM_SIGN_UP.equals(event.get("triggerSource"))) {
            return event;
        }

        String userPoolId = (String) event.get("userPoolId");
        String userName = (String) event.get("userName");

        // If this fails, the exception makes Cognito report the failure, rather
        // than leaving a customer who can sign in but cannot order.
        COGNITO.adminAddUserToGroup(AdminAddUserToGroupRequest.builder()
                .userPoolId(userPoolId)
                .username(userName)
                .groupName(CUSTOMERS_GROUP)
                .build());
        logger.log("User " + userName + " added to " + CUSTOMERS_GROUP, LogLevel.INFO);

        if (VERIFY_IN_SES) {
            requestSesVerification(emailOf(event), logger);
        }
        return event;
    }

    /**
     * While SES is in its sandbox it only delivers to verified addresses, so
     * the customer gets an AWS verification link. Failing here must not block
     * the sign-up, so errors are logged, not thrown.
     */
    private static void requestSesVerification(String email, LambdaLogger logger) {
        if (email == null) {
            logger.log("No email on the confirmed user; skipping SES verification", LogLevel.WARN);
            return;
        }
        try {
            SES.createEmailIdentity(CreateEmailIdentityRequest.builder().emailIdentity(email).build());
            logger.log("SES verification email requested for the new customer", LogLevel.INFO);
        } catch (AlreadyExistsException e) {
            logger.log("Customer email is already known to SES", LogLevel.INFO);
        } catch (Exception e) {
            logger.log("Could not request SES verification: " + Errors.describe(e), LogLevel.WARN);
        }
    }

    @SuppressWarnings("unchecked")
    private static String emailOf(Map<String, Object> event) {
        Object request = event.get("request");
        if (!(request instanceof Map<?, ?> requestMap)) {
            return null;
        }
        Object attributes = requestMap.get("userAttributes");
        if (!(attributes instanceof Map<?, ?> attributeMap)) {
            return null;
        }
        Object email = ((Map<String, Object>) attributeMap).get("email");
        return email instanceof String text ? text : null;
    }
}
