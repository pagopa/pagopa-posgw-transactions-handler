package it.pagopa.posgw.transactions.handler.services

import it.pagopa.generated.posgw.transactions.handler.model.CreditorInstitutionInfoDto
import it.pagopa.generated.posgw.transactions.handler.model.PosSessionRequestDto
import it.pagopa.generated.posgw.transactions.handler.model.PspInfoDto
import it.pagopa.posgw.common.documents.v1.sessions.data.SessionInitializedData
import it.pagopa.posgw.common.repositories.redis.v1.PaymentSession
import it.pagopa.posgw.common.repositories.redis.v1.PaymentSessionTemplateWrapper
import it.pagopa.posgw.transactions.handler.exception.SessionDelayPublishException
import it.pagopa.posgw.transactions.handler.exception.SessionRedisSaveException
import it.pagopa.posgw.transactions.handler.queues.publisher.SessionExpirePublisher
import it.pagopa.posgw.transactions.handler.repositories.SessionsEventStoreRepository
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import reactor.core.publisher.Mono
import reactor.test.StepVerifier

class TransactionServiceTest {

    private val sessionsEventStoreRepository: SessionsEventStoreRepository<SessionInitializedData> =
        mock()
    private val paymentSessionRedisTemplate: PaymentSessionTemplateWrapper = mock()
    private val sessionExpirePublisher: SessionExpirePublisher = mock()
    private val initSessionTtlMinutes = 5L

    private val service =
        TransactionService(
            sessionsEventStoreRepository,
            paymentSessionRedisTemplate,
            sessionExpirePublisher,
            initSessionTtlMinutes)

    private val correlationId: UUID = UUID.randomUUID()

    private val request =
        PosSessionRequestDto(
            psp = PspInfoDto(id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
            creditorInstitution =
                CreditorInstitutionInfoDto(
                    fiscalCode = "80001230456", logicalOffice = "OFFICE_01", workstation = "WS_01"),
            terminalIds = listOf("POS00001"))

    private fun mockEventStoreSaveReturningSameEvent() {
        whenever(sessionsEventStoreRepository.save(any())).thenAnswer {
            Mono.just(it.arguments[0])
        }
    }

    private fun mockRedisSave(result: Mono<Boolean>) {
        whenever(paymentSessionRedisTemplate.save(any(), any<Duration>())).thenReturn(result)
    }

    private fun mockPublish(result: Mono<String>) {
        whenever(sessionExpirePublisher.publish(any(), any(), anyOrNull())).thenReturn(result)
    }

    @Test
    fun `Should save the session on redis with ttl and schedule the expiration message`() {
        mockEventStoreSaveReturningSameEvent()
        mockRedisSave(Mono.just(true))
        mockPublish(Mono.just("messageId"))

        val response = service.posGatewayPostPaymentSession(correlationId, request).block()!!

        val sessionCaptor = argumentCaptor<PaymentSession>()
        val ttlCaptor = argumentCaptor<Duration>()
        verify(paymentSessionRedisTemplate).save(sessionCaptor.capture(), ttlCaptor.capture())

        val savedSession = sessionCaptor.firstValue
        val expectedTimeout: OffsetDateTime =
            savedSession.lifecycle.createdAt
                .atOffset(ZoneOffset.UTC)
                .plusMinutes(initSessionTtlMinutes)

        verify(sessionExpirePublisher)
            .publish(
                eq("ExpireSessionCommand"),
                eq(
                    mapOf(
                        "sessionId" to savedSession.sessionId,
                        "correlationId" to correlationId.toString())),
                eq(expectedTimeout))

        assertEquals(response.sessionId.toString(), savedSession.sessionId)
        assertEquals(correlationId.toString(), savedSession.correlationId)
        assertEquals(Duration.ofMinutes(initSessionTtlMinutes), ttlCaptor.firstValue)
        assertEquals(expectedTimeout.toInstant(), savedSession.lifecycle.activationTimeoutAt)
    }

    @Test
    fun `Should map a redis failure to SessionRedisSaveException`() {
        mockEventStoreSaveReturningSameEvent()
        mockRedisSave(Mono.error(RuntimeException("redis down")))
        mockPublish(Mono.just("messageId"))

        StepVerifier.create(service.posGatewayPostPaymentSession(correlationId, request))
            .expectErrorSatisfies {
                val error = it as SessionRedisSaveException
                assertEquals("80001230456", error.ciFiscalCode)
                assertEquals("PSP_001", error.pspId)
            }
            .verify()
    }

    @Test
    fun `Should map a publish failure to SessionDelayPublishException`() {
        mockEventStoreSaveReturningSameEvent()
        mockRedisSave(Mono.just(true))
        mockPublish(Mono.error(RuntimeException("service bus down")))

        StepVerifier.create(service.posGatewayPostPaymentSession(correlationId, request))
            .expectErrorSatisfies {
                val error = it as SessionDelayPublishException
                assertEquals("80001230456", error.ciFiscalCode)
                assertEquals("PSP_001", error.pspId)
            }
            .verify()
    }

    @Test
    fun `Should emit a single error when both redis and publish fail`() {
        mockEventStoreSaveReturningSameEvent()
        mockRedisSave(Mono.error(RuntimeException("redis down")))
        mockPublish(Mono.error(RuntimeException("service bus down")))

        StepVerifier.create(service.posGatewayPostPaymentSession(correlationId, request))
            .expectErrorSatisfies {
                assert(it is SessionRedisSaveException || it is SessionDelayPublishException)
            }
            .verify()
    }

    @Test
    fun `Should not write on redis nor publish when the event store save fails`() {
        whenever(sessionsEventStoreRepository.save(any()))
            .thenReturn(Mono.error(RuntimeException("mongo down")))

        StepVerifier.create(service.posGatewayPostPaymentSession(correlationId, request))
            .expectError(RuntimeException::class.java)
            .verify()

        verifyNoInteractions(paymentSessionRedisTemplate)
        verify(sessionExpirePublisher, never()).publish(any(), any(), anyOrNull())
    }
}
