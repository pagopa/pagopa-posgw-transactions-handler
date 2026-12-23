package it.pagopa.posgw.transactions.handler.exception

import org.springframework.http.HttpStatusCode

class SessionDelayPublishException(
    val ciFiscalCode: String,
    val pspId: String,
    val sessionId: String
) : ApiError("Failed to publish session command message with delay") {
    override fun toRestException(): RestApiException {
        return RestApiException(
            httpStatusCode = HttpStatusCode.valueOf(500),
            title = "Session Delay Publish Error",
            description = "Failed to publish session command message with delay")
    }
}
