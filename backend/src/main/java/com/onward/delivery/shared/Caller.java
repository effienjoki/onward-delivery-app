package com.onward.delivery.shared;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Who is calling the API, read from the Cognito token.
 *
 * The API's JWT authorizer has already checked the token is genuine, unexpired
 * and issued to our app, so its claims can be trusted here.
 *
 * @param userId the Cognito user ID ("sub"), which never changes
 * @param groups the Cognito groups the user is in
 */
public record Caller(String userId, Set<String> groups) {

    public static Caller from(APIGatewayV2HTTPEvent event) {
        Map<String, String> claims = claimsOf(event);
        String userId = claims.get("sub");
        if (userId == null || userId.isBlank()) {
            throw new IllegalStateException("Token has no sub claim");
        }
        return new Caller(userId, parseGroups(claims.get("cognito:groups")));
    }

    public boolean isIn(String group) {
        return groups.contains(group);
    }

    /**
     * HTTP APIs pass list claims as one string, for example "[customers]"
     * or "[customers riders]". This turns it back into a set.
     */
    static Set<String> parseGroups(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        String inner = raw.strip();
        if (inner.startsWith("[") && inner.endsWith("]")) {
            inner = inner.substring(1, inner.length() - 1);
        }
        return Arrays.stream(inner.split("[\\s,]+"))
                .map(group -> group.replace("\"", "").strip())
                .filter(group -> !group.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    private static Map<String, String> claimsOf(APIGatewayV2HTTPEvent event) {
        if (event.getRequestContext() == null
                || event.getRequestContext().getAuthorizer() == null
                || event.getRequestContext().getAuthorizer().getJwt() == null
                || event.getRequestContext().getAuthorizer().getJwt().getClaims() == null) {
            throw new IllegalStateException("Request has no JWT claims; is the route missing the authorizer?");
        }
        return event.getRequestContext().getAuthorizer().getJwt().getClaims();
    }
}
