package ru.qajuniors.lesson28.homework;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.Random;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

@Tag("homework")
public class RateProducerHomeworkTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static KafkaConsumer<String, String> consumer;

    @BeforeAll
    public static void connect() {
        Properties config = new Properties();
        config.put("bootstrap.servers", "localhost:29092");
        config.put("group.id", "rate-producer-homework-" + System.currentTimeMillis());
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
    @DisplayName("Сервис курса публикует сообщение на каждый запрос цены")
    public void shouldPublishMessageForEachRequest() throws Exception {
        double firstPrice = 9000 + new Random().nextDouble() * 500;
        double secondPrice = 9600 + new Random().nextDouble() * 300;
        double firstExpected = firstPrice + 0.05;
        double secondExpected = secondPrice + 0.05;

        consumer.subscribe(List.of("prices"));

        given().get("http://localhost:8081/rate/" + firstPrice).then().statusCode(200);
        given().get("http://localhost:8081/rate/" + secondPrice).then().statusCode(200);

        long deadline = System.currentTimeMillis() + 10_000;
        JsonNode firstFound = null;
        JsonNode secondFound = null;

        while (System.currentTimeMillis() < deadline && (firstFound == null || secondFound == null)) {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(200));
            for (ConsumerRecord<String, String> record : records) {
                JsonNode node = OBJECT_MAPPER.readTree(record.value());
                if (!node.has("price")) {
                    continue;
                }
                double publishedPrice = node.get("price").asDouble();
                if (firstFound == null && Math.abs(publishedPrice - firstExpected) < 0.001) {
                    firstFound = node;
                }
                if (secondFound == null && Math.abs(publishedPrice - secondExpected) < 0.001) {
                    secondFound = node;
                }
            }
        }

        if (firstFound == null || secondFound == null) {
            fail("Не дождались двух сообщений за 10 секунд: первое " + firstFound
                    + ", второе " + secondFound + ", ожидали цены " + firstExpected + " и " + secondExpected);
        }

        assertEquals("USD", firstFound.get("currency").asText(), "Валюта первого сообщения должна быть USD");
        assertEquals(firstExpected, firstFound.get("price").asDouble(), 0.001,
                "Цена первого сообщения должна совпадать с точностью 0.001");
        assertEquals("USD", secondFound.get("currency").asText(), "Валюта второго сообщения должна быть USD");
        assertEquals(secondExpected, secondFound.get("price").asDouble(), 0.001,
                "Цена второго сообщения должна совпадать с точностью 0.001");
    }
}
