#!/bin/sh
set -eu

cd "${PROJECT_DIR:?SERVER_PROJECT_DIR is required}"
test -f .env

# 未更新的服务继续使用服务器 .env 中记录的镜像版本。
set --
if [ -n "${BACKEND_IMAGE:-}" ]; then
  export BACKEND_IMAGE
  set -- "$@" backend
else
  unset BACKEND_IMAGE
fi
if [ -n "${FRONTEND_IMAGE:-}" ]; then
  export FRONTEND_IMAGE
  set -- "$@" frontend
else
  unset FRONTEND_IMAGE
fi
test "$#" -gt 0

# CI Token 只用于本次部署，凭据不写入用户共享的 Docker 配置。
if [ -n "${GHCR_TOKEN:-}" ]; then
  registry_config=$(mktemp -d "$PWD/.registry-auth.XXXXXX")
  trap 'rm -rf -- "$registry_config"' EXIT
  export DOCKER_CONFIG="$registry_config"
  printf '%s' "$GHCR_TOKEN" | docker login ghcr.io -u "${GHCR_USER:?GHCR_USER is required}" --password-stdin
  unset GHCR_TOKEN
fi

docker compose -f docker-compose.yml config --quiet
docker compose -f docker-compose.yml pull "$@"
docker compose -f docker-compose.yml up -d --no-deps --wait "$@"

# 保留已部署的版本，后续 Compose 操作及另一侧服务更新使用相同镜像。
save_image() {
  key="$1"
  value="$2"
  if grep -q "^$key=" .env; then
    sed -i "s|^$key=.*|$key=$value|" .env
  else
    printf '\n%s=%s\n' "$key" "$value" >> .env
  fi
}
if [ -n "${BACKEND_IMAGE:-}" ]; then
  save_image BACKEND_IMAGE "$BACKEND_IMAGE"
fi
if [ -n "${FRONTEND_IMAGE:-}" ]; then
  save_image FRONTEND_IMAGE "$FRONTEND_IMAGE"
fi
