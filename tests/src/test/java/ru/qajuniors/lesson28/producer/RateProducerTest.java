package ru.qajuniors.lesson28.producer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.Random;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

public class RateProducerTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static KafkaConsumer<String, String> consumer;

    @BeforeAll
    public static void connect() {
        Properties config = new Properties();
        config.put("bootstrap.servers", "localhost:29092");
        config.put("group.id", "rate-producer-test-" + System.currentTimeMillis());
        config.put("auto.offset.reset", "earliest");
        config.put("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        config.put("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        consumer = new KafkaConsumer<>(config);
    }

    @AfterAll
    public static void disconnect() {
        consumer.close();
    }

    @Test
    @DisplayName("Сервис курса валют публикует цену с наценкой 0.05")
    public void shouldPublishRateWithMarkup() throws Exception {
        double price = 1000 + new Random().nextDouble() * 1000;
        double expectedPrice = price + 0.05;

        consumer.subscribe(List.of("prices"));

        given()
                .get("http://localhost:8081/rate/" + price)
                .then()
                .statusCode(200);

        long deadline = System.currentTimeMillis() + 10_000;
        JsonNode found = null;

        while (System.currentTimeMillis() < deadline) {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(200));
            for (ConsumerRecord<String, String> record : records) {
                JsonNode node = OBJECT_MAPPER.readTree(record.value());
                if (node.has("price") && Math.abs(node.get("price").asDouble() - expectedPrice) < 0.001) {
                    found = node;
                    break;
                }
            }
            if (found != null) {
                break;
            }
        }

        if (found == null) {
            fail("Не дождались сообщения в топике prices с ценой " + expectedPrice + " за 10 секунд");
        }

        assertEquals("USD", found.get("currency").asText(), "Валюта должна быть USD");
        assertEquals(expectedPrice, found.get("price").asDouble(), 0.001, "Цена должна совпадать с точностью 0.001");
    }
}
