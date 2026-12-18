package com.lenshub.dto;

public record ReturnReportResponse(
    String from,
    String to,
    int totalReturned,
    int lateReturned,
    int lateRate,
    long revenue) {}
