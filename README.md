# docker-rocketmq-example

## Quickstart

### docker

```bash
docker run -it --rm dyrnq/rocketmq:4.9.4 mqnamesrv

docker run -it --rm dyrnq/rocketmq:4.9.4 mqbroker
```

### docker-compose-example

```bash
cd compose

# start
./launch.sh

# or

./launch.sh -d

# remove

./launch.sh -r

```

```bash
jim@debian:~/docker-rocketmq-example/compose$ docker-compose ps
   Name                 Command               State                     Ports                  
-----------------------------------------------------------------------------------------------
mqbroker1    /docker-entrypoint.sh mqbr ...   Up      10909/tcp, 10911/tcp, 10912/tcp, 9876/tcp
mqbroker2    /docker-entrypoint.sh mqbr ...   Up      10909/tcp, 10911/tcp, 10912/tcp, 9876/tcp
mqbroker3    /docker-entrypoint.sh mqbr ...   Up      10909/tcp, 10911/tcp, 10912/tcp, 9876/tcp
mqnamesrv1   /docker-entrypoint.sh mqna ...   Up      10909/tcp, 10911/tcp, 10912/tcp, 9876/tcp
mqnamesrv2   /docker-entrypoint.sh mqna ...   Up      10909/tcp, 10911/tcp, 10912/tcp, 9876/tcp
mqnamesrv3   /docker-entrypoint.sh mqna ...   Up      10909/tcp, 10911/tcp, 10912/tcp, 9876/tcp
rmqconsole   sh -c java $JAVA_OPTS -jar ...   Up      0.0.0.0:28080->8080/tcp                  
```

```bash
# no mqbroker1
docker exec -it mqbroker1

./mqadmin clusterList -n mqnamesrv1:9876
RocketMQLog:WARN No appenders could be found for logger (io.netty.util.internal.PlatformDependent0).
RocketMQLog:WARN Please initialize the logger system properly.
#Cluster Name     #Broker Name            #BID  #Addr                  #Version                #InTPS(LOAD)       #OutTPS(LOAD) #PCWait(ms) #Hour #SPACE
DefaultCluster    mqbroker1               0     172.222.0.6:10911      V4_8_0                   0.00(0,0ms)         0.00(0,0ms)          0 448636.55 0.2411
DefaultCluster    mqbroker2               0     172.222.0.7:10911      V4_8_0                   0.00(0,0ms)         0.00(0,0ms)          0 448636.55 0.2411
DefaultCluster    mqbroker3               0     172.222.0.8:10911      V4_8_0                   0.00(0,0ms)         0.00(0,0ms)          0 448636.55 0.2411
```

### k8s-example

```bash
cd k8s
kubectl apply -f rocketmq-example.yml

# get namesrv
kubectl get pod -o wide -lapp=rocketmq-namesrv

# get broker
kubectl get pod -o wide -lapp=rocketmq-broker

```

```bash
kubectl exec -it rocketmq-broker-0 -- bash -c "./mqadmin clusterList -n rocketmq-namesrv-1.rocketmq-namesrv.default.svc.cluster.local:9876"
RocketMQLog:WARN No appenders could be found for logger (io.netty.util.internal.PlatformDependent0).
RocketMQLog:WARN Please initialize the logger system properly.
#Cluster Name     #Broker Name            #BID  #Addr                  #Version                #InTPS(LOAD)       #OutTPS(LOAD) #PCWait(ms) #Hour #SPACE
DefaultCluster    rocketmq-broker-0       0     172.16.8.224:10911     V4_8_0                   0.00(0,0ms)         0.00(0,0ms)          0 448646.10 0.8097
DefaultCluster    rocketmq-broker-1       0     172.16.4.144:10911     V4_8_0                   0.00(0,0ms)         0.00(0,0ms)          0 448646.10 0.1669
DefaultCluster    rocketmq-broker-2       0     172.16.3.125:10911     V4_8_0                   0.00(0,0ms)         0.00(0,0ms)          0 448646.10 0.1470
```

## e2e

The example is verified end to end by the github workflow `.github/workflows/e2e.yml`,
it starts the cluster of `compose/docker-compose.yml` and runs a java test suite
against it.

| test | what it checks |
| --- | --- |
| `ClusterRegistrationTest` | every name server knows every broker of the cluster |
| `BrokerConfigTest` | the brokers run with the configuration of `compose/broker.sed` |
| `TopicRouteTest` | a new topic is routed to all brokers with the configured queues |
| `SyncSendConsumeTest` | a message that is sent synchronously arrives |
| `AsyncSendConsumeTest` | a message that is sent asynchronously arrives |
| `OneWaySendConsumeTest` | a message that is sent one way arrives |
| `OrderedMessageTest` | the messages of a queue keep their order |
| `DelayMessageTest` | a delayed message arrives after its delay |
| `TransactionMessageTest` | a committed transaction arrives, a rolled back one does not |
| `BroadcastConsumeTest` | a consumer in broadcast mode receives the message |
| `ConsumerOffsetTest` | a consumer continues at the offset it has stored |
| `DashboardTest` | the dashboard shows the brokers and the topics |

The workflow runs on every push to `main`, on every pull request, on demand
(`workflow_dispatch`) and every night (`schedule`). The logs of the cluster are
uploaded as an artifact of the run, the kubernetes manifest of `k8s/` is
validated with kubeconform in a second job.

### the compose overlay

`compose/docker-compose.e2e.yml` is only used by the tests, it publishes the
name servers on the host, so that the test suite can reach them:

```bash
cd compose
export COMPOSE_FILE=docker-compose.yml:docker-compose.e2e.yml
./launch.sh -d
```

The brokers keep the address they detect inside the compose network, that
address is routable from the host, so they do not have to be published.

### run the tests locally

```bash
# start the cluster and wait until the brokers are registered
./scripts/e2e-up.sh

# run the tests
mvn -f e2e/pom.xml verify

# collect the logs of the cluster
./scripts/e2e-logs.sh e2e-logs

# stop the cluster
./scripts/e2e-down.sh
```

The scripts and the tests can be tuned with the environment:

| variable | default | meaning |
| --- | --- | --- |
| `E2E_NAMESRV1_PORT` | `9876` | the host port of the first name server |
| `E2E_NAMESRV2_PORT` | `9877` | the host port of the second name server |
| `E2E_NAMESRV3_PORT` | `9878` | the host port of the third name server |
| `E2E_SUBNET` | `172.222.0.0/16` | the subnet of the compose network |
| `E2E_BROKER_COUNT` | `3` | the number of brokers the cluster waits for |
| `E2E_READY_TIMEOUT` | `300` | the seconds the cluster may take to start |

## ref

* <https://github.com/dyrnq/docker-rocketmq>
* <https://hub.docker.com/r/dyrnq/rocketmq>
