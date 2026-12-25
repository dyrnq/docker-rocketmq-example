package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
 * The compose example mounts the store of every broker as a volume, so the
 * consumed offset has to survive a restart of the consumer: a consumer group
 * continues where it stopped.
 */
class ConsumerOffsetTest {

    private static final int FIRST_BATCH = 5;
    private static final int SECOND_BATCH = 5;

    @Test
    @DisplayName("a consumer group continues at the offset it stopped at")
    void consumerGroupResumesAtItsOffset() throws Exception {
        String topic = E2eSupport.uniqueName("e2e-offset");
        String group = E2eSupport.uniqueName("e2e-offset-consumer");
        E2eSupport.ensureTopic(topic, QUEUE_NUMS);
        E2eSupport.ensureSubscriptionGroup(group);

        DefaultMQProducer producer = E2eSupport.newProducer(E2eSupport.uniqueName("e2e-offset-producer"));
        producer.start();
        try {
            List<MessageQueue> publishQueues = producer.fetchPublishMessageQueues(topic);
            MessageQueue target = publishQueues.get(0);

            List<String> firstRun = new ArrayList<>();
            consume(group, topic, target, producer, firstRun, "first-", FIRST_BATCH);

            // the consumer goes away, the broker keeps the offset
            E2eSupport.sleep(2_000);

            List<String> secondRun = new ArrayList<>();
            consume(group, topic, target, producer, secondRun, "second-", SECOND_BATCH);

            assertEquals(SECOND_BATCH, secondRun.size(),
                    "the second consumer should only get the new messages, got " + secondRun);
            for (int i = 0; i < SECOND_BATCH; i++) {
                assertEquals("second-" + i, secondRun.get(i),
                        "the new messages have to arrive in order, got " + secondRun);
            }
            assertFalse(secondRun.contains("first-0"), "an already consumed message must not be delivered again");
        } finally {
            producer.shutdown();
        }
    }

    /**
     * Starts a consumer, sends the given number of messages and waits until
     * they are consumed.
     */
    private void consume(String group, String topic, MessageQueue target, DefaultMQProducer producer,
            List<String> received, String prefix, int count) throws Exception {
        DefaultMQPushConsumer consumer = E2eSupport.newConsumer(group);
        consumer.subscribe(topic, "*");
        // the orderly listener hands the messages of a queue over one by one, so
        // they keep their order. The concurrent one processes the batches in a
        // thread pool, which does not promise any order between them.
        consumer.registerMessageListener((MessageListenerOrderly) (messages, context) -> {
            for (MessageExt message : messages) {
                received.add(new String(message.getBody(), StandardCharsets.UTF_8));
            }
            return ConsumeOrderlyStatus.SUCCESS;
        });
        consumer.start();
        try {
            for (int i = 0; i < count; i++) {
                producer.send(new Message(topic, "e2e-tag",
                        (prefix + i).getBytes(StandardCharsets.UTF_8)), target);
            }
            E2eSupport.await(count + " consumed messages", Duration.ofSeconds(60),
                    () -> received.size() >= count);
            assertTrue(received.size() >= count, "consumed messages");
        } finally {
            consumer.shutdown();
        }
    }
}
