package com.jill.ecommerce.payment.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
public class KafkaTopicConfig {

    public static final String PAYMENT_COMMANDS = "payment.commands";
    public static final String PAYMENT_EVENTS = "payment.events";

    private static final int PARTITIONS = 3;

    @Bean
    KafkaAdmin.NewTopics paymentTopics() {
        return new KafkaAdmin.NewTopics(
                topic(PAYMENT_COMMANDS),
                topic(PAYMENT_EVENTS),
                topic(PAYMENT_COMMANDS + ".DLT"));
    }

    private static NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(PARTITIONS).replicas(1).build();
    }

}
