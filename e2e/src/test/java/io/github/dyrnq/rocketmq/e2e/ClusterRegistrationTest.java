package io.github.dyrnq.rocketmq.e2e;

import static io.github.dyrnq.rocketmq.e2e.E2eSupport.BROKER_COUNT;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.CLUSTER_NAME;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.NAMESRV_ADDR;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.NAMESRV_ADDR_2;
import static io.github.dyrnq.rocketmq.e2e.E2eSupport.NAMESRV_ADDR_3;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.apache.rocketmq.common.protocol.route.BrokerData;
import org.apache.rocketmq.common.protocol.body.ClusterInfo;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The compose example starts three name servers and three brokers. Every broker
 * registers itself with all name servers, so all of them have to know the whole
 * cluster.
 */
class ClusterRegistrationTest {

    private static final List<String> NAMESRV_ADDRESSES = List.of(NAMESRV_ADDR, NAMESRV_ADDR_2, NAMESRV_ADDR_3);

    @Test
    @DisplayName("every name server knows all brokers of the cluster")
    void everyNamesrvKnowsAllBrokers() {
        for (String namesrvAddr : NAMESRV_ADDRESSES) {
            DefaultMQAdminExt admin = E2eSupport.newAdmin(namesrvAddr);
            try {
                ClusterInfo clusterInfo = admin.examineBrokerClusterInfo();
                Map<String, BrokerData> brokers = clusterInfo.getBrokerAddrTable();

                assertEquals(BROKER_COUNT, brokers.size(),
                        "name server " + namesrvAddr + " should know " + BROKER_COUNT + " brokers");
                for (BrokerData broker : brokers.values()) {
                    assertEquals(CLUSTER_NAME, broker.getCluster(),
                            "broker " + broker.getBrokerName() + " should belong to " + CLUSTER_NAME);
                    assertFalse(broker.getBrokerAddrs().isEmpty(),
                            "broker " + broker.getBrokerName() + " should have an address");
                    assertTrue(broker.getBrokerAddrs().containsValue(
                                    broker.getBrokerAddrs().values().iterator().next()),
                            "broker " + broker.getBrokerName() + " should be registered with a reachable address");
                }
            } catch (Exception e) {
                throw new AssertionError("cannot inspect the cluster through " + namesrvAddr, e);
            } finally {
                admin.shutdown();
            }
        }
    }

    @Test
    @DisplayName("the brokers are named after the compose services and act as masters")
    void brokersAreMastersOfTheConfiguredCluster() {
        DefaultMQAdminExt admin = E2eSupport.newAdmin();
        try {
            ClusterInfo clusterInfo = admin.examineBrokerClusterInfo();
            Map<String, BrokerData> brokers = clusterInfo.getBrokerAddrTable();

            for (int i = 1; i <= BROKER_COUNT; i++) {
                String expected = "mqbroker" + i;
                BrokerData broker = brokers.get(expected);
                assertTrue(broker != null, "broker " + expected + " should be registered, got " + brokers.keySet());
                // brokerId=0 means master, the compose example does not run any slave
                assertTrue(broker.getBrokerAddrs().containsKey(0L),
                        "broker " + expected + " should be registered as master, got " + broker.getBrokerAddrs());
            }
        } catch (Exception e) {
            throw new AssertionError("cannot inspect the cluster", e);
        } finally {
            admin.shutdown();
        }
    }
}
