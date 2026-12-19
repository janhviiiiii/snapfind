package com.snapfind.web;

import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
class Errors {
    private static ResponseEntity<Map<String, String>> say(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }

    @ExceptionHandler
    ResponseEntity<?> bad(IllegalArgumentException e) {
        return say(HttpStatus.BAD_REQUEST, e.getMessage() == null ? "That didn't work" : e.getMessage());
    }

    /** Such as a kind that doesn't exist. The original message would name the code behind it. */
    @ExceptionHandler
    ResponseEntity<?> unreadable(TypeMismatchException e) {
        return say(HttpStatus.BAD_REQUEST, "That address isn't valid");
    }

    @ExceptionHandler
    ResponseEntity<?> wait(IllegalStateException e) {
        return say(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<?> missing(NoSuchElementException e) {
        return say(HttpStatus.NOT_FOUND, "That isn't here any more");
    }

    @ExceptionHandler
    ResponseEntity<?> tooBig(MaxUploadSizeExceededException e) {
        return say(HttpStatus.CONTENT_TOO_LARGE, "Files can be up to 25 MB each");
    }
}
