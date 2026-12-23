package it.pagopa.posgw.transactions.handler.exception

import org.springframework.http.HttpStatusCode

class SessionRedisSaveException(
    val ciFiscalCode: String,
    val pspId: String,
    val sessionId: String
) : ApiError("Failed to save session to Redis") {
    override fun toRestException(): RestApiException {
        return RestApiException(
            httpStatusCode = HttpStatusCode.valueOf(500),
            title = "Session Redis Save Error",
            description = "Failed to save session to Redis")
    }
}
