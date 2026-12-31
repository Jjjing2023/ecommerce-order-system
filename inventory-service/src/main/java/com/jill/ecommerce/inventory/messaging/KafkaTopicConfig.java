package com.jill.ecommerce.inventory.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
public class KafkaTopicConfig {

    public static final String INVENTORY_COMMANDS = "inventory.commands";

    private static final int PARTITIONS = 3;

    @Bean
    KafkaAdmin.NewTopics inventoryTopics() {
        return new KafkaAdmin.NewTopics(
                topic(INVENTORY_COMMANDS),
                topic(INVENTORY_COMMANDS + ".DLT"));
    }

    private static NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(PARTITIONS).replicas(1).build();
    }

}
