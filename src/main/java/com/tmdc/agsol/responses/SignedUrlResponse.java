package com.tmdc.agsol.responses;

/** A short-lived URL the browser uses directly against storage; storagePath is set for uploads. */
public record SignedUrlResponse(String url, String storagePath) {
}
