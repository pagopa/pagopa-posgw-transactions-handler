package it.pagopa.posgw.transactions.handler.services

import it.pagopa.generated.posgw.transactions.handler.model.PosSessionRequestDto
import it.pagopa.generated.posgw.transactions.handler.model.PosSessionResponseDto
import it.pagopa.posgw.common.documents.v1.sessions.data.SessionInitializedData
import it.pagopa.posgw.common.documents.v1.sessions.events.SessionInitializedEvent
import it.pagopa.posgw.common.domain.v1.sessions.SessionStatus
import it.pagopa.posgw.common.repositories.redis.v1.PaymentSession
import it.pagopa.posgw.common.repositories.redis.v1.PaymentSessionTemplateWrapper
import it.pagopa.posgw.common.utils.LogTracingUtils
import it.pagopa.posgw.transactions.handler.exception.SessionDelayPublishException
import it.pagopa.posgw.transactions.handler.exception.SessionRedisSaveException
import it.pagopa.posgw.transactions.handler.mappers.toSessionInitializedData
import it.pagopa.posgw.transactions.handler.queues.publisher.SessionExpirePublisher
import it.pagopa.posgw.transactions.handler.repositories.SessionsEventStoreRepository
import java.time.Duration
import java.time.ZoneOffset
import java.util.UUID
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono

@Service
class TransactionService(
    val sessionsEventStoreRepository: SessionsEventStoreRepository<SessionInitializedData>,
    val paymentSessionRedisTemplate: PaymentSessionTemplateWrapper,
    val sessionExpirePublisher: SessionExpirePublisher,
    @Value($$"${session.initialize.ttl.minutes}") val initSessionTtl: Long
) {

    val logger: Logger = LoggerFactory.getLogger(TransactionService::class.java)

    /**
     * Creates a new payment session and saves it in the event store and redis.
     *
     * @param xCorrelationId the correlation ID for tracing
     * @param posSessionRequestDto the request DTO containing session details
     * @return a Mono emitting the response DTO with the created session ID
     */
    fun posGatewayPostPaymentSession(
        xCorrelationId: UUID,
        posSessionRequestDto: PosSessionRequestDto
    ): Mono<PosSessionResponseDto> =
        Mono.just(posSessionRequestDto)
            .map {
                // Write the event of initSession in the event store
                SessionInitializedEvent(
                    sessionId = UUID.randomUUID(),
                    data = posSessionRequestDto.toSessionInitializedData(xCorrelationId.toString()))
            }
            .flatMap { initSessionEvent ->
                sessionsEventStoreRepository.save(initSessionEvent)
            }
            .doOnNext {
                LogTracingUtils.loggerTracingUtils()
                    .dependency(LogTracingUtils.MONGO_DEPENDENCY)
                    .details(
                        mapOf(
                            "organization_fiscal_code" to
                                posSessionRequestDto.creditorInstitution.fiscalCode,
                            "psp_id" to posSessionRequestDto.psp.id,
                            "session_id" to it.sessionId.toString(),
                        ))
                    .success()
                    .logInfo(logger, "POS session saved successfully")
            }
            .flatMap { sessionInitializedEvent ->
                val sessionTimeout =
                    sessionInitializedEvent.timestamp
                        .atOffset(ZoneOffset.UTC)
                        .plusMinutes(initSessionTtl)

                val redisTtl = Duration.between(sessionInitializedEvent.timestamp, sessionTimeout)

                val sessionRedis =
                    PaymentSession(
                        sessionId = sessionInitializedEvent.sessionId.toString(),
                        status = SessionStatus.INITIALIZED.name,
                        correlationId = xCorrelationId.toString(),
                        integrationType =
                            PaymentSession.IntegrationType
                                .STANDARD, // mocked value, to be retrieved from authorization fase
                        pos =
                            PaymentSession.Pos(
                                terminalId = "", // tobe choose during the payment
                            ),
                        transaction =
                            PaymentSession.Transaction(
                                id = "", // mocked value, to be retrieved in next fase
                                amount = 0, // mocked value, to be retrieved in next fase
                            ),
                        lifecycle =
                            PaymentSession.LifeCycle(
                                createdAt = sessionInitializedEvent.timestamp,
                                activationTimeoutAt =
                                    sessionTimeout
                                        .toInstant(), // mocked value, to be retrieved from
                                // authorization fase
                                authorizationTimeoutAt =
                                    sessionTimeout
                                        .toInstant(), // mocked value, to be retrieved from
                                // authorization fase
                            ),
                        routing =
                            PaymentSession.Routing(
                                ciNotificationUrl =
                                    "ciNotificationUrlMocked", // mocked value, to be retrieved from
                                // authorization fase
                                layerPosPSPUrl =
                                    "layerPosPSPUrlMocked", // mocked value, to be retrieved from
                                // authorization fase
                            ))

                val saveToRedisMono =
                    paymentSessionRedisTemplate.save(sessionRedis, ttl = redisTtl).onErrorMap {
                        SessionRedisSaveException(
                            ciFiscalCode = posSessionRequestDto.creditorInstitution.fiscalCode,
                            pspId = posSessionRequestDto.psp.id,
                            sessionId = sessionRedis.sessionId)
                    }

                // Create the delayed message to send to the session expiration queue
                val sessionExpirationMessage = "ExpireSessionCommand"
                val sessionExpirationProperties =
                    mapOf(
                        "sessionId" to sessionRedis.sessionId,
                        "correlationId" to sessionRedis.correlationId,
                    )

                val publishExpiredSessionMono =
                    sessionExpirePublisher
                        .publish(
                            message = sessionExpirationMessage,
                            properties = sessionExpirationProperties,
                            scheduledAt = sessionTimeout)
                        .onErrorMap {
                            SessionDelayPublishException(
                                ciFiscalCode = posSessionRequestDto.creditorInstitution.fiscalCode,
                                pspId = posSessionRequestDto.psp.id,
                                sessionId = sessionRedis.sessionId)
                        }

                Mono.zip(saveToRedisMono, publishExpiredSessionMono).map {
                    // Return the sessionInitializedEvent after both operations are completed
                    // without errors
                    sessionInitializedEvent
                }
            }
            .doOnNext {
                LogTracingUtils.loggerTracingUtils()
                    .details(
                        mapOf(
                            "organization_fiscal_code" to it.data.creditorInstitution.fiscalCode,
                            "psp_id" to it.data.psp.id,
                            "session_id" to it.sessionId.toString(),
                        ))
                    .success()
                    .logInfo(
                        logger,
                        "POS redis session saved and expiration message published successfully")
            }
            .map {
                PosSessionResponseDto(
                    sessionId = it.sessionId,
                )
            }
}
