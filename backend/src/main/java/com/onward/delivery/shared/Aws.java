package com.onward.delivery.shared;

import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sns.SnsClient;

/**
 * Builds AWS clients. Handlers keep them in static fields, so each client is
 * built once when the function starts (and captured in the SnapStart
 * snapshot), not on every request. Region and credentials come from the
 * Lambda environment; nothing is hard-coded.
 */
public final class Aws {

    private Aws() {
    }

    public static DynamoDbClient dynamoDb() {
        return DynamoDbClient.builder().httpClient(UrlConnectionHttpClient.create()).build();
    }

    public static SnsClient sns() {
        return SnsClient.builder().httpClient(UrlConnectionHttpClient.create()).build();
    }

    public static SesV2Client ses() {
        return SesV2Client.builder().httpClient(UrlConnectionHttpClient.create()).build();
    }

    public static CognitoIdentityProviderClient cognito() {
        return CognitoIdentityProviderClient.builder().httpClient(UrlConnectionHttpClient.create()).build();
    }

    /** Signs upload links locally; it makes no network call. */
    public static S3Presigner s3Presigner() {
        return S3Presigner.create();
    }
}
