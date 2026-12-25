package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeOrderlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerOrderly;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.common.message.MessageQueue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Messages of one queue are consumed in the order they were sent. The test
 * sends everything to a single queue, which is what the ordered message
 * pattern of RocketMQ is about.
 */
class OrderedMessageTest {

    private static final int MESSAGE_COUNT = 30;

    @Test
    @DisplayName("messages of a single queue are consumed in the order they were sent")
    void messagesOfOneQueueKeepTheirOrder() throws Exception {
        String topic = E2eSupport.uniqueName("e2e-ordered");
        String group = E2eSupport.uniqueName("e2e-ordered-consumer");
        E2eSupport.ensureTopic(topic, QUEUE_NUMS);
        E2eSupport.ensureSubscriptionGroup(group);

        List<String> received = Collections.synchronizedList(new ArrayList<>());
        Set<String> queues = ConcurrentHashMap.newKeySet();
        DefaultMQPushConsumer consumer = E2eSupport.newConsumer(group);
        consumer.subscribe(topic, "*");
        consumer.registerMessageListener((MessageListenerOrderly) (messages, context) -> {
            for (MessageExt message : messages) {
                queues.add(message.getBrokerName() + ":" + message.getQueueId());
                received.add(new String(message.getBody(), StandardCharsets.UTF_8));
            }
            return ConsumeOrderlyStatus.SUCCESS;
        });
        consumer.start();

        DefaultMQProducer producer = E2eSupport.newProducer(E2eSupport.uniqueName("e2e-ordered-producer"));
        producer.start();
        try {
            List<MessageQueue> publishQueues = producer.fetchPublishMessageQueues(topic);
            assertTrue(publishQueues.size() > 1, "the topic should be spread over several queues");
            MessageQueue target = publishQueues.get(0);

            List<String> expected = new ArrayList<>();
            for (int i = 0; i < MESSAGE_COUNT; i++) {
                String body = "ordered-message-" + i;
                expected.add(body);
                producer.send(new Message(topic, "e2e-tag", body.getBytes(StandardCharsets.UTF_8)), target);
            }

            E2eSupport.await(MESSAGE_COUNT + " consumed messages", Duration.ofSeconds(60),
                    () -> received.size() >= MESSAGE_COUNT);
            assertEquals(MESSAGE_COUNT, received.size(), "consumed messages");
            assertEquals(1, queues.size(), "all messages should be consumed from one queue, got " + queues);

            List<String> ordered = new ArrayList<>();
            for (String body : received) {
                if (body.startsWith("ordered-message-")) {
                    ordered.add(body);
                }
            }
            assertEquals(expected, ordered, "the messages have to keep their order");
        } finally {
            producer.shutdown();
            consumer.shutdown();
        }
    }
}
