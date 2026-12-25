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
import org.apache.rocketmq.client.producer.LocalTransactionState;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.client.producer.TransactionListener;
import org.apache.rocketmq.client.producer.TransactionMQProducer;
import org.apache.rocketmq.client.producer.TransactionSendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A transactional message is only delivered to the consumers when the local
 * transaction has been committed, a rolled back one never shows up.
 */
class TransactionMessageTest {

    @Test
    @DisplayName("only committed transactional messages are consumed")
    void onlyCommittedMessagesAreConsumed() throws Exception {
        String topic = E2eSupport.uniqueName("e2e-transaction");
        String group = E2eSupport.uniqueName("e2e-transaction-consumer");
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

        TransactionMQProducer producer = new TransactionMQProducer(E2eSupport.uniqueName("e2e-transaction-producer"));
        producer.setNamesrvAddr(E2eSupport.NAMESRV_ADDR);
        producer.setTransactionListener(new TransactionListener() {
            @Override
            public LocalTransactionState executeLocalTransaction(Message message, Object arg) {
                String body = new String(message.getBody(), StandardCharsets.UTF_8);
                // the body tells the listener what to do with the message
                return body.startsWith("commit")
                        ? LocalTransactionState.COMMIT_MESSAGE
                        : LocalTransactionState.ROLLBACK_MESSAGE;
            }

            @Override
            public LocalTransactionState checkLocalTransaction(MessageExt message) {
                return LocalTransactionState.COMMIT_MESSAGE;
            }
        });
        producer.start();
        try {
            TransactionSendResult committed = producer.sendMessageInTransaction(new Message(topic, "e2e-tag",
                    "commit-transaction".getBytes(StandardCharsets.UTF_8)), null);
            assertEquals(SendStatus.SEND_OK, committed.getSendStatus());

            TransactionSendResult rolledBack = producer.sendMessageInTransaction(new Message(topic, "e2e-tag",
                    "rollback-transaction".getBytes(StandardCharsets.UTF_8)), null);
            assertEquals(SendStatus.SEND_OK, rolledBack.getSendStatus());

            E2eSupport.await("the committed message", Duration.ofSeconds(60),
                    () -> received.contains("commit-transaction"));

            // the rolled back message must never be delivered
            E2eSupport.sleep(10_000);
            assertEquals(1, received.size(), "only the committed message may be consumed, got " + received);
            assertTrue(received.stream().noneMatch(body -> body.startsWith("rollback")),
                    "the rolled back message was consumed");
        } finally {
            producer.shutdown();
            consumer.shutdown();
        }
    }
}
