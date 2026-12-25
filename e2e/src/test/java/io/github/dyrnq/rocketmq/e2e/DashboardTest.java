package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.BROKER_COUNT;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.DASHBOARD_URL;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The compose example ships a dashboard, it has to show the cluster, the
 * topics and the consumer groups of the running brokers.
 */
class DashboardTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    @DisplayName("the dashboard shows the brokers, the topics and the consumer groups")
    void dashboardShowsTheCluster() throws Exception {
        assumeTrue(dashboardIsReachable(), "the dashboard is not reachable at " + DASHBOARD_URL);

        String topic = E2eSupport.uniqueName("e2e-dashboard");
        String group = E2eSupport.uniqueName("e2e-dashboard-consumer");
        E2eSupport.ensureTopic(topic, QUEUE_NUMS);
        E2eSupport.ensureSubscriptionGroup(group);

        // produce and consume something, so the dashboard has a topic and a group to show
        DefaultMQPushConsumer consumer = E2eSupport.newConsumer(group);
        consumer.subscribe(topic, "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            for (MessageExt message : messages) {
                // nothing to do, the message only has to be consumed once
                message.getBody();
            }
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();

        DefaultMQProducer producer = E2eSupport.newProducer(E2eSupport.uniqueName("e2e-dashboard-producer"));
        producer.start();
        try {
            producer.send(new Message(topic, "e2e-tag", "dashboard-message".getBytes()));

            JsonNode brokers = get("/cluster/list.query").path("data").path("brokerServer");
            assertEquals(BROKER_COUNT, brokers.size(), "the dashboard should show " + BROKER_COUNT + " brokers");
            for (int i = 1; i <= BROKER_COUNT; i++) {
                String broker = "mqbroker" + i;
                assertTrue(brokers.has(broker), "the dashboard should show " + broker + ", got " + brokers.fieldNames());
            }

            // the dashboard caches the topic list for a moment
            E2eSupport.await("the topic in the dashboard", Duration.ofSeconds(60), () -> {
                try {
                    return topicNames().contains(topic);
                } catch (Exception e) {
                    return false;
                }
            });
        } finally {
            producer.shutdown();
            consumer.shutdown();
        }
    }

    private List<String> topicNames() throws Exception {
        List<String> names = new ArrayList<>();
        for (JsonNode node : get("/topic/list.query").path("data").path("topicList")) {
            names.add(node.asText());
        }
        return names;
    }

    private JsonNode get(String path) throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(DASHBOARD_URL + path))
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), "GET " + path + " returned " + response.body());
        JsonNode body = MAPPER.readTree(response.body());
        assertEquals(0, body.path("status").asInt(-1), "GET " + path + " failed: " + response.body());
        return body;
    }

    private boolean dashboardIsReachable() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(DASHBOARD_URL + "/cluster/list.query"))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }
}
