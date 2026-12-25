package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Delay level 3 means ten seconds, the message must not show up before that.
 */
class DelayMessageTest {

    /** Delay level 3 is ten seconds. */
    private static final int DELAY_LEVEL = 3;
    private static final Duration DELAY = Duration.ofSeconds(10);

    @Test
    @DisplayName("a delayed message is only delivered after its delay level has passed")
    void delayedMessageArrivesLate() throws Exception {
        String topic = E2eSupport.uniqueName("e2e-delay");
        String group = E2eSupport.uniqueName("e2e-delay-consumer");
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

        DefaultMQProducer producer = E2eSupport.newProducer(E2eSupport.uniqueName("e2e-delay-producer"));
        producer.start();
        try {
            Message message = new Message(topic, "e2e-tag", "delayed-message".getBytes(StandardCharsets.UTF_8));
            message.setDelayTimeLevel(DELAY_LEVEL);
            long sentAt = System.currentTimeMillis();

            SendResult result = producer.send(message);
            assertEquals(SendStatus.SEND_OK, result.getSendStatus());

            // the message must not be delivered while it is still waiting
            E2eSupport.sleep(DELAY.minusSeconds(4).toMillis());
            assertTrue(received.isEmpty(), "the delayed message was delivered too early: " + received);

            E2eSupport.await("the delayed message", Duration.ofSeconds(30), () -> !received.isEmpty());
            assertEquals(1, received.size(), "consumed messages");
            long deliveredAfter = System.currentTimeMillis() - sentAt;
            assertTrue(deliveredAfter >= DELAY.toMillis() - 1_000,
                    "the message was delivered after " + deliveredAfter + "ms, expected at least " + DELAY.toMillis() + "ms");
        } finally {
            producer.shutdown();
            consumer.shutdown();
        }
    }
}
