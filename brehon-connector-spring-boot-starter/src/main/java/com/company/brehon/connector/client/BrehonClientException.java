package com.company.brehon.connector.client;

import org.jspecify.annotations.Nullable;

/** Failure of a call to the Brehon service API. A status of 0 means Brehon could not be reached. */
public class BrehonClientException extends RuntimeException {

    private final int status;
    private final @Nullable String responseBody;

    public BrehonClientException(int status, @Nullable String responseBody, String message, @Nullable Throwable cause) {
        super(message, cause);
        this.status = status;
        this.responseBody = responseBody;
    }

    public static BrehonClientException unreachable(Throwable cause) {
        return new BrehonClientException(0, null, "Brehon could not be reached: " + cause.getMessage(), cause);
    }

    public static BrehonClientException fromStatus(int status, @Nullable String responseBody) {
        return new BrehonClientException(status, responseBody, "Brehon responded with status " + status, null);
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
