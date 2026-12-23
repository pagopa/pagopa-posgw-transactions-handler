package it.pagopa.posgw.transactions.handler.exceptionhandler

import it.pagopa.posgw.transactions.handler.exception.RestApiException
import it.pagopa.posgw.transactions.handler.exception.SessionDelayPublishException
import it.pagopa.posgw.transactions.handler.exception.SessionRedisSaveException
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

class ExceptionHandlerTest {

    private val exceptionHandler = ExceptionHandler()

    @Test
    fun `Should handle a RestApiException`() {
        val response =
            exceptionHandler.handleException(
                RestApiException(
                    httpStatusCode = HttpStatus.NOT_FOUND,
                    title = "Not Found",
                    description = "The requested resource was not found"))

        assertEquals(HttpStatus.NOT_FOUND, response.statusCode)
        assertEquals(404, response.body?.status)
        assertEquals("Not Found", response.body?.title)
        assertEquals("The requested resource was not found", response.body?.detail)
    }

    @Test
    fun `Should handle a SessionRedisSaveException as internal server error`() {
        val response =
            exceptionHandler.handleException(
                SessionRedisSaveException(
                    ciFiscalCode = "80001230456", pspId = "PSP_001", sessionId = "session-id"))

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.statusCode)
        assertEquals(500, response.body?.status)
        assertEquals("Session Redis Save Error", response.body?.title)
        assertEquals("Failed to save session to Redis", response.body?.detail)
    }

    @Test
    fun `Should handle a SessionDelayPublishException as internal server error`() {
        val response =
            exceptionHandler.handleException(
                SessionDelayPublishException(
                    ciFiscalCode = "80001230456", pspId = "PSP_001", sessionId = "session-id"))

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.statusCode)
        assertEquals(500, response.body?.status)
        assertEquals("Session Delay Publish Error", response.body?.title)
        assertEquals("Failed to publish session command message with delay", response.body?.detail)
    }
}
