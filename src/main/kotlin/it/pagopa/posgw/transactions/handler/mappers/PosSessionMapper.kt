package it.pagopa.posgw.transactions.handler.mappers

import it.pagopa.generated.posgw.transactions.handler.model.CreditorInstitutionInfoDto
import it.pagopa.generated.posgw.transactions.handler.model.PosSessionRequestDto
import it.pagopa.generated.posgw.transactions.handler.model.PspInfoDto
import it.pagopa.posgw.common.documents.v1.sessions.data.Psp
import it.pagopa.posgw.common.documents.v1.sessions.data.SessionInitializedData

fun PosSessionRequestDto.toSessionInitializedData(correlationId: String): SessionInitializedData {
    return SessionInitializedData(
        psp = this.psp.toPspData(),
        creditorInstitution = this.creditorInstitution.toCreditorInstitutionData(),
        terminalIds = this.terminalIds,
        correlationId = correlationId)
}

fun CreditorInstitutionInfoDto.toCreditorInstitutionData():
    SessionInitializedData.CreditorInstitution {
    return SessionInitializedData.CreditorInstitution(
        fiscalCode = this.fiscalCode,
        logicalOffice = this.logicalOffice.orEmpty(),
        workStation = this.workstation.orEmpty())
}

fun PspInfoDto.toPspData(): Psp {
    return Psp(id = this.id, brokerId = this.broker, channelId = this.channel)
}
