package com.inception.volume.collector.client;

/**
 * Thrown when the Meltwater Search API returns HTTP 400 with errorCode 2001
 * ("too many documents"), which is the signal to split the time range.
 */
public class TooManyDocumentsException extends RuntimeException {
    public TooManyDocumentsException(String message) {
        super(message);
    }
}
