# docker-rocketmq-example

[![e2e](https://github.com/dyrnq/docker-rocketmq-example/actions/workflows/e2e.yml/badge.svg)](https://github.com/dyrnq/docker-rocketmq-example/actions/workflows/e2e.yml)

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

The workflow runs on every push, on every pull request, on demand
(`workflow_dispatch`) and every night (`schedule`), so a change is verified
before it lands on `main`. It has two jobs, each of them runs the suite
against three images:

| job | what it does |
| --- | --- |
| `e2e (docker compose)` | starts the cluster of `compose/` and runs the test suite against it |
| `e2e (kubernetes)` | installs k3s, deploys `k8s/rocketmq-example.yml` and runs the same test suite against the cluster of the pods |

The logs of the cluster are uploaded as an artifact of every run.

### the images

The image of a release carries the jdk, every release has a jdk 8 and a
jdk 21 image. Every image is tested with the client of its release:

| image | jdk | client |
| --- | --- | --- |
| `dyrnq/rocketmq:4.9.4` | 8 | 4.9.4 |
| `dyrnq/rocketmq:4.9.4-jdk21` | 21 | 4.9.4 |
| `dyrnq/rocketmq:5.5.1-jdk25` | 25 | 5.5.1 |

The jdk 25 image exists for the latest release only, that entry is therefore
the current release and not the one of the example.

The releases before 5.3.2 pass `-XX:-UseBiasedLocking` to the broker, a flag
the jvm does not know anymore on jdk 18 and later, so the example sets
`-XX:+IgnoreUnrecognizedVMOptions` in `JAVA_OPT` of the broker. The release
script puts the options of `JAVA_OPT` in front of its own, so the unknown
flag is ignored. It is harmless on jdk 8.

`JAVA_TOOL_OPTIONS` would do as well, but the jvm prints a line about it
before its version and the release script of the broker reads the version
from the first line of `java -version` to pick the gc options — the broker
of a jdk 8 image would get the gc options of jdk 9 and refuse to start.
`JAVA_TOOL_OPTIONS` is the variable for the clients, the `mqadmin` of the
image does not read `JAVA_OPT`.

The api of the client changed between the 4.x and the 5.x releases: a few
classes moved from `rocketmq-common` to `rocketmq-remoting` and the admin
client got another signature of `createTopic`. The suite runs against the
client of the release of the broker it talks to, the calls that changed are
made with reflection in `e2e/src/test/java/io/github/dyrnq/rocketmq/e2e/ClientCompat.java`.

The image is picked with the `ROCKETMQ_IMAGE` variable, the client of the
test suite with `-Drocketmq.version`:

```bash
ROCKETMQ_IMAGE=dyrnq/rocketmq:4.9.4-jdk21 ./scripts/e2e-up.sh

mvn -f e2e/pom.xml verify -Drocketmq.version=4.9.4
```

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
| `ROCKETMQ_IMAGE` | `dyrnq/rocketmq:4.9.4` | the image the cluster runs |
| `E2E_NAMESRV1_PORT` | `9876` | the host port of the first name server |
| `E2E_NAMESRV2_PORT` | `9877` | the host port of the second name server |
| `E2E_NAMESRV3_PORT` | `9878` | the host port of the third name server |
| `E2E_SUBNET` | `172.222.0.0/16` | the subnet of the compose network |
| `E2E_BROKER_COUNT` | `3` | the number of brokers the cluster waits for |
| `E2E_READY_TIMEOUT` | `300` | the seconds the cluster may take to start |
| `E2E_PULL_RETRIES` | `3` | the attempts the script makes to pull the images |
| `E2E_PULL_RETRY_DELAY` | `15` | the seconds between two attempts |

The images are pulled before the cluster starts, a pull that fails is
retried: the registry is not always available, a `502` of the registry
should not fail the whole run.

The ports and the subnet have to be moved when the host already uses them,
docker refuses overlapping pools and a published port can only be used once:

```bash
E2E_NAMESRV1_PORT=19876 E2E_NAMESRV2_PORT=19877 E2E_NAMESRV3_PORT=19878 \
E2E_SUBNET=172.223.0.0/16 ./scripts/e2e-up.sh

mvn -f e2e/pom.xml verify \
  -Drocketmq.namesrv.addr=localhost:19876 \
  -Drocketmq.namesrv.addr2=localhost:19877 \
  -Drocketmq.namesrv.addr3=localhost:19878
```

The tests do not need the cluster of this repository, they run against any
cluster that is reachable from the host:

```bash
mvn -f e2e/pom.xml verify \
  -Drocketmq.namesrv.addr=localhost:9876 \
  -Drocketmq.dashboard.url=http://localhost:28080
```

The names of the brokers are a property of the suite, the compose example
names them `mqbroker1..3` while the kubernetes example names them after their
pods:

```bash
mvn -f e2e/pom.xml verify \
  -Drocketmq.namesrv.addr=10.42.0.5:9876 \
  -Drocketmq.broker.names=rocketmq-broker-0,rocketmq-broker-1,rocketmq-broker-2
```

### the kubernetes example

The manifest of `k8s/rocketmq-example.yml` can be deployed into any
namespace, the brokers reach the name servers with their short names:

```bash
kubectl create namespace rocketmq
kubectl -n rocketmq apply -f k8s/rocketmq-example.yml
kubectl -n rocketmq rollout status statefulset/rocketmq-namesrv
kubectl -n rocketmq rollout status statefulset/rocketmq-broker
```

The pods are reachable from the host, so the test suite can be run against
them:

```bash
mvn -f e2e/pom.xml verify \
  -Drocketmq.namesrv.addr=$(kubectl -n rocketmq get pod rocketmq-namesrv-0 -o jsonpath='{.status.podIP}'):9876 \
  -Drocketmq.namesrv.addr2=$(kubectl -n rocketmq get pod rocketmq-namesrv-1 -o jsonpath='{.status.podIP}'):9876 \
  -Drocketmq.namesrv.addr3=$(kubectl -n rocketmq get pod rocketmq-namesrv-2 -o jsonpath='{.status.podIP}'):9876 \
  -Drocketmq.broker.names=rocketmq-broker-0,rocketmq-broker-1,rocketmq-broker-2
```

The dashboard is not part of the kubernetes example, the `DashboardTest` is
skipped when there is no dashboard to talk to.

## ref

* <https://github.com/dyrnq/docker-rocketmq>
* <https://hub.docker.com/r/dyrnq/rocketmq>
