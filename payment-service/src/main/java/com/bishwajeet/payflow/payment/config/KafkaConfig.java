package com.bishwajeet.payflow.payment.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import com.bishwajeet.payflow.events.Topics;
import com.fasterxml.jackson.core.JsonProcessingException;

@Configuration
public class KafkaConfig {

    @Bean
    NewTopic paymentRequestedTopic() {
        return TopicBuilder.name(Topics.PAYMENT_REQUESTED).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic ledgerResultsTopic() {
        return TopicBuilder.name(Topics.LEDGER_RESULTS).partitions(3).replicas(1).build();
    }

    /**
     * Retries a failing record 3 times, then sends it to "<topic>-dlt".
     * Malformed JSON goes straight to the dead-letter topic because retrying cannot fix it.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DefaultErrorHandler handler = new DefaultErrorHandler(
                new DeadLetterPublishingRecoverer(kafkaTemplate), new FixedBackOff(1000L, 3));
        handler.addNotRetryableExceptions(JsonProcessingException.class);
        return handler;
    }
}
