package pl.piomin.services.travel.api;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import pl.piomin.services.travel.service.TripException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(TripException.class)
    ProblemDetail handle(TripException e) {
        return ProblemDetail.forStatusAndDetail(e.getStatus(), e.getMessage());
    }

}
