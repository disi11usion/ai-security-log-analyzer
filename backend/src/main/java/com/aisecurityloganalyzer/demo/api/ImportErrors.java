package com.aisecurityloganalyzer.demo.api;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;

@RestControllerAdvice(assignableTypes = {DemoController.class, TextImportController.class})
class ImportErrors {
    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ProblemDetail databaseFailure(RuntimeException failure) {
        if (failure instanceof DataAccessException data && data.getMostSpecificCause() instanceof SQLException sql
                && "22P02".equals(sql.getSQLState())) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid source IP address.");
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "BATCH_STORAGE_UNAVAILABLE");
    }
}
