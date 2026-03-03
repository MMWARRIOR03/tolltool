package com.example.tollTool.entity;

/**
 * Enumeration representing the type of dispute
 */
public enum DisputeType {
    INCORRECT_TOLL_AMOUNT,
    WRONG_ROUTE_CALCULATION,
    GPS_MALFUNCTION,
    DUPLICATE_CHARGE,
    PAYMENT_ISSUE,
    TECHNICAL_ERROR,
    OTHER
}