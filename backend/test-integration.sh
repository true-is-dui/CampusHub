#!/usr/bin/env bash
# 使用正式 Schema 和一次性 MySQL / Redis 运行后端测试，不读取私有数据库配置。
set -euo pipefail
task_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
redis_container_id=
test_container_id=
cleanup() {
    if [[ -n "$redis_container_id" ]]; then
        docker rm -f "$redis_container_id" >/dev/null
    fi
    if [[ -n "$test_container_id" ]]; then
        docker rm -f "$test_container_id" >/dev/null
    fi
}
trap cleanup EXIT
test_password="$(openssl rand -hex 24)"
test_container_id="$(docker run --rm -d --label campushub.test=mysql \
    --tmpfs /var/lib/mysql:rw,size=512m -p 127.0.0.1::3306 \
    -e TZ=Asia/Shanghai -e MYSQL_ROOT_PASSWORD="$test_password" \
    mysql:8.0 --default-time-zone=+08:00)"
mysql_test() {
    docker exec -i "$test_container_id" sh -c \
        'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql --protocol=TCP --host=127.0.0.1 --user=root "$@"' sh "$@"
}
for attempt in $(seq 1 60); do
    if mysql_test --execute="SELECT 1" >/dev/null 2>&1; then
        break
    fi
    if [[ "$attempt" == 60 ]]; then
        echo 'Temporary test MySQL did not become ready.' >&2
        exit 1
    fi
    sleep 1
done
mysql_test < "$task_root/backend/src/main/resources/schema.sql"
test_binding="$(docker port "$test_container_id" 3306/tcp)"
export CAMPUSHUB_TEST_DB_URL="jdbc:mysql://127.0.0.1:${test_binding##*:}/campushub?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai"
export CAMPUSHUB_TEST_DB_USERNAME=root
export CAMPUSHUB_TEST_DB_PASSWORD="$test_password"
redis_password="$(openssl rand -hex 24)"
redis_container_id="$(docker run --rm -d --label campushub.test=redis \
    -p 127.0.0.1::6379 -e REDIS_PASSWORD="$redis_password" redis:8.2-alpine \
    sh -c 'exec redis-server --requirepass "$REDIS_PASSWORD"')"
for attempt in $(seq 1 60); do
    if docker exec -e REDISCLI_AUTH="$redis_password" "$redis_container_id" redis-cli ping 2>/dev/null | grep -q PONG; then
        break
    fi
    if [[ "$attempt" == 60 ]]; then
        echo 'Temporary test Redis did not become ready.' >&2
        exit 1
    fi
    sleep 1
done
redis_binding="$(docker port "$redis_container_id" 6379/tcp)"
export SPRING_DATA_REDIS_HOST=127.0.0.1
export SPRING_DATA_REDIS_PORT="${redis_binding##*:}"
export SPRING_DATA_REDIS_PASSWORD="$redis_password"
export TZ=Asia/Shanghai
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"
cd "$task_root/backend"
./mvnw -B -ntp -Dspring.config.import= "$@" clean verify
