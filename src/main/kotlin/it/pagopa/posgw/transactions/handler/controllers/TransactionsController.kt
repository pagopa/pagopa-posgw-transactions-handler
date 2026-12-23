package it.pagopa.posgw.transactions.handler.controllers

import it.pagopa.generated.posgw.transactions.handler.api.PosApi
import it.pagopa.generated.posgw.transactions.handler.model.AuthorizationOutcomeDetailsDto
import it.pagopa.generated.posgw.transactions.handler.model.PaymentRequestDto
import it.pagopa.generated.posgw.transactions.handler.model.PaymentResponseDto
import it.pagopa.generated.posgw.transactions.handler.model.PosSessionRequestDto
import it.pagopa.generated.posgw.transactions.handler.model.PosSessionResponseDto
import it.pagopa.generated.posgw.transactions.handler.model.SessionStatusResponseDto
import it.pagopa.posgw.transactions.handler.services.TransactionService
import java.util.UUID
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import kotlinx.coroutines.reactive.awaitSingle

@RestController
class TransactionsController(
    private val transactionService: TransactionService
) : PosApi {

    override suspend fun posGatewayPostPaymentSession(
        xCorrelationId: UUID,
        posSessionRequestDto: PosSessionRequestDto
    ): ResponseEntity<PosSessionResponseDto> =
         transactionService
            .posGatewayPostPaymentSession(xCorrelationId, posSessionRequestDto)
            .map { ResponseEntity.ok(it) }
            .awaitSingle()


    override suspend fun ciCreatePosPayment(
        sessionId: UUID,
        xCorrelationId: UUID,
        paymentRequestDto: PaymentRequestDto
    ): ResponseEntity<PaymentResponseDto> {
        TODO("Not yet implemented")
    }

    override suspend fun paymentAuthorizationCallback(
        xCorrelationId: UUID,
        sessionId: UUID,
        authorizationOutcomeDetailsDto: AuthorizationOutcomeDetailsDto
    ): ResponseEntity<Unit> {
        TODO("Not yet implemented")
    }

    override suspend fun posGatewayGetPaymentSession(
        sessionId: UUID,
        xCorrelationId: UUID
    ): ResponseEntity<SessionStatusResponseDto> {
        TODO("Not yet implemented")
    }
}
