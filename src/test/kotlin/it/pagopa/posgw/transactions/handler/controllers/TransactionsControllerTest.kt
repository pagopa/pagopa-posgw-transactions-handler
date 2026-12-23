package it.pagopa.posgw.transactions.handler.controllers

import it.pagopa.generated.posgw.transactions.handler.model.*
import it.pagopa.posgw.transactions.handler.services.TransactionService
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpStatus
import org.springframework.test.web.reactive.server.WebTestClient
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import kotlin.test.assertEquals
import reactor.core.publisher.Mono

class TransactionsControllerTest {

    private lateinit var controller: TransactionsController
    private lateinit var webTestClient: WebTestClient
    private val transactionService: TransactionService = mock()

    @BeforeEach
    fun setUp() {
        controller = TransactionsController(transactionService)
        webTestClient = WebTestClient.bindToController(controller).build()
    }

    @Test
    fun `posGatewayPostPaymentSession returns 200 with the created session`() = runTest {
        val correlationId = UUID.randomUUID()
        val body =
            PosSessionRequestDto(
                psp = PspInfoDto(id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
                creditorInstitution = CreditorInstitutionInfoDto(fiscalCode = "80001230456"),
                terminalIds = listOf("POS00001"))
        val expected = PosSessionResponseDto(sessionId = UUID.randomUUID())
        given(transactionService.posGatewayPostPaymentSession(correlationId, body))
            .willReturn(Mono.just(expected))

        val response = controller.posGatewayPostPaymentSession(correlationId, body)

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals(expected, response.body)
    }

    @Test
    fun `posGatewayPostPaymentSession propagates the service error`() = runTest {
        val correlationId = UUID.randomUUID()
        val body =
            PosSessionRequestDto(
                psp = PspInfoDto(id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
                creditorInstitution = CreditorInstitutionInfoDto(fiscalCode = "80001230456"),
                terminalIds = listOf("POS00001"))
        given(transactionService.posGatewayPostPaymentSession(correlationId, body))
            .willReturn(Mono.error(IllegalStateException("boom")))

        assertThrows<IllegalStateException> {
            controller.posGatewayPostPaymentSession(correlationId, body)
        }
    }

    @Test
    fun `ciCreatePosPayment direct call throws NotImplementedError`() = runTest {
        val sessionId = UUID.randomUUID()
        val correlationId = UUID.randomUUID()
        val body = PaymentRequestDto(terminalId = "12345678", debtPositions = emptyList())

        assertThrows<NotImplementedError> {
            controller.ciCreatePosPayment(sessionId, correlationId, body)
        }
    }

    @Test
    fun `paymentAuthorizationCallback direct call throws NotImplementedError`() = runTest {
        val sessionId = UUID.randomUUID()
        val correlationId = UUID.randomUUID()
        val body =
            AuthorizationOutcomeDetailsDto(
                outcome = AuthorizationOutcomeDto.DECLINED,
                terminalId = "12345678",
                timestamp = OffsetDateTime.now(),
                amount = 1000L,
                details = AuthorizationCallbackDetailsKoDto("error"))

        assertThrows<NotImplementedError> {
            controller.paymentAuthorizationCallback(correlationId, sessionId, body)
        }
    }

    @Test
    fun `posGatewayGetPaymentSession direct call throws NotImplementedError`() = runTest {
        val sessionId = UUID.randomUUID()
        val correlationId = UUID.randomUUID()

        assertThrows<NotImplementedError> {
            controller.posGatewayGetPaymentSession(sessionId, correlationId)
        }
    }

    @Test
    fun `GET posGatewayGetPaymentSession endpoint returns 500 when TODO is executed`() {
        val sessionId = UUID.randomUUID()
        val correlationId = UUID.randomUUID()

        webTestClient
            .get()
            .uri("/pos/sessions/$sessionId")
            .header("x-correlation-id", correlationId.toString())
            .exchange()
            .expectStatus()
            .is5xxServerError
    }
}
