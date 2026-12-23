package it.pagopa.posgw.transactions.handler.queues.publisher

import com.azure.messaging.servicebus.ServiceBusClientBuilder
import com.azure.messaging.servicebus.ServiceBusMessage
import com.azure.messaging.servicebus.ServiceBusSenderAsyncClient
import it.pagopa.posgw.transactions.handler.queues.ResourceType
import java.time.OffsetDateTime
import java.util.UUID
import org.slf4j.Logger
import reactor.core.publisher.Mono
import reactor.kotlin.core.publisher.switchIfEmpty

interface Publisher {
    val connectionString: String
    val resourceName: String
    val logger: Logger
    val client: ServiceBusSenderAsyncClient

    fun clientBuilder(resourceType: ResourceType): ServiceBusSenderAsyncClient =
        ServiceBusClientBuilder()
            .connectionString(connectionString)
            .sender()
            .let {
                when (resourceType) {
                    ResourceType.TOPIC -> it.topicName(resourceName)
                    ResourceType.QUEUE -> it.queueName(resourceName)
                }
            }
            .buildAsyncClient()

    fun publish(
        message: String,
        properties: Map<String, Any> = mapOf(),
        scheduledAt: OffsetDateTime? = null
    ): Mono<String> {
        val queueMessage =
            ServiceBusMessage(message).apply {
                messageId = UUID.randomUUID().toString()
                scheduledAt?.let { scheduledEnqueueTime = it }
                applicationProperties.putAll(properties)
            }

        return client
            .sendMessage(queueMessage)
            .map { _ -> queueMessage.messageId }
            .switchIfEmpty { Mono.just(queueMessage.messageId) }
            .doOnNext {
                logger.info(
                    "Message published from ${this.javaClass.name} with id: ${queueMessage.messageId}")
            }
    }
}
