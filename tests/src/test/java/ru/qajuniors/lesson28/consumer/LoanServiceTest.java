package ru.qajuniors.lesson28.consumer;

import io.restassured.response.Response;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

public class LoanServiceTest {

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
    @DisplayName("Сервис кредитов пересчитывает totalPrice из цены в Kafka")
    public void shouldCalculateTotalPrice() throws Exception {
        double price = 5000 + new Random().nextDouble() * 1000;
        double expectedTotalPrice = price * 1.05;

        String message = "{\"currency\":\"USD\",\"price\":" + price + "}";
        ProducerRecord<String, String> record = new ProducerRecord<>("prices", message);
        record.headers().add("__TypeId__", "com.example.Price".getBytes(StandardCharsets.UTF_8));
        producer.send(record).get(10, TimeUnit.SECONDS);

        long deadline = System.currentTimeMillis() + 10_000;
        Double lastTotalPrice = null;
        boolean matched = false;

        while (System.currentTimeMillis() < deadline) {
            Response response = given().get("http://localhost:8082/loan");
            response.then().statusCode(200);
            lastTotalPrice = response.jsonPath().getDouble("totalPrice");

            if (Math.abs(lastTotalPrice - expectedTotalPrice) < 0.001) {
                matched = true;
                break;
            }

            Thread.sleep(200);
        }

        if (!matched) {
            fail("Не дождались totalPrice " + expectedTotalPrice + " за 10 секунд, последнее значение: " + lastTotalPrice);
        }

        assertEquals(expectedTotalPrice, lastTotalPrice, 0.001, "totalPrice должен совпадать с ожидаемым с точностью 0.001");
    }
}
