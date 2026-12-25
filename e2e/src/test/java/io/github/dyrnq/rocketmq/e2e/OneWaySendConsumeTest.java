package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * One way messages are fire and forget, but they still have to arrive.
 */
class OneWaySendConsumeTest {

    private static final int MESSAGE_COUNT = 20;

    @Test
    @DisplayName("messages sent one way are consumed")
    void oneWaySentMessagesAreConsumed() throws Exception {
        String topic = E2eSupport.uniqueName("e2e-oneway");
        String group = E2eSupport.uniqueName("e2e-oneway-consumer");
        E2eSupport.ensureTopic(topic, QUEUE_NUMS);
        E2eSupport.ensureSubscriptionGroup(group);

        List<String> received = Collections.synchronizedList(new ArrayList<>());
        DefaultMQPushConsumer consumer = E2eSupport.newConsumer(group);
        consumer.subscribe(topic, "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            for (MessageExt message : messages) {
                received.add(new String(message.getBody(), StandardCharsets.UTF_8));
            }
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();

        DefaultMQProducer producer = E2eSupport.newProducer(E2eSupport.uniqueName("e2e-oneway-producer"));
        producer.start();
        try {
            Set<String> expected = new HashSet<>();
            for (int i = 0; i < MESSAGE_COUNT; i++) {
                String body = "oneway-message-" + i;
                expected.add(body);
                producer.sendOneway(new Message(topic, "e2e-tag", body.getBytes(StandardCharsets.UTF_8)));
            }

            E2eSupport.await(MESSAGE_COUNT + " consumed messages", Duration.ofSeconds(60),
                    () -> received.size() >= MESSAGE_COUNT);
            assertEquals(MESSAGE_COUNT, received.size(), "consumed messages");
            assertEquals(expected, new HashSet<>(received), "consumed payloads");
        } finally {
            producer.shutdown();
            consumer.shutdown();
        }
    }
}
