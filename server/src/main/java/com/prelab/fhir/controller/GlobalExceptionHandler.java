package com.prelab.fhir.controller;

import com.prelab.fhir.search.SearchParameterParser;
import com.prelab.fhir.util.OperationOutcomeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final MediaType FHIR_JSON = MediaType.parseMediaType("application/fhir+json; charset=utf-8");

    @ExceptionHandler(SearchParameterParser.UnknownSearchParameterException.class)
    public ResponseEntity<Map<String, Object>> handleUnknownSearchParam(
            SearchParameterParser.UnknownSearchParameterException ex) {
        return respond(HttpStatus.BAD_REQUEST, "invalid", ex.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleBadJson(HttpMessageNotReadableException ex) {
        return respond(HttpStatus.BAD_REQUEST, "invalid", "Invalid JSON: " + ex.getMostSpecificCause().getMessage());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleUnsupportedMedia(HttpMediaTypeNotSupportedException ex) {
        return respond(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "not-supported",
            "Unsupported Content-Type. Use application/fhir+json or application/json");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return respond(HttpStatus.METHOD_NOT_ALLOWED, "not-supported",
            "HTTP method " + ex.getMethod() + " is not supported for this endpoint");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handlePayloadTooLarge(MaxUploadSizeExceededException ex) {
        return respond(HttpStatus.PAYLOAD_TOO_LARGE, "too-costly", "Request payload exceeds maximum size of 1 MB");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception ex) {
        log.error("Unhandled exception", ex);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "exception", "Internal server error");
    }

    private ResponseEntity<Map<String, Object>> respond(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status)
            .contentType(FHIR_JSON)
            .body(OperationOutcomeBuilder.error(code, message));
    }
}
