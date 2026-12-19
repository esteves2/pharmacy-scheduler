package com.farmacia.scheduler.api;

import org.springframework.web.server.ResponseStatusException;
import com.farmacia.scheduler.api.dto.ValidationMessageResponse;
import com.farmacia.scheduler.service.exception.ScheduleAlreadyExistsException;
import com.farmacia.scheduler.service.exception.ScheduleAlreadyPublishedException;
import com.farmacia.scheduler.service.exception.ScheduleHasValidationErrorsException;
import com.farmacia.scheduler.service.exception.ScheduleNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ScheduleNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(ScheduleNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(ScheduleAlreadyExistsException.class)
    public ResponseEntity<Map<String, String>> handleAlreadyExists(ScheduleAlreadyExistsException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(ScheduleAlreadyPublishedException.class)
    public ResponseEntity<Map<String, String>> handleAlreadyPublished(ScheduleAlreadyPublishedException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    /**
     * Controllers throw ResponseStatusException with a Portuguese reason ("O turno fixo deve ter
     * entre 4 e 8 horas"). Spring's default error body drops the reason, so the UI could only show
     * a status code; return it as {"message": ...} like the other handlers. Decision 041.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException ex) {
        String reason = ex.getReason() != null ? ex.getReason() : "";
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", reason));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(ScheduleHasValidationErrorsException.class)
    public ResponseEntity<Map<String, Object>> handleValidationErrors(ScheduleHasValidationErrorsException ex) {
        List<ValidationMessageResponse> errors = ex.getErrors().stream()
                .map(vm -> new ValidationMessageResponse(
                        vm.getSeverity().name(), vm.getDate(), vm.getHour(), vm.getMessage()))
                .collect(Collectors.toList());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", ex.getMessage());
        body.put("errors", errors);
        return ResponseEntity.status(422).body(body);
    }
}
