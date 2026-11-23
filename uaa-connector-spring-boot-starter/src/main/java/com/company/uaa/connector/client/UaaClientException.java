package com.company.uaa.connector.client;

import org.jspecify.annotations.Nullable;

/** Failure of a call to the UAA service API. A status of 0 means UAA could not be reached. */
public class UaaClientException extends RuntimeException {

    private final int status;
    private final @Nullable String responseBody;

    public UaaClientException(int status, @Nullable String responseBody, String message, @Nullable Throwable cause) {
        super(message, cause);
        this.status = status;
        this.responseBody = responseBody;
    }

    public static UaaClientException unreachable(Throwable cause) {
        return new UaaClientException(0, null, "UAA could not be reached: " + cause.getMessage(), cause);
    }

    public static UaaClientException fromStatus(int status, @Nullable String responseBody) {
        return new UaaClientException(status, responseBody, "UAA responded with status " + status, null);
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
