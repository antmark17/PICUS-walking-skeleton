package it.picus.geocoding.infrastructure;

import java.util.Map;

/** Thin HTTP seam, so the service is tested with canned answers and no credits are ever spent in tests. */
public interface GeoapifyTransport {

    /** @param status HTTP status; {@code body} may be empty. */
    record Response(int status, String body) {}

    class TransportTimeoutException extends Exception {
        public TransportTimeoutException() { super("timeout"); }
    }

    class TransportIoException extends Exception {
        public TransportIoException() { super("i/o error"); }
    }

    /** @param params query parameters WITHOUT the api key (the transport adds it and never logs it) */
    Response search(Map<String, String> params) throws TransportTimeoutException, TransportIoException;
}
