package it.pagopa.posgw.transactions.handler.exceptionhandler

import it.pagopa.generated.posgw.transactions.handler.model.ProblemJsonDto
import it.pagopa.posgw.common.utils.LogTracingUtils
import it.pagopa.posgw.transactions.handler.exception.ApiError
import it.pagopa.posgw.transactions.handler.exception.RestApiException
import it.pagopa.posgw.transactions.handler.exception.SessionDelayPublishException
import it.pagopa.posgw.transactions.handler.exception.SessionRedisSaveException
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

/**
 * Exception handler used to output a custom message in case an incoming request is invalid or an
 * api encounter an error and throw an RestApiException
 */
@RestControllerAdvice
class ExceptionHandler {

    val logger: Logger = LoggerFactory.getLogger(javaClass.name)

    /** RestApiException exception handler */
    @ExceptionHandler(RestApiException::class)
    fun handleException(e: RestApiException): ResponseEntity<ProblemJsonDto> {
        logFailure(e)
        return toResponse(e)
    }

    /** ApiError exception handler */
    @ExceptionHandler(ApiError::class)
    fun handleException(e: ApiError): ResponseEntity<ProblemJsonDto> {
        logFailure(e)
        return toResponse(e.toRestException())
    }

    @ExceptionHandler(SessionRedisSaveException::class)
    fun handleException(e: SessionRedisSaveException): ResponseEntity<ProblemJsonDto> {
        LogTracingUtils.loggerTracingUtils()
            .details(
                mapOf(
                    "organization_fiscal_code" to e.ciFiscalCode,
                    "psp_id" to e.pspId,
                    "session_id" to e.sessionId,
                ))
            .dependency(LogTracingUtils.REDIS_DEPENDENCY)
            .failure()
            .logError(logger, "Pos session save on Redis failed")

        return toResponse(e.toRestException())
    }

    @ExceptionHandler(SessionDelayPublishException::class)
    fun handleException(e: SessionDelayPublishException): ResponseEntity<ProblemJsonDto> {
        LogTracingUtils.loggerTracingUtils()
            .details(
                mapOf(
                    "organization_fiscal_code" to e.ciFiscalCode,
                    "psp_id" to e.pspId,
                    "session_id" to e.sessionId))
            .failure()
            .logError(logger, "POS session expiration message publish failed")

        return toResponse(e.toRestException())
    }

    private fun logFailure(e: Exception) {
        LogTracingUtils.loggerTracingUtils()
            .failure()
            .logWithStackTrace(
                logger,
                e,
                "Exception processing request",
            )
    }

    private fun toResponse(e: RestApiException): ResponseEntity<ProblemJsonDto> =
        problem(e.httpStatusCode.value(), e.title, e.description)

    private fun problem(
        status: Int,
        title: String,
        detail: String
    ): ResponseEntity<ProblemJsonDto> =
        ResponseEntity.status(status)
            .body(ProblemJsonDto(title = title, status = status, detail = detail))
}
