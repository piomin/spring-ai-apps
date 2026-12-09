package pl.piomin.services.travel.service;

import org.springframework.http.HttpStatus;

/**
 * A failure of a trip request, mapped to a Problem Details response with the given status.
 */
public class TripException extends RuntimeException {

    private final HttpStatus status;

    private TripException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static TripException badRequest(String message) {
        return new TripException(HttpStatus.BAD_REQUEST, message);
    }

    public static TripException notFound(String message) {
        return new TripException(HttpStatus.NOT_FOUND, message);
    }

    public static TripException unprocessable(String message) {
        return new TripException(HttpStatus.UNPROCESSABLE_CONTENT, message);
    }

    public HttpStatus getStatus() {
        return status;
    }

}
