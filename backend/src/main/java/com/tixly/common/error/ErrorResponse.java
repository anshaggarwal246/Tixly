package com.tixly.common.error;

public record ErrorResponse(String code, String message, String traceId) {
}
