package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.BROKER_COUNT;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.CLUSTER_NAME;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.QUEUE_NUMS;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Properties;

import org.apache.rocketmq.common.protocol.route.BrokerData;
import org.apache.rocketmq.common.protocol.body.ClusterInfo;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The brokers are started with the configuration generated from
 * compose/broker.sed, so the running broker has to report exactly those
 * values.
 */
class BrokerConfigTest {

    @Test
    @DisplayName("the running brokers use the configuration from compose/broker.sed")
    void brokersUseTheConfigurationFromBrokerSed() {
        DefaultMQAdminExt admin = E2eSupport.newAdmin();
        try {
            ClusterInfo clusterInfo = admin.examineBrokerClusterInfo();
            Map<String, BrokerData> brokers = clusterInfo.getBrokerAddrTable();
            assertEquals(BROKER_COUNT, brokers.size(), "unexpected number of brokers: " + brokers.keySet());

            for (Map.Entry<String, BrokerData> entry : brokers.entrySet()) {
                String brokerName = entry.getKey();
                String brokerAddr = entry.getValue().getBrokerAddrs().values().iterator().next();
                Properties config = admin.getBrokerConfig(brokerAddr);

                assertEquals(CLUSTER_NAME, config.getProperty("brokerClusterName"), brokerName + " cluster name");
                assertEquals(brokerName, config.getProperty("brokerName"), brokerName + " broker name");
                assertEquals("0", config.getProperty("brokerId"), brokerName + " has to be a master");
                assertEquals("ASYNC_MASTER", config.getProperty("brokerRole"), brokerName + " broker role");
                assertEquals(String.valueOf(QUEUE_NUMS), config.getProperty("defaultTopicQueueNums"),
                        brokerName + " default queue number");
                assertEquals("true", config.getProperty("autoCreateTopicEnable"),
                        brokerName + " has to create topics on demand");
                assertEquals("true", config.getProperty("autoCreateSubscriptionGroup"),
                        brokerName + " has to create subscription groups on demand");
                assertEquals("ASYNC_FLUSH", config.getProperty("flushDiskType"), brokerName + " flush type");
                assertEquals("65536", config.getProperty("maxMessageSize"), brokerName + " max message size");
                assertEquals("10911", config.getProperty("listenPort"), brokerName + " listen port");
            }
        } catch (Exception e) {
            throw new AssertionError("cannot read the broker configuration", e);
        } finally {
            admin.shutdown();
        }
    }
}
