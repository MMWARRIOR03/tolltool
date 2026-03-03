package com.example.tollTool.service;

/**
 * Exception thrown during payment processing operations.
 */
public class PaymentProcessingException extends RuntimeException {
    
    /**
     * Constructs a new payment processing exception with the specified detail message.
     * @param message the detail message
     */
    public PaymentProcessingException(String message) {
        super(message);
    }
    
    /**
     * Constructs a new payment processing exception with the specified detail message and cause.
     * @param message the detail message
     * @param cause the cause
     */
    public PaymentProcessingException(String message, Throwable cause) {
        super(message, cause);
    }
    
    /**
     * Constructs a new payment processing exception with the specified cause.
     * @param cause the cause
     */
    public PaymentProcessingException(Throwable cause) {
        super(cause);
    }
}