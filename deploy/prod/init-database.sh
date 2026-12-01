#!/bin/bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

# .env 使用模板中的 KEY=value 格式，密码为随机十六进制字符串。
set -a
# shellcheck disable=SC1091
source .env
set +a
: "${MYSQL_CONTAINER:?Set MYSQL_CONTAINER in .env}"
: "${MYSQL_PASSWORD:?Set MYSQL_PASSWORD in .env}"
if [[ ! "$MYSQL_PASSWORD" =~ ^[a-fA-F0-9]{64}$ ]]; then
  echo 'MYSQL_PASSWORD must be a 64-character random hex string.' >&2
  exit 1
fi

mysql_root() {
  docker exec -i "$MYSQL_CONTAINER" sh -c \
    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --batch --skip-column-names'
}

# 只初始化全新的 CampusHub 数据库；已有库或账号时停止，避免重置已有数据。
existing=$(mysql_root <<'SQL'
SELECT
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = 'campushub')
  + (SELECT COUNT(*) FROM mysql.user WHERE User = 'campushub');
SQL
)
if [[ "$existing" != 0 ]]; then
  echo 'CampusHub database or account already exists; initialization stopped.' >&2
  exit 1
fi

mysql_root <<SQL
CREATE DATABASE campushub CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'campushub'@'%' IDENTIFIED BY '$MYSQL_PASSWORD';
GRANT ALL PRIVILEGES ON campushub.* TO 'campushub'@'%';
SQL

for sql in mysql/init/01-schema.sql mysql/init/02-data-test.sql; do
  docker exec -i -e MYSQL_PWD="$MYSQL_PASSWORD" "$MYSQL_CONTAINER" \
    mysql -ucampushub campushub < "$sql"
done

# 仅为共享 MySQL 增加 CampusHub 专用网络连接，不重建或重启原容器。
if ! docker network inspect campushub-data >/dev/null 2>&1; then
  docker network create campushub-data >/dev/null
fi
if ! docker network inspect -f '{{range .Containers}}{{println .Name}}{{end}}' campushub-data \
    | grep -Fxq "$MYSQL_CONTAINER"; then
  docker network connect --alias campushub-mysql campushub-data "$MYSQL_CONTAINER"
fi
echo 'CampusHub database and demo data initialized.'
