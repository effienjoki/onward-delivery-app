package com.onward.delivery.shared;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CallerTest {

    @Test
    void readsOneGroupInTheFormatHttpApisSend() {
        assertEquals(Set.of("customers"), Caller.parseGroups("[customers]"));
    }

    @Test
    void readsSeveralGroups() {
        assertEquals(Set.of("customers", "riders"), Caller.parseGroups("[customers riders]"));
        assertEquals(Set.of("customers", "riders"), Caller.parseGroups("[\"customers\",\"riders\"]"));
    }

    @Test
    void noGroupsMeansEmptySet() {
        assertEquals(Set.of(), Caller.parseGroups(null));
        assertEquals(Set.of(), Caller.parseGroups(""));
        assertEquals(Set.of(), Caller.parseGroups("[]"));
    }

    @Test
    void buildsCallerFromTokenClaims() {
        Caller caller = Caller.from(eventWithClaims(Map.of(
                "sub", "3f2b1c9e-8d4a-4f6e-9b7a-1c2d3e4f5a6b",
                "cognito:groups", "[riders]")));

        assertEquals("3f2b1c9e-8d4a-4f6e-9b7a-1c2d3e4f5a6b", caller.userId());
        assertTrue(caller.isIn(Roles.RIDERS));
        assertFalse(caller.isIn(Roles.CUSTOMERS));
    }

    @Test
    void refusesARequestWithoutClaims() {
        assertThrows(IllegalStateException.class, () -> Caller.from(new APIGatewayV2HTTPEvent()));
    }

    static APIGatewayV2HTTPEvent eventWithClaims(Map<String, String> claims) {
        APIGatewayV2HTTPEvent.RequestContext.Authorizer.JWT jwt = new APIGatewayV2HTTPEvent.RequestContext.Authorizer.JWT();
        jwt.setClaims(claims);
        APIGatewayV2HTTPEvent.RequestContext.Authorizer authorizer = new APIGatewayV2HTTPEvent.RequestContext.Authorizer();
        authorizer.setJwt(jwt);
        APIGatewayV2HTTPEvent.RequestContext context = new APIGatewayV2HTTPEvent.RequestContext();
        context.setAuthorizer(authorizer);
        APIGatewayV2HTTPEvent event = new APIGatewayV2HTTPEvent();
        event.setRequestContext(context);
        return event;
    }
}
