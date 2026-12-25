package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.common.protocol.heartbeat.MessageModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A broadcasting consumer gets every message of the topic, it does not share
 * the progress with the other members of its group.
 */
class BroadcastConsumeTest {

    @Test
    @DisplayName("a broadcasting consumer receives the messages of the topic")
    void broadcastingConsumerReceivesMessages() throws Exception {
        String topic = E2eSupport.uniqueName("e2e-broadcast");
        String group = E2eSupport.uniqueName("e2e-broadcast-consumer");
        E2eSupport.ensureTopic(topic, QUEUE_NUMS);
        E2eSupport.ensureSubscriptionGroup(group);

        List<String> received = Collections.synchronizedList(new ArrayList<>());
        DefaultMQPushConsumer consumer = E2eSupport.newConsumer(group);
        consumer.setMessageModel(MessageModel.BROADCASTING);
        consumer.subscribe(topic, "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            for (MessageExt message : messages) {
                received.add(new String(message.getBody(), StandardCharsets.UTF_8));
            }
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();

        DefaultMQProducer producer = E2eSupport.newProducer(E2eSupport.uniqueName("e2e-broadcast-producer"));
        producer.start();
        try {
            // a broadcasting consumer starts at the end of the queue, so the
            // message has to be sent after the consumer is up
            E2eSupport.sleep(5_000);
            producer.send(new Message(topic, "e2e-tag", "broadcast-message".getBytes(StandardCharsets.UTF_8)));

            E2eSupport.await("the broadcast message", Duration.ofSeconds(60), () -> !received.isEmpty());
            assertEquals(1, received.size(), "consumed messages");
            assertEquals("broadcast-message", received.get(0), "consumed payload");
        } finally {
            producer.shutdown();
            consumer.shutdown();
        }
    }
}
