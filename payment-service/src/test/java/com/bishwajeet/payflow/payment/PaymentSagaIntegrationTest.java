package com.bishwajeet.payflow.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;

import com.bishwajeet.payflow.events.LedgerResultEvent;
import com.bishwajeet.payflow.events.PaymentRequestedEvent;
import com.bishwajeet.payflow.events.Topics;
import com.bishwajeet.payflow.payment.api.CreatePaymentRequest;
import com.bishwajeet.payflow.payment.domain.OutboxEventRepository;
import com.bishwajeet.payflow.payment.domain.PaymentStatus;
import com.bishwajeet.payflow.payment.service.PaymentResult;
import com.bishwajeet.payflow.payment.service.PaymentService;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Full saga inside one JVM: H2 for the database, an embedded Kafka broker for messaging.
 * The ledger side is simulated by publishing a LedgerResultEvent by hand.
 */
@SpringBootTest
@ActiveProfiles("test")
@EmbeddedKafka(partitions = 1, bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class PaymentSagaIntegrationTest {

    @Autowired
    private PaymentService paymentService;
    @Autowired
    private OutboxEventRepository outbox;
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private EmbeddedKafkaBroker broker;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void paymentIsPublishedThroughOutboxAndCompletedByLedgerResult() throws Exception {
        PaymentResult result = paymentService.initiate("saga-key-1",
                new CreatePaymentRequest("GB-ACC-001", "GB-ACC-002", new BigDecimal("10.00"), "GBP"));

        // 1. The outbox poller publishes the event and marks the row as sent
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(outbox.findByAggregateId(result.payment().getId()))
                        .allSatisfy(e -> assertThat(e.getPublishedAt()).isNotNull()));

        // 2. The event is on the topic, keyed by payment id
        Map<String, Object> props = KafkaTestUtils.consumerProps("saga-test", "false", broker);
        try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(props,
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            consumer.subscribe(java.util.List.of(Topics.PAYMENT_REQUESTED));
            ConsumerRecord<String, String> record =
                    KafkaTestUtils.getSingleRecord(consumer, Topics.PAYMENT_REQUESTED, Duration.ofSeconds(15));
            PaymentRequestedEvent event = objectMapper.readValue(record.value(), PaymentRequestedEvent.class);
            assertThat(record.key()).isEqualTo(result.payment().getId().toString());
            assertThat(event.amount()).isEqualByComparingTo("10.00");
        }

        // 3. The ledger approves it and the payment completes
        String approved = objectMapper.writeValueAsString(
                LedgerResultEvent.approved(result.payment().getId(), Instant.now()));
        kafkaTemplate.send(Topics.LEDGER_RESULTS, result.payment().getId().toString(), approved).get();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(paymentService.get(result.payment().getId()).getStatus())
                        .isEqualTo(PaymentStatus.COMPLETED));
    }
}
