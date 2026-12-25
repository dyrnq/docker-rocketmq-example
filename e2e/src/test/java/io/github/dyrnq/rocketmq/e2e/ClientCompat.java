package io.github.dyrnq.rocketmq.e2e;

import java.lang.reflect.Method;
import java.util.Map;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;

/**
 * The api of the client changed between the 4.x and the 5.x releases: a few
 * classes moved from rocketmq-common to rocketmq-remoting and the admin
 * client got another signature of {@code createTopic}.
 *
 * <p>The suite runs against the client of the release of the broker it talks
 * to, so the few calls that changed are made with reflection here. The tests
 * themselves do not name the classes that moved, they use {@code var}.
 */
final class ClientCompat {

    private ClientCompat() {
    }

    /**
     * Creates the topic. The 4.x client takes three arguments, the 5.x client
     * a map of attributes of the topic as well.
     */
    static void createTopic(DefaultMQAdminExt admin, String key, String topic, int queueNums) throws Exception {
        for (Method method : admin.getClass().getMethods()) {
            if (!"createTopic".equals(method.getName())) {
                continue;
            }
            Class<?>[] types = method.getParameterTypes();
            if (types.length == 3) {
                method.invoke(admin, key, topic, queueNums);
                return;
            }
            if (types.length == 4 && Map.class.isAssignableFrom(types[3])) {
                method.invoke(admin, key, topic, queueNums, Map.of());
                return;
            }
        }
        throw new IllegalStateException("the client has no createTopic method");
    }

    /**
     * Creates the subscription group. The class of its configuration moved
     * from rocketmq-common to rocketmq-remoting.
     */
    static void createSubscriptionGroup(DefaultMQAdminExt admin, String brokerAddr, String group) throws Exception {
        for (Method method : admin.getClass().getMethods()) {
            if (!"createAndUpdateSubscriptionGroupConfig".equals(method.getName()) || method.getParameterCount() != 2) {
                continue;
            }
            Class<?> configType = method.getParameterTypes()[1];
            Object config = configType.getDeclaredConstructor().newInstance();
            configType.getMethod("setGroupName", String.class).invoke(config, group);
            method.invoke(admin, brokerAddr, config);
            return;
        }
        throw new IllegalStateException("the client has no createAndUpdateSubscriptionGroupConfig method");
    }

    /**
     * Puts the consumer into the broadcasting mode. The enum of the message
     * model moved from rocketmq-common to rocketmq-remoting.
     */
    static void broadcast(DefaultMQPushConsumer consumer) throws Exception {
        for (Method method : consumer.getClass().getMethods()) {
            if (!"setMessageModel".equals(method.getName()) || method.getParameterCount() != 1) {
                continue;
            }
            for (Object model : method.getParameterTypes()[0].getEnumConstants()) {
                if ("BROADCASTING".equals(model.toString())) {
                    method.invoke(consumer, model);
                    return;
                }
            }
        }
        throw new IllegalStateException("the client has no broadcasting message model");
    }
}
