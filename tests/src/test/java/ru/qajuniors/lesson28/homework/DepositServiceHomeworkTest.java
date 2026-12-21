package ru.qajuniors.lesson28.homework;

import io.restassured.response.Response;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@Tag("homework")
public class DepositServiceHomeworkTest {

    private static KafkaProducer<String, String> producer;

    @BeforeAll
    public static void connect() {
        Properties config = new Properties();
        config.put("bootstrap.servers", "localhost:29092");
        config.put("acks", "all");
        config.put("key.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        config.put("value.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        producer = new KafkaProducer<>(config);
    }

    @AfterAll
    public static void disconnect() {
        producer.close();
    }

    @Test
    @DisplayName("Сервис депозита обновляет basePrice из сообщения Kafka")
    public void shouldUpdateDepositFromMessage() throws Exception {
        double price = 8000 + new Random().nextDouble() * 1000;
        String message = "{\"currency\":\"USD\",\"price\":" + price + "}";

        ProducerRecord<String, String> record = new ProducerRecord<>("prices", message);
        record.headers().add("__TypeId__", "com.example.Price".getBytes(StandardCharsets.UTF_8));
        producer.send(record).get(10, TimeUnit.SECONDS);

        long deadline = System.currentTimeMillis() + 10_000;
        double lastPrice = Double.NaN;
        double lastRate = Double.NaN;
        String lastCurrency = "";
        boolean matched = false;

        while (System.currentTimeMillis() < deadline) {
            Response response = given().get("http://localhost:8083/deposit");
            response.then().statusCode(200);
            lastPrice = response.jsonPath().getDouble("basePrice.price");
            lastRate = response.jsonPath().getDouble("rate");
            lastCurrency = response.jsonPath().getString("basePrice.currency");

            if (Math.abs(lastPrice - price) < 0.001) {
                matched = true;
                break;
            }

            Thread.sleep(200);
        }

        if (!matched) {
            fail("Не дождались basePrice.price " + price + " за 10 секунд, последнее значение: "
                    + lastPrice + ", rate: " + lastRate);
        }

        assertEquals("USD", lastCurrency, "Валюта basePrice должна быть USD");
        assertEquals(price, lastPrice, 0.001, "basePrice.price должен совпадать с отправленной ценой");
        assertTrue(lastRate >= price && lastRate < price + 1,
                "rate должен быть price + случайное число от 0 до 1, получено: " + lastRate);
    }
}
