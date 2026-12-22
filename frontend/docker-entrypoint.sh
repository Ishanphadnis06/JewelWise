#!/bin/sh
set -eu

ENV_CONFIG_PATH="/usr/share/nginx/html/env-config.js"
PROXY_INC_PATH="/etc/nginx/conf.d/jewelwise-api-proxy.inc"

if [ -n "${JEWELWISE_API_BASE:-}" ]; then
    # Escape backslashes and double quotes safely for JS string literal
    ESCAPED_API_BASE=$(printf '%s' "${JEWELWISE_API_BASE}" | sed 's/\\/\\\\/g; s/"/\\"/g')
    cat > "${ENV_CONFIG_PATH}" <<EOF
/* Generated at container startup from JEWELWISE_API_BASE */
window.JEWELWISE_API_BASE = "${ESCAPED_API_BASE}";
EOF
else
    cat > "${ENV_CONFIG_PATH}" <<'EOF'
/* Default runtime configuration: config.js resolves /api or http://localhost:8080/api */
EOF
fi

if [ -n "${JEWELWISE_BACKEND_PROXY_URL:-}" ]; then
    CLEAN_PROXY_URL=$(printf '%s' "${JEWELWISE_BACKEND_PROXY_URL}" | sed 's:/*$::')
    cat > "${PROXY_INC_PATH}" <<EOF
location /api/ {
    proxy_pass ${CLEAN_PROXY_URL}/api/;
    proxy_http_version 1.1;
    proxy_set_header Host \$http_host;
    proxy_set_header X-Real-IP \$remote_addr;
    proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto \$scheme;
    client_max_body_size 8M;
}
EOF
else
    : > "${PROXY_INC_PATH}"
fi
