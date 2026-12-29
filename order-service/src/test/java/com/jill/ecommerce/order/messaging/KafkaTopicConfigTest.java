package com.jill.ecommerce.order.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.apache.kafka.clients.admin.TopicDescription;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaAdmin;

import com.jill.ecommerce.order.TestcontainersConfiguration;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class KafkaTopicConfigTest {

    @Autowired
    KafkaAdmin kafkaAdmin;

    @Test
    void createsTopicsWithThreePartitions() {
        Map<String, TopicDescription> topics = kafkaAdmin.describeTopics(
                "payment.commands", "payment.events", "inventory.commands", "payment.events.DLT");

        assertThat(topics).hasSize(4);
        assertThat(topics.values()).allSatisfy(topic -> assertThat(topic.partitions()).hasSize(3));
    }

}
