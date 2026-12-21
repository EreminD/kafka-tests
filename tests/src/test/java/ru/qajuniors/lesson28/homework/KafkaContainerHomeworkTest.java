package ru.qajuniors.lesson28.homework;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

@Tag("homework")
@Testcontainers
public class KafkaContainerHomeworkTest {

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka:3.8.1"));

    @Test
    @DisplayName("Две группы читают одно сообщение из отдельного брокера")
    public void twoGroupsReadSameMessage() throws Exception {
        String topic = "homework-prices";
        String message = "{\"currency\":\"USD\",\"price\":2500.05}";
        String suffix = String.valueOf(System.currentTimeMillis());

        try (KafkaProducer<String, String> producer = new KafkaProducer<>(producerConfig());
             KafkaConsumer<String, String> first = new KafkaConsumer<>(consumerConfig("homework-a-" + suffix));
             KafkaConsumer<String, String> second = new KafkaConsumer<>(consumerConfig("homework-b-" + suffix))) {

            first.subscribe(List.of(topic));
            second.subscribe(List.of(topic));
            producer.send(new ProducerRecord<>(topic, message)).get(10, TimeUnit.SECONDS);

            long deadline = System.currentTimeMillis() + 10_000;
            String firstReceived = null;
            String secondReceived = null;

            while (System.currentTimeMillis() < deadline && (firstReceived == null || secondReceived == null)) {
                if (firstReceived == null) {
                    firstReceived = findMessage(first.poll(Duration.ofMillis(200)), message);
                }
                if (secondReceived == null) {
                    secondReceived = findMessage(second.poll(Duration.ofMillis(200)), message);
                }
            }

            if (firstReceived == null || secondReceived == null) {
                fail("Не дождались сообщения за 10 секунд: первая группа получила " + firstReceived
                        + ", вторая получила " + secondReceived);
            }

            assertEquals(message, firstReceived, "Первая группа должна получить отправленное сообщение");
            assertEquals(message, secondReceived, "Вторая группа должна получить то же сообщение");
        }
    }

    private static String findMessage(ConsumerRecords<String, String> records, String expected) {
        for (var record : records) {
            if (expected.equals(record.value())) {
                return record.value();
            }
        }
        return null;
    }

    private static Properties producerConfig() {
        Properties config = new Properties();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, "org.apache.kafka.common.serialization.StringSerializer");
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, "org.apache.kafka.common.serialization.StringSerializer");
        return config;
    }

    private static Properties consumerConfig(String groupId) {
        Properties config = new Properties();
        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        config.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, "org.apache.kafka.common.serialization.StringDeserializer");
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, "org.apache.kafka.common.serialization.StringDeserializer");
        return config;
    }
}
