package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.BROKER_COUNT;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.rocketmq.common.constant.PermName;
import org.apache.rocketmq.common.protocol.route.QueueData;
import org.apache.rocketmq.common.protocol.route.TopicRouteData;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A topic created on the cluster has to be spread over all brokers, every one
 * of them with the configured number of queues.
 */
class TopicRouteTest {

    @Test
    @DisplayName("a topic is routed to every broker with the configured number of queues")
    void topicIsRoutedToEveryBroker() throws Exception {
        String topic = E2eSupport.uniqueName("e2e-route");
        E2eSupport.ensureTopic(topic, QUEUE_NUMS);

        DefaultMQAdminExt admin = E2eSupport.newAdmin();
        try {
            TopicRouteData route = admin.examineTopicRouteInfo(topic);

            assertEquals(BROKER_COUNT, route.getBrokerDatas().size(),
                    "the topic should live on every broker, got " + route.getBrokerDatas().size() + " brokers");
            assertEquals(BROKER_COUNT, route.getQueueDatas().size(),
                    "every broker should own a queue, got " + route.getQueueDatas().size());

            int queues = 0;
            for (QueueData queueData : route.getQueueDatas()) {
                assertEquals(QUEUE_NUMS, queueData.getReadQueueNums(), "read queues of " + queueData.getBrokerName());
                assertEquals(QUEUE_NUMS, queueData.getWriteQueueNums(), "write queues of " + queueData.getBrokerName());
                assertTrue((queueData.getPerm() & PermName.PERM_READ) == PermName.PERM_READ,
                        "broker " + queueData.getBrokerName() + " has to be readable");
                assertTrue((queueData.getPerm() & PermName.PERM_WRITE) == PermName.PERM_WRITE,
                        "broker " + queueData.getBrokerName() + " has to be writable");
                queues += queueData.getWriteQueueNums();
            }
            assertEquals(BROKER_COUNT * QUEUE_NUMS, queues, "total number of queues");
        } finally {
            admin.shutdown();
        }
    }
}
