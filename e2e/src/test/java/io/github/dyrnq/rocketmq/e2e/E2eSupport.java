package io.github.dyrnq.rocketmq.e2e;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.protocol.route.BrokerData;
import org.apache.rocketmq.common.subscription.SubscriptionGroupConfig;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;

/**
 * Shared configuration and helpers for the e2e suite.
 *
 * <p>Everything is driven by system properties so that the same tests can be
 * pointed at any running cluster:
 *
 * <pre>
 *   -Drocketmq.namesrv.addr=localhost:9876    first name server
 *   -Drocketmq.namesrv.addr2=localhost:9877   second name server
 *   -Drocketmq.namesrv.addr3=localhost:9878   third name server
 *   -Drocketmq.dashboard.url=http://localhost:28080
 *   -Drocketmq.cluster.name=DefaultCluster
 *   -Drocketmq.broker.count=3
 *   -Drocketmq.broker.names=mqbroker1,mqbroker2,mqbroker3
 * </pre>
 */
public final class E2eSupport {

    /** Name server the producer and the consumer talk to. */
    public static final String NAMESRV_ADDR = property("rocketmq.namesrv.addr", "localhost:9876");
    /** Second name server, used to prove that every name server knows the whole cluster. */
    public static final String NAMESRV_ADDR_2 = property("rocketmq.namesrv.addr2", "localhost:9877");
    /** Third name server, used to prove that every name server knows the whole cluster. */
    public static final String NAMESRV_ADDR_3 = property("rocketmq.namesrv.addr3", "localhost:9878");
    /** RocketMQ dashboard started by the compose example. */
    public static final String DASHBOARD_URL = property("rocketmq.dashboard.url", "http://localhost:28080");
    /** Cluster name configured in compose/broker.sed. */
    public static final String CLUSTER_NAME = property("rocketmq.cluster.name", "DefaultCluster");
    /** Number of brokers started by the compose example. */
    public static final int BROKER_COUNT = Integer.parseInt(property("rocketmq.broker.count", "3"));
    /**
     * The names of the brokers. The compose example names them mqbroker1..3,
     * the kubernetes example names them after their pods.
     */
    public static final List<String> BROKER_NAMES = brokerNames();
    /** Queue number configured in compose/broker.sed (defaultTopicQueueNums). */
    public static final int QUEUE_NUMS = Integer.parseInt(property("rocketmq.queue.nums", "4"));
    /** The default topic of every broker, its route holds all brokers of the cluster. */
    private static final String DEFAULT_TOPIC = "TBW102";
    /** Broker id of a master. */
    private static final Long MASTER_ID = 0L;

    private E2eSupport() {
    }

    public static String property(String key, String defaultValue) {
        String value = System.getProperty(key);
        if (value == null || value.isEmpty()) {
            value = System.getenv(key.toUpperCase().replace('.', '_'));
        }
        return (value == null || value.isEmpty()) ? defaultValue : value;
    }

    /** Topic and group names have to be unique, otherwise the tests share state. */
    public static String uniqueName(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    /** Reads the comma separated list of the broker names. */
    private static List<String> brokerNames() {
        List<String> names = new ArrayList<>();
        for (String name : property("rocketmq.broker.names", "mqbroker1,mqbroker2,mqbroker3").split(",")) {
            String trimmed = name.trim();
            if (!trimmed.isEmpty()) {
                names.add(trimmed);
            }
        }
        return names;
    }

    /**
     * Waits until the condition becomes true.
     *
     * @param description what is waited for, used in the failure message
     * @param timeout     how long to wait before giving up
     * @param condition   the condition to poll
     */
    public static void await(String description, Duration timeout, BooleanSupplier condition) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            sleep(200);
        }
        if (condition.getAsBoolean()) {
            return;
        }
        throw new AssertionError("timed out after " + timeout + " while waiting for " + description);
    }

    public static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while waiting", e);
        }
    }

    /** Admin client used to inspect and prepare the cluster. */
    public static DefaultMQAdminExt newAdmin() {
        DefaultMQAdminExt admin = new DefaultMQAdminExt(NAMESRV_ADDR, 5_000L);
        try {
            admin.start();
        } catch (Exception e) {
            throw new IllegalStateException("cannot reach the cluster at " + NAMESRV_ADDR, e);
        }
        return admin;
    }

    public static DefaultMQAdminExt newAdmin(String namesrvAddr) {
        DefaultMQAdminExt admin = new DefaultMQAdminExt(namesrvAddr, 5_000L);
        try {
            admin.start();
        } catch (Exception e) {
            throw new IllegalStateException("cannot reach the cluster at " + namesrvAddr, e);
        }
        return admin;
    }

    /** Creates the topic on every broker of the cluster. */
    public static void ensureTopic(String topic, int queueNums) throws Exception {
        DefaultMQAdminExt admin = newAdmin();
        try {
            // the default topic holds the route of every broker of the cluster
            admin.createTopic(DEFAULT_TOPIC, topic, queueNums);
        } finally {
            admin.shutdown();
        }
    }

    /** Creates the subscription group on every broker of the cluster. */
    public static void ensureSubscriptionGroup(String group) throws Exception {
        DefaultMQAdminExt admin = newAdmin();
        try {
            SubscriptionGroupConfig config = new SubscriptionGroupConfig();
            config.setGroupName(group);
            for (String brokerAddr : brokerAddresses(admin)) {
                admin.createAndUpdateSubscriptionGroupConfig(brokerAddr, config);
            }
        } finally {
            admin.shutdown();
        }
    }

    /** The addresses of all brokers of the cluster. */
    public static List<String> brokerAddresses(DefaultMQAdminExt admin) throws Exception {
        List<String> addresses = new ArrayList<>();
        for (BrokerData broker : admin.examineBrokerClusterInfo().getBrokerAddrTable().values()) {
            String address = broker.getBrokerAddrs().get(MASTER_ID);
            if (address != null) {
                addresses.add(address);
            }
        }
        return addresses;
    }

    public static DefaultMQProducer newProducer(String group) {
        DefaultMQProducer producer = new DefaultMQProducer(group);
        producer.setNamesrvAddr(NAMESRV_ADDR);
        return producer;
    }

    public static DefaultMQPushConsumer newConsumer(String group) {
        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(group);
        consumer.setNamesrvAddr(NAMESRV_ADDR);
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
        return consumer;
    }
}
