package com.authvane.spring.connector.client;

import org.jspecify.annotations.Nullable;

/** Failure of a call to the Authvane service API. A status of 0 means Authvane could not be reached. */
public class AuthvaneClientException extends RuntimeException {

    private final int status;
    private final @Nullable String responseBody;

    public AuthvaneClientException(int status, @Nullable String responseBody, String message, @Nullable Throwable cause) {
        super(message, cause);
        this.status = status;
        this.responseBody = responseBody;
    }

    public static AuthvaneClientException unreachable(Throwable cause) {
        return new AuthvaneClientException(0, null, "Authvane could not be reached: " + cause.getMessage(), cause);
    }

    public static AuthvaneClientException fromStatus(int status, @Nullable String responseBody) {
        return new AuthvaneClientException(status, responseBody, "Authvane responded with status " + status, null);
    }

    public int status() {
        return status;
    }

    public @Nullable String responseBody() {
        return responseBody;
    }

    public boolean isRetryable() {
        return status == 0 || status == 408 || status == 429 || status >= 500;
    }
}
