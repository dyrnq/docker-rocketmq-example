package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The asynchronous send API has to report the result of every single message
 * through its callback.
 */
class AsyncSendConsumeTest {

    private static final int MESSAGE_COUNT = 50;

    @Test
    @DisplayName("asynchronously sent messages are consumed and every callback succeeds")
    void asynchronouslySentMessagesAreConsumed() throws Exception {
        String topic = E2eSupport.uniqueName("e2e-async");
        String group = E2eSupport.uniqueName("e2e-async-consumer");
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

        DefaultMQProducer producer = E2eSupport.newProducer(E2eSupport.uniqueName("e2e-async-producer"));
        producer.start();
        try {
            CountDownLatch callbacks = new CountDownLatch(MESSAGE_COUNT);
            List<SendResult> results = Collections.synchronizedList(new ArrayList<>());
            AtomicReference<Throwable> failure = new AtomicReference<>();

            for (int i = 0; i < MESSAGE_COUNT; i++) {
                String body = "async-message-" + i;
                producer.send(new Message(topic, "e2e-tag", body.getBytes(StandardCharsets.UTF_8)), new SendCallback() {
                    @Override
                    public void onSuccess(SendResult sendResult) {
                        results.add(sendResult);
                        callbacks.countDown();
                    }

                    @Override
                    public void onException(Throwable e) {
                        failure.compareAndSet(null, e);
                        callbacks.countDown();
                    }
                });
            }

            assertTrue(callbacks.await(60, TimeUnit.SECONDS), "every send has to call back");
            if (failure.get() != null) {
                throw new AssertionError("asynchronous send failed", failure.get());
            }
            assertEquals(MESSAGE_COUNT, results.size(), "number of successful callbacks");
            for (SendResult result : results) {
                assertEquals(SendStatus.SEND_OK, result.getSendStatus(), "send status");
            }

            E2eSupport.await(MESSAGE_COUNT + " consumed messages", Duration.ofSeconds(60),
                    () -> received.size() >= MESSAGE_COUNT);
            assertEquals(MESSAGE_COUNT, received.size(), "consumed messages");
        } finally {
            producer.shutdown();
            consumer.shutdown();
        }
    }
}
